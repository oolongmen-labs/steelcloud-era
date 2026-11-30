package com.steelcloud.society.client;

import com.steelcloud.society.entity.SalespersonRegistry;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;

/** 社会模块客户端入口。 */
public class SocietyClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        EntityRendererRegistry.register(SalespersonRegistry.TYPE, SalespersonRenderer::new);
        SocietyClientNet.register();
        InventoryButtons.register();
        DebugHighlight.register();
        BoundBlockGlintRenderer.register();
    }
}
