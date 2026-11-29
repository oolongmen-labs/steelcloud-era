package com.steelcloud.transport;

import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 钢云纪元：交通 入口。
 *
 * <p>交通侧内容：列车、线路、车站与调度。
 * 列车生命周期与存储接口由核心 API 提供（TrainService / TrainStorageService）。
 *
 * <p>本模块目前是空模板：只挂初始化入口与日志，具体内容按阶段逐个补。
 */
public class SteelCloudTransport implements ModInitializer {
    public static final String MOD_ID = "steelcloud-transport";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        LOGGER.info("steelcloud-transport initialized");
    }
}
