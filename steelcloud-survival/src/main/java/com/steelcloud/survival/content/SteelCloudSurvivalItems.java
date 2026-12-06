package com.steelcloud.survival.content;

import com.steelcloud.core.api.SteelCloudRegistry;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;

/** 生存侧物品注册（目前只有随机附魔书，材料仍由 BambooMaterials/ArmorItems 注册）。 */
public final class SteelCloudSurvivalItems {
    public static Item RANDOM_ENCHANT_BOOK;
    public static Item RANDOM_ENCHANT_BOOK_T2;
    public static Item RANDOM_ENCHANT_BOOK_T3;

    private SteelCloudSurvivalItems() {}

    public static void register() {
        if (RANDOM_ENCHANT_BOOK != null) {
            return;
        }
        RANDOM_ENCHANT_BOOK = registerBook("random_enchant_book", 1);
        RANDOM_ENCHANT_BOOK_T2 = registerBook("random_enchant_book_t2", 2);
        RANDOM_ENCHANT_BOOK_T3 = registerBook("random_enchant_book_t3", 3);
    }

    private static Item registerBook(String name, int tier) {
        return Registry.register(Registries.ITEM, SteelCloudRegistry.id(name),
                new RandomEnchantBookItem(tier, new Item.Settings().maxCount(1)));
    }
}
