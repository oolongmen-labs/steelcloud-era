package com.steelcloud.industry.client;

import com.steelcloud.industry.net.IndustryProbe;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;

import java.util.ArrayList;
import java.util.List;

/** 客户端入口：检测仪 HUD 与探测回包。 */
public class SteelCloudIndustryClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(IndustryProbe.RESULT, (client, handler, buf, sender) -> {
            BlockPos pos = buf.readBlockPos();
            int count = buf.readVarInt();
            List<Text> lines = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                Text line = Text.Serializer.fromJson(buf.readString(32767));
                if (line != null) {
                    lines.add(line);
                }
            }
            client.execute(() -> ProbeHud.accept(pos, lines));
        });
        HudRenderCallback.EVENT.register(new ProbeHud());
    }
}
