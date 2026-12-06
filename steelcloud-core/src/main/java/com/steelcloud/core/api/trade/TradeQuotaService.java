package com.steelcloud.core.api.trade;

import net.minecraft.item.Item;
import net.minecraft.server.network.ServerPlayerEntity;

/**
 * 每个玩家、每种物品、每个游戏日的交易限额。
 *
 * <p>只做「还能成交多少」与「记一笔」，具体怎么算限额由实现方决定
 * （当前实现按物品价格折算每日可成交金额，价格越高件数越少）。
 * 引擎在扣货 / 扣钱之前查，成功后记账；没有实现时视为不限额。
 */
public interface TradeQuotaService {
    /** 该玩家今天还能从柜台买多少件；-1 表示不限额。 */
    int remainingBuy(ServerPlayerEntity player, Item item);

    /** 该玩家今天还能卖给柜台多少件；-1 表示不限额。 */
    int remainingSell(ServerPlayerEntity player, Item item);

    /** 成交后记账（数量为实际成交件数）。 */
    void consumeBuy(ServerPlayerEntity player, Item item, int count);

    void consumeSell(ServerPlayerEntity player, Item item, int count);

    /** 今天该物品的限额（用于界面展示）。 */
    int dailyLimitBuy(Item item);

    int dailyLimitSell(Item item);
}
