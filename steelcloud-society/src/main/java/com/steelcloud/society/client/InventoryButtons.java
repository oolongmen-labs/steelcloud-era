package com.steelcloud.society.client;

import com.steelcloud.society.impl.mixin.ScreenAccessor;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

/**
 * 物品栏里的两个入口按钮：创建企业 / 领取已有营业执照。
 *
 * <p>用 {@code ScreenEvents.AFTER_INIT} 挂在原版物品栏上，不改任何原版界面类。
 * 位置放在原版面板正上方（面板固定 176×166、居中，与原版 HandledScreen 的计算一致），
 * 这个区域在原版里是空的，不会和配方书按钮、快捷栏重叠；配方书展开时面板右移，按钮跟着不动，
 * 也不会遮挡。
 *
 * <p>创造模式物品栏是另一个 Screen（CreativeInventoryScreen），这里不挂。
 */
public final class InventoryButtons {
    private static final int PANEL_W = 176;
    private static final int PANEL_H = 166;

    private InventoryButtons() {}

    public static void register() {
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            if (!(screen instanceof InventoryScreen)) {
                return;
            }
            int panelX = (scaledWidth - PANEL_W) / 2;
            int panelY = (scaledHeight - PANEL_H) / 2;
            int y = Math.max(2, panelY - 24);

            ScreenAccessor accessor = (ScreenAccessor) screen;
            accessor.steelcloud$addDrawableChild(ButtonWidget.builder(
                            Text.translatable("gui.steelcloud-society.inv.create_company"),
                            b -> client.setScreen(new CreateCompanyScreen(screen)))
                    .dimensions(panelX + 6, y, 80, 20).build());

            accessor.steelcloud$addDrawableChild(ButtonWidget.builder(
                            Text.translatable("gui.steelcloud-society.inv.take_license"),
                            b -> client.setScreen(new LicenseListScreen(screen)))
                    .dimensions(panelX + 90, y, 80, 20).build());
        });
    }

    /** 只在客户端调用；给 CreateCompanyScreen 之类回跳用。 */
    static MinecraftClient client() {
        return MinecraftClient.getInstance();
    }
}
