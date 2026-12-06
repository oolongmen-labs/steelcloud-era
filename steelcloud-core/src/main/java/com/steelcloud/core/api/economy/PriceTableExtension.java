package com.steelcloud.core.api.economy;

import net.minecraft.registry.tag.TagKey;
import net.minecraft.item.Item;
import net.minecraft.util.Identifier;

/**
 * 物价表的运行期扩展口：给「别的模组带来的物品」补价。
 *
 * <p>{@link PriceTableService} 保持只读，避免玩法逻辑随手改价；
 * 这条接口只给模组初始化阶段用（注册自己的物品 / 标签的买价），收购价仍按 90% 自动算。
 * 运行期补的价不会因为重载数据文件被清掉。
 */
public interface PriceTableExtension {
    /** 给单个物品补买价；buy ≤ 0 视为移除。收购价仍按默认 90% 计算。 */
    void addItemPrice(Identifier itemId, long buy);

    /**
     * 给单个物品补买价与收购价。
     *
     * @param sell 收购价：{@code > 0} 直接覆盖（不再按 90% 折算）；{@code -1} 表示政府不收（只卖不收）；
     *             其它非正数表示走默认 90%。{@code buy ≤ 0} 时整条移除。
     */
    void addItemPrice(Identifier itemId, long buy, long sell);

    /** 给物品标签补买价（整族同价，优先级低于单件价）。 */
    void addTagPrice(TagKey<Item> tag, long buy);

    /** 撤销单件价；标签价用 {@code addTagPrice(tag, 0)} 撤销。 */
    boolean removeItemPrice(Identifier itemId);
}
