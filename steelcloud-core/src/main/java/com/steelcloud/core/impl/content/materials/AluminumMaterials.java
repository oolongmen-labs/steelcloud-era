package com.steelcloud.core.impl.content.materials;

import com.steelcloud.core.api.SteelCloudRegistry;
import net.fabricmc.fabric.api.object.builder.v1.block.FabricBlockSettings;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;

/**
 * 铝系共享材料：铝矿石 / 深板岩铝矿石 / 铝锭 / 铝块 / 铝合金锭 / 铝合金块。
 *
 * <p>铝合金是钛合金的前置，也是烧钢液压机外壳的材料，因此归核心；
 * 铝合金盔甲属于玩法内容，注册在 survival。
 *
 * <p>配方：4 铝锭 → 1 铝合金锭（v0.1 裁定，覆盖设计文档的 9:1）。
 */
public final class AluminumMaterials {
    private static boolean registered;

    public static Block ALUMINUM_ORE;
    public static Block DEEPSLATE_ALUMINUM_ORE;
    public static Block ALUMINUM_BLOCK;
    public static Block ALUMINUM_ALLOY_BLOCK;
    public static Item ALUMINUM_INGOT;
    public static Item ALUMINUM_ALLOY_INGOT;

    private AluminumMaterials() {}

    /** 铝系是否已注册（没装需要铝的子模块时为 false，矿脉生成也要跟着关）。 */
    public static boolean isRegistered() {
        return registered;
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;

        ALUMINUM_ORE = block("aluminum_ore", FabricBlockSettings.copyOf(Blocks.STONE).strength(3.0f, 3.0f).requiresTool());
        DEEPSLATE_ALUMINUM_ORE = block("deepslate_aluminum_ore", FabricBlockSettings.copyOf(Blocks.DEEPSLATE).strength(4.5f, 3.0f).requiresTool());
        ALUMINUM_BLOCK = block("aluminum_block", FabricBlockSettings.copyOf(Blocks.IRON_BLOCK).strength(5.0f, 6.0f).requiresTool());
        ALUMINUM_ALLOY_BLOCK = block("aluminum_alloy_block", FabricBlockSettings.copyOf(Blocks.IRON_BLOCK).strength(5.0f, 6.0f).requiresTool());

        ALUMINUM_INGOT = item("aluminum_ingot");
        ALUMINUM_ALLOY_INGOT = item("aluminum_alloy_ingot");
    }

    private static Block block(String path, FabricBlockSettings settings) {
        Block block = Registry.register(Registries.BLOCK, SteelCloudRegistry.id(path), new Block(settings));
        SteelCloudRegistry.register(Registries.ITEM, path, new BlockItem(block, new Item.Settings()));
        return block;
    }

    private static Item item(String path) {
        return SteelCloudRegistry.register(Registries.ITEM, path, new Item(new Item.Settings()));
    }
}
