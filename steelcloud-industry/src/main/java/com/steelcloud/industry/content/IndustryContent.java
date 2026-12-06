package com.steelcloud.industry.content;

import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.fabricmc.fabric.api.object.builder.v1.block.FabricBlockSettings;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroup;
import com.steelcloud.industry.item.DetectorItem;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/**
 * 工业模块的内容注册（方块、物品、方块实体、创造模式物品栏）。
 */
public final class IndustryContent {
    public static final String MOD_ID = "steelcloud-industry";

    public static SteamEngineCoreBlock STEAM_ENGINE_CORE;
    public static WaterPipeBlock COPPER_WATER_PIPE;
    public static DriveShaftBlock DRIVE_SHAFT;
    public static FlywheelBlock FLYWHEEL;
    public static HydraulicPressBlock HYDRAULIC_PRESS;

    public static Item STEAM_ENGINE_CORE_ITEM;
    public static Item COPPER_WATER_PIPE_ITEM;
    public static Item DRIVE_SHAFT_ITEM;
    public static Item FLYWHEEL_ITEM;
    public static Item HYDRAULIC_PRESS_ITEM;
    public static Item DETECTOR;

    public static BlockEntityType<SteamEngineCoreBlockEntity> STEAM_ENGINE_CORE_ENTITY;
    public static BlockEntityType<FlywheelBlockEntity> FLYWHEEL_ENTITY;
    public static BlockEntityType<DriveShaftBlockEntity> DRIVE_SHAFT_ENTITY;
    public static BlockEntityType<HydraulicPressBlockEntity> HYDRAULIC_PRESS_ENTITY;

    private static boolean registered;

    private IndustryContent() {}

    public static Identifier id(String path) {
        return new Identifier(MOD_ID, path);
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;

        // 六台机器都显式要求工具才能掉：只写 requiresTool() 而方块不在 mineable/pickaxe 里，
        // 1.20.1 会判定「工具不对」，镐子挖也只碎不落。标签见 data/steelcloud/tags/blocks/。
        STEAM_ENGINE_CORE = registerBlock("steam_engine_core",
                new SteamEngineCoreBlock(FabricBlockSettings.copyOf(Blocks.IRON_BLOCK).strength(4.0f, 6.0f).requiresTool()));
        // 注意：不能用 nonOpaque()——它会把方块标成非固体，流动水会把管道当成空位直接覆盖。
        // 这里只关掉遮光与窒息，保留 solid，水才不会灌进管道方块。
        COPPER_WATER_PIPE = registerBlock("copper_water_pipe",
                new WaterPipeBlock(FabricBlockSettings.copyOf(Blocks.COPPER_BLOCK)
                        .strength(2.5f, 4.0f)
                        .requiresTool()
                        .suffocates((state, world, pos) -> false)
                        .blockVision((state, world, pos) -> false)));

        DRIVE_SHAFT = registerBlock("drive_shaft",
                new DriveShaftBlock(FabricBlockSettings.copyOf(Blocks.IRON_BLOCK)
                        .strength(3.0f, 5.0f)
                        .requiresTool()
                        .suffocates((state, world, pos) -> false)
                        .blockVision((state, world, pos) -> false)));
        FLYWHEEL = registerBlock("flywheel",
                new FlywheelBlock(FabricBlockSettings.copyOf(Blocks.IRON_BLOCK).strength(4.5f, 7.0f).requiresTool()));
        HYDRAULIC_PRESS = registerBlock("hydraulic_press",
                new HydraulicPressBlock(FabricBlockSettings.copyOf(Blocks.IRON_BLOCK).strength(4.0f, 6.0f).requiresTool()));

        STEAM_ENGINE_CORE_ITEM = registerBlockItem("steam_engine_core", STEAM_ENGINE_CORE);
        COPPER_WATER_PIPE_ITEM = registerBlockItem("copper_water_pipe", COPPER_WATER_PIPE);
        DRIVE_SHAFT_ITEM = registerBlockItem("drive_shaft", DRIVE_SHAFT);
        FLYWHEEL_ITEM = registerBlockItem("flywheel", FLYWHEEL);
        HYDRAULIC_PRESS_ITEM = registerBlockItem("hydraulic_press", HYDRAULIC_PRESS);
        DETECTOR = Registry.register(Registries.ITEM, id("detector"),
                new DetectorItem(new Item.Settings().maxCount(1)));

        STEAM_ENGINE_CORE_ENTITY = Registry.register(Registries.BLOCK_ENTITY_TYPE, id("steam_engine_core"),
                FabricBlockEntityTypeBuilder.create(SteamEngineCoreBlockEntity::new, STEAM_ENGINE_CORE).build());
        FLYWHEEL_ENTITY = Registry.register(Registries.BLOCK_ENTITY_TYPE, id("flywheel"),
                FabricBlockEntityTypeBuilder.create(FlywheelBlockEntity::new, FLYWHEEL).build());
        DRIVE_SHAFT_ENTITY = Registry.register(Registries.BLOCK_ENTITY_TYPE, id("drive_shaft"),
                FabricBlockEntityTypeBuilder.create(DriveShaftBlockEntity::new, DRIVE_SHAFT).build());
        HYDRAULIC_PRESS_ENTITY = Registry.register(Registries.BLOCK_ENTITY_TYPE, id("hydraulic_press"),
                FabricBlockEntityTypeBuilder.create(HydraulicPressBlockEntity::new, HYDRAULIC_PRESS).build());

        registerItemGroup();
    }

    private static <T extends Block> T registerBlock(String name, T block) {
        return Registry.register(Registries.BLOCK, id(name), block);
    }

    private static Item registerBlockItem(String name, Block block) {
        return Registry.register(Registries.ITEM, id(name), new BlockItem(block, new Item.Settings()));
    }

    private static void registerItemGroup() {
        Registry.register(Registries.ITEM_GROUP, id("main"), FabricItemGroup.builder()
                .displayName(Text.translatable("itemGroup.steelcloud-industry.main"))
                .icon(() -> new ItemStack(STEAM_ENGINE_CORE))
                .entries((context, entries) -> {
                    entries.add(STEAM_ENGINE_CORE_ITEM);
                    entries.add(COPPER_WATER_PIPE_ITEM);
                    entries.add(DRIVE_SHAFT_ITEM);
                    entries.add(FLYWHEEL_ITEM);
                    entries.add(HYDRAULIC_PRESS_ITEM);
                    entries.add(DETECTOR);
                })
                .build());
    }
}
