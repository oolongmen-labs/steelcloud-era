package com.steelcloud.industry.content;

/**
 * 机械端口：能挂到钢云传动轴管网上、并实现 {@link MechanicalEnergyConsumer} 的方块。
 *
 * <p>存在的唯一理由是解耦：传动轴判断邻居要不要连线时，只需要认这个接口，
 * 不必 import 任何 Create 的类。这样「没装机械动力」时主模块完全不接触兼容代码。
 */
public interface MechanicalPortBlock {
}
