package com.steelcloud.industry.water;

import com.steelcloud.industry.content.SteamEngineSpec;
import com.steelcloud.industry.content.WaterPipeBlock;
import net.minecraft.block.AbstractCauldronBlock;
import net.minecraft.block.BlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.BlockView;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 连接水管网络扫描。
 *
 * <p>不做流体模拟：管道只回答两件事 —— 「这套管网有几个合法取水口」和
 * 「管网旁边有哪些炼药锅」。扫描是纯函数，由核心方块实体在结构变化时调用，
 * 结果缓存下来，每 tick 不做世界查询。
 */
public final class WaterNetwork {
    private WaterNetwork() {}

    /**
     * @param intakes   合法取水口（水方块坐标，已去重）
     * @param cauldrons 与管网相邻的炼药锅坐标
     * @param pipes     本次遍历到的管道数量
     */
    public record Result(Set<BlockPos> intakes, List<BlockPos> cauldrons, int pipes) {
        public static final Result EMPTY = new Result(Set.of(), List.of(), 0);
    }

    /** 从核心出发，沿相邻水管做广度优先遍历。 */
    public static Result scan(BlockView world, BlockPos corePos) {
        Set<BlockPos> pipes = new LinkedHashSet<>();
        Set<BlockPos> intakes = new LinkedHashSet<>();
        Set<BlockPos> cauldrons = new LinkedHashSet<>();
        Deque<BlockPos> queue = new ArrayDeque<>();

        for (Direction direction : Direction.values()) {
            BlockPos neighbor = corePos.offset(direction);
            if (world.getBlockState(neighbor).getBlock() instanceof WaterPipeBlock && pipes.add(neighbor)) {
                queue.add(neighbor);
            }
        }
        if (queue.isEmpty()) {
            return Result.EMPTY;
        }

        while (!queue.isEmpty() && pipes.size() <= SteamEngineSpec.PIPE_SCAN_LIMIT) {
            BlockPos pipe = queue.poll();
            for (Direction direction : Direction.values()) {
                BlockPos next = pipe.offset(direction);
                BlockState state = world.getBlockState(next);
                if (state.getBlock() instanceof WaterPipeBlock) {
                    if (pipes.add(next)) {
                        queue.add(next);
                    }
                    continue;
                }
                if (state.getBlock() instanceof AbstractCauldronBlock) {
                    cauldrons.add(next.toImmutable());
                    continue;
                }
                // 管道的非管道侧面直接贴着的水，才登记为取水口
                if (OpenWaterCheck.isIntake(world, next)) {
                    intakes.add(next.toImmutable());
                }
            }
            // 吸水口的「够得着」范围：管道正下方隔一格的水也算。
            // 玩家习惯把竖管末端停在水面上方一格（不泡进水里），
            // 只要这一格水本身是合法开放水域，就当作取水口（问题⑤）。
            // 下方一格若还是管道，它自己会在队列里处理，这里不重复登记。
            if (!(world.getBlockState(pipe.down(1)).getBlock() instanceof WaterPipeBlock)
                    && OpenWaterCheck.isIntake(world, pipe.down(2))) {
                intakes.add(pipe.down(2).toImmutable());
            }
        }

        return new Result(new HashSet<>(intakes), new ArrayList<>(cauldrons), pipes.size());
    }
}
