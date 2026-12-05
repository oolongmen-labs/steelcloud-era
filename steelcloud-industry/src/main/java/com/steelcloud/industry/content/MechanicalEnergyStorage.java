package com.steelcloud.industry.content;

/**
 * 机械能存储的统一口径：全模组只认 kJ。
 *
 * <p>功率即「每 tick 结算的 kJ × 20」，所以后续做能量传输方块、
 * 飞轮、传动轴时都实现这一个接口即可，不需要各自发明单位。
 */
public interface MechanicalEnergyStorage {
    long getEnergy();

    long getCapacity();

    /**
     * 输入能量，返回实际接收量。
     *
     * @param simulate true 时只试算不落账（供管道/传输方块探量）
     */
    long insert(long amountKj, boolean simulate);

    /**
     * 抽取能量，返回实际抽出量。
     *
     * @param simulate true 时只试算不落账
     */
    long extract(long amountKj, boolean simulate);

    /** 压力 0~1，供仪表与后续传输逻辑判断。 */
    default float getPressure() {
        long capacity = getCapacity();
        return capacity <= 0L ? 0.0f : (float) Math.min(1.0, (double) getEnergy() / capacity);
    }
}
