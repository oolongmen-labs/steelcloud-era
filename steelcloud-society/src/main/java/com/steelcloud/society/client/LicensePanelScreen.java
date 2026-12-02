package com.steelcloud.society.client;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

import java.util.UUID;

/**
 * 营业执照操作面板。
 *
 * <p>当前是空白面板：只显示归属企业、企业 ID、账面资产与权限状态，
 * 具体功能（改名、定价、取钱、仓库）留到后续接。
 */
public class LicensePanelScreen extends Screen {
    private final Screen parent;
    private final UUID companyId;
    private final String companyName;
    private final long assets;
    private final boolean operable;

    public LicensePanelScreen(UUID companyId, String companyName, long assets, boolean operable,
                              Screen parent) {
        super(Text.translatable("gui.steelcloud-society.license.panel"));
        this.companyId = companyId;
        this.companyName = companyName == null ? "" : companyName;
        this.assets = assets;
        this.operable = operable;
        this.parent = parent;
    }

    @Override
    protected void init() {
        this.addDrawableChild(ButtonWidget.builder(Text.translatable("gui.done"), b -> close())
                .dimensions(this.width / 2 - 50, this.height / 2 + 50, 100, 20).build());
    }

    @Override
    public void close() {
        if (this.client != null) {
            this.client.setScreen(this.parent);
        }
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        this.renderBackground(context);
        int cx = this.width / 2;
        int y = this.height / 2 - 40;

        context.drawCenteredTextWithShadow(this.textRenderer, this.title, cx, y - 20, 0xFFFFFF);
        context.drawCenteredTextWithShadow(this.textRenderer,
                Text.translatable("gui.steelcloud-society.license.name", this.companyName), cx, y, 0xFFD700);
        context.drawCenteredTextWithShadow(this.textRenderer,
                Text.translatable("gui.steelcloud-society.license.id", this.companyId), cx, y + 16, 0xA0A0A0);
        context.drawCenteredTextWithShadow(this.textRenderer,
                Text.translatable("gui.steelcloud-society.license.assets", this.assets), cx, y + 32, 0xC0C0C0);
        context.drawCenteredTextWithShadow(this.textRenderer,
                Text.translatable(this.operable
                        ? "gui.steelcloud-society.license.op" : "gui.steelcloud-society.license.readonly"),
                cx, y + 48, this.operable ? 0x55FF55 : 0xFFAA55);
        context.drawCenteredTextWithShadow(this.textRenderer,
                Text.translatable("gui.steelcloud-society.license.todo"), cx, y + 70, 0x707070);

        super.render(context, mouseX, mouseY, delta);
    }
}
