package com.steelcloud.society.client;

import com.steelcloud.society.net.SocietyNet;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** 客户端收包：企业列表、操作结果、打开执照面板。 */
public final class SocietyClientNet {
    private static final List<SocietyNet.CompanyEntry> LAST_LIST = new ArrayList<>();

    private SocietyClientNet() {}

    public static List<SocietyNet.CompanyEntry> lastList() {
        return LAST_LIST;
    }

    /** C2S：创建企业。 */
    public static void requestCreate(String name, long capital) {
        PacketByteBuf buf = new PacketByteBuf(Unpooled.buffer());
        buf.writeString(name, 64);
        buf.writeLong(capital);
        ClientPlayNetworking.send(SocietyNet.COMPANY_CREATE, buf);
    }

    /** C2S：请求企业列表（打开领取执照界面时调用）。 */
    public static void requestList() {
        ClientPlayNetworking.send(SocietyNet.COMPANY_LIST_REQ, new PacketByteBuf(Unpooled.buffer()));
    }

    /** C2S：领一张某企业的营业执照。 */
    public static void requestLicense(UUID companyId) {
        PacketByteBuf buf = new PacketByteBuf(Unpooled.buffer());
        buf.writeUuid(companyId);
        ClientPlayNetworking.send(SocietyNet.LICENSE_REQUEST, buf);
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(SocietyNet.COMPANY_LIST,
                (client, handler, buf, responseSender) -> {
                    int n = buf.readVarInt();
                    List<SocietyNet.CompanyEntry> entries = new ArrayList<>(n);
                    for (int i = 0; i < n; i++) {
                        UUID id = buf.readUuid();
                        String name = buf.readString(64);
                        long assets = buf.readLong();
                        boolean operable = buf.readBoolean();
                        entries.add(new SocietyNet.CompanyEntry(id, name, assets, operable));
                    }
                    client.execute(() -> {
                        LAST_LIST.clear();
                        LAST_LIST.addAll(entries);
                        if (client.currentScreen instanceof LicenseListScreen screen) {
                            screen.accept(entries);
                        }
                    });
                });

        ClientPlayNetworking.registerGlobalReceiver(SocietyNet.COMPANY_RESULT,
                (client, handler, buf, responseSender) -> {
                    boolean ok = buf.readBoolean();
                    String json = buf.readString(4096);
                    Text message = Text.Serializer.fromJson(json);
                    client.execute(() -> {
                        if (client.player != null && message != null) {
                            client.player.sendMessage(
                                    Text.literal(ok ? "§a" : "§c").append(message), false);
                        }
                    });
                });

        ClientPlayNetworking.registerGlobalReceiver(SocietyNet.OPEN_LICENSE,
                (client, handler, buf, responseSender) -> {
                    UUID id = buf.readUuid();
                    String name = buf.readString(64);
                    long assets = buf.readLong();
                    boolean operable = buf.readBoolean();
                    client.execute(() -> MinecraftClient.getInstance().setScreen(
                            new LicensePanelScreen(id, name, assets, operable, null)));
                });

        // 断线清缓存，避免换服后看到上一个服的企业列表
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> LAST_LIST.clear());
    }
}
