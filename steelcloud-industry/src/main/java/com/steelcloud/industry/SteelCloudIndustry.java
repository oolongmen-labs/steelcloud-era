package com.steelcloud.industry;

import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 钢云纪元：工业 入口。
 *
 * <p>工业侧内容：矿物加工、板材与机械，含烧钢锅、液压机、水车与转子。
 *
 * <p>本模块目前是空模板：只挂初始化入口与日志，具体内容按阶段逐个补。
 * 以 steelcloud-core 为前置，可用的共享接口见 docs/CORE_API.md。
 */
public class SteelCloudIndustry implements ModInitializer {
    public static final String MOD_ID = "steelcloud-industry";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        LOGGER.info("steelcloud-industry initialized");
    }
}
