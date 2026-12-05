package com.steelcloud.industry.water;

import com.steelcloud.industry.content.WaterPipeBlock;
import net.minecraft.block.BlockState;
import net.minecraft.block.LilyPadBlock;
import net.minecraft.fluid.FluidState;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.BlockView;

/**
 * 「开放水域」判定 —— 水管取水口的唯一合法依据。
 *
 * <p>口径来自原版钓鱼对 open water 的定义（5×4×5 视野内每层只能是纯水源或空气/睡莲），
 * 这里按标准档落地为可建造的三条硬条件：
 * <ol>
 *   <li>取水那一格是<b>水源方块</b>（流动水不算）；</li>
 *   <li>向下连续 3 格都是水源（对应浮标可能沉一格，浅水不合格）；</li>
 *   <li>向上 2 格通透（空气/睡莲/无碰撞含水方块），水平 3×3 整层都是水源。</li>
 * </ol>
 *
 * <p>这样做的好处：2×2 无限水源池、室内加盖水池、水渠引水统统不合格，
 * 玩家必须把取水口建在真正的湖、河、海上 —— 选址成了工业线的第一个决策。
 */
public final class OpenWaterCheck {
    private OpenWaterCheck() {}

    /** 判断 pos 这一格水能否作为取水口。pos 必须是水方块本身。 */
    public static boolean isIntake(BlockView world, BlockPos pos) {
        if (!isStillWater(world, pos)) {
            return false;
        }
        // 深度：向下连续 3 格水源
        if (!isStillWater(world, pos.down(1)) || !isStillWater(world, pos.down(2))) {
            return false;
        }
        // 上方 2 格必须通透，否则算「加盖水池」
        if (!isOpenAbove(world, pos.up(1)) || !isOpenAbove(world, pos.up(2))) {
            return false;
        }
        // 水平方向：取水口必然贴着岸，所以不要求「接触水格」四周铺满，
        // 而是要求这一层附近存在一个 3×3 的纯水源窗口（管道自身格不计）。
        // 这既能挡住 1×1、2×2 无限水坑，也符合「取水口要建在大片水面上」的直觉。
        if (!hasOpenWaterPatch(world, pos)) {
            return false;
        }
        return true;
    }

    private static boolean hasOpenWaterPatch(BlockView world, BlockPos pos) {
        BlockPos.Mutable cursor = new BlockPos.Mutable();
        for (int offsetX = -2; offsetX <= 0; offsetX++) {
            for (int offsetZ = -2; offsetZ <= 0; offsetZ++) {
                boolean allWater = true;
                for (int dx = 0; dx < 3 && allWater; dx++) {
                    for (int dz = 0; dz < 3; dz++) {
                        cursor.set(pos.getX() + offsetX + dx, pos.getY(), pos.getZ() + offsetZ + dz);
                        if (world.getBlockState(cursor).getBlock() instanceof WaterPipeBlock) {
                            continue;
                        }
                        if (!isStillWater(world, cursor)) {
                            allWater = false;
                            break;
                        }
                    }
                }
                if (allWater) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean isStillWater(BlockView world, BlockPos pos) {
        FluidState fluid = world.getFluidState(pos);
        return fluid.isStill() && fluid.isIn(FluidTags.WATER);
    }

    private static boolean isOpenAbove(BlockView world, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        return state.isAir()
                || state.getBlock() instanceof LilyPadBlock
                || !state.isSolidBlock(world, pos);
    }
}
