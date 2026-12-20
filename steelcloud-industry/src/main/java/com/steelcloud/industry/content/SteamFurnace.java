package com.steelcloud.industry.content;

import net.minecraft.block.BlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

/**
 * 由 Mixin 织入 {@code AbstractFurnaceBlockEntity} 的「蒸汽模式」状态。
 *
 * <p>绑定关系存在炉子自己的 NBT 里（steelcloud:steam_core），核心坐标而不是对象引用，
 * 这样区块卸载/重载后依然能重新解析到核心。
 */
public interface SteamFurnace {
    @Nullable
    BlockPos steelcloud$getCorePos();

    void steelcloud$setCorePos(@Nullable BlockPos corePos);

    /** 解析绑定的核心；核心不存在时自动解绑并返回 null。 */
    @Nullable
    SteamEngineCoreBlockEntity steelcloud$resolveCore();

    /** 蒸汽模式下的整 tick 推进（由 Mixin 的 tick HEAD 调用并取消原版逻辑）。 */
    void steelcloud$steamTick(World world, BlockPos pos, BlockState state, SteamEngineCoreBlockEntity core);

    /** 当前是否处于「有火」状态（燃料正在燃烧）。 */
    boolean steelcloud$isBurning();

    /** 剩余燃烧 tick（检测仪读数用）。 */
    int steelcloud$burnTicks();

    /** 当前进度 tick。 */
    int steelcloud$cookTicks();

    /** 当前一圈需要多少 tick。 */
    int steelcloud$cookTotalTicks();
}
