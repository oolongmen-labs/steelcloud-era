package com.steelcloud.society.client;

import com.steelcloud.society.entity.SalespersonEntity;
import net.minecraft.client.render.entity.BipedEntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.model.EntityModelLayers;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.util.Identifier;

/** 售货员外观：玩家样式，默认 Steve 皮肤。 */
public class SalespersonRenderer
        extends BipedEntityRenderer<SalespersonEntity, PlayerEntityModel<SalespersonEntity>> {
    private static final Identifier TEXTURE = new Identifier("textures/entity/player/wide/steve.png");

    public SalespersonRenderer(EntityRendererFactory.Context ctx) {
        super(ctx, new PlayerEntityModel<>(ctx.getPart(EntityModelLayers.PLAYER), false), 0.5f);
    }

    @Override
    public Identifier getTexture(SalespersonEntity entity) {
        return TEXTURE;
    }
}
