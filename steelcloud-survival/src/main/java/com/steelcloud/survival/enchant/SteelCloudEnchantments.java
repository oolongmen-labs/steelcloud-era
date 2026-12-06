package com.steelcloud.survival.enchant;

import net.minecraft.enchantment.Enchantment;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

/** 生存侧附魔注册。 */
public final class SteelCloudEnchantments {
    public static final Identifier RADIANCE_ID = new Identifier("steelcloud", "radiance");
    public static Enchantment RADIANCE;

    private SteelCloudEnchantments() {}

    public static void register() {
        if (RADIANCE != null) {
            return;
        }
        RADIANCE = Registry.register(Registries.ENCHANTMENT, RADIANCE_ID, new RadianceEnchantment());
    }
}
