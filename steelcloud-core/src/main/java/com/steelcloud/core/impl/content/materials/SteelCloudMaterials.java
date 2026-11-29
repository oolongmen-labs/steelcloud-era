package com.steelcloud.core.impl.content.materials;

import com.steelcloud.core.api.SteelCloudRegistry;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.fabricmc.fabric.api.object.builder.v1.block.FabricBlockSettings;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroup;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.Registry;
import net.minecraft.text.Text;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 共享材料注册。
 *
 * <p>这里只登记"不止一个内容模块都要引用、且没有专属玩法归属"的材料：
 * 生存线把它们当装备/防护服原料，工业线把它们当机器零件或被液压机加工。
 * 任何带玩法逻辑的物品（机器、工具、装备、食物）都不放在核心。
 *
 * <p>注册在 {@code steelcloud} 命名空间下，ID 与设计文档、配方、标签一致。
 * 具体的贴图与模型由核心自带的 {@code assets/steelcloud} 资源提供。
 */
public final class SteelCloudMaterials {
    private static boolean registered;

    // ---- 钢系：生存线（钢刀、钢盾）与工业线（液压机、水车、转子）共用 ----
    public static Item STEEL_INGOT;
    public static Item STEEL_PLATE;
    public static Item STEEL_BEARING;

    // ---- 烧钢系：终局装备与烧钢锅 / 烧钢液压机共用 ----
    public static Item SCORCHED_STEEL_INGOT;
    public static Item SCORCHED_STEEL_PLATE;
    public static Block SCORCHED_STEEL_BLOCK;

    // ---- 板材系：工业线压制产物，生存线防护服也要消耗 ----
    public static Item COPPER_PLATE;
    public static Item IRON_PLATE;
    public static Item HARDENED_COPPER_MESH;

    /** 创造模式物品栏「钢云纪元」，其他内容模块通过 ItemGroupEvents 追加自己的物品。 */
    public static ItemGroup MATERIALS_GROUP;
    /** 同上，供 ItemGroupEvents 使用（该 API 只接受 RegistryKey）。 */
    public static final RegistryKey<ItemGroup> MATERIALS_GROUP_KEY =
            RegistryKey.of(RegistryKeys.ITEM_GROUP, SteelCloudRegistry.id("materials"));

    private SteelCloudMaterials() {}

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;

        STEEL_INGOT = item("steel_ingot");
        STEEL_PLATE = item("steel_plate");
        STEEL_BEARING = item("steel_bearing");

        SCORCHED_STEEL_INGOT = item("scorched_steel_ingot");
        SCORCHED_STEEL_PLATE = item("scorched_steel_plate");
        SCORCHED_STEEL_BLOCK = Registry.register(
                Registries.BLOCK,
                SteelCloudRegistry.id("scorched_steel_block"),
                new Block(FabricBlockSettings.copyOf(Blocks.IRON_BLOCK).strength(5.0f, 8.0f).requiresTool()));

        COPPER_PLATE = item("copper_plate");
        IRON_PLATE = item("iron_plate");
        HARDENED_COPPER_MESH = item("hardened_copper_mesh");

        // 铝系材料（铝矿、铝锭、铝块、铝合金）
        AluminumMaterials.register();

        // 矿物块的物品形式
        SteelCloudRegistry.register(
                Registries.ITEM,
                "scorched_steel_block",
                new BlockItem(SCORCHED_STEEL_BLOCK, new Item.Settings()));

        MATERIALS_GROUP = FabricItemGroup.builder()
                .displayName(Text.translatable("itemGroup.steelcloud.materials"))
                .icon(() -> new ItemStack(STEEL_INGOT))
                .entries((context, entries) -> {
                    entries.add(STEEL_INGOT);
                    entries.add(STEEL_PLATE);
                    entries.add(STEEL_BEARING);
                    entries.add(COPPER_PLATE);
                    entries.add(IRON_PLATE);
                    entries.add(HARDENED_COPPER_MESH);
                    entries.add(SCORCHED_STEEL_INGOT);
                    entries.add(SCORCHED_STEEL_PLATE);
                    entries.add(SCORCHED_STEEL_BLOCK);
                    entries.add(AluminumMaterials.ALUMINUM_ORE);
                    entries.add(AluminumMaterials.DEEPSLATE_ALUMINUM_ORE);
                    entries.add(AluminumMaterials.ALUMINUM_INGOT);
                    entries.add(AluminumMaterials.ALUMINUM_BLOCK);
                    entries.add(AluminumMaterials.ALUMINUM_ALLOY_INGOT);
                    entries.add(AluminumMaterials.ALUMINUM_ALLOY_BLOCK);
                })
                .build();
        Registry.register(Registries.ITEM_GROUP, MATERIALS_GROUP_KEY, MATERIALS_GROUP);

        long count = Registries.ITEM.getIds().stream()
                .filter(id -> SteelCloudRegistry.MOD_ID.equals(id.getNamespace()))
                .count();
        LOGGER.info("SteelCloud shared materials registered (namespace items={})", count);
    }

    private static final Logger LOGGER = LoggerFactory.getLogger("steelcloud-materials");

    private static Item item(String path) {
        return SteelCloudRegistry.register(Registries.ITEM, path, new Item(new Item.Settings()));
    }
}
