package com.steelcloud.society.impl;

import com.steelcloud.core.api.SteelCloudServices;
import com.steelcloud.core.api.economy.PriceTableService;
import com.steelcloud.core.api.trade.TradeQuotaService;
import com.steelcloud.society.SocietyConfig;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.UUID;

/**
 * 每人每物品每游戏日的限额：按「每日可成交金额」折算件数。
 *
 * <p>限价公式：
 * <pre>
 * 每天可买件数 = max(1, floor(limit.daily_value.buy  / 政府卖价))
 * 每天可卖件数 = max(1, floor(limit.daily_value.sell / 政府收购价))
 * </pre>
 *
 * <p>物价表里给某条写了 {@code daily_cap} 时，这条**优先用它**（件数直接生效，
 * 不再按金额折算）；没写才走上面的金额折算。全局 {@code limit.daily_value.*=0}
 * 仍然表示关闭限额，此时条目上限也不生效。
 * 所以便宜货能走量、贵重货几件就封顶；刷铁机哪怕日产上万铁锭，
 * 单人每天也只能按铁锭价折算出固定金额，不会一次性变成巨款。
 *
 * <p>记在统一存档的 {@code Limits} 段，按「玩家 UUID → {Day, Buy, Sell}」存；
 * 跨游戏日自动清零（只比较日号，不依赖服务器重启）。
 */
public class TradeQuotaServiceImpl implements TradeQuotaService {
    /** 没有价格时（理论上不会成交）按 1 件算，避免除零。 */
    private static final long MIN_PRICE = 1L;

    @Override
    public int remainingBuy(ServerPlayerEntity player, Item item) {
        int cap = dailyLimitBuy(item);
        if (cap < 0) {
            return -1;
        }
        return Math.max(0, cap - used(player, item, true));
    }

    @Override
    public int remainingSell(ServerPlayerEntity player, Item item) {
        int cap = dailyLimitSell(item);
        if (cap < 0) {
            return -1;
        }
        return Math.max(0, cap - used(player, item, false));
    }

    @Override
    public void consumeBuy(ServerPlayerEntity player, Item item, int count) {
        add(player, item, true, count);
    }

    @Override
    public void consumeSell(ServerPlayerEntity player, Item item, int count) {
        add(player, item, false, count);
    }

    @Override
    public int dailyLimitBuy(Item item) {
        return limitFor(item, true, SocietyConfig.get().limitBuyValue);
    }

    @Override
    public int dailyLimitSell(Item item) {
        return limitFor(item, false, SocietyConfig.get().limitSellValue);
    }

    private static int limitFor(Item item, boolean buy, long dailyValue) {
        if (dailyValue <= 0L) {
            return -1; // 全局关闭限额
        }
        Integer configured = tableCap(item, buy);
        if (configured != null) {
            return Math.min(Integer.MAX_VALUE, configured);
        }
        return capFor(dailyValue, price(item, buy));
    }

    /** 物价表条目里的每日件数上限；没配返回 null。 */
    private static Integer tableCap(Item item, boolean buy) {
        var table = SteelCloudServices.find(PriceTableService.class).orElse(null);
        if (table == null) {
            return null;
        }
        var cap = table.getDailyCap(new ItemStack(item), buy);
        return cap.isPresent() ? cap.getAsInt() : null;
    }

    private static int capFor(long dailyValue, long price) {
        if (dailyValue <= 0L) {
            return -1; // 配置为 0 = 不限额
        }
        if (price <= 0L) {
            return 0; // 没有价格，本来也成交不了
        }
        long cap = dailyValue / Math.max(MIN_PRICE, price);
        return (int) Math.max(1L, Math.min(Integer.MAX_VALUE, cap));
    }

    private static long price(Item item, boolean buy) {
        var table = SteelCloudServices.find(PriceTableService.class).orElse(null);
        if (table == null) {
            return 0L;
        }
        ItemStack stack = new ItemStack(item);
        var value = buy ? table.getBuyPrice(stack) : table.getSellPrice(stack);
        return value.isPresent() ? value.getAsLong() : 0L;
    }

    // ---- 存档 ----

    private static NbtCompound limitsRoot() {
        NbtCompound root = SocietyRuntime.ledger().root();
        if (!root.contains("Limits")) {
            root.put("Limits", new NbtCompound());
        }
        return root.getCompound("Limits");
    }

    private static NbtCompound bucket(ServerPlayerEntity player) {
        NbtCompound limits = limitsRoot();
        String key = player.getUuidAsString();
        long day = currentDay(player.getServer());
        NbtCompound mine = limits.contains(key) ? limits.getCompound(key) : new NbtCompound();
        if (mine.getLong("Day") != day) {
            mine = new NbtCompound();
            mine.putLong("Day", day);
        }
        limits.put(key, mine);
        return mine;
    }

    private static long currentDay(MinecraftServer server) {
        return Math.floorDiv(server.getOverworld().getTimeOfDay(),
                Math.max(1L, SocietyConfig.get().dayLengthTicks));
    }

    private static int used(ServerPlayerEntity player, Item item, boolean buy) {
        NbtCompound mine = bucket(player);
        String section = buy ? "Buy" : "Sell";
        NbtCompound map = mine.contains(section) ? mine.getCompound(section) : new NbtCompound();
        return map.getInt(Registries.ITEM.getId(item).toString());
    }

    private static void add(ServerPlayerEntity player, Item item, boolean buy, int count) {
        NbtCompound limits = limitsRoot();
        String key = player.getUuidAsString();
        NbtCompound mine = bucket(player);
        String section = buy ? "Buy" : "Sell";
        NbtCompound map = mine.contains(section) ? mine.getCompound(section) : new NbtCompound();
        String id = Registries.ITEM.getId(item).toString();
        map.putLong(id, map.getLong(id) + Math.max(0, count));
        mine.put(section, map);
        limits.put(key, mine);
        SocietyRuntime.ledger().metaDirty();
    }

    /** 给调试命令用：今日已成交件数。 */
    public static int usedToday(ServerPlayerEntity player, Item item, boolean buy) {
        return used(player, item, buy);
    }

    /** 给调试命令用：当前日号。 */
    public static long today(MinecraftServer server) {
        return currentDay(server);
    }

    /** 测试辅助：直接读某玩家 UUID 的 Day。 */
    public static long storedDay(UUID uuid) {
        NbtCompound limits = limitsRoot();
        return limits.contains(uuid.toString()) ? limits.getCompound(uuid.toString()).getLong("Day") : -1L;
    }
}
