package com.steelcloud.society.impl;

import com.steelcloud.core.api.SteelCloudServices;
import com.steelcloud.core.api.market.ItemKnowledgeService;
import com.steelcloud.core.api.market.ItemOwnershipService;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.recipe.Recipe;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 探索进度采样：只在玩家背包真的发生变化时扫。
 *
 * <p>触发点都收敛到 {@code PlayerInventory} 的写入方法上（{@code com.steelcloud.society.impl.mixin.PlayerInventoryMixin}）：
 * 拾取、容器取放、Shift 转移、合成产物入包、{@code /give} 等都会走到那里，mixin 只把一个 UUID 丢进脏集合。
 * 真正扫描发生在同一 tick 的末尾，一次容器操作触发的几十次写入只算一次扫描；没有变更时第一个
 * {@code isEmpty()} 就返回，完全没有空转。
 *
 * <p>登录与重生不经过背包写入，各自单独扫一次。
 */
public final class KnowledgeSampler {
    private static final Set<UUID> DIRTY = ConcurrentHashMap.newKeySet();

    private KnowledgeSampler() {}

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(KnowledgeSampler::flush);
        // 进服：配方书 + 背包各扫一次（配方书里的产出也算「见过」）
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> scanRecipes(handler.getPlayer()));
        // 重生：背包被重建，重扫一次
        ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> scan(newPlayer));
    }

    /** 背包写入后的记账入口：只记 UUID，不扫。 */
    public static void markDirty(ServerPlayerEntity player) {
        if (player != null) {
            DIRTY.add(player.getUuid());
        }
    }

    private static void flush(MinecraftServer server) {
        if (DIRTY.isEmpty()) {
            return;
        }
        for (UUID id : DIRTY) {
            DIRTY.remove(id);
            ServerPlayerEntity player = server.getPlayerManager().getPlayer(id);
            if (player != null) {
                scan(player);
            }
        }
    }

    /** 扫描单个玩家背包，把没见过的物品记为已知。 */
    public static void scan(ServerPlayerEntity player) {
        ItemKnowledgeService knowledge = SteelCloudServices.get(ItemKnowledgeService.class);
        // 收购门槛单独记：只有背包里真的出现过才算「拥有过」，配方书解锁不算
        ItemOwnershipService ownership = SteelCloudServices.find(ItemOwnershipService.class).orElse(null);
        for (int i = 0; i < player.getInventory().size(); i++) {
            ItemStack stack = player.getInventory().getStack(i);
            if (stack.isEmpty()) {
                continue;
            }
            mark(knowledge, player, stack);
            if (ownership != null && !ownership.wasOwned(stack.getItem())) {
                ownership.markOwned(stack.getItem());
            }
        }
    }

    private static void scanRecipes(ServerPlayerEntity player) {
        scan(player);
        ItemKnowledgeService knowledge = SteelCloudServices.get(ItemKnowledgeService.class);
        for (Recipe<?> recipe : player.getServer().getRecipeManager().values()) {
            if (player.getRecipeBook().contains(recipe)) {
                ItemStack output = recipe.getOutput(player.getServer().getRegistryManager());
                if (!output.isEmpty()) {
                    mark(knowledge, player, output);
                }
            }
        }
    }

    private static void mark(ItemKnowledgeService knowledge, ServerPlayerEntity player, ItemStack stack) {
        if (knowledge.isKnown(stack.getItem())) {
            return;
        }
        knowledge.markKnown(stack.getItem());
        DebugFlags.logSell("已知物品 +{}（玩家 {}，来源：背包出现）",
                Registries.ITEM.getId(stack.getItem()), player.getGameProfile().getName());
    }
}
