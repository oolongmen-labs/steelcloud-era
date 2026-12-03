package com.steelcloud.core.api.trade;

import net.minecraft.item.Item;

/** 货架上的一项：商品、单价、剩余件数。 */
public record TradeQuote(Item item, long unitPrice, int stock) {
}
