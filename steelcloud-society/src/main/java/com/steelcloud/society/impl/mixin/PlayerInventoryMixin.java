package com.steelcloud.society.impl.mixin;

import com.steelcloud.society.impl.KnowledgeSampler;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 玩家背包写入的统一收口。
 *
 * <p>背包内容发生变化只可能经过这几个方法：插入（拾取 / 容器转移 / 合成产出 / {@code /give}）、
 * 直接赋值（GUI 格子、{@code /item replace}）、取出（卖出 / 丢弃）、清空（{@code /clear}）。
 * 每次只把一个 UUID 塞进脏集合，真正的扫描合并在 tick 末尾，开销可以忽略。
 */
@Mixin(PlayerInventory.class)
public abstract class PlayerInventoryMixin {
    @Shadow @Final public PlayerEntity player;

    @Inject(method = "insertStack(Lnet/minecraft/item/ItemStack;)Z", at = @At("TAIL"))
    private void steelcloud$afterInsert(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        mark();
    }

    @Inject(method = "setStack(ILnet/minecraft/item/ItemStack;)V", at = @At("TAIL"))
    private void steelcloud$afterSet(int slot, ItemStack stack, CallbackInfo ci) {
        mark();
    }

    @Inject(method = "removeStack(II)Lnet/minecraft/item/ItemStack;", at = @At("TAIL"))
    private void steelcloud$afterRemove(int slot, int amount, CallbackInfoReturnable<ItemStack> cir) {
        mark();
    }

    @Inject(method = "clear()V", at = @At("TAIL"))
    private void steelcloud$afterClear(CallbackInfo ci) {
        mark();
    }

    private void mark() {
        if (player instanceof ServerPlayerEntity server) {
            KnowledgeSampler.markDirty(server);
        }
    }
}
