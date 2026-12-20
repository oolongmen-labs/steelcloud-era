package com.steelcloud.society.client;

import com.steelcloud.society.impl.mixin.ScreenAccessor;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.CreativeInventoryScreen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

/**
 * 物品栏里的两个入口按钮：创建企业 / 领取已有营业执照。
 *
 * <p>用 {@code ScreenEvents.AFTER_INIT} 挂在原版物品栏上，不改任何原版界面类。
 * 生存物品栏（{@link InventoryScreen}，面板 176×166）把按钮放在面板正上方 ——
 * 这块区域在原版里是空的，不会和配方书按钮、快捷栏重叠；配方书展开时面板右移，按钮跟着不动，
 * 也不会遮挡。
 *
 * <p>创造模式物品栏是另一个 Screen（{@link CreativeInventoryScreen}），面板 195×136，
 * 且顶部还压着一排物品分组标签和搜索框，所以按钮改放面板**正下方**。1.1.1 起两个物品栏都有入口
 * （之前只挂了生存物品栏，创造模式完全看不到这两个按钮）。
 */
public final class InventoryButtons {
    /** 生存物品栏面板尺寸。 */
    private static final int INV_W = 176;
    private static final int INV_H = 166;
    /** 创造物品栏面板尺寸（不含上方 28 px 的分组标签）。 */
    private static final int CREATIVE_W = 195;
    private static final int CREATIVE_H = 136;

    private static final int BUTTON_W = 80;
    private static final int BUTTON_H = 20;

    private InventoryButtons() {}

    public static void register() {
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            if (screen instanceof InventoryScreen) {
                int panelX = (scaledWidth - INV_W) / 2;
                int panelY = (scaledHeight - INV_H) / 2;
                addButtons(client, screen, panelX + 6, Math.max(2, panelY - BUTTON_H - 4));
            } else if (screen instanceof CreativeInventoryScreen) {
                int panelX = (scaledWidth - CREATIVE_W) / 2;
                int panelY = (scaledHeight - CREATIVE_H) / 2;
                int y = panelY + CREATIVE_H + 4;
                addButtons(client, screen, panelX + 18, Math.min(y, scaledHeight - BUTTON_H - 2));
            }
        });
    }

    /** 两个按钮并排；{@code left} 是第一个按钮的左上角 X，{@code y} 是两者的顶边。 */
    private static void addButtons(MinecraftClient client, Screen parent, int left, int y) {
        ScreenAccessor accessor = (ScreenAccessor) parent;
        accessor.steelcloud$addDrawableChild(ButtonWidget.builder(
                        Text.translatable("gui.steelcloud-society.inv.create_company"),
                        b -> client.setScreen(new CreateCompanyScreen(parent)))
                .dimensions(left, y, BUTTON_W, BUTTON_H).build());

        accessor.steelcloud$addDrawableChild(ButtonWidget.builder(
                        Text.translatable("gui.steelcloud-society.inv.take_license"),
                        b -> client.setScreen(new LicenseListScreen(parent)))
                .dimensions(left + BUTTON_W + 10, y, BUTTON_W, BUTTON_H).build());
    }

    /** 只在客户端调用；给 CreateCompanyScreen 之类回跳用。 */
    static MinecraftClient client() {
        return MinecraftClient.getInstance();
    }
}
