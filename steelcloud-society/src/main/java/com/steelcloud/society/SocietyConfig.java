package com.steelcloud.society;

import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/**
 * 社会模块配置（config/steelcloud-society.properties）。
 *
 * 所有可调参数都集中在这里，不散落在实现类里；改完执行
 * {@code /steelcloud society reload} 即可生效，不需要重启。
 */
public final class SocietyConfig {
    private static final String FILE_NAME = "steelcloud-society.properties";

    /** 公司起始资金下限。 */
    public final long companyMinCapital;
    /** 公司名称长度下限 / 上限。 */
    public final int companyNameMinLength;
    public final int companyNameMaxLength;

    /** 每天补货的商品种类数。 */
    public final int clerkItemKinds;
    /** 每种商品补到多少件。 */
    public final int clerkStockPerItem;
    /** 补货动作持续 tick 数。 */
    public final int restockTicks;
    /** 一天的“清晨”判定 tick（原版 23000 = 天亮前）。 */
    public final long clerkDawnTick;
    /** 走向工作方块 / 柜台的无响应超时 tick，超时则传送。 */
    public final long clerkMoveTimeoutTicks;

    /** 补货结算完成后，旧实体在工作方块旁消失、当场换成“新一天”的实体（库存沿用）。 */
    public final boolean clerkRotateAfterRestock;

    /** 首次进入是否发放启动资金。 */
    public final boolean grantOnFirstJoin;
    /** 单张启动资金的面额。 */
    public final int grantNoteValue;
    /** 启动资金发放张数。 */
    public final int grantNoteCount;

    /** 市场均价窗口（保留最近多少笔成交）。 */
    public final int marketWindow;
    /** 村民基准价换算：1 绿宝石 = 多少 SCC。 */
    /** 找村民报价的扫描半径（方块）。 */

    /** 调试：把「物品进入售卖列表」的过程打到日志（/steelcloud society debug sell 可运行时切换）。 */
    public final boolean debugSellList;

    /** 游戏日长度（tick），用于“补货日”和村民报价缓存按天失效。 */
    public final long dayLengthTicks;

    /** 白名单追加配置的文件名（位于 config/ 下）。 */
    public final String saleWhitelistConfigFile;

    /** 每日购进/售出限额（账面口径），0 表示不限。 */
    public final long economyDailyPurchaseLimit;
    public final long economyDailySaleLimit;

    /** 定时解锁：是否开启、每隔多少 tick 随机放出一个「对进度影响不大」的物品。 */
    public final int clerkPurchaseKinds;

    /** 政府每日清晨的随机拨款区间（钢云铸币）。 */
    public final int treasuryIncomePerPlayer;
    /** 每人每物品每日可成交金额（0 = 不限额）。 */
    public final long limitBuyValue;
    public final long limitSellValue;

    public final boolean unlockEnabled;
    public final long unlockIntervalTicks;

    private SocietyConfig(Properties p) {
        this.companyMinCapital = readLong(p, "company.min_capital", 1000L);
        this.companyNameMinLength = (int) readLong(p, "company.name_min_length", 2L);
        this.companyNameMaxLength = (int) readLong(p, "company.name_max_length", 20L);

        this.clerkItemKinds = (int) readLong(p, "clerk.item_kinds", 8L);
        this.clerkStockPerItem = (int) readLong(p, "clerk.stock_per_item", 64L);
        this.restockTicks = (int) readLong(p, "clerk.restock_ticks", 100L);
        this.clerkDawnTick = readLong(p, "clerk.dawn_tick", 23000L);
        this.clerkMoveTimeoutTicks = readLong(p, "clerk.move_timeout_ticks", 600L);
        this.clerkRotateAfterRestock = Boolean.parseBoolean(
                p.getProperty("clerk.rotate_after_restock", "true"));

        this.grantOnFirstJoin = Boolean.parseBoolean(p.getProperty("grant.first_join.enabled", "true"));
        this.grantNoteValue = (int) readLong(p, "grant.note_value", 100L);
        this.grantNoteCount = (int) readLong(p, "grant.note_count", 50L);

        this.marketWindow = (int) readLong(p, "market.window", 10L);

        this.debugSellList = Boolean.parseBoolean(p.getProperty("debug.sell_list", "false"));

        this.dayLengthTicks = readLong(p, "society.day_length_ticks", 24000L);

        this.saleWhitelistConfigFile = p.getProperty("sale.whitelist_config_file",
                "steelcloud-society-sale-whitelist.json").trim();

        this.economyDailyPurchaseLimit = readLong(p, "economy.daily_purchase_limit", 0L);
        this.economyDailySaleLimit = readLong(p, "economy.daily_sale_limit", 0L);

        this.clerkPurchaseKinds = (int) readLong(p, "clerk.purchase_kinds", 8L);

        this.treasuryIncomePerPlayer = (int) readLong(p, "treasury.daily_income_per_player", 200L);
        this.limitBuyValue = readLong(p, "limit.daily_value.buy", 5000L);
        this.limitSellValue = readLong(p, "limit.daily_value.sell", 5000L);

        this.unlockEnabled = Boolean.parseBoolean(p.getProperty("unlock.enabled", "true"));
        this.unlockIntervalTicks = Math.max(200L, readLong(p, "unlock.interval_ticks", 36000L));
    }

    private static long readLong(Properties p, String key, long def) {
        try {
            return Long.parseLong(p.getProperty(key, Long.toString(def)).trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static volatile SocietyConfig instance;

    public static SocietyConfig get() {
        SocietyConfig local = instance;
        if (local == null) {
            local = load();
            instance = local;
        }
        return local;
    }

    /** 管理员命令改定时解锁周期：写回 config 文件并立即生效。 */
    public static SocietyConfig setUnlockInterval(long ticks) {
        long value = Math.max(200L, ticks);
        Path path = FabricLoader.getInstance().getConfigDir().resolve(FILE_NAME);
        Properties props = new Properties();
        if (Files.exists(path)) {
            try (InputStream in = Files.newInputStream(path)) {
                props.load(in);
            } catch (IOException e) {
                SteelCloudSociety.LOGGER.warn("读取 {} 失败：{}", FILE_NAME, e.toString());
            }
        } else {
            putDefault(props);
        }
        props.setProperty("unlock.interval_ticks", Long.toString(value));
        try {
            Files.createDirectories(path.getParent());
            try (OutputStream out = Files.newOutputStream(path)) {
                props.store(out, "steelcloud-society");
            }
        } catch (IOException e) {
            SteelCloudSociety.LOGGER.warn("写入 {} 失败：{}", FILE_NAME, e.toString());
        }
        return reload();
    }

    /** 重新读取配置文件，返回新配置；缺失的键仍按默认值补足，不会覆盖玩家已有设置。 */
    public static SocietyConfig reload() {
        SocietyConfig fresh = load();
        instance = fresh;
        return fresh;
    }

    /** 当前生效的参数，供 `/steelcloud society config` 打印。 */
    public List<String> describe() {
        List<String> out = new ArrayList<>();
        out.add("company.min_capital=" + companyMinCapital);
        out.add("company.name_min_length=" + companyNameMinLength);
        out.add("company.name_max_length=" + companyNameMaxLength);
        out.add("clerk.item_kinds=" + clerkItemKinds);
        out.add("clerk.stock_per_item=" + clerkStockPerItem);
        out.add("clerk.purchase_kinds=" + clerkPurchaseKinds);
        out.add("clerk.restock_ticks=" + restockTicks);
        out.add("clerk.dawn_tick=" + clerkDawnTick);
        out.add("clerk.move_timeout_ticks=" + clerkMoveTimeoutTicks);
        out.add("clerk.rotate_after_restock=" + clerkRotateAfterRestock);
        out.add("grant.first_join.enabled=" + grantOnFirstJoin);
        out.add("grant.note_value=" + grantNoteValue);
        out.add("grant.note_count=" + grantNoteCount);
        out.add("market.window=" + marketWindow);
        out.add("debug.sell_list=" + debugSellList);
        out.add("society.day_length_ticks=" + dayLengthTicks);
        out.add("sale.whitelist_config_file=" + saleWhitelistConfigFile);
        out.add("economy.daily_purchase_limit=" + economyDailyPurchaseLimit);
        out.add("economy.daily_sale_limit=" + economyDailySaleLimit);
        out.add("treasury.daily_income_per_player=" + treasuryIncomePerPlayer);
        out.add("limit.daily_value.buy=" + limitBuyValue);
        out.add("limit.daily_value.sell=" + limitSellValue);
        out.add("unlock.enabled=" + unlockEnabled);
        out.add("unlock.interval_ticks=" + unlockIntervalTicks);
        return out;
    }

    private static SocietyConfig load() {
        Path path = FabricLoader.getInstance().getConfigDir().resolve(FILE_NAME);
        Properties props = new Properties();
        if (Files.exists(path)) {
            try (InputStream in = Files.newInputStream(path)) {
                props.load(in);
            } catch (IOException e) {
                SteelCloudSociety.LOGGER.warn("读取 {} 失败，使用默认值", FILE_NAME, e);
            }
        } else {
            putDefault(props);
            try {
                Files.createDirectories(path.getParent());
                try (OutputStream out = Files.newOutputStream(path)) {
                    props.store(out, "steelcloud-society defaults");
                }
            } catch (IOException e) {
                SteelCloudSociety.LOGGER.warn("写入默认配置失败：{}", e.toString());
            }
        }
        return new SocietyConfig(props);
    }

    private static void putDefault(Properties p) {
        p.setProperty("company.min_capital", "1000");
        p.setProperty("company.name_min_length", "2");
        p.setProperty("company.name_max_length", "20");
        p.setProperty("clerk.item_kinds", "8");
        p.setProperty("clerk.stock_per_item", "64");
        p.setProperty("clerk.purchase_kinds", "8");
        p.setProperty("clerk.restock_ticks", "100");
        p.setProperty("clerk.dawn_tick", "23000");
        p.setProperty("clerk.move_timeout_ticks", "600");
        p.setProperty("clerk.rotate_after_restock", "true");
        p.setProperty("grant.first_join.enabled", "true");
        p.setProperty("grant.note_value", "100");
        p.setProperty("grant.note_count", "50");
        p.setProperty("market.window", "10");
        p.setProperty("debug.sell_list", "false");
        p.setProperty("society.day_length_ticks", "24000");
        p.setProperty("sale.whitelist_config_file", "steelcloud-society-sale-whitelist.json");
        p.setProperty("economy.daily_purchase_limit", "0");
        p.setProperty("economy.daily_sale_limit", "0");
        p.setProperty("treasury.daily_income_per_player", "200");
        p.setProperty("limit.daily_value.buy", "5000");
        p.setProperty("limit.daily_value.sell", "5000");
        p.setProperty("unlock.enabled", "true");
        p.setProperty("unlock.interval_ticks", "36000");
    }
}
