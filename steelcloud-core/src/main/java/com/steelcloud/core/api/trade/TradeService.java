package com.steelcloud.core.api.trade;

import com.steelcloud.core.api.currency.PaymentResult;
import net.minecraft.item.Item;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

import java.util.List;

/**
 * 柜台交易引擎：玩家付钱 → 扣货 → 交货 → 入账 → 回写市场价。
 *
 * <p>资金模型是「现收现熔」：钱由 {@code payToVoidWithChange} 直接收进系统（找零由系统铸造），
 * 柜台身上不存任何货币，所以拆柜台、换班都不牵涉现金。收入按柜台声明的归属入账——
 * 于是「现金消失」等价于「转成虚拟资产」，归属方资产不减少。
 *
 * <p>价格优先级：柜台自定价 → 市场价（近期成交均价 → 基准价）。
 * 所有方法都在服务端线程调用。
 */
public interface TradeService {
    /** 单笔上限，与 {@code PaymentServiceImpl.MAX_AMOUNT} 保持一致。 */
    long MAX_ORDER_VALUE = 100_000L;

    /** 当前货架（按商品 ID 排序，便于 GUI 与命令列表稳定）。 */
    List<TradeQuote> quotes(TradeCounter counter);

    /** 售价：柜台自定价优先，否则政府物价表，最后才退回市场价；都没有返回 0（不可售）。 */
    long unitPrice(TradeCounter counter, Item item);

    /**
     * 买 {@code count} 件。
     *
     * <p>顺序刻意是「先算后扣」：库存、价格、金额上限全部校验完才动物品栏，
     * 付款失败时库存一件不动，付款成功后库存必减，不会出现钱货两空。
     */
    TradeOutcome buy(ServerPlayerEntity buyer, TradeCounter counter, Item item, int count);

    /** 收购单价：柜台声明才有（政府走物价表 sell 价），否则 0。 */
    long sellPrice(TradeCounter counter, Item item);

    /**
     * 玩家把物品卖给柜台（柜台收购）。
     *
     * <p>门槛：物品必须曾经出现在玩家背包里（{@link com.steelcloud.core.api.market.ItemOwnershipService}）；
     * 政府柜台还要先从政府账面支出货款，账上不够则拒收。顺序仍是「先算后扣」：
     * 数量、价格、拥有记录、财政余额全部过完才动背包，扣货后付款失败会把货还回去。
     */
    TradeOutcome sell(ServerPlayerEntity seller, TradeCounter counter, Item item, int count);

    /** 把货架打到聊天栏（右键柜台与 {@code trade list} 共用）。 */
    void sendShelf(ServerPlayerEntity player, TradeCounter counter);

    /** 把支付失败原因翻译成给玩家看的一句话。 */
    Text describe(PaymentResult result);
}
