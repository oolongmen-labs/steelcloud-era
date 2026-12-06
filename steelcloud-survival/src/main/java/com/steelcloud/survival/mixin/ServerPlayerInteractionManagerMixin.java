package com.steelcloud.survival.mixin;

import com.steelcloud.survival.enchant.RadianceHandler;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.network.ServerPlayerInteractionManager;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 光辉：方块交互全部走完仍然是 PASS（说明没有任何原版/模组操作接手）时，才放置光源。
 *
 * <p>放在 RETURN 而不是 HEAD，是为了让方块交互、其它模组的右键逻辑优先执行；
 * 它们只要返回 SUCCESS/CONSUME 就不会走到这里。
 */
@Mixin(ServerPlayerInteractionManager.class)
public abstract class ServerPlayerInteractionManagerMixin {
    @Inject(method = "interactBlock", at = @At("RETURN"))
    private void steelcloud$radianceLight(ServerPlayerEntity player, World world, ItemStack stack,
                                          Hand hand, BlockHitResult hit,
                                          CallbackInfoReturnable<ActionResult> cir) {
        if (cir.getReturnValue() != ActionResult.PASS) {
            return;
        }
        if (RadianceHandler.tryPlaceLight(player, world, stack, hand, hit)) {
            cir.setReturnValue(ActionResult.SUCCESS);
        }
    }
}
