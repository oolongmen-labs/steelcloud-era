package com.steelcloud.society.impl;

import com.steelcloud.society.SteelCloudSociety;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.WorldSavePath;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * 旧版单文件账本 → 四份分域文件的迁移。
 *
 * <p>规则：
 * <ul>
 *   <li>只有旧文件 {@code steelcloud_society.dat} 存在时才动；新档不产生任何多余文件。</li>
 *   <li>若四份新文件里**任何一份已存在**，视为已经迁移过或已是新布局，只把旧文件改名留档，
 *       绝不用旧数据覆盖新数据。</li>
 *   <li>先完整读出旧根，再把四份新文件**同步写完**，最后才把旧文件改名——
 *       中途抛异常时旧文件仍是原样，下一次启动可以重来。</li>
 *   <li>改名而不是删除：旧文件保留为 {@code steelcloud_society.dat.migrated-<时间戳>}，
 *       出问题能人工回滚。</li>
 * </ul>
 *
 * <p>必须跑在任何 {@code getOrCreate} 之前：一旦 PSM 先把空域读进内存，
 * 再往磁盘写迁移结果也不会被这次的实例看到。
 */
public final class SocietyMigration {
    /** 迁移对每个服务器进程只尝试一次；失败也不重试，避免每次取账本都碰磁盘。 */
    private static boolean attempted;

    private SocietyMigration() {}

    public static void ensure(MinecraftServer server) {
        if (attempted) {
            return;
        }
        attempted = true;
        try {
            run(server);
        } catch (Exception e) {
            SteelCloudSociety.logWarn("社会模块存档迁移失败，继续使用旧文件：" + e);
        }
    }

    /** 停服后复位，下次启动（或换服务器实例）重新判定。 */
    public static void reset() {
        attempted = false;
    }

    private static void run(MinecraftServer server) throws IOException {
        Path dataDir = server.getSavePath(WorldSavePath.ROOT).resolve("data");
        Path legacy = dataDir.resolve(SocietyLedger.LEGACY + ".dat");
        if (!Files.exists(legacy)) {
            return;
        }

        boolean anyNewFile = Files.exists(dataDir.resolve(SocietyLedger.META + ".dat"))
                || Files.exists(dataDir.resolve(SocietyLedger.ACCOUNTS + ".dat"))
                || Files.exists(dataDir.resolve(SocietyLedger.MARKET + ".dat"))
                || Files.exists(dataDir.resolve(SocietyLedger.COMPANIES + ".dat"));
        if (anyNewFile) {
            renameLegacy(legacy);
            SteelCloudSociety.logInfo("检测到旧账本与新分域文件并存，旧文件已留档，不改写新数据");
            return;
        }

        NbtCompound root = NbtIo.readCompressed(legacy.toFile());
        if (root == null) {
            SteelCloudSociety.logWarn("旧账本读取失败，跳过迁移");
            return;
        }

        NbtCompound meta = new NbtCompound();
        copy(root, meta, "Initialized");
        copy(root, meta, "Granted");
        meta.putInt("LayoutVersion", SocietyLedger.LAYOUT_VERSION);
        meta.putString("MigratedFrom", legacy.getFileName().toString());

        NbtCompound accounts = new NbtCompound();
        copy(root, accounts, "Accounts");
        copy(root, accounts, "VAccounts");

        NbtCompound market = new NbtCompound();
        copy(root, market, "Known");
        copy(root, market, "Trades");

        NbtCompound companies = new NbtCompound();
        copy(root, companies, "Companies");

        write(dataDir, SocietyLedger.META, meta);
        write(dataDir, SocietyLedger.ACCOUNTS, accounts);
        write(dataDir, SocietyLedger.MARKET, market);
        write(dataDir, SocietyLedger.COMPANIES, companies);

        renameLegacy(legacy);
        SteelCloudSociety.logInfo("社会模块存档已拆分为四份：meta/accounts/market/companies");
    }

    private static void copy(NbtCompound from, NbtCompound to, String key) {
        if (from.contains(key)) {
            to.put(key, from.get(key).copy());
        }
    }

    private static void write(Path dir, String name, NbtCompound nbt) throws IOException {
        Files.createDirectories(dir);
        Path target = dir.resolve(name + ".dat");
        Path temp = dir.resolve(name + ".dat.tmp");
        NbtIo.writeCompressed(nbt, temp.toFile());
        // 先写临时文件再原子替换：崩在写一半时不会留下半截 .dat
        Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    private static void renameLegacy(Path legacy) throws IOException {
        Path archived = legacy.resolveSibling(SocietyLedger.LEGACY + ".dat.migrated-" + System.currentTimeMillis());
        Files.move(legacy, archived, StandardCopyOption.REPLACE_EXISTING);
        SteelCloudSociety.logInfo("旧账本已留档为 " + archived.getFileName());
    }
}
