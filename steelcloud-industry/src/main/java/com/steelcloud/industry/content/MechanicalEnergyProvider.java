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

    /** 本装置这一段的转速（RPM），仅供读数与将来的变速齿轮箱使用。 */
    default float speedRpm() {
        return 0.0f;
    }
}
