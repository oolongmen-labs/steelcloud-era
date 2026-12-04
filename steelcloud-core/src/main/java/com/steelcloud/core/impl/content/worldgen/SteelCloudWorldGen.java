package com.steelcloud.core.impl.content.worldgen;

import com.steelcloud.core.api.SteelCloudRegistry;
import com.steelcloud.core.impl.content.materials.AluminumMaterials;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.world.gen.GenerationStep;
import net.minecraft.world.gen.feature.PlacedFeature;

/**
 * 铝矿脉：主世界全域、Y -48~64。形状与目标方块写在 data/steelcloud/worldgen，
 * 这里只负责把它挂进主世界生物群系。
 *
 * <p>铝系按需注册：没装 survival / industry 时铝矿石不存在，这里也必须跳过，
 * 否则生物群系会挂上指向“未注册方块”的矿脉。
 */
public final class SteelCloudWorldGen {
    private static boolean registered;

    private SteelCloudWorldGen() {}

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        if (!AluminumMaterials.isRegistered()) {
            return;
        }
        BiomeModifications.addFeature(
                BiomeSelectors.foundInOverworld(),
                GenerationStep.Feature.UNDERGROUND_ORES,
                RegistryKey.of(RegistryKeys.PLACED_FEATURE, SteelCloudRegistry.id("aluminum_ore")));
    }
}
