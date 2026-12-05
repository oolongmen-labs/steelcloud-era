package com.steelcloud.industry.client;

import com.steelcloud.industry.item.DetectorItem;
import com.steelcloud.industry.net.IndustryProbe;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;

import java.util.List;

/**
 * 检测仪 HUD：手持检测仪且准星指向方块时，右上角显示该装置的数据。
 *
 * <p>数据来自服务端（见 {@code IndustryProbe}），客户端只缓存 600 ms；
 * 准星每 5 tick 发一次请求，服务端自己还会限流。
 */
public final class ProbeHud implements HudRenderCallback {
    private static final int PANEL_COLOR = 0xC0101418;
    private static final int TITLE_COLOR = 0xFF9BD3FF;
    private static final int TEXT_COLOR = 0xFFE6EDF5;
    private static final int PAD = 5;
    private static final long STALE_MS = 600L;

    private static BlockPos pos;
    private static List<Text> lines = List.of();
    private static long stamp;
    private static long lastRequestTick = -100;

    public static void accept(BlockPos probed, List<Text> data) {
        pos = probed;
        lines = data;
        stamp = System.currentTimeMillis();
    }

    @Override
    public void onHudRender(DrawContext context, float tickDelta) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.world == null) {
            return;
        }
        if (!isHoldingDetector(client)) {
            return;
        }
        if (!(client.crosshairTarget instanceof BlockHitResult hit)) {
            return;
        }
        BlockPos target = hit.getBlockPos();
        request(client, target);

        boolean fresh = pos != null && pos.equals(target) && System.currentTimeMillis() - stamp < STALE_MS;
        List<Text> shown = fresh ? lines : List.of(Text.translatable("hud.steelcloud-industry.detector.probing")
                .formatted(Formatting.DARK_GRAY));

        Text title = Text.translatable("hud.steelcloud-industry.detector.title");
        Text blockName = client.world.getBlockState(target).getBlock().getName();

        int lineHeight = 10;
        int width = client.textRenderer.getWidth(title);
        width = Math.max(width, client.textRenderer.getWidth(blockName));
        for (Text line : shown) {
            width = Math.max(width, client.textRenderer.getWidth(line));
        }
        int height = lineHeight * (shown.size() + 2);

        int x = client.getWindow().getScaledWidth() - width - PAD * 2 - 6;
        int y = 10;
        context.fill(x - PAD, y - PAD, x + width + PAD, y + height + PAD - 2, PANEL_COLOR);
        context.drawTextWithShadow(client.textRenderer, title, x, y, TITLE_COLOR);
        context.drawTextWithShadow(client.textRenderer, blockName, x, y + lineHeight, TEXT_COLOR);
        int row = y + lineHeight * 2;
        for (Text line : shown) {
            context.drawTextWithShadow(client.textRenderer, line, x, row, TEXT_COLOR);
            row += lineHeight;
        }
    }

    private static boolean isHoldingDetector(MinecraftClient client) {
        return client.player.getMainHandStack().getItem() instanceof DetectorItem
                || client.player.getOffHandStack().getItem() instanceof DetectorItem;
    }

    private static void request(MinecraftClient client, BlockPos target) {
        long now = client.world.getTime();
        if (now - lastRequestTick < 5) {
            return;
        }
        lastRequestTick = now;
        PacketByteBuf buf = new PacketByteBuf(io.netty.buffer.Unpooled.buffer());
        buf.writeBlockPos(target);
        ClientPlayNetworking.send(IndustryProbe.REQUEST, buf);
    }
}
