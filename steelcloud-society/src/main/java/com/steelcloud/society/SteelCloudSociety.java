package com.steelcloud.society;

import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 钢云纪元：社会 入口。
 *
 * <p>社会侧内容：政府（公告、法令、税收）与商业（货币、交易、店铺）。
 * 经济、价格表、槽位等能力由核心 API 提供。
 *
 * <p>本模块目前是空模板：只挂初始化入口与日志，具体内容按阶段逐个补。
 */
public class SteelCloudSociety implements ModInitializer {
    public static final String MOD_ID = "steelcloud-society";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        LOGGER.info("steelcloud-society initialized");
    }
}
