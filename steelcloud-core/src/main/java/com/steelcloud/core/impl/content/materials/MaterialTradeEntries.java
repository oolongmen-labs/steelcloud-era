package com.steelcloud.core.impl.content.materials;

import com.steelcloud.core.api.SteelCloudServices;
import com.steelcloud.core.api.economy.PriceTableExtension;
import com.steelcloud.core.api.market.SalePolicyService;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * 把核心共享材料（铝系）交给社会模块的政府柜台。
 *
 * <p>物品在核心注册，价格与白名单也由核心自己报给社会模块：
 * 价格走 {@link PriceTableExtension}（核心物价表的运行期扩展口），
 * 白名单走 {@link SalePolicyService#registerSource}；社会模块没装时后者不会执行，
 * 价格留在物价表里也无副作用（没有柜台就没人问价）。
 *
 * <p>辉夜石故意不登记：它属于独立货币材料，不参与政府买卖。
 */
public final class MaterialTradeEntries {
    private static final String NS = "steelcloud";
    private static final Set<Item> ITEMS = new LinkedHashSet<>();

    private MaterialTradeEntries() {}

    /** 由 {@link SteelCloudMaterials#register()} 在金属材料注册后调用。 */
    public static void register() {
        add("aluminum_ore", 14L, 11L);
        add("deepslate_aluminum_ore", 16L, 13L);
        add("aluminum_ingot", 22L, 18L);
        add("aluminum_block", 196L, 160L);
        add("aluminum_alloy_ingot", 60L, 50L);
        add("aluminum_alloy_block", 540L, 450L);
        if (ITEMS.isEmpty()) {
            return;
        }
        SteelCloudServices.onAvailable(SalePolicyService.class, policy ->
                policy.registerSource(new Identifier(NS, "core_materials"), 40,
                        stack -> !stack.isEmpty() && ITEMS.contains(stack.getItem())));
    }

    private static void add(String path, long buy, long sell) {
        Identifier id = new Identifier(NS, path);
        if (!Registries.ITEM.containsId(id)) {
            return;
        }
        Item item = Registries.ITEM.get(id);
        long resolvedBuy = buy;
        long resolvedSell = sell;
        SteelCloudServices.find(PriceTableExtension.class)
                .ifPresent(table -> table.addItemPrice(id, resolvedBuy, resolvedSell));
        ITEMS.add(item);
    }

    /** 供调试命令/测试查看已登记的条目数。 */
    public static int count() {
        return ITEMS.size();
    }

    /** 是否登记过某件物品（测试用）。 */
    public static boolean contains(ItemStack stack) {
        return stack != null && !stack.isEmpty() && ITEMS.contains(stack.getItem());
    }
}
