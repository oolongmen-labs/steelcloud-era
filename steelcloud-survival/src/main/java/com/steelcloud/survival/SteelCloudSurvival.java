package com.steelcloud.survival;

import com.steelcloud.core.impl.content.materials.SteelCloudMaterials;
import com.steelcloud.survival.content.ArmorItems;
import com.steelcloud.survival.content.BambooMaterials;
import com.steelcloud.survival.content.RandomEnchantBookItem;
import com.steelcloud.survival.content.SteelCloudSurvivalItems;
import com.steelcloud.survival.content.ToolItems;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 「钢云纪元：生存」入口。
 *
 * <p>本模块负责生存侧内容：竹系材料与后续的装备、食物、工具。
 * 与工业线共用的材料（钢、烧钢、板材、铝与铝合金）由 core 注册，本模块只消费。
 */
public class SteelCloudSurvival implements ModInitializer {
    public static final String MOD_ID = "steelcloud-survival";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        BambooMaterials.register();
        ArmorItems.register();
        ToolItems.register();
        SteelCloudSurvivalItems.register();
        com.steelcloud.survival.content.SurvivalTradeEntries.register();
        com.steelcloud.survival.enchant.SteelCloudEnchantments.register();
        com.steelcloud.survival.enchant.RadianceHandler.register();

        // 自检：`-Pselftest` 起服后跑一遍「永存」断言再关服
        if (Boolean.getBoolean("steelcloud.selftest")) {
            com.steelcloud.survival.debug.EverlastingSelfTest.register();
        }

        // 把生存侧物品追加到核心定义的「钢云纪元：材料」创造栏
        ItemGroupEvents.modifyEntriesEvent(SteelCloudMaterials.MATERIALS_GROUP_KEY).register(entries -> {
            entries.add(BambooMaterials.BAMBOO_FIBER);
            entries.add(BambooMaterials.BAMBOO_ALLOY_INGOT);
            entries.add(BambooMaterials.BAMBOO_ALLOY_BLOCK);
            entries.add(SteelCloudSurvivalItems.RANDOM_ENCHANT_BOOK);
            entries.add(SteelCloudSurvivalItems.RANDOM_ENCHANT_BOOK_T2);
            entries.add(SteelCloudSurvivalItems.RANDOM_ENCHANT_BOOK_T3);

            // 盔甲与防护服
            ArmorItems.addToGroup(entries);
            // 六套材料的武器与工具
            ToolItems.addToGroup(entries);
        });

        LOGGER.info("SteelCloud Survival initialized (materials={})", BambooMaterials.count());
    }
}
