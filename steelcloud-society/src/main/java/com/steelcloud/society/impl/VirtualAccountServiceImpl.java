package com.steelcloud.society.impl;

import com.steelcloud.core.api.SteelCloudServices;
import com.steelcloud.core.api.currency.PaymentService;
import com.steelcloud.core.api.society.VirtualAccountService;
import com.steelcloud.society.SocietyIds;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

import java.util.Optional;
import java.util.UUID;

/** 虚拟账户：付款走 payToVoid 并记账，结算时进归属者账户。 */
public class VirtualAccountServiceImpl implements VirtualAccountService {
    @Override
    public UUID create(UUID owner) {
        UUID id = UUID.randomUUID();
        NbtCompound c = SocietyRuntime.ledger().virtualAccounts().getCompound(id.toString());
        c.putUuid("Owner", owner);
        c.putLong("Balance", 0L);
        SocietyRuntime.ledger().virtualAccounts().put(id.toString(), c);
        SocietyRuntime.ledger().accountsDirty();
        return id;
    }

    @Override
    public Optional<UUID> ownerOf(UUID accountId) {
        NbtCompound all = SocietyRuntime.ledger().virtualAccounts();
        if (!all.contains(accountId.toString())) {
            return Optional.empty();
        }
        return Optional.of(all.getCompound(accountId.toString()).getUuid("Owner"));
    }

    @Override
    public boolean pay(ServerPlayerEntity payer, UUID accountId, Identifier currencyId, long amount) {
        NbtCompound all = SocietyRuntime.ledger().virtualAccounts();
        if (!all.contains(accountId.toString()) || amount <= 0) {
            return false;
        }
        var result = SteelCloudServices.get(PaymentService.class)
                .payToVoid(payer, currencyId, amount, "virtual-account:" + accountId);
        if (!(result instanceof com.steelcloud.core.api.currency.PaymentResult.Success)) {
            return false;
        }
        NbtCompound c = all.getCompound(accountId.toString());
        c.putLong("Balance", c.getLong("Balance") + amount);
        SocietyRuntime.ledger().accountsDirty();
        return true;
    }

    @Override
    public long balance(UUID accountId) {
        NbtCompound all = SocietyRuntime.ledger().virtualAccounts();
        return all.contains(accountId.toString()) ? all.getCompound(accountId.toString()).getLong("Balance") : 0L;
    }

    @Override
    public long settle(UUID accountId) {
        NbtCompound all = SocietyRuntime.ledger().virtualAccounts();
        if (!all.contains(accountId.toString())) {
            return 0L;
        }
        NbtCompound c = all.getCompound(accountId.toString());
        long amount = c.getLong("Balance");
        UUID owner = c.getUuid("Owner");

        var economy = SteelCloudServices.find(com.steelcloud.core.api.economy.EconomyService.class);
        if (economy.isEmpty()) {
            // 没有经济服务时宁可留着这笔钱也不要删号：删了钱就彻底消失了
            com.steelcloud.society.SteelCloudSociety.logWarn(
                    "EconomyService 未注册，虚拟账户 " + accountId + " 的 " + amount
                            + " 暂不能入账，账户保留待后续结算");
            return 0L;
        }
        if (amount > 0) {
            economy.get().deposit(owner, amount, "virtual-account-settle");
        }
        all.remove(accountId.toString());
        SocietyRuntime.ledger().accountsDirty();
        return amount;
    }

    @Override
    public void discard(UUID accountId) {
        SocietyRuntime.ledger().virtualAccounts().remove(accountId.toString());
        SocietyRuntime.ledger().accountsDirty();
    }

    public static UUID government() {
        return SocietyIds.GOVERNMENT;
    }
}
