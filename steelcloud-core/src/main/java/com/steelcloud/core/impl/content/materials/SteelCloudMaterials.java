package com.steelcloud.core.impl.content.materials;

import com.steelcloud.core.api.SteelCloudRegistry;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.fabricmc.fabric.api.object.builder.v1.block.FabricBlockSettings;
import net.fabricmc.loader.api.FabricLoader;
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
 * <p><b>按需注册</b>：只有装了需要它们的子模块时才注册，避免只装核心时凭空冒出一堆
 * 没人用的物品、方块与矿物生成。分组与需求方：
 * <pre>
 *   钢系 / 烧钢系 / 板材系   ← 装了 survival 或 industry 任意一个
 *   铝系（含矿脉生成）       ← 装了 survival 或 industry 任意一个
 *   辉夜石                  ← 永远注册（核心的标识性材料，不被任何子模块“背书”）
 * </pre>
 * 子模块自己调 {@link #register()} 即可（幂等），因此谁先初始化都不会漏。
 *
 * <p>注册在 {@code steelcloud} 命名空间下，ID 与设计文档、配方、标签一致。
 * 具体的贴图与模型由核心自带的 {@code assets/steelcloud} 资源提供。
 */
public final class SteelCloudMaterials {
    /** 需要金属/板材/铝系材料的子模块；装了其中任意一个，对应分组才注册。 */
    private static final String[] MATERIAL_CONSUMERS = {"steelcloud-survival", "steelcloud-industry"};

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

    // ---- 辉夜石：核心自有材料，与子模块无关，永远注册 ----
    public static Item GLORYNIGHT_STONE;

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

        // 辉夜石永远在：核心的标识性材料，不给任何子模块“背书”
        GLORYNIGHT_STONE = item("glorynight_stone");

        boolean metals = needsAnyModule(MATERIAL_CONSUMERS);
        if (metals) {
            registerMetals();
            // 铝系交给政府柜台（社会模块装着才会真正生效）
            MaterialTradeEntries.register();
        }

        MATERIALS_GROUP = FabricItemGroup.builder()
                .displayName(Text.translatable("itemGroup.steelcloud.materials"))
                .icon(() -> new ItemStack(metals ? STEEL_INGOT : GLORYNIGHT_STONE))
                .entries((context, entries) -> {
                    if (metals) {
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
                    }
                    entries.add(GLORYNIGHT_STONE);
                })
                .build();
        Registry.register(Registries.ITEM_GROUP, MATERIALS_GROUP_KEY, MATERIALS_GROUP);

        long count = Registries.ITEM.getIds().stream()
                .filter(id -> SteelCloudRegistry.MOD_ID.equals(id.getNamespace()))
                .count();
        LOGGER.info("SteelCloud shared materials registered (metals={}, namespace items={})",
                metals, count);
    }

    /** 钢系、烧钢系、板材系、铝系：只在需要它们的子模块存在时注册。 */
    private static void registerMetals() {
        STEEL_INGOT = item("steel_ingot");
        STEEL_PLATE = item("steel_plate");
        STEEL_BEARING = item("steel_bearing");

        SCORCHED_STEEL_INGOT = item("scorched_steel_ingot");
        SCORCHED_STEEL_PLATE = item("scorched_steel_plate");
        SCORCHED_STEEL_BLOCK = Registry.register(
                Registries.BLOCK,
                SteelCloudRegistry.id("scorched_steel_block"),
                new Block(FabricBlockSettings.copyOf(Blocks.IRON_BLOCK).strength(5.0f, 8.0f).requiresTool()));
        SteelCloudRegistry.register(
                Registries.ITEM,
                "scorched_steel_block",
                new BlockItem(SCORCHED_STEEL_BLOCK, new Item.Settings()));

        COPPER_PLATE = item("copper_plate");
        IRON_PLATE = item("iron_plate");
        HARDENED_COPPER_MESH = item("hardened_copper_mesh");

        // 铝系材料（铝矿、铝锭、铝块、铝合金）；矿脉生成由 SteelCloudWorldGen 跟着开关
        AluminumMaterials.register();
    }

    /** 是否装了 {@code MATERIAL_CONSUMERS} 里的任意一个模块。 */
    private static boolean needsAnyModule(String[] modIds) {
        FabricLoader loader = FabricLoader.getInstance();
        for (String modId : modIds) {
            if (loader.isModLoaded(modId)) {
                return true;
            }
        }
        return false;
    }

    private static final Logger LOGGER = LoggerFactory.getLogger("steelcloud-materials");

    private static Item item(String path) {
        return SteelCloudRegistry.register(Registries.ITEM, path, new Item(new Item.Settings()));
    }
}
