package com.steelcloud.survival.content;

import com.steelcloud.core.api.SteelCloudRegistry;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;

/** 生存侧物品注册（目前只有随机附魔书，材料仍由 BambooMaterials/ArmorItems 注册）。 */
public final class SteelCloudSurvivalItems {
    public static Item RANDOM_ENCHANT_BOOK;

    private SteelCloudSurvivalItems() {}

    public static void register() {
        if (RANDOM_ENCHANT_BOOK != null) {
            return;
        }
        RANDOM_ENCHANT_BOOK = Registry.register(Registries.ITEM,
                SteelCloudRegistry.id("random_enchant_book"),
                new RandomEnchantBookItem(new Item.Settings().maxCount(1)));
    }
}
