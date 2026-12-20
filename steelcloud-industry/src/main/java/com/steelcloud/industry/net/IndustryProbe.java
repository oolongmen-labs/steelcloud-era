package com.steelcloud.industry.net;

import com.steelcloud.industry.content.DiagnosticProvider;
import com.steelcloud.industry.content.IndustryContent;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 检测仪的服务端侧：C2S 请求一个坐标，S2C 回一组文本行。
 *
 * <p>只回 {@link DiagnosticProvider} 的数据；不是装置就回空列表，客户端显示“无数据”。
 * 每个玩家 4 tick 内只处理一次，避免准星抖动时刷包。
 */
public final class IndustryProbe {
    public static final Identifier REQUEST = IndustryContent.id("probe_request");
    public static final Identifier RESULT = IndustryContent.id("probe_result");
    private static final int MIN_INTERVAL_TICKS = 4;

    private static final Map<UUID, Long> LAST_PROBE = new HashMap<>();

    private IndustryProbe() {}

    public static void registerServer() {
        ServerPlayNetworking.registerGlobalReceiver(REQUEST, (server, player, handler, buf, sender) -> {
            BlockPos pos = buf.readBlockPos();
            server.execute(() -> {
                long now = player.getServerWorld().getTime();
                Long last = LAST_PROBE.get(player.getUuid());
                if (last != null && now - last < MIN_INTERVAL_TICKS) {
                    return;
                }
                LAST_PROBE.put(player.getUuid(), now);
                send(player, pos);
            });
        });
    }

    public static List<Text> collect(World world, BlockPos pos) {
        BlockEntity entity = world.getBlockEntity(pos);
        if (entity instanceof DiagnosticProvider provider) {
            List<Text> lines = provider.diagnosticLines();
            return lines == null ? List.of() : lines;
        }
        // 带 BE 的装置走上面的接口；水管、传动轴中段、炼药锅、原版熔炉这些没有 BE，
        // 由 ProbeSupport 现场生成读数（问题⑧：以前这些一律显示「无数据」）。
        List<Text> fallback = com.steelcloud.industry.content.ProbeSupport.describe(world, pos, world.getBlockState(pos));
        return fallback == null ? List.of() : fallback;
    }

    public static void send(ServerPlayerEntity player, BlockPos pos) {
        List<Text> lines = new ArrayList<>(collect(player.getWorld(), pos));
        PacketByteBuf out = new PacketByteBuf(io.netty.buffer.Unpooled.buffer());
        out.writeBlockPos(pos);
        out.writeVarInt(lines.size());
        for (Text line : lines) {
            out.writeString(Text.Serializer.toJson(line), 32767);
        }
        ServerPlayNetworking.send(player, RESULT, out);
    }
}
