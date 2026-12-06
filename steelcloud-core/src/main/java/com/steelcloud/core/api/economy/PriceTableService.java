package com.steelcloud.core.api.economy;

import net.minecraft.item.ItemStack;

import java.util.OptionalInt;
import java.util.OptionalLong;

public interface PriceTableService {
    OptionalLong getBuyPrice(ItemStack stack);
    OptionalLong getSellPrice(ItemStack stack);
    boolean isTradeable(ItemStack stack);

    /**
     * 该物品每个游戏日的成交件数上限（按方向区分）。
     *
     * <p>数据文件里给条目写 {@code "daily_cap": 32} 或 {@code "daily_cap": {"buy": 8, "sell": 32}}。
     * 返回 {@code empty} 表示没配，限额由实现方按金额折算。
     */
    default OptionalInt getDailyCap(ItemStack stack, boolean buy) {
        return OptionalInt.empty();
    }

    /** 语义版本号，如 "1.0.3"，与 xlsx 源文件版本对应。 */
    String getTableVersion();
}