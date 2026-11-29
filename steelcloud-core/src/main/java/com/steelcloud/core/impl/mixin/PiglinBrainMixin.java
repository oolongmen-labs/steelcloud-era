package com.steelcloud.core.impl.mixin;

import com.steelcloud.core.api.trim.TrimMaterials;
import com.steelcloud.core.impl.trim.TrimEffects;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.PiglinBrain;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 金纹饰：≥2 件金纹饰让猪灵把玩家当作穿金装，从而保持中立。
 * 猪灵蛮兵不走这条判定，仍然敌对（与设计一致）。
 */
@Mixin(PiglinBrain.class)
public class PiglinBrainMixin {
    @Inject(method = "wearsGoldArmor", at = @At("RETURN"), cancellable = true)
    private static void steelcloud$goldTrimNeutral(LivingEntity entity, CallbackInfoReturnable<Boolean> cir) {
        if (Boolean.TRUE.equals(cir.getReturnValue())) {
            return;
        }
        if (TrimEffects.hasActiveTrim(entity, TrimMaterials.GOLD)) {
            cir.setReturnValue(true);
        }
    }
}
