package com.steelcloud.society.entity;

import com.steelcloud.society.SocietyIds;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.util.Identifier;

/** 售货员实体类型注册。 */
public final class SalespersonRegistry {
    private SalespersonRegistry() {}

    public static final Identifier ID = new Identifier(SocietyIds.MOD_ID, "salesperson");
    public static EntityType<SalespersonEntity> TYPE;

    public static void register() {
        TYPE = Registry.register(Registries.ENTITY_TYPE, ID,
                EntityType.Builder.create(SalespersonEntity::new, SpawnGroup.MISC)
                        .setDimensions(0.6f, 1.8f)
                        .maxTrackingRange(64)
                        .build(ID.toString()));

        FabricDefaultAttributeRegistry.register(TYPE, MobEntity.createMobAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 1000.0)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.35)
                .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 32.0));
    }
}
