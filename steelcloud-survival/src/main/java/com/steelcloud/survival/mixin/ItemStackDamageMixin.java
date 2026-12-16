package com.steelcloud.survival.mixin;

import com.steelcloud.survival.enchant.EverlastingState;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.random.Random;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 「永存」：这一下本来会把耐久打光时拦下来，把耐久钉在 1 点并锁定。
 *
 * <p>挂在 {@code ItemStack#damage(int, Random, ServerPlayerEntity)} 的返回处：原版返回 true
 * 表示"已损坏、调用方该把它删掉"，这里改成 false 并把耐久钉住，物品就不会被销毁。
 */
@Mixin(ItemStack.class)
public abstract class ItemStackDamageMixin {

    @Inject(method = "damage(ILnet/minecraft/util/math/random/Random;Lnet/minecraft/server/network/ServerPlayerEntity;)Z",
            at = @At("RETURN"), cancellable = true)
    private void steelcloud$everlastingStopBreak(int amount, Random random, ServerPlayerEntity player,
                                                 CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ()) {
            return;
        }
        ItemStack self = (ItemStack) (Object) this;
        if (EverlastingState.has(self)) {
            EverlastingState.trigger(self);
            cir.setReturnValue(false);
        }
    }
}