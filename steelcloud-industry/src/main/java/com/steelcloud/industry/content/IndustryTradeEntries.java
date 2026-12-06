package com.steelcloud.industry.content;

import com.steelcloud.core.api.SteelCloudServices;
import com.steelcloud.core.api.economy.PriceTableExtension;
import com.steelcloud.core.api.market.SalePolicyService;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * 工业机械交给政府柜台：政府**只卖不收**（收购价写 -1）。
 *
 * <p>机械是玩家的生产工具，政府收购会形成“造机器卖给政府”的套利，
 * 所以这些条目只上架、不回收。原材料（钢锭/钢板等）仍由物价表按「只收不卖」处理。
 * 机械联轴器只在装了 Create 时才存在，这里按注册表判断，没装就跳过。
 */
public final class IndustryTradeEntries {
    private static final Set<Item> ITEMS = new LinkedHashSet<>();

    private IndustryTradeEntries() {}

    public static void register() {
        add("copper_water_pipe", 4L);
        add("drive_shaft", 110L);
        add("steam_engine_core", 220L);
        add("flywheel", 420L);
        add("hydraulic_press", 800L);
        add("detector", 220L);
        if (FabricLoader.getInstance().isModLoaded("create")) {
            add("mechanical_coupling", 420L);
        }
        if (ITEMS.isEmpty()) {
            return;
        }
        SteelCloudServices.onAvailable(SalePolicyService.class, policy ->
                policy.registerSource(new Identifier("steelcloud-industry", "machines"), 30,
                        stack -> !stack.isEmpty() && ITEMS.contains(stack.getItem())));
    }

    /** 只卖不收：sell = -1。 */
    private static void add(String path, long buy) {
        Identifier id = new Identifier("steelcloud-industry", path);
        if (!Registries.ITEM.containsId(id)) {
            return;
        }
        SteelCloudServices.find(PriceTableExtension.class)
                .ifPresent(table -> table.addItemPrice(id, buy, -1L));
        ITEMS.add(Registries.ITEM.get(id));
    }

    public static int count() {
        return ITEMS.size();
    }
}
