package com.steelcloud.survival.mixin;

import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import com.steelcloud.survival.enchant.EverlastingState;
import net.minecraft.block.BlockState;
import net.minecraft.client.item.TooltipContext;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.ItemUsageContext;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.TypedActionResult;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/**
 * 锁定状态下的物品"完全不能用"：属性加成为空（剑变空手、盔甲不加护甲）、挖掘速度按手算、
 * 右键使用与放置失效、拉弓/使用中断。另外耐久条画成灰色、说明里补一行提示。
 *
 * <p>与 BottleCapMod 的同名混合注入行为等价（那边用 Mojang 映射，这里用 Yarn）。
 * 两个模组同时安装时，那边会自行退出，只由这里生效，提示不会重复两行。
 */
@Mixin(ItemStack.class)
public abstract class ItemStackLockMixin {

    @Inject(method = "getAttributeModifiers", at = @At("HEAD"), cancellable = true)
    private void steelcloud$noAttributes(EquipmentSlot slot,
                                         CallbackInfoReturnable<Multimap<EntityAttribute, EntityAttributeModifier>> cir) {
        if (EverlastingState.isLocked((ItemStack) (Object) this)) {
            cir.setReturnValue(ImmutableMultimap.of());
        }
    }

    @Inject(method = "getMiningSpeedMultiplier", at = @At("HEAD"), cancellable = true)
    private void steelcloud$handSpeed(BlockState state, CallbackInfoReturnable<Float> cir) {
        if (EverlastingState.isLocked((ItemStack) (Object) this)) {
            cir.setReturnValue(1.0F);
        }
    }

    @Inject(method = "use", at = @At("HEAD"), cancellable = true)
    private void steelcloud$noUse(World world, PlayerEntity user, Hand hand,
                                  CallbackInfoReturnable<TypedActionResult<ItemStack>> cir) {
        if (EverlastingState.isLocked((ItemStack) (Object) this)) {
            cir.setReturnValue(TypedActionResult.pass((ItemStack) (Object) this));
        }
    }

    @Inject(method = "useOnBlock", at = @At("HEAD"), cancellable = true)
    private void steelcloud$noPlace(ItemUsageContext context, CallbackInfoReturnable<ActionResult> cir) {
        if (EverlastingState.isLocked((ItemStack) (Object) this)) {
            cir.setReturnValue(ActionResult.PASS);
        }
    }

    @Inject(method = "onStoppedUsing", at = @At("HEAD"), cancellable = true)
    private void steelcloud$noRelease(World world, LivingEntity user, int remainingUseTicks, CallbackInfo ci) {
        if (EverlastingState.isLocked((ItemStack) (Object) this)) {
            ci.cancel();
        }
    }

    @Inject(method = "getItemBarColor", at = @At("HEAD"), cancellable = true)
    private void steelcloud$greyBar(CallbackInfoReturnable<Integer> cir) {
        if (EverlastingState.isLocked((ItemStack) (Object) this)) {
            cir.setReturnValue(0x555555);
        }
    }

    @Inject(method = "getTooltip", at = @At("RETURN"))
    private void steelcloud$tooltip(PlayerEntity player, TooltipContext context,
                                    CallbackInfoReturnable<List<Text>> cir) {
        if (EverlastingState.isLocked((ItemStack) (Object) this)) {
            cir.getReturnValue().add(Text.translatable("bottlecapmod.tooltip.everlasting_locked")
                    .formatted(Formatting.GRAY));
        }
    }
}