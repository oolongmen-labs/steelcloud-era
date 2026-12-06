package com.steelcloud.core.api.trade;

import net.minecraft.item.Item;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.Map;
import java.util.OptionalLong;
import java.util.UUID;

/** 一个可交易的柜台：货架、单价来源、收款归属。 */
public interface TradeCounter {
    UUID id();

    /** 活引用：改库存必须写回柜台自身（实体字段 / 方块实体字段）。 */
    Map<Item, Integer> stock();

    int stockOf(Item item);

    void setStock(Item item, int count);

    /** 柜台自定价（企业价）；没有则交给市场价格或物价表。 */
    OptionalLong companyPrice(Item item);

    /** 是否用政府物价表定价：为 true 时买卖都只认 {@code PriceTableService}，不读市场成交价。 */
    default boolean usesPriceTable() {
        return false;
    }

    /** 本轮柜台愿意收购的物品清单（售货员每次补货重抽）；空表示什么也不收。 */
    default java.util.List<Item> purchaseList() {
        return java.util.List.of();
    }

    /** 收购价（政府从玩家手里买）；没有收购能力的柜台返回 empty。 */
    default OptionalLong sellPrice(Item item) {
        return OptionalLong.empty();
    }

    Identifier currencyId();

    void receiveRevenue(long amount, String reason);

    /** 收购付款的支出方；返回 null 表示该柜台不设账（直接铸币支付）。 */
    default java.util.UUID payerAccount() {
        return null;
    }

    Text shelfOwner();
}
