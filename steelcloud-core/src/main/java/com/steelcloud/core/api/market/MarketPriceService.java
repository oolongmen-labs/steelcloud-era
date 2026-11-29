package com.steelcloud.core.api.market;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;

import java.util.OptionalLong;

/** 市场价：近 10 笔非政府成交均价 → 村民基准价 → 无价。 */
public interface MarketPriceService {
    int WINDOW = 10;

    void recordTrade(Item item, long unitPrice);

    void recordTrade(Identifier itemId, long unitPrice);

    OptionalLong averagePrice(Item item);

    OptionalLong priceOf(ItemStack stack);

    OptionalLong priceOf(Item item);

    int tradeCount(Item item);
}
