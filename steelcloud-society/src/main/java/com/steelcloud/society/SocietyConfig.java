package com.steelcloud.society;

import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** 社会模块配置（config/steelcloud-society.properties）。 */
public final class SocietyConfig {
    private static final String FILE_NAME = "steelcloud-society.properties";

    public final long companyMinCapital;
    public final int clerkItemKinds;
    public final int clerkStockPerItem;
    public final int clerkCashPerDenom;
    public final int restockTicks;
    public final boolean grantOnFirstJoin;
    public final int grantNoteValue;
    public final int grantNoteCount;

    private SocietyConfig(Properties p) {
        this.companyMinCapital = readLong(p, "company.min_capital", 1000L);
        this.clerkItemKinds = (int) readLong(p, "clerk.item_kinds", 8L);
        this.clerkStockPerItem = (int) readLong(p, "clerk.stock_per_item", 64L);
        this.clerkCashPerDenom = (int) readLong(p, "clerk.cash_per_denomination", 64L);
        this.restockTicks = (int) readLong(p, "clerk.restock_ticks", 100L);
        this.grantOnFirstJoin = Boolean.parseBoolean(p.getProperty("grant.first_join.enabled", "true"));
        this.grantNoteValue = (int) readLong(p, "grant.note_value", 100L);
        this.grantNoteCount = (int) readLong(p, "grant.note_count", 50L);
    }

    private static long readLong(Properties p, String key, long def) {
        try {
            return Long.parseLong(p.getProperty(key, Long.toString(def)).trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static SocietyConfig instance;

    public static SocietyConfig get() {
        if (instance == null) {
            instance = load();
        }
        return instance;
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
        p.setProperty("clerk.item_kinds", "8");
        p.setProperty("clerk.stock_per_item", "64");
        p.setProperty("clerk.cash_per_denomination", "64");
        p.setProperty("clerk.restock_ticks", "100");
        p.setProperty("grant.first_join.enabled", "true");
        p.setProperty("grant.note_value", "100");
        p.setProperty("grant.note_count", "50");
    }
}
