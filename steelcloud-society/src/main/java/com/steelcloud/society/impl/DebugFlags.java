package com.steelcloud.society.impl;

import com.steelcloud.society.SocietyConfig;
import com.steelcloud.society.SteelCloudSociety;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 运行时调试开关。
 *
 * <p>两个开关都不落盘到玩家数据里：
 * <ul>
 *   <li>{@code sell}：把「物品进入售卖列表」的判定过程打到日志；初值取自配置
 *       {@code debug.sell_list}，{@code /steelcloud society reload} 后回到配置文件的值。</li>
 *   <li>{@code highlight}：只对单个玩家生效的方块高亮（工作方块/柜台附魔纹理），
 *       存在内存里，重启即清空。</li>
 * </ul>
 */
public final class DebugFlags {
    private static volatile boolean sellList;
    private static final Set<UUID> HIGHLIGHT = ConcurrentHashMap.newKeySet();

    private DebugFlags() {}

    /** 配置重载后同步初值。 */
    public static void syncFromConfig() {
        sellList = SocietyConfig.get().debugSellList;
    }

    public static boolean sellList() {
        return sellList;
    }

    public static void setSellList(boolean on) {
        sellList = on;
    }

    /** 售卖列表调试日志；关掉时只是一个空的静态检查，不产生任何字符串拼接。 */
    public static void logSell(String format, Object... args) {
        if (sellList) {
            SteelCloudSociety.LOGGER.info("[sell-debug] " + format, args);
        }
    }

    public static boolean isHighlighted(UUID playerId) {
        return HIGHLIGHT.contains(playerId);
    }

    public static void setHighlighted(UUID playerId, boolean on) {
        if (on) {
            HIGHLIGHT.add(playerId);
        } else {
            HIGHLIGHT.remove(playerId);
        }
    }
}
