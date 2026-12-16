package com.steelcloud.survival.enchant;

import com.steelcloud.survival.SteelCloudSurvival;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

/**
 * 生存侧附魔注册。
 *
 * <p>「永存」= {@code bottlecapmod:everlasting}，与瓶盖模组共享的魔咒（见 {@code docs/SURVIVAL.md} 7）。
 * 共存时由本模组注册：瓶盖那边检测到 {@code steelcloud-survival} 会自己跳过，所以这里只要
 * "没被占就注册、被占了就复用"就够了，重复注册会崩服。
 */
public final class SteelCloudEnchantments {
    public static final Identifier RADIANCE_ID = new Identifier("steelcloud", "radiance");
    public static Enchantment RADIANCE;

    /** 与瓶盖模组共享的魔咒 id：命名空间故意用瓶盖的。 */
    public static final Identifier EVERLASTING_ID = new Identifier("bottlecapmod", "everlasting");
    /** 缓存实例；只写非 null 值。 */
    public static Enchantment EVERLASTING;

    private SteelCloudEnchantments() {}

    public static void register() {
        if (RADIANCE != null) {
            return;
        }
        RADIANCE = Registry.register(Registries.ENCHANTMENT, RADIANCE_ID, new RadianceEnchantment());

        Enchantment existing = Registries.ENCHANTMENT.get(EVERLASTING_ID);
        if (existing != null) {
            EVERLASTING = existing;
            SteelCloudSurvival.LOGGER.info("Enchantment {} already registered by another mod, reusing it", EVERLASTING_ID);
        } else {
            EVERLASTING = Registry.register(Registries.ENCHANTMENT, EVERLASTING_ID,
                    new com.steelcloud.survival.content.everlasting.EverlastingEnchantment());
            SteelCloudSurvival.LOGGER.info("Registered enchantment {}", EVERLASTING_ID);
        }
    }

    /**
     * 取「永存」实例。
     *
     * @return 已注册实例；两个模组都没注册时为 {@code null}
     */
    public static Enchantment everlasting() {
        if (EVERLASTING == null) {
            EVERLASTING = Registries.ENCHANTMENT.get(EVERLASTING_ID);
        }
        return EVERLASTING;
    }
}
