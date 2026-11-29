package com.steelcloud.society.content;

import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

/** 社会模块物品注册。 */
public final class SocietyContent {
    private SocietyContent() {}

    public static Item BUSINESS_LICENSE;

    public static void register() {
        com.steelcloud.society.entity.SalespersonRegistry.register();
        BUSINESS_LICENSE = Registry.register(Registries.ITEM,
                new Identifier("steelcloud-society", "business_license"),
                new BusinessLicenseItem(new Item.Settings().maxCount(1)));
    }

    public static Identifier licenseId() {
        return new Identifier("steelcloud-society", "business_license");
    }
}
