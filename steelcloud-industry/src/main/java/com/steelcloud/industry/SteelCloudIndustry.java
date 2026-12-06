package com.steelcloud.industry;

import com.steelcloud.industry.command.IndustryCommand;
import com.steelcloud.industry.content.IndustryContent;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 钢云纪元：工业 入口。
 *
 * <p>工业侧内容：矿物加工、板材与机械，含烧钢锅、液压机、水车与转子。
 * 当前已落地第一批：蒸汽机核心（steam_engine_core）与铜水管（copper_water_pipe）。
 * 以 steelcloud-core 为前置，可用的共享接口见 docs/CORE_API.md。
 */
public class SteelCloudIndustry implements ModInitializer {
    public static final String MOD_ID = "steelcloud-industry";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        IndustryContent.register();
        com.steelcloud.industry.content.IndustryTradeEntries.register();
        com.steelcloud.industry.content.IndustryRecipes.register();
        IndustryCommand.register();
        com.steelcloud.industry.net.IndustryProbe.registerServer();
        registerCreateCompat();
        LOGGER.info("steelcloud-industry initialized");
    }

    /**
     * 只有装了 Create 才注册兼容内容。
     *
     * <p>用反射而不是直接调用，是因为 {@code CreateCompat} 的字段/父类型全是 Create 的类；
     * 直接引用会让 JVM 在类解析阶段就去找 Create，没装就崩。反射把「解析」推迟到确认之后。
     */
    private static void registerCreateCompat() {
        if (!FabricLoader.getInstance().isModLoaded("create")) {
            LOGGER.info("未检测到 Create（机械动力），跳过联轴器等兼容内容");
            return;
        }
        try {
            Class<?> compat = Class.forName("com.steelcloud.industry.compat.create.CreateCompat");
            compat.getMethod("register").invoke(null);
            LOGGER.info("已检测到 Create，注册机械联轴器（mechanical_coupling）");
        } catch (ReflectiveOperationException | LinkageError e) {
            LOGGER.error("Create 兼容注册失败，联轴器将不可用：{}", e.toString());
        }
    }
}
