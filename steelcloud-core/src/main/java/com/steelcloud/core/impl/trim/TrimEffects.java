package com.steelcloud.core.impl.trim;

import com.steelcloud.core.api.trim.TrimMaterials;
import com.steelcloud.core.api.trim.TrimService;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.world.ServerWorld;

/**
 * 4 种功能纹饰的实际结算：
 * 下界合金 = 火焰/岩浆免疫（火焰抵抗），钻石 = 抗性提升 I，
 * 红石 = 急迫 I + 10% 攻速，金 = 猪灵中立（见 {@code PiglinBrainMixin}）。
 */
public final class TrimEffects {
    private static final UUID REDSTONE_ATTACK_SPEED = UUID.fromString("6d1b4a52-6f3d-4f4a-9d2e-6c7f21a8b3c5");
    private static final int DURATION = 60;

    private TrimEffects() {}

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTicks() % 20 != 0) {
                return;
            }
            for (ServerWorld world : server.getWorlds()) {
                for (PlayerEntity player : world.getPlayers()) {
                    apply(player);
                }
            }
        });
    }

    private static void apply(PlayerEntity player) {
        TrimService service = com.steelcloud.core.api.SteelCloudServices.get(TrimService.class);
        if (service == null) {
            return;
        }
        Set<String> active = service.activeMaterials(player);

        if (active.contains(TrimMaterials.NETHERITE)) {
            player.addStatusEffect(new StatusEffectInstance(StatusEffects.FIRE_RESISTANCE, DURATION, 0, true, false, true));
        }
        if (active.contains(TrimMaterials.DIAMOND)) {
            player.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, DURATION, 0, true, false, true));
        }
        if (active.contains(TrimMaterials.REDSTONE)) {
            player.addStatusEffect(new StatusEffectInstance(StatusEffects.HASTE, DURATION, 0, true, false, true));
        }
        setAttackSpeed(player, active.contains(TrimMaterials.REDSTONE));
    }

    private static void setAttackSpeed(PlayerEntity player, boolean enabled) {
        EntityAttributeInstance attribute = player.getAttributeInstance(EntityAttributes.GENERIC_ATTACK_SPEED);
        if (attribute == null) {
            return;
        }
        boolean present = attribute.getModifier(REDSTONE_ATTACK_SPEED) != null;
        if (enabled && !present) {
            attribute.addPersistentModifier(new EntityAttributeModifier(
                    REDSTONE_ATTACK_SPEED, "steelcloud:trim_redstone_attack_speed", 0.10,
                    EntityAttributeModifier.Operation.MULTIPLY_TOTAL));
        } else if (!enabled && present) {
            attribute.removeModifier(REDSTONE_ATTACK_SPEED);
        }
    }

    /** 供 mixin 调用：该实体是否激活了指定纹饰材料。 */
    public static boolean hasActiveTrim(LivingEntity entity, String materialId) {
        TrimService service = com.steelcloud.core.api.SteelCloudServices.get(TrimService.class);
        return service != null && service.hasActive(entity, materialId);
    }
}
