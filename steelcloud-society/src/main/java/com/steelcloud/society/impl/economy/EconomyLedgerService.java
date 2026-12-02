package com.steelcloud.society.impl.economy;

import com.steelcloud.core.api.economy.DailyLimit;
import com.steelcloud.core.api.economy.EconomyService;
import com.steelcloud.core.api.economy.NoSuchAccountException;
import com.steelcloud.core.api.economy.TransferResult;
import com.steelcloud.society.SocietyConfig;
import com.steelcloud.society.SocietyIds;
import com.steelcloud.society.impl.SocietyLedger;
import com.steelcloud.society.impl.SocietyRuntime;
import net.minecraft.nbt.NbtCompound;

import java.util.UUID;

/**
 * 账面经济：账户余额落在社会模块统一存档的 {@code Accounts} 下，UUID 主键。
 *
 * <p>这是 {@link EconomyService} 的默认实现。钢云纪元此前只有接口没有实现，
 * 政府营业额、虚拟账户结算都取不到服务——本类把它补上：
 * <ul>
 *   <li>{@code deposit} 遇到陌生 UUID 会建号（政府、公司、玩家一视同仁），
 *       这样“政府初始 1000”“公司起始资金”都能直接落在账面上；</li>
 *   <li>{@code getBalance / withdraw / transfer} 对陌生 UUID 抛 {@link NoSuchAccountException}，
 *       避免把“不存在”当成“余额 0”悄悄吞掉。</li>
 * </ul>
 *
 * <p>转账税固定 5%（向下取整），税金进入政府账户（{@link SocietyIds#GOVERNMENT}）。
 * 每日限额默认为 0 表示不限，可在配置里打开。
 */
public final class EconomyLedgerService implements EconomyService {
    private static final String ACCOUNTS = "Accounts";
    private static final String BALANCE = "Balance";
    private static final String PURCHASE_USED = "PurchaseUsed";
    private static final String SALE_USED = "SaleUsed";
    private static final String RESET_DAY = "ResetDay";

    private static SocietyLedger ledger() {
        return SocietyRuntime.ledger();
    }

    private static NbtCompound accounts() {
        NbtCompound root = ledger().accountsRoot();
        if (!root.contains(ACCOUNTS)) {
            root.put(ACCOUNTS, new NbtCompound());
        }
        return root.getCompound(ACCOUNTS);
    }

    private static NbtCompound account(UUID id, boolean create) {
        NbtCompound all = accounts();
        String key = id.toString();
        if (!all.contains(key)) {
            if (!create) {
                return null;
            }
            all.put(key, new NbtCompound());
        }
        return all.getCompound(key);
    }

    private static NbtCompound require(UUID id) {
        NbtCompound c = account(id, false);
        if (c == null) {
            throw new NoSuchAccountException(id);
        }
        return c;
    }

    private static void save() {
        ledger().accountsDirty();
    }

    @Override
    public long getBalance(UUID playerId) {
        return require(playerId).getLong(BALANCE);
    }

    @Override
    public void ensureAccount(UUID playerId) {
        if (account(playerId, true) != null) {
            save();
        }
    }

    @Override
    public boolean hasAccount(UUID playerId) {
        return account(playerId, false) != null;
    }

    @Override
    public boolean withdraw(UUID playerId, long amount, String reason) {
        if (amount <= 0) {
            return false;
        }
        NbtCompound c = account(playerId, false);
        if (c == null) {
            throw new NoSuchAccountException(playerId);
        }
        long balance = c.getLong(BALANCE);
        if (balance < amount) {
            return false;
        }
        c.putLong(BALANCE, balance - amount);
        c.putLong(PURCHASE_USED, c.getLong(PURCHASE_USED) + amount);
        save();
        return true;
    }

    @Override
    public boolean deposit(UUID playerId, long amount, String reason) {
        if (amount <= 0) {
            return false;
        }
        NbtCompound c = account(playerId, true);
        c.putLong(BALANCE, c.getLong(BALANCE) + amount);
        c.putLong(SALE_USED, c.getLong(SALE_USED) + amount);
        save();
        return true;
    }

    @Override
    public TransferResult transfer(UUID from, UUID to, long amount) {
        if (amount <= 0) {
            return new TransferResult.Rejected("转账金额必须为正");
        }
        NbtCompound sender = account(from, false);
        if (sender == null) {
            throw new NoSuchAccountException(from);
        }
        long balance = sender.getLong(BALANCE);
        if (balance < amount) {
            return new TransferResult.InsufficientFunds(amount, balance);
        }
        long tax = amount / 20L;
        long received = amount - tax;

        sender.putLong(BALANCE, balance - amount);
        sender.putLong(PURCHASE_USED, sender.getLong(PURCHASE_USED) + amount);

        NbtCompound receiver = account(to, true);
        receiver.putLong(BALANCE, receiver.getLong(BALANCE) + received);
        receiver.putLong(SALE_USED, receiver.getLong(SALE_USED) + received);

        if (tax > 0) {
            NbtCompound government = account(SocietyIds.GOVERNMENT, true);
            government.putLong(BALANCE, government.getLong(BALANCE) + tax);
        }
        save();
        return TransferResult.success(amount, tax, received);
    }

    @Override
    public DailyLimit getDailyLimit(UUID playerId) {
        NbtCompound c = require(playerId);
        SocietyConfig cfg = SocietyConfig.get();
        refreshDay(c);
        long purchaseLimit = cfg.economyDailyPurchaseLimit;
        long saleLimit = cfg.economyDailySaleLimit;
        return new DailyLimit(
                purchaseLimit <= 0 ? Long.MAX_VALUE : purchaseLimit,
                c.getLong(PURCHASE_USED),
                saleLimit <= 0 ? Long.MAX_VALUE : saleLimit,
                c.getLong(SALE_USED));
    }

    @Override
    public boolean resetDailyLimitsIfNeeded() {
        SocietyConfig cfg = SocietyConfig.get();
        long today = currentDay(cfg);
        boolean changed = false;
        NbtCompound all = accounts();
        for (String key : all.getKeys()) {
            NbtCompound c = all.getCompound(key);
            if (c.getLong(RESET_DAY) != today
                    && (c.getLong(PURCHASE_USED) != 0 || c.getLong(SALE_USED) != 0)) {
                c.putLong(PURCHASE_USED, 0);
                c.putLong(SALE_USED, 0);
                c.putLong(RESET_DAY, today);
                changed = true;
            }
        }
        if (changed) {
            save();
        }
        return changed;
    }

    private static void refreshDay(NbtCompound c) {
        long today = currentDay(SocietyConfig.get());
        if (c.getLong(RESET_DAY) != today) {
            c.putLong(PURCHASE_USED, 0);
            c.putLong(SALE_USED, 0);
            c.putLong(RESET_DAY, today);
            save();
        }
    }

    /** 与补货同一套“游戏日”口径：主世界 timeOfDay / day_length。 */
    private static long currentDay(SocietyConfig cfg) {
        long dayLength = Math.max(1L, cfg.dayLengthTicks);
        return Math.floorDiv(SocietyRuntime.server().getOverworld().getTimeOfDay(), dayLength);
    }
}
