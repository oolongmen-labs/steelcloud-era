package com.steelcloud.industry.compat.create;

import com.steelcloud.industry.content.IndustryContent;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.object.builder.v1.block.FabricBlockSettings;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;

/**
 * Create（机械动力）兼容内容注册。
 *
 * <p>这个类的每一个成员都直接 import 了 Create 的类，所以<b>只能在确认 Create 已加载后</b>经反射进入
 * （见 {@code SteelCloudIndustry} 里的守卫）。没装 Create 时这个类根本不会被 JVM 解析，
 * 因此不需要把兼容内容做成独立模组，也不会出现 NoClassDefFoundError。
 */
public final class CreateCompat {
    public static MechanicalCouplingBlock MECHANICAL_COUPLING;
    public static Item MECHANICAL_COUPLING_ITEM;
    public static BlockEntityType<MechanicalCouplingBlockEntity> MECHANICAL_COUPLING_ENTITY;

    private CreateCompat() {}

    public static void register() {
        if (MECHANICAL_COUPLING != null) {
            return;
        }
        // 与其它机器一致：要求工具才能掉，配套标签见 data/steelcloud/tags/blocks/pickaxe_industry_create.json
        MECHANICAL_COUPLING = Registry.register(Registries.BLOCK, IndustryContent.id("mechanical_coupling"),
                new MechanicalCouplingBlock(FabricBlockSettings.copyOf(Blocks.IRON_BLOCK)
                        .strength(4.0f, 6.5f)
                        .requiresTool()
                        .suffocates((state, world, pos) -> false)
                        .blockVision((state, world, pos) -> false)));
        MECHANICAL_COUPLING_ITEM = Registry.register(Registries.ITEM, IndustryContent.id("mechanical_coupling"),
                new BlockItem(MECHANICAL_COUPLING, new Item.Settings()));
        MECHANICAL_COUPLING_ENTITY = Registry.register(Registries.BLOCK_ENTITY_TYPE,
                IndustryContent.id("mechanical_coupling"),
                FabricBlockEntityTypeBuilder.create(MechanicalCouplingBlockEntity::new, MECHANICAL_COUPLING).build());

        // 主物品栏是延迟构建的，这里挂事件即可，不需要等主模块注册时就知道联轴器存在
        ItemGroupEvents.modifyEntriesEvent(RegistryKey.of(RegistryKeys.ITEM_GROUP, IndustryContent.id("main")))
                .register(entries -> entries.add(MECHANICAL_COUPLING_ITEM));
    }
}
