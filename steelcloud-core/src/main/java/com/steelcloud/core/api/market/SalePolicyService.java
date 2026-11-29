package com.steelcloud.core.api.market;

import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;

import java.util.Set;
import java.util.function.Predicate;

/**
 * 售卖白名单策略：默认“一律不售”，只有命中白名单的条目才可能上架。
 *
 * 白名单有三个来源，运行期合并：
 * 1. 内置数据 `data/steelcloud-society/sale_whitelist.json`（模组自带的基础物资名单）
 * 2. 配置文件 `config/steelcloud-society-sale-whitelist.json`（整合包/服主追加）
 * 3. 其它模组调用 {@link #registerSource} 或 {@link #addItem} 动态注册
 *
 * 无论白名单怎么配，货币、钱包、附魔物品都属于系统级硬性拒绝，永远不会被售出。
 */
public interface SalePolicyService {
    /** 是否命中白名单（不含硬性拒绝项判定）。 */
    boolean isWhitelisted(ItemStack stack);

    /** 是否允许政府售货员售卖：命中白名单且不属于硬性拒绝项。 */
    boolean isSellable(ItemStack stack);

    /** 注册一个白名单来源；同一 key 重复注册视为覆盖，priority 仅用于日志与排查。 */
    void registerSource(Identifier key, int priority, Predicate<ItemStack> test);

    /** 移除一个白名单来源。 */
    boolean unregisterSource(Identifier key);

    /** 运行期直接把某个物品加入白名单（不持久化，持久请用配置文件）。 */
    void addItem(Identifier itemId);

    /** 运行期从白名单移除某个物品；只影响运行期加进来的条目。 */
    boolean removeItem(Identifier itemId);

    /** 当当前物品类白名单（内置 + 配置 + 运行期）。 */
    Set<Identifier> whitelistedItems();

    /** 重新读取内置名单与配置文件，返回可见的物品条目数量。 */
    int reload();
}
