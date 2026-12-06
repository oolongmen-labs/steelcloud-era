package com.steelcloud.society.impl;

import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;

/**
 * 社会模块的存档门面（facade）：对外仍是一套 API，内部落在四份独立 {@code .dat} 上。
 *
 * <pre>
 * &lt;存档&gt;/world/data/
 *   steelcloud_society_meta.dat       Initialized / Granted
 *   steelcloud_society_accounts.dat   Accounts（政府/企业/玩家账面）+ VAccounts
 *   steelcloud_society_market.dat     Known（已解锁可售物品）+ Trades（成交价窗口）
 *   steelcloud_society_companies.dat  Companies（档案 / 所有者 / Warehouse / Prices）
 * </pre>
 *
 * 拆域带来的取舍：跨域操作（例如“成交”同时改账户 + 企业库存 + 成交历史）会写到多个文件，
 * 它们之间没有事务；极端情况下崩在两次写之间，可能出现半截状态。单个文件反而在这点上更强。
 * 这是有意识接受的代价，换来的是“一份写坏不连坐”。
 */
public final class SocietyLedger {
    /** 元信息：首档标记、发放标记、存档版本。 */
    public static final String META = "steelcloud_society_meta";
    /** 账户：账面余额、每日限额用量、虚拟账户。 */
    public static final String ACCOUNTS = "steelcloud_society_accounts";
    /** 市场：已解锁物品、成交价窗口。 */
    public static final String MARKET = "steelcloud_society_market";
    /** 企业档案。 */
    public static final String COMPANIES = "steelcloud_society_companies";

    private static MinecraftServer cachedServer;
    private static SocietyLedger cached;

    private final SocietyDomainState meta;
    private final SocietyDomainState accounts;
    private final SocietyDomainState market;
    private final SocietyDomainState companies;

    private SocietyLedger(ServerWorld world) {
        var manager = world.getServer().getOverworld().getPersistentStateManager();
        this.meta = manager.getOrCreate(
                nbt -> new SocietyDomainState(META, nbt),
                () -> new SocietyDomainState(META, new NbtCompound()), META);
        this.accounts = manager.getOrCreate(
                nbt -> new SocietyDomainState(ACCOUNTS, nbt),
                () -> new SocietyDomainState(ACCOUNTS, new NbtCompound()), ACCOUNTS);
        this.market = manager.getOrCreate(
                nbt -> new SocietyDomainState(MARKET, nbt),
                () -> new SocietyDomainState(MARKET, new NbtCompound()), MARKET);
        this.companies = manager.getOrCreate(
                nbt -> new SocietyDomainState(COMPANIES, nbt),
                () -> new SocietyDomainState(COMPANIES, new NbtCompound()), COMPANIES);
    }

    public static SocietyLedger get(ServerWorld world) {
        MinecraftServer server = world.getServer();
        if (cached != null && cachedServer == server) {
            return cached;
        }
        cached = new SocietyLedger(world);
        cachedServer = server;
        return cached;
    }

    /** 停服时清缓存，避免把上一个服务器的状态带进新实例。 */
    public static void invalidateCache() {
        cached = null;
        cachedServer = null;
    }

    // ---- 元信息 ----

    public NbtCompound root() {
        return meta.root();
    }

    public void metaDirty() {
        meta.markDirty();
    }

    // ---- 账户 ----

    public NbtCompound accountsRoot() {
        return accounts.root();
    }

    public NbtCompound virtualAccounts() {
        NbtCompound root = accounts.root();
        if (!root.contains("VAccounts")) {
            root.put("VAccounts", new NbtCompound());
        }
        return root.getCompound("VAccounts");
    }

    public void accountsDirty() {
        accounts.markDirty();
    }

    // ---- 市场 ----

    public NbtCompound trades() {
        NbtCompound root = market.root();
        if (!root.contains("Trades")) {
            root.put("Trades", new NbtCompound());
        }
        return root.getCompound("Trades");
    }

    public NbtCompound known() {
        NbtCompound root = market.root();
        if (!root.contains("Known")) {
            root.put("Known", new NbtCompound());
        }
        return root.getCompound("Known");
    }

    public NbtCompound owned() {
        NbtCompound root = market.root();
        if (!root.contains("Owned")) {
            root.put("Owned", new NbtCompound());
        }
        return root.getCompound("Owned");
    }

    public void markOwned(Identifier itemId) {
        NbtCompound owned = owned();
        if (!owned.getBoolean(itemId.toString())) {
            owned.putBoolean(itemId.toString(), true);
            marketDirty();
        }
    }

    public boolean wasOwned(Identifier itemId) {
        return owned().getBoolean(itemId.toString());
    }

    public void markKnown(Identifier itemId) {
        known().putBoolean(itemId.toString(), true);
        marketDirty();
    }

    public boolean isKnown(Identifier itemId) {
        return known().getBoolean(itemId.toString());
    }

    public void marketDirty() {
        market.markDirty();
    }

    // ---- 企业 ----

    public NbtCompound companies() {
        NbtCompound root = companies.root();
        if (!root.contains("Companies")) {
            root.put("Companies", new NbtCompound());
        }
        return root.getCompound("Companies");
    }

    public NbtCompound company(String id) {
        NbtCompound all = companies();
        if (!all.contains(id)) {
            all.put(id, new NbtCompound());
        }
        return all.getCompound(id);
    }

    public void companiesDirty() {
        companies.markDirty();
    }
}
