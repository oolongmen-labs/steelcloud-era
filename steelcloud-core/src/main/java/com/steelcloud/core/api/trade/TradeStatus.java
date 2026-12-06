package com.steelcloud.core.api.trade;

/** 一次柜台交易的状态。 */
public enum TradeStatus {
    SUCCESS, NO_STOCK, NO_PRICE, TOO_EXPENSIVE, PAYMENT_FAILED,
    /** 收购时玩家手里的数量不够。 */
    NOT_ENOUGH_ITEMS,
    /** 收购门槛：该物品从未在玩家背包里出现过。 */
    NOT_OWNED,
    /** 政府账面不足以支付收购款。 */
    TREASURY_EMPTY,
    /** 柜台本轮不收这件物品（收购清单是每轮抽的 8 项）。 */
    NOT_WANTED,
    /** 超过该玩家今天对这件物品的买卖限额。 */
    LIMIT_REACHED
}
