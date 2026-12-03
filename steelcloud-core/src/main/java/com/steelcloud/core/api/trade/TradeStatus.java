package com.steelcloud.core.api.trade;

/** 一次柜台交易的状态。 */
public enum TradeStatus {
    SUCCESS, NO_STOCK, NO_PRICE, TOO_EXPENSIVE, PAYMENT_FAILED
}
