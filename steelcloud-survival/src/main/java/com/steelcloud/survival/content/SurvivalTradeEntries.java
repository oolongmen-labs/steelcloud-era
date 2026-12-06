package com.steelcloud.survival.content;

import com.steelcloud.core.api.SteelCloudServices;
import com.steelcloud.core.api.economy.PriceTableExtension;
import com.steelcloud.core.api.market.SalePolicyService;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * 生存侧材料交给政府柜台：竹纤维、竹合金锭/块。
 *
 * <p>价格登记在核心物价表的运行期扩展口（{@link PriceTableExtension}），白名单等
 * {@link SalePolicyService} 就绪后再登记（社会模块可能晚于本模块初始化，也可能没装）。
 * 装备/工具/食物不在这里登记——它们是玩家进度，政府不做这方面的生意。
 */
public final class SurvivalTradeEntries {
    private static final Set<Item> ITEMS = new LinkedHashSet<>();

    private SurvivalTradeEntries() {}

    public static void register() {
        add("bamboo_fiber", 4L, 3L);
        add("bamboo_alloy_ingot", 60L, 50L);
        add("bamboo_alloy_block", 540L, 450L);
        if (ITEMS.isEmpty()) {
            return;
        }
        SteelCloudServices.onAvailable(SalePolicyService.class, policy ->
                policy.registerSource(new Identifier("steelcloud-survival", "materials"), 30,
                        stack -> !stack.isEmpty() && ITEMS.contains(stack.getItem())));
    }

    private static void add(String path, long buy, long sell) {
        Identifier id = new Identifier("steelcloud", path);
        if (!Registries.ITEM.containsId(id)) {
            return;
        }
        SteelCloudServices.find(PriceTableExtension.class)
                .ifPresent(table -> table.addItemPrice(id, buy, sell));
        ITEMS.add(Registries.ITEM.get(id));
    }

    public static int count() {
        return ITEMS.size();
    }
}
