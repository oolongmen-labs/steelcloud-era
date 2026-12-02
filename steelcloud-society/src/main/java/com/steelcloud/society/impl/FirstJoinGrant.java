package com.steelcloud.society.impl;

import com.steelcloud.core.api.SteelCloudServices;
import com.steelcloud.core.api.currency.CurrencyService;
import com.steelcloud.core.api.currency.CurrencySpec;
import com.steelcloud.core.impl.content.currency.SteelWalletItem;
import com.steelcloud.society.SocietyConfig;
import com.steelcloud.society.SocietyIds;
import com.steelcloud.society.SteelCloudSociety;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/** 首次进入发放启动资金：1 个钱包 + 50 张 100 面额彩虹币，幂等。 */
public final class FirstJoinGrant {
    private static final String GRANTED = "Granted";
    private static final Identifier WALLET_ID = new Identifier("steelcloud", "wallet");

    private FirstJoinGrant() {}

    public static void register() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
                grant(handler.getPlayer()));
    }

    private static void grant(ServerPlayerEntity player) {
        SocietyConfig cfg = SocietyConfig.get();
        if (!cfg.grantOnFirstJoin) {
            return;
        }
        NbtCompound ledgerRoot = SocietyRuntime.ledger().root();
        if (!ledgerRoot.contains(GRANTED)) {
            ledgerRoot.put(GRANTED, new NbtCompound());
        }
        NbtCompound granted = ledgerRoot.getCompound(GRANTED);
        String key = player.getUuidAsString();
        if (granted.getBoolean(key)) {
            return;
        }

        CurrencySpec spec = SteelCloudServices.get(CurrencyService.class)
                .getCurrency(SocietyIds.CURRENCY).orElse(null);
        if (spec == null) {
            SteelCloudSociety.logWarn("彩虹币未注册，跳过启动资金发放");
            return;
        }
        Item noteItem = Registries.ITEM.get(new Identifier("caihongcity", "chb"));
        if (noteItem == net.minecraft.item.Items.AIR) {
            return;
        }

        ItemStack wallet = findWallet(player);
        boolean isNew = wallet.isEmpty();
        if (isNew) {
            wallet = new ItemStack(Registries.ITEM.get(WALLET_ID));
        }
        SteelWalletItem.deposit(wallet, spec.createStack(cfg.grantNoteValue, cfg.grantNoteCount),
                SteelCloudServices.get(CurrencyService.class));

        if (isNew) {
            if (!player.getInventory().insertStack(wallet)) {
                player.getServerWorld().spawnEntity(new ItemEntity(player.getServerWorld(),
                        player.getX(), player.getY(), player.getZ(), wallet));
            }
        }

        granted.putBoolean(key, true);
        SocietyRuntime.ledger().metaDirty();
        player.sendMessage(Text.translatable("message.steelcloud-society.grant",
                (long) cfg.grantNoteValue * cfg.grantNoteCount), false);
    }

    private static ItemStack findWallet(ServerPlayerEntity player) {
        for (int i = 0; i < player.getInventory().size(); i++) {
            ItemStack stack = player.getInventory().getStack(i);
            if (!stack.isEmpty() && Registries.ITEM.getId(stack.getItem()).equals(WALLET_ID)) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }
}
