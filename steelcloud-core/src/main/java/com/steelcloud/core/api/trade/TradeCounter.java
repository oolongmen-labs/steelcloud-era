package com.steelcloud.core.api.trade;

import net.minecraft.item.Item;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.Map;
import java.util.OptionalLong;
import java.util.UUID;

/**
 * 一个「柜台」：交易引擎只认这个接口，不认具体实体或方块。
 *
 * <p>谁想卖东西——售货员、自动售货机、火车餐车——实现它即可获得整套交易能力
 * （货架、定价、扣款找零、入账、成交价回写市场价）。引擎不假设柜台归政府还是企业：
 * 自定价由 {@link #companyPrice} 提供，钱进哪儿由 {@link #receiveRevenue} 决定。
 *
 * <p>实现方须保证 {@link #stock()} 返回的是**活引用**（引擎直接读 Map 生成货架），
 * 修改库存走 {@link #setStock}。所有调用都在服务端线程上。
 */
public interface TradeCounter {
    /** 柜台标识，只用于流水与日志（"clerk-sale:&lt;id&gt;"）。 */
    UUID id();

    /** 实时货架：商品 → 件数（件数 &le; 0 视为无货）。 */
    Map<Item, Integer> stock();

    int stockOf(Item item);

    void setStock(Item item, int count);

    /** 柜台自定价；没定价就返回空，交给市场价兜底。 */
    OptionalLong companyPrice(Item item);

    /** 收款币种。 */
    Identifier currencyId();

    /** 收入归属：成交金额入谁的账。{@code reason} 供账本留痕。 */
    void receiveRevenue(long amount, String reason);

    /** 货架标题里的归属名（如「政府柜台」「企业柜台」）。 */
    Text shelfOwner();
}
