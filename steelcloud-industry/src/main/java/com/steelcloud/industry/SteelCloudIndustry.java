package com.steelcloud.industry;

import com.steelcloud.industry.command.IndustryCommand;
import com.steelcloud.industry.content.IndustryContent;
import net.fabricmc.api.ModInitializer;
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
        IndustryCommand.register();
        LOGGER.info("steelcloud-industry initialized");
    }
}
