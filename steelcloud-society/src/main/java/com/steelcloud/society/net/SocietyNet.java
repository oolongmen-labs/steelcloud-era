package com.steelcloud.society.net;

import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

import java.util.List;
import java.util.UUID;

/** 社会模块的客户端同步通道（1.20.1：Identifier 式频道 + PacketByteBuf）。 */
public final class SocietyNet {
    /** S2C：单个玩家的方块高亮开关（布尔）。 */
    public static final Identifier DEBUG_HIGHLIGHT = new Identifier("steelcloud-society", "debug_highlight");

    /** C2S：创建企业（名称 + 起始资金）。 */
    public static final Identifier COMPANY_CREATE = new Identifier("steelcloud-society", "company_create");
    /** C2S：请求自己可操作的企业列表。 */
    public static final Identifier COMPANY_LIST_REQ = new Identifier("steelcloud-society", "company_list_req");
    /** S2C：企业列表。 */
    public static final Identifier COMPANY_LIST = new Identifier("steelcloud-society", "company_list");
    /** C2S：请求给自己发某企业的营业执照。 */
    public static final Identifier LICENSE_REQUEST = new Identifier("steelcloud-society", "license_request");
    /** S2C：操作结果提示（成功/失败 + 文案）。 */
    public static final Identifier COMPANY_RESULT = new Identifier("steelcloud-society", "company_result");
    /** S2C：打开营业执照面板。 */
    public static final Identifier OPEN_LICENSE = new Identifier("steelcloud-society", "open_license");

    private SocietyNet() {}

    /** 企业列表条目：给客户端画列表用，不含任何服务端对象引用。 */
    public record CompanyEntry(UUID id, String name, long assets, boolean operable) {}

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

    /**
     * 发一条操作结果给客户端。文案按 JSON 传，客户端再用玩家自己的语言渲染，
     * 所以中文/英文客户端看到的是同一件事的不同说法，而不是服务端语言。
     */
    public static void sendResult(ServerPlayerEntity player, boolean ok, net.minecraft.text.Text message) {
        if (player == null || !ServerPlayNetworking.canSend(player, COMPANY_RESULT)) {
            return;
        }
        PacketByteBuf buf = new PacketByteBuf(Unpooled.buffer());
        buf.writeBoolean(ok);
        buf.writeString(net.minecraft.text.Text.Serializer.toJson(message), 4096);
        ServerPlayNetworking.send(player, COMPANY_RESULT, buf);
    }

    public static void sendCompanyList(ServerPlayerEntity player, List<CompanyEntry> entries) {
        if (player == null || !ServerPlayNetworking.canSend(player, COMPANY_LIST)) {
            return;
        }
        PacketByteBuf buf = new PacketByteBuf(Unpooled.buffer());
        buf.writeVarInt(entries.size());
        for (CompanyEntry e : entries) {
            buf.writeUuid(e.id());
            buf.writeString(e.name(), 64);
            buf.writeLong(e.assets());
            buf.writeBoolean(e.operable());
        }
        ServerPlayNetworking.send(player, COMPANY_LIST, buf);
    }

    public static void sendOpenLicense(ServerPlayerEntity player, UUID companyId, String name,
                                       long assets, boolean operable) {
        if (player == null || !ServerPlayNetworking.canSend(player, OPEN_LICENSE)) {
            return;
        }
        PacketByteBuf buf = new PacketByteBuf(Unpooled.buffer());
        buf.writeUuid(companyId);
        buf.writeString(name == null ? "" : name, 64);
        buf.writeLong(assets);
        buf.writeBoolean(operable);
        ServerPlayNetworking.send(player, OPEN_LICENSE, buf);
    }
}
