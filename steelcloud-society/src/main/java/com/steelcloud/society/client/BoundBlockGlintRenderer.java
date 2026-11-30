package com.steelcloud.society.client;

import com.steelcloud.society.entity.SalespersonEntity;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import org.joml.Matrix4f;

import java.util.List;

/**
 * 调试：把售货员绑定的工作方块与柜台在当前玩家视角里罩一层附魔光泽。
 *
 * <p>贴图直接用原版的 {@code enchanted_item_glint.png}，走原版 {@code getEntityTranslucent}
 * 图层（LEQUAL 深度 + 半透明混合），所以方块被墙挡住时也会被遮挡，不会穿墙。UV 按时间平移，
 * 看起来就是附魔的流动光带；外圈再补一圈淡紫色描边，保证即使方块模型不是满格（桶、工作台这类
 * 内缩模型）也一眼能看到是哪一个方块。
 */
public final class BoundBlockGlintRenderer {
    private static final Identifier GLINT_TEXTURE = new Identifier("textures/misc/enchanted_item_glint.png");
    private static final float INFLATE = 0.004f;
    private static final float SCAN_RADIUS = 64.0f;

    private BoundBlockGlintRenderer() {}

    public static void register() {
        WorldRenderEvents.AFTER_TRANSLUCENT.register(BoundBlockGlintRenderer::render);
    }

    private static void render(WorldRenderContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!DebugHighlight.enabled() || client.world == null || client.player == null) {
            return;
        }
        if (context.consumers() == null || context.matrixStack() == null) {
            return;
        }
        Box range = client.player.getBoundingBox().expand(SCAN_RADIUS);
        List<SalespersonEntity> clerks = client.world.getEntitiesByClass(SalespersonEntity.class, range, e -> true);
        if (clerks.isEmpty()) {
            return;
        }
        MatrixStack matrices = context.matrixStack();
        VertexConsumerProvider.Immediate consumers = (VertexConsumerProvider.Immediate) context.consumers();
        VertexConsumer glint = consumers.getBuffer(RenderLayer.getEntityTranslucent(GLINT_TEXTURE));
        VertexConsumer lines = consumers.getBuffer(RenderLayer.getLines());
        // 缓慢平移的 UV：就是附魔光带在方块表面流动
        float scroll = (System.currentTimeMillis() % 6000L) / 6000.0f * 2.0f;

        for (SalespersonEntity clerk : clerks) {
            box(matrices, glint, clerk.workstation(), scroll);
            box(matrices, glint, clerk.counter(), scroll);
            outline(matrices, lines, clerk.workstation());
            outline(matrices, lines, clerk.counter());
        }
        consumers.draw();
    }

    private static void outline(MatrixStack matrices, VertexConsumer lines, BlockPos pos) {
        if (pos == null || pos.equals(BlockPos.ORIGIN)) {
            return;
        }
        Box box = new Box(pos).expand(INFLATE * 2);
        WorldRenderer.drawBox(matrices, lines, box, 0.85f, 0.55f, 1.0f, 0.9f);
    }

    private static void box(MatrixStack matrices, VertexConsumer vc, BlockPos pos, float scroll) {
        if (pos == null || pos.equals(BlockPos.ORIGIN)) {
            return;
        }
        Matrix4f m = matrices.peek().getPositionMatrix();
        float x0 = pos.getX() - INFLATE;
        float y0 = pos.getY() - INFLATE;
        float z0 = pos.getZ() - INFLATE;
        float x1 = pos.getX() + 1 + INFLATE;
        float y1 = pos.getY() + 1 + INFLATE;
        float z1 = pos.getZ() + 1 + INFLATE;
        float u0 = scroll;
        float u1 = scroll + 1.0f;
        float v0 = scroll * 0.5f;
        float v1 = v0 + 1.0f;

        // 每个面正反各发一遍：图层的剔除开不开都不影响可见性（调试用，多这点面数无所谓）
        quad(m, vc, x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0, 0f, 0f, -1f, u0, v0, u1, v1);
        quad(m, vc, x1, y0, z1, x0, y0, z1, x0, y1, z1, x1, y1, z1, 0f, 0f, 1f, u0, v0, u1, v1);
        quad(m, vc, x0, y0, z1, x0, y0, z0, x0, y1, z0, x0, y1, z1, -1f, 0f, 0f, u0, v0, u1, v1);
        quad(m, vc, x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0, 1f, 0f, 0f, u0, v0, u1, v1);
        quad(m, vc, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1, 0f, 1f, 0f, u0, v0, u1, v1);
        quad(m, vc, x0, y0, z1, x1, y0, z1, x1, y0, z0, x0, y0, z0, 0f, -1f, 0f, u0, v0, u1, v1);
    }

    @SuppressWarnings("checkstyle:ParameterNumber")
    private static void quad(Matrix4f m, VertexConsumer vc,
                             float ax, float ay, float az, float bx, float by, float bz,
                             float cx, float cy, float cz, float dx, float dy, float dz,
                             float nx, float ny, float nz,
                             float u0, float v0, float u1, float v1) {
        emit(m, vc, ax, ay, az, u0, v0, nx, ny, nz);
        emit(m, vc, bx, by, bz, u1, v0, nx, ny, nz);
        emit(m, vc, cx, cy, cz, u1, v1, nx, ny, nz);
        emit(m, vc, dx, dy, dz, u0, v1, nx, ny, nz);
        // 反向再来一遍（剔除掉的话由这一遍补上）
        emit(m, vc, dx, dy, dz, u0, v1, -nx, -ny, -nz);
        emit(m, vc, cx, cy, cz, u1, v1, -nx, -ny, -nz);
        emit(m, vc, bx, by, bz, u1, v0, -nx, -ny, -nz);
        emit(m, vc, ax, ay, az, u0, v0, -nx, -ny, -nz);
    }

    private static void emit(Matrix4f m, VertexConsumer vc, float x, float y, float z,
                             float u, float v, float nx, float ny, float nz) {
        vc.vertex(m, x, y, z)
                .color(0.85f, 0.6f, 1.0f, 0.55f)
                .texture(u, v)
                .overlay(OverlayTexture.DEFAULT_UV)
                .light(LightmapTextureManager.MAX_LIGHT_COORDINATE)
                .normal(nx, ny, nz)
                .next();
    }
}
