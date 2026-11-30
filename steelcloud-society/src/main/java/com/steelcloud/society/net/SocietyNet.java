package com.steelcloud.society.net;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import io.netty.buffer.Unpooled;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

/** 社会模块的客户端同步通道。 */
public final class SocietyNet {
    /** 单个玩家的方块高亮开关（布尔）。 */
    public static final Identifier DEBUG_HIGHLIGHT = new Identifier("steelcloud-society", "debug_highlight");

    private SocietyNet() {}

    public static void sendHighlight(ServerPlayerEntity player, boolean on) {
        if (player == null) {
            return;
        }
        PacketByteBuf buf = new PacketByteBuf(Unpooled.buffer());
        buf.writeBoolean(on);
        // 客户端没装本模块时发送会失败，调试信息不值得让命令报错
        if (ServerPlayNetworking.canSend(player, DEBUG_HIGHLIGHT)) {
            ServerPlayNetworking.send(player, DEBUG_HIGHLIGHT, buf);
        }
    }
}
