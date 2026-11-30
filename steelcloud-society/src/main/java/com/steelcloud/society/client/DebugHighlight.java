package com.steelcloud.society.client;

import com.steelcloud.society.net.SocietyNet;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

/** 客户端侧的高亮开关状态：由服务端下发的包切换，退出服务器时复位。 */
public final class DebugHighlight {
    private static volatile boolean enabled;

    private DebugHighlight() {}

    public static boolean enabled() {
        return enabled;
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(SocietyNet.DEBUG_HIGHLIGHT,
                (client, handler, buf, responseSender) -> {
                    boolean on = buf.readBoolean();
                    client.execute(() -> enabled = on);
                });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> enabled = false);
    }
}
