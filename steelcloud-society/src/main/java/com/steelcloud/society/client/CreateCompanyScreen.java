package com.steelcloud.society.client;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

/**
 * 创建企业界面（物品栏按钮进入）。
 *
 * <p>只负责收集“名称 + 起始资金”，真正的校验与扣钱在服务端
 * （{@code SocietyServerNet#createCompany}），客户端不做任何可信判断。
 */
public class CreateCompanyScreen extends Screen {
    private static final int W = 200;
    private static final int H = 120;

    private final Screen parent;
    private TextFieldWidget nameField;
    private TextFieldWidget capitalField;
    private Text hint = Text.empty();

    public CreateCompanyScreen(Screen parent) {
        super(Text.translatable("gui.steelcloud-society.company.create.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int left = (this.width - W) / 2;
        int top = (this.height - H) / 2;

        this.nameField = new TextFieldWidget(this.textRenderer, left + 50, top + 20, 130, 18,
                Text.translatable("gui.steelcloud-society.company.name"));
        this.nameField.setMaxLength(20);
        this.nameField.setPlaceholder(Text.translatable("gui.steelcloud-society.company.name.hint"));
        this.addDrawableChild(this.nameField);

        this.capitalField = new TextFieldWidget(this.textRenderer, left + 50, top + 48, 80, 18,
                Text.translatable("gui.steelcloud-society.company.capital"));
        this.capitalField.setMaxLength(12);
        this.capitalField.setText("1000");
        this.addDrawableChild(this.capitalField);

        this.addDrawableChild(ButtonWidget.builder(
                        Text.translatable("gui.steelcloud-society.company.create.confirm"), b -> submit())
                .dimensions(left + 50, top + 78, 60, 20).build());
        this.addDrawableChild(ButtonWidget.builder(
                        Text.translatable("gui.cancel"), b -> close())
                .dimensions(left + 118, top + 78, 60, 20).build());
    }

    private void submit() {
        String name = this.nameField.getText().trim();
        long capital;
        try {
            capital = Long.parseLong(this.capitalField.getText().trim());
        } catch (NumberFormatException e) {
            this.hint = Text.translatable("gui.steelcloud-society.company.capital.invalid");
            return;
        }
        if (name.isEmpty()) {
            this.hint = Text.translatable("gui.steelcloud-society.company.name.empty");
            return;
        }
        SocietyClientNet.requestCreate(name, capital);
        close();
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
        int left = (this.width - W) / 2;
        int top = (this.height - H) / 2;

        context.drawCenteredTextWithShadow(this.textRenderer, this.title, this.width / 2, top - 12, 0xFFFFFF);
        context.drawTextWithShadow(this.textRenderer, Text.translatable("gui.steelcloud-society.company.name"),
                left + 4, top + 25, 0xA0A0A0);
        context.drawTextWithShadow(this.textRenderer, Text.translatable("gui.steelcloud-society.company.capital"),
                left + 4, top + 53, 0xA0A0A0);
        if (!this.hint.getString().isEmpty()) {
            context.drawCenteredTextWithShadow(this.textRenderer, this.hint, this.width / 2, top + 102, 0xFF5555);
        }
        super.render(context, mouseX, mouseY, delta);
    }
}
