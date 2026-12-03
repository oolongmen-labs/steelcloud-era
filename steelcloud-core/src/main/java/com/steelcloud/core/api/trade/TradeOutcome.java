package com.steelcloud.core.api.trade;

import net.minecraft.item.Item;
import net.minecraft.text.Text;

/**
 * 一次成交的结果。
 *
 * <p>{@code detail} 是给玩家看的一句话（可翻译文本），只在失败时非空；
 * 成功的默认文案由调用方决定，引擎不代写。
 */
public record TradeOutcome(TradeStatus status, Item item, int count, long total, long unitPrice,
                           Text detail) {
    public boolean ok() {
        return status == TradeStatus.SUCCESS;
    }
}
