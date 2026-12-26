package com.steelcloud.society.impl;

import com.steelcloud.core.api.SteelCloudServices;
import com.steelcloud.core.api.currency.CurrencyIds;
import com.steelcloud.core.api.economy.EconomyService;
import com.steelcloud.society.SocietyConfig;
import com.steelcloud.society.SocietyIds;
import com.steelcloud.society.SteelCloudSociety;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;

/**
 * 政府财政拨款：每个游戏日清晨随机进账 {@code treasury.daily_income_min} ~ {@code max} 钢云铸币。
 *
 * <p>这是政府收购玩家的资金来源；不靠卖货、不与绿宝石/辉夜石兑换。
 * 已发过款的游戏日写在统一存档的 {@code TreasuryIncomeDay} 里，重启不会重复发。
 */
public final class TreasuryIncome {
    private static final String SYM = CurrencyIds.SYMBOL;

    private static final String LAST_DAY_KEY = "TreasuryIncomeDay";
    private static boolean paidThisBoot = false;

    private TreasuryIncome() {}

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(TreasuryIncome::tick);
    }

    private static void tick(MinecraftServer server) {
        SocietyConfig cfg = SocietyConfig.get();
        long dayLength = Math.max(1L, cfg.dayLengthTicks);
        long now = server.getOverworld().getTimeOfDay();
        long day = Math.floorDiv(now, dayLength);
        if (Math.floorMod(now, dayLength) < cfg.clerkDawnTick) {
            return;
        }
        SocietyLedger ledger = SocietyRuntime.ledger();
        // 没有记录时用 Long.MIN_VALUE：第 0 日也应该发一次款
        long lastDay = ledger.root().contains(LAST_DAY_KEY)
                ? ledger.root().getLong(LAST_DAY_KEY) : Long.MIN_VALUE;
        if (lastDay >= day) {
            return;
        }
        ledger.root().putLong(LAST_DAY_KEY, day);
        ledger.metaDirty();

        // 上限 = 每人 200 × 当前在线人数；没人上线就不拨款
        int online = server.getPlayerManager().getCurrentPlayerCount();
        int max = Math.max(0, cfg.treasuryIncomePerPlayer) * online;
        if (max <= 0) {
            return;
        }
        int amount = server.getOverworld().getRandom().nextInt(max + 1);
        EconomyService economy = SteelCloudServices.get(EconomyService.class);
        economy.ensureAccount(SocietyIds.GOVERNMENT);
        economy.deposit(SocietyIds.GOVERNMENT, amount, "treasury:daily-income");
        SteelCloudSociety.logInfo("政府清晨拨款 " + amount + " " + SYM + "（第 " + day + " 日，在线 " + online + "，余额 "
                + economy.getBalance(SocietyIds.GOVERNMENT) + "）");
        paidThisBoot = true;
    }
}
