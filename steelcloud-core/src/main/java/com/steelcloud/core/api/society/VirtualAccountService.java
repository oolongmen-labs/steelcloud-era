package com.steelcloud.core.api.society;

import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

import java.util.Optional;
import java.util.UUID;

/** 虚拟账户：现场创建、收钱、结算进归属者账户、销毁。 */
public interface VirtualAccountService {
    UUID create(UUID owner);

    Optional<UUID> ownerOf(UUID accountId);

    boolean pay(ServerPlayerEntity payer, UUID accountId, Identifier currencyId, long amount);

    long balance(UUID accountId);

    long settle(UUID accountId);

    void discard(UUID accountId);
}
