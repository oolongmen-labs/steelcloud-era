package com.steelcloud.society.impl;

import com.steelcloud.core.api.SteelCloudServices;
import com.steelcloud.core.api.economy.EconomyService;
import com.steelcloud.society.SocietyIds;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.MinecraftServer;

/**
 * 开档引导：每个新存档第一次启动时建好“政府”和内置测试企业 {@code TEST}。
 *
 * <p>判定用存档根上的 {@code Initialized} 标记而不是“账户存不存在”：
 * <ul>
 *   <li>标记没有 → 首次开档：政府账户存入 {@link SocietyIds#GOVERNMENT_INITIAL_BALANCE}，
 *       并建 TEST 企业（资产 {@link SocietyIds#TEST_COMPANY_INITIAL_ASSETS}）；</li>
 *   <li>标记有 → 只做“自愈”：TEST 企业或政府账户被删了会补回来，但不会再发钱。</li>
 * </ul>
 * 这样玩家删掉重来不会白拿初始资金，也不会因为手滑删了 TEST 就再也建不出来。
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
        CompanyServiceImpl companies = (CompanyServiceImpl) SteelCloudServices.get(
                com.steelcloud.core.api.society.CompanyService.class);

        boolean firstBoot = !root.getBoolean(INITIALIZED);

        if (firstBoot) {
            economy.deposit(SocietyIds.GOVERNMENT, SocietyIds.GOVERNMENT_INITIAL_BALANCE,
                    "bootstrap:government");
        }

        // 政府账户自愈：账面没有这个 UUID 就建一个 0 余额的号（不再重复发钱）
        if (!economy.hasAccount(SocietyIds.GOVERNMENT)) {
            economy.ensureAccount(SocietyIds.GOVERNMENT);
        }

        boolean createdTest = companies.ensureCompany(
                SocietyIds.TEST_COMPANY,
                SocietyIds.GOVERNMENT,
                SocietyIds.TEST_COMPANY_NAME,
                "内置测试企业：所有 OP 共管，用来验证公司与售货员的各类功能",
                firstBoot ? SocietyIds.TEST_COMPANY_INITIAL_ASSETS : 0L);

        if (firstBoot) {
            root.putBoolean(INITIALIZED, true);
            ledger.markDirty();
        }

        if (firstBoot || createdTest) {
            com.steelcloud.society.SteelCloudSociety.logInfo("社会引导完成：政府余额 "
                    + economy.getBalance(SocietyIds.GOVERNMENT)
                    + "，测试企业 " + SocietyIds.TEST_COMPANY_NAME + "（"
                    + SocietyIds.TEST_COMPANY + "）");
        }
    }
}
