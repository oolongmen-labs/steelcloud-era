package com.steelcloud.industry.content;

/**
 * 机械能负载：接受传动轴送来的能量。
 *
 * <p>与 {@link MechanicalEnergyStorage} 的区别：存储是「能存也能取」的容器，
 * 负载是「只进不出」的消费端（飞轮先收着，之后由机器从存储接口取用）。
 */
public interface MechanicalEnergyConsumer {
    /**
     * @param amountKj 本次最多可接收的能量
     * @param simulate true 时只试算
     * @return 实际接收量
     */
    long acceptEnergy(long amountKj, boolean simulate);
}
