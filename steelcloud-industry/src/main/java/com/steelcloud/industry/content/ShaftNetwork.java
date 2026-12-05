package com.steelcloud.industry.content;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.BlockView;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 传动轴网络扫描：从核心出发，找出连通的轴段与挂在轴上的负载。
 *
 * <p>和 {@link com.steelcloud.industry.water.WaterNetwork} 同一套思路：只在结构变化时扫一次，
 * 结果缓存在核心；每 tick 只做「按缓存列表送能量」。
 */
public final class ShaftNetwork {
    private ShaftNetwork() {}

    /**
     * @param shafts    连通轴段数量
     * @param consumers 负载（方块实体实现 {@link MechanicalEnergyConsumer}）坐标
     */
    public record Result(int shafts, List<BlockPos> consumers) {
        public static final Result EMPTY = new Result(0, List.of());
    }

    public static Result scan(BlockView world, BlockPos corePos) {
        Set<BlockPos> shafts = new LinkedHashSet<>();
        Set<BlockPos> consumers = new LinkedHashSet<>();
        Deque<BlockPos> queue = new ArrayDeque<>();

        for (Direction direction : Direction.values()) {
            BlockPos neighbor = corePos.offset(direction);
            if (world.getBlockState(neighbor).getBlock() instanceof DriveShaftBlock && shafts.add(neighbor)) {
                queue.add(neighbor);
            }
            if (isConsumer(world, neighbor)) {
                consumers.add(neighbor.toImmutable());
            }
        }
        if (queue.isEmpty()) {
            return new Result(0, new ArrayList<>(consumers));
        }

        while (!queue.isEmpty() && shafts.size() <= SteamEngineSpec.PIPE_SCAN_LIMIT) {
            BlockPos shaft = queue.poll();
            for (Direction direction : Direction.values()) {
                BlockPos next = shaft.offset(direction);
                if (world.getBlockState(next).getBlock() instanceof DriveShaftBlock) {
                    if (shafts.add(next)) {
                        queue.add(next);
                    }
                } else if (isConsumer(world, next)) {
                    consumers.add(next.toImmutable());
                }
            }
        }
        return new Result(shafts.size(), new ArrayList<>(consumers));
    }

    private static boolean isConsumer(BlockView world, BlockPos pos) {
        return world.getBlockEntity(pos) instanceof MechanicalEnergyConsumer;
    }
}
