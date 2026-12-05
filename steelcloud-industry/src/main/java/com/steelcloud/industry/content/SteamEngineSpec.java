package com.steelcloud.industry.content;

/**
 * 蒸汽机的全部可调数值，集中在这里，方便手感调整。
 *
 * <p>单位约定：能量 kJ，功率 kJ/s；水以「级」为对外单位，内部用 1000 单位 = 1 级。
 */
public final class SteamEngineSpec {
    /** 核心的机械能缓冲上限。满了之后继续产出直接损耗（用户明确要求）。 */
    public static final long CAPACITY_KJ = 10_000L;

    /** 每完成一圈（一个冶炼进度条）结算的能量，再乘效率。 */
    public static final double CYCLE_KJ = 250.0;

    /** 一台炉子一圈的原版时间：熔炉 200 tick，高炉/烟熏炉 100 tick。 */
    public static final int FURNACE_CYCLE_TICKS = 200;
    public static final int FAST_CYCLE_TICKS = 100;

    /** 内部水值：1000 = 1 级（一个炼药锅满水为 3 级）。 */
    public static final int WATER_UNITS_PER_LEVEL = 1000;
    public static final int WATER_CAPACITY = 3 * WATER_UNITS_PER_LEVEL;

    /** 每消耗 1 级水对应的发电量；数值越大越省水。 */
    public static final double KJ_PER_WATER_LEVEL = 2_500.0;

    /** 效率曲线 η(N) = 1 + 0.15 × (N − 1)，最多按 6 台算。 */
    public static final double EFFICIENCY_STEP = 0.15;
    public static final int EFFICIENCY_MAX_FURNACES = 6;

    /** 管网单次扫描的方块上限，防止恶意/巨型结构卡服。 */
    public static final int PIPE_SCAN_LIMIT = 4096;

    /** 补水节拍（tick）。 */
    public static final int REFILL_INTERVAL = 20;

    /** 传动轴网络：每秒最多推送的能量。 */
    public static final double TRANSFER_KJ_PER_SECOND = 200.0;

    /** 产出装置定下的转速（RPM）。传动轴沿线传递这个值，目前不影响能量结算。 */
    public static final float SPEED_RPM = 32.0f;
    /** 传动损耗：基础 2%，每段轴 +0.2%，上限 20%。 */
    public static final double TRANSFER_LOSS_BASE = 0.02;
    public static final double TRANSFER_LOSS_PER_SHAFT = 0.002;
    public static final double TRANSFER_LOSS_MAX = 0.20;

    private SteamEngineSpec() {}

    public static double efficiency(int furnaces) {
        if (furnaces <= 0) {
            return 1.0;
        }
        int counted = Math.min(furnaces, EFFICIENCY_MAX_FURNACES);
        return 1.0 + EFFICIENCY_STEP * (counted - 1);
    }

    /** 传动损耗率（0~1）。 */
    public static double transferLoss(int shafts) {
        if (shafts <= 0) {
            return 0.0;
        }
        return Math.min(TRANSFER_LOSS_MAX, TRANSFER_LOSS_BASE + TRANSFER_LOSS_PER_SHAFT * shafts);
    }

    /** kJ → 内部水值。 */
    public static double waterUnitsForKj(double kj) {
        return kj / KJ_PER_WATER_LEVEL * WATER_UNITS_PER_LEVEL;
    }
}
