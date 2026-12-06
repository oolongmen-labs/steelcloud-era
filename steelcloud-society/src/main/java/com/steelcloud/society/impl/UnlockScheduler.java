package com.steelcloud.society.impl;

import com.steelcloud.core.api.SteelCloudServices;
import com.steelcloud.core.api.economy.PriceTableService;
import com.steelcloud.core.api.market.ItemKnowledgeService;
import com.steelcloud.core.api.market.SalePolicyService;
import com.steelcloud.society.SocietyConfig;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.recipe.Ingredient;
import net.minecraft.recipe.Recipe;
import net.minecraft.recipe.RecipeType;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 定时解锁：每隔一段游戏时间随机放出一个「对进度影响不大」的物品。
 *
 * <p>判定口径（刻意简单，便于服主理解）：
 * <ol>
 *   <li>在白名单里、物价表有价、且当前还不算「已知」；</li>
 *   <li>它的某个合成配方里至少有一种原材料已经获取过（{@link ItemKnowledgeService#isKnown}），
 *       所以只会沿着玩家现有材料链往外扩一层，不会凭空放出终局物品；</li>
 *   <li>没有合成配方的物品不参与抽签。</li>
 * </ol>
 *
 * <p>作为「政府直营」的补充：玩家不必自己撞见，也能慢慢把货架铺开。
 * 周期由 {@code unlock.interval_ticks} 控制，{@code unlock.enabled=false} 可整体关掉。
 */
public final class UnlockScheduler {
    private static long nextTick = -1L;

    private UnlockScheduler() {}

    /** 管理员改周期后调用：从下一个 tick 重新计时。 */
    public static void resetTimer() {
        nextTick = -1L;
    }

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(UnlockScheduler::tick);
    }

    private static void tick(MinecraftServer server) {
        SocietyConfig config = SocietyConfig.get();
        if (!config.unlockEnabled) {
            return;
        }
        long now = server.getOverworld().getTime();
        if (nextTick < 0L) {
            nextTick = now + config.unlockIntervalTicks;
            return;
        }
        if (now < nextTick) {
            return;
        }
        nextTick = now + config.unlockIntervalTicks;
        unlockOne(server);
    }

    /** 当前所有符合条件的候选（白名单 + 有价 + 未解锁 + 配方里已有已知材料）。 */
    public static List<Item> candidates(MinecraftServer server) {
        ItemKnowledgeService knowledge = SteelCloudServices.get(ItemKnowledgeService.class);
        SalePolicyService policy = SteelCloudServices.get(SalePolicyService.class);
        PriceTableService priceTable = SteelCloudServices.find(PriceTableService.class).orElse(null);
        List<Item> candidates = new ArrayList<>();
        if (priceTable == null) {
            return candidates;
        }
        for (Item item : Registries.ITEM) {
            ItemStack stack = new ItemStack(item);
            if (stack.isEmpty() || knowledge.isKnown(item)) {
                continue;
            }
            if (!policy.isSellable(stack) || !priceTable.isTradeable(stack)) {
                continue;
            }
            if (hasKnownIngredient(server, item, knowledge)) {
                candidates.add(item);
            }
        }
        return candidates;
    }

    /** 抽一个候选并标记为已知；没有候选就跳过这一轮。 */
    public static Item unlockOne(MinecraftServer server) {
        ItemKnowledgeService knowledge = SteelCloudServices.get(ItemKnowledgeService.class);
        List<Item> candidates = candidates(server);
        if (candidates.isEmpty()) {
            return null;
        }
        Random random = new Random(server.getOverworld().getRandom().nextLong());
        Item picked = candidates.get(random.nextInt(candidates.size()));
        knowledge.markKnown(picked);
        com.steelcloud.society.SteelCloudSociety.logInfo("定时解锁："
                + Registries.ITEM.getId(picked) + "（候选 " + candidates.size() + " 项）");
        return picked;
    }

    /** 该物品的任意一个配方里，是否已有至少一种原材料被获取过。 */
    private static boolean hasKnownIngredient(MinecraftServer server, Item item,
                                              ItemKnowledgeService knowledge) {
        for (Recipe<?> recipe : server.getRecipeManager().listAllOfType(RecipeType.CRAFTING)) {
            if (!recipe.getOutput(server.getRegistryManager()).isOf(item)) {
                continue;
            }
            for (Ingredient ingredient : recipe.getIngredients()) {
                for (ItemStack stack : ingredient.getMatchingStacks()) {
                    if (!stack.isEmpty() && knowledge.isKnown(stack.getItem())) {
                        return true;
                    }
                }
            }
        }
        return false;
    }
}
