package com.steelcloud.survival.enchant;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.block.LightBlock;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.GameMode;

/**
 * 光辉附魔的行为：
 * <ul>
 *   <li>手持时持续夜视（离开手后自然消退）；</li>
 *   <li>对空气右键放一个亮度 15 的光源方块，消耗 1 点耐久；</li>
 *   <li>击杀发光鱿鱼回 6 点耐久，击杀烈焰人回 24 点。</li>
 * </ul>
 *
 * <p>放置光源只在「这次右键确实什么都没发生」（交互结果是 PASS）时执行，
 * 所以瓶盖、箱子、按钮等原版或其它模组操作优先，不会被附魔抢掉。
 */
public final class RadianceHandler {
    private static final int NIGHT_VISION_TICKS = 300;
    /** 剩余不到这么多 tick 时续一次，避免每 tick 都刷效果包。 */
    private static final int REFRESH_THRESHOLD = 200;

    private RadianceHandler() {}

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
                if (!holdsRadiance(player)) {
                    continue;
                }
                StatusEffectInstance current = player.getStatusEffect(StatusEffects.NIGHT_VISION);
                if (current == null || current.getDuration() < REFRESH_THRESHOLD) {
                    player.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION,
                            NIGHT_VISION_TICKS, 0, true, false, false));
                }
            }
        });

        ServerLivingEntityEvents.AFTER_DEATH.register(RadianceHandler::onDeath);
    }

    public static boolean hasRadiance(ItemStack stack) {
        return !stack.isEmpty() && EnchantmentHelper.getLevel(SteelCloudEnchantments.RADIANCE, stack) > 0;
    }

    private static boolean holdsRadiance(ServerPlayerEntity player) {
        return hasRadiance(player.getMainHandStack()) || hasRadiance(player.getOffHandStack());
    }

    /**
     * 尝试放置光源。只在服务端、交互结果为空（PASS）时调用。
     *
     * @return 是否放置成功
     */
    public static boolean tryPlaceLight(ServerPlayerEntity player, World world, ItemStack stack,
                                        Hand hand, BlockHitResult hit) {
        if (!(world instanceof ServerWorld serverWorld) || player.isSpectator()) {
            return false;
        }
        if (!hasRadiance(stack)) {
            return false;
        }
        BlockPos target = hit.getBlockPos().offset(hit.getSide());
        if (!serverWorld.getBlockState(target).isReplaceable()) {
            return false;
        }
        if (!serverWorld.canPlayerModifyAt(player, hit.getBlockPos())) {
            return false;
        }
        serverWorld.setBlockState(target, Blocks.LIGHT.getDefaultState().with(LightBlock.LEVEL_15, 15),
                Block.NOTIFY_ALL);
        if (player.interactionManager.getGameMode() != GameMode.CREATIVE) {
            stack.damage(1, player, entity -> entity.sendToolBreakStatus(hand));
        }
        return true;
    }

    private static void onDeath(LivingEntity entity, net.minecraft.entity.damage.DamageSource source) {
        if (!(source.getAttacker() instanceof ServerPlayerEntity player)) {
            return;
        }
        ItemStack stack = player.getMainHandStack();
        if (!hasRadiance(stack)) {
            return;
        }
        int repair = 0;
        if (entity.getType() == EntityType.GLOW_SQUID) {
            repair = 6;
        } else if (entity.getType() == EntityType.BLAZE) {
            repair = 24;
        }
        if (repair <= 0 || stack.getDamage() <= 0) {
            return;
        }
        stack.setDamage(Math.max(0, stack.getDamage() - repair));
    }
}
