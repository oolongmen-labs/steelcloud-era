package com.steelcloud.industry.content;

/**
 * 机械能来源：可以被下游「拉」的方块（产出装置、储能、传动轴端点）。
 *
 * <p>能量流是<b>拉</b>的：只有下游索要时才结算，因此链路不需要知道下游有谁。
 */
public interface MechanicalEnergyProvider {
    /**
     * @param maxKj   最多要多少 kJ
     * @param simulate true 时只试算
     * @return 实际给出量
     */
    long provideEnergy(long maxKj, boolean simulate);

    /**
     * 从哪一面能取到能量。
     *
     * @param face 本装置朝向索取者那一侧的面（世界方向）
     * @return false 表示这一面不连接，索取者不该把它当上游
     */
    default boolean canConnect(net.minecraft.util.math.Direction face) {
        return true;
    }

    /** 带面的取能：不连接的面一律返回 0，避免「侧面蹭能量」。 */
    default long provideEnergy(net.minecraft.util.math.Direction face, long maxKj, boolean simulate) {
        return canConnect(face) ? provideEnergy(maxKj, simulate) : 0L;
    }

    /** 本装置这一段的转速（RPM），仅供读数与将来的变速齿轮箱使用。 */
    default float speedRpm() {
        return 0.0f;
    }
}
