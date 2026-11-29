package com.steelcloud.core.api.society;

import net.minecraft.inventory.Inventory;

/** 非玩家持有的现钞箱；6 格对应 6 种面额，可直接交给支付层。 */
public interface CompanyWallet {
    Inventory inventory();

    long totalValue();

    void clear();
}
