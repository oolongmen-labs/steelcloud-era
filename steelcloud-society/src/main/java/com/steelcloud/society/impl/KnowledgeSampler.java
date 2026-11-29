package com.steelcloud.society.impl;

import com.steelcloud.core.api.SteelCloudServices;
import com.steelcloud.society.SocietyConfig;
import com.steelcloud.core.api.market.ItemKnowledgeService;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.recipe.Recipe;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;

/** 探索进度采样：每 5 秒扫在线玩家背包，进入时扫一次配方书。 */
public final class KnowledgeSampler {
    private static int counter;

    private KnowledgeSampler() {}

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(KnowledgeSampler::onTick);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> scanRecipes(handler.getPlayer()));
    }

    private static void onTick(MinecraftServer server) {
        if (++counter % SocietyConfig.get().knowledgeSamplePeriod != 0) {
            return;
        }
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            scanInventory(player);
        }
    }

    private static void scanInventory(ServerPlayerEntity player) {
        ItemKnowledgeService knowledge = SteelCloudServices.get(ItemKnowledgeService.class);
        for (int i = 0; i < player.getInventory().size(); i++) {
            ItemStack stack = player.getInventory().getStack(i);
            if (!stack.isEmpty()) {
                knowledge.markKnown(stack.getItem());
            }
        }
    }

    private static void scanRecipes(ServerPlayerEntity player) {
        ItemKnowledgeService knowledge = SteelCloudServices.get(ItemKnowledgeService.class);
        scanInventory(player);
        for (Recipe<?> recipe : player.getServer().getRecipeManager().values()) {
            if (player.getRecipeBook().contains(recipe)) {
                ItemStack output = recipe.getOutput(player.getServer().getRegistryManager());
                if (!output.isEmpty()) {
                    knowledge.markKnown(output.getItem());
                }
            }
        }
    }
}
