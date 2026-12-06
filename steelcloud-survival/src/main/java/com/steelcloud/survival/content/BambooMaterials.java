package com.steelcloud.survival.content;

import com.steelcloud.core.api.SteelCloudRegistry;
import net.fabricmc.fabric.api.object.builder.v1.block.FabricBlockSettings;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;

/**
 * 竹系材料：竹纤维、竹合金锭、竹合金块。
 *
 * <p>配方全部来自设计文档 §2.2 与附录 A：
 * <ul>
 *   <li>1 竹子 → 2 竹纤维</li>
 *   <li>四角 4 石英（此处使用原版下界石英 {@code minecraft:quartz}）+ 中心 1 铁锭 + 四边 4 竹纤维 → 1 竹合金锭</li>
 *   <li>9 竹合金锭 ↔ 1 竹合金块</li>
 * </ul>
 */
public final class BambooMaterials {
    private static boolean registered;

    public static Item BAMBOO_FIBER;
    public static Item BAMBOO_ALLOY_INGOT;
    public static Block BAMBOO_ALLOY_BLOCK;

    private BambooMaterials() {}

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;

        BAMBOO_FIBER = item("bamboo_fiber");
        BAMBOO_ALLOY_INGOT = item("bamboo_alloy_ingot");

        // 与铝块/烧钢块同档：石镐及以上，标签见 data/steelcloud/tags/blocks/pickaxe_survival.json
        BAMBOO_ALLOY_BLOCK = Registry.register(
                Registries.BLOCK,
                SteelCloudRegistry.id("bamboo_alloy_block"),
                new Block(FabricBlockSettings.copyOf(Blocks.IRON_BLOCK).strength(4.0f, 6.0f).requiresTool()));
        SteelCloudRegistry.register(
                Registries.ITEM,
                "bamboo_alloy_block",
                new BlockItem(BAMBOO_ALLOY_BLOCK, new Item.Settings()));
    }

    public static int count() {
        return 3;
    }

    private static Item item(String path) {
        return SteelCloudRegistry.register(Registries.ITEM, path, new Item(new Item.Settings()));
    }
}
