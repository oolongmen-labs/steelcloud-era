package com.steelcloud.society.impl;

import com.steelcloud.core.api.SteelCloudServices;
import com.steelcloud.core.api.economy.EconomyService;
import com.steelcloud.society.SocietyIds;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.MinecraftServer;

/**
 * 开档引导：每个新存档第一次启动时建好“政府”账户。
 *
 * <p>判定用存档根上的 {@code Initialized} 标记而不是“账户存不存在”：
 * <ul>
 *   <li>标记没有 → 首次开档：政府账户存入 {@link SocietyIds#GOVERNMENT_INITIAL_BALANCE}；</li>
 *   <li>标记有 → 只做“自愈”：政府账户被删了会补一个 0 余额的号，但不会再发钱。</li>
 * </ul>
 * 这样玩家删掉重来不会白拿初始资金，也不会因为手滑删了政府账户就再也建不出来。
 *
 * <p>不预置任何测试企业：要试企业/售货员功能，用
 * {@code /steelcloud society company create <名称> <注册资金>} 自己建一家。
 *
 * <p>存档是按主世界持久化存取的，换一个存档就是全新的一份账本，天然满足“每个新存档都有”。
 */
public final class SocietyBootstrap {
    private static final String INITIALIZED = "Initialized";

    private SocietyBootstrap() {}

    public static void ensure(MinecraftServer server) {
        SocietyLedger ledger = SocietyLedger.get(server.getOverworld());
        NbtCompound root = ledger.root();
        EconomyService economy = SteelCloudServices.get(EconomyService.class);

        boolean firstBoot = !root.getBoolean(INITIALIZED);

        if (firstBoot) {
            economy.deposit(SocietyIds.GOVERNMENT, SocietyIds.GOVERNMENT_INITIAL_BALANCE,
                    "bootstrap:government");
            root.putBoolean(INITIALIZED, true);
            ledger.metaDirty();
        }

        // 政府账户自愈：账面没有这个 UUID 就建一个 0 余额的号（不再重复发钱）
        if (!economy.hasAccount(SocietyIds.GOVERNMENT)) {
            economy.ensureAccount(SocietyIds.GOVERNMENT);
        }

        if (firstBoot) {
            com.steelcloud.society.SteelCloudSociety.logInfo("社会引导完成：政府余额 "
                    + economy.getBalance(SocietyIds.GOVERNMENT));
        }
    }
}
