package com.steelcloud.society.client;

import com.steelcloud.society.net.SocietyNet;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

import java.util.List;

/** 领取营业执照：列出“自己可操作的企业”，点一下就让服务端发一张执照。 */
public class LicenseListScreen extends Screen {
    private final Screen parent;
    private List<SocietyNet.CompanyEntry> entries = List.of();
    private boolean waiting = true;

    public LicenseListScreen(Screen parent) {
        super(Text.translatable("gui.steelcloud-society.license.pick"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        this.waiting = true;
        this.entries = List.of();
        this.addDrawableChild(ButtonWidget.builder(Text.translatable("gui.cancel"), b -> close())
                .dimensions(this.width / 2 - 50, this.height - 40, 100, 20).build());
        SocietyClientNet.requestList();
    }

    /** 服务端把列表推过来了：重建按钮。 */
    public void accept(List<SocietyNet.CompanyEntry> list) {
        if (this.client == null || this.client.currentScreen != this) {
            return;
        }
        this.entries = list;
        this.waiting = false;
        this.clearChildren();
        int y = this.height / 2 - list.size() * 12;
        for (SocietyNet.CompanyEntry e : list) {
            this.addDrawableChild(ButtonWidget.builder(
                            Text.translatable("gui.steelcloud-society.license.entry", e.name(), e.assets()),
                            b -> {
                                SocietyClientNet.requestLicense(e.id());
                                close();
                            })
                    .dimensions(this.width / 2 - 90, y, 180, 20).build());
            y += 24;
        }
        this.addDrawableChild(ButtonWidget.builder(Text.translatable("gui.cancel"), b -> close())
                .dimensions(this.width / 2 - 50, this.height - 40, 100, 20).build());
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
        context.drawCenteredTextWithShadow(this.textRenderer, this.title, this.width / 2, 20, 0xFFFFFF);
        if (this.waiting) {
            context.drawCenteredTextWithShadow(this.textRenderer,
                    Text.translatable("gui.steelcloud-society.license.loading"), this.width / 2,
                    this.height / 2, 0xA0A0A0);
        } else if (this.entries.isEmpty()) {
            context.drawCenteredTextWithShadow(this.textRenderer,
                    Text.translatable("gui.steelcloud-society.license.none"), this.width / 2,
                    this.height / 2, 0xA0A0A0);
        }
        super.render(context, mouseX, mouseY, delta);
    }
}
