package com.steelcloud.core.api.market;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;

import java.util.OptionalLong;

/**
 * 市场价：近期非政府成交均价 → 村民基准价 → 无价。
 *
 * 均价窗口大小、绿宝石兑换率等参数由实现层按配置提供，核心不写死。
 */
public interface MarketPriceService {
    /** 均价窗口大小（最近多少笔成交参与平均）。 */
    int window();

    void recordTrade(Item item, long unitPrice);

    void recordTrade(Identifier itemId, long unitPrice);

    OptionalLong averagePrice(Item item);

    OptionalLong priceOf(ItemStack stack);

    OptionalLong priceOf(Item item);

    int tradeCount(Item item);
}
