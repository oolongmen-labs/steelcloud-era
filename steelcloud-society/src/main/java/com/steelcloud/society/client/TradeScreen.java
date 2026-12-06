package com.steelcloud.society.client;

import com.steelcloud.society.net.SocietyNet;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;

/**
 * 售货员交易界面：左栏上方是售卖（点一下买），下方是收购（点一下卖）。
 *
 * <p>没有容器：所有数量、价格、库存都由服务端报价推过来，点一下就发一个交易包，
 * 服务端用与命令相同的 {@code TradeService} 结算，结算完再推一次最新货架。
 */
public class TradeScreen extends Screen {
    private static final int PANEL_W = 236;
    private static final int ROW_H = 16;
    private static final int ICON = 16;

    private final int clerkId;
    private List<SocietyNet.SellQuote> sells;
    private List<SocietyNet.BuyQuote> buys;

    private int left;
    private int top;
    private int sellRowsY;
    private int buyRowsY;
    /** 命中检测用：[x1, y1, x2, y2, 是否售卖区, 下标]。 */
    private final List<int[]> hitBoxes = new ArrayList<>();

    public TradeScreen(int clerkId, List<SocietyNet.SellQuote> sells, List<SocietyNet.BuyQuote> buys) {
        super(Text.translatable("gui.steelcloud-society.trade.title"));
        this.clerkId = clerkId;
        this.sells = sells;
        this.buys = buys;
    }

    /** 服务端推来新货架时原地刷新。 */
    public void accept(int clerkId, List<SocietyNet.SellQuote> sells, List<SocietyNet.BuyQuote> buys) {
        if (this.client == null || this.client.currentScreen != this) {
            return;
        }
        this.sells = sells;
        this.buys = buys;
    }

    @Override
    protected void init() {
        int panelH = 20 + 16 + sells.size() * ROW_H + 14 + 16 + buys.size() * ROW_H + 10;
        panelH = Math.max(220, panelH);
        this.left = (this.width - PANEL_W) / 2;
        this.top = Math.max(6, (this.height - panelH) / 2);
        this.sellRowsY = this.top + 36;
        this.buyRowsY = this.sellRowsY + Math.max(1, sells.size()) * ROW_H + 18;
        this.addDrawableChild(ButtonWidget.builder(Text.translatable("gui.done"), b -> close())
                .dimensions(this.left + PANEL_W - 60, this.top + panelH - 24, 52, 18).build());
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        this.renderBackground(context);
        int panelH = 20 + 16 + Math.max(1, sells.size()) * ROW_H + 18
                + 16 + Math.max(1, buys.size()) * ROW_H + 30;
        context.fill(this.left - 4, this.top - 4, this.left + PANEL_W, this.top + panelH, 0xE0101010);
        context.drawBorder(this.left - 4, this.top - 4, PANEL_W + 4, panelH + 4, 0xFF404040);
        context.drawTextWithShadow(this.textRenderer, this.title, this.left + 4, this.top + 4, 0xFFE0B040);

        hitBoxes.clear();
        int y = this.sellRowsY;
        context.drawTextWithShadow(this.textRenderer,
                Text.translatable("gui.steelcloud-society.trade.sell"), this.left + 4, y - 12, 0xFF7FD07F);
        if (sells.isEmpty()) {
            context.drawTextWithShadow(this.textRenderer,
                    Text.translatable("gui.steelcloud-society.trade.empty"), this.left + 8, y + 4, 0xFF808080);
        }
        for (int i = 0; i < sells.size(); i++) {
            SocietyNet.SellQuote q = sells.get(i);
            Item item = resolve(q.itemId());
            int rowY = y + i * ROW_H;
            if (mouseX >= this.left && mouseX < this.left + PANEL_W && mouseY >= rowY - 2
                    && mouseY < rowY + 14) {
                context.fill(this.left, rowY - 2, this.left + PANEL_W, rowY + 14, 0x30FFFFFF);
            }
            boolean blocked = q.remaining() == 0 || q.stock() <= 0;
            context.drawItem(new ItemStack(item), this.left + 4, rowY - 2);
            context.drawTextWithShadow(this.textRenderer, item.getName(), this.left + 24, rowY,
                    blocked ? 0xFF707070 : 0xFFFFFFFF);
            String right = q.stock() + " × " + q.price();
            context.drawTextWithShadow(this.textRenderer, right,
                    this.left + PANEL_W - 8 - this.textRenderer.getWidth(right), rowY,
                    blocked ? 0xFF707070 : 0xFFC0C0C0);
            drawArrow(context, this.left + PANEL_W - 84, rowY, blocked ? 0xFF606060 : 0xFF9BE89B);
            if (blocked) {
                drawCross(context, this.left + PANEL_W - 84, rowY);
            }
            hitBoxes.add(new int[]{this.left, rowY - 2, this.left + PANEL_W, rowY + 14, 1, i});
        }

        y = this.buyRowsY;
        context.drawTextWithShadow(this.textRenderer,
                Text.translatable("gui.steelcloud-society.trade.buy"), this.left + 4, y - 12, 0xFF7FA0FF);
        if (buys.isEmpty()) {
            context.drawTextWithShadow(this.textRenderer,
                    Text.translatable("gui.steelcloud-society.trade.empty"), this.left + 8, y + 4, 0xFF808080);
        }
        for (int i = 0; i < buys.size(); i++) {
            SocietyNet.BuyQuote q = buys.get(i);
            Item item = resolve(q.itemId());
            int rowY = y + i * ROW_H;
            if (mouseX >= this.left && mouseX < this.left + PANEL_W && mouseY >= rowY - 2
                    && mouseY < rowY + 14) {
                context.fill(this.left, rowY - 2, this.left + PANEL_W, rowY + 14, 0x30FFFFFF);
            }
            boolean blocked = q.remaining() == 0;
            context.drawItem(new ItemStack(item), this.left + 4, rowY - 2);
            context.drawTextWithShadow(this.textRenderer, item.getName(), this.left + 24, rowY,
                    blocked ? 0xFF707070 : 0xFFFFFFFF);
            String right = Long.toString(q.price());
            context.drawTextWithShadow(this.textRenderer, right,
                    this.left + PANEL_W - 8 - this.textRenderer.getWidth(right), rowY,
                    blocked ? 0xFF707070 : 0xFFC0C0C0);
            drawArrow(context, this.left + PANEL_W - 84, rowY, blocked ? 0xFF606060 : 0xFF9BA8E8);
            if (blocked) {
                drawCross(context, this.left + PANEL_W - 84, rowY);
            }
            hitBoxes.add(new int[]{this.left, rowY - 2, this.left + PANEL_W, rowY + 14, 0, i});
        }

        context.drawTextWithShadow(this.textRenderer,
                Text.translatable("gui.steelcloud-society.trade.hint"), this.left + 4,
                this.top + panelH - 36, 0xFF909090);
        super.render(context, mouseX, mouseY, delta);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && this.client != null && this.client.player != null) {
            for (int[] box : hitBoxes) {
                if (mouseX < box[0] || mouseX >= box[2] || mouseY < box[1] || mouseY >= box[3]) {
                    continue;
                }
                boolean sellSide = box[4] == 1;
                boolean shift = hasShiftDown();
                if (sellSide) {
                    SocietyNet.SellQuote q = sells.get(box[5]);
                    if (q.remaining() == 0 || q.stock() <= 0) {
                        return true; // 已达今日限额 / 售罄：箭头上有叉，点不动
                    }
                    int want = shift ? Math.min(8, q.remaining() < 0 ? 8 : q.remaining()) : 1;
                    SocietyClientNet.requestTradeAction(clerkId, q.itemId(), want, true);
                } else {
                    SocietyNet.BuyQuote q = buys.get(box[5]);
                    if (q.remaining() == 0) {
                        return true;
                    }
                    int held = countHeld(resolve(q.itemId()));
                    int count = shift ? held : Math.min(1, held);
                    if (q.remaining() > 0) {
                        count = Math.min(count, q.remaining());
                    }
                    if (count > 0) {
                        SocietyClientNet.requestTradeAction(clerkId, q.itemId(), count, false);
                    }
                }
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    /** 画一个右向箭头（不用字体，避免缺字形）。 */
    private static void drawArrow(DrawContext context, int x, int y, int color) {
        context.fill(x, y + 4, x + 7, y + 6, color);
        context.fill(x + 6, y + 2, x + 8, y + 8, color);
        context.fill(x + 8, y + 3, x + 9, y + 7, color);
        context.fill(x + 9, y + 4, x + 10, y + 6, color);
    }

    /** 红叉：盖在箭头上，表示今天这件物品不能再交易。 */
    private static void drawCross(DrawContext context, int x, int y) {
        for (int i = 0; i < 11; i++) {
            context.fill(x + i, y + i, x + i + 1, y + i + 1, 0xFFD03030);
            context.fill(x + 10 - i, y + i, x + 11 - i, y + i + 1, 0xFFD03030);
        }
    }

    private int countHeld(Item item) {
        if (this.client == null || this.client.player == null) {
            return 0;
        }
        int total = 0;
        var inv = this.client.player.getInventory();
        for (int i = 0; i < inv.size(); i++) {
            if (inv.getStack(i).isOf(item)) {
                total += inv.getStack(i).getCount();
            }
        }
        return total;
    }

    private static Item resolve(String id) {
        Identifier parsed = Identifier.tryParse(id);
        return parsed == null ? net.minecraft.item.Items.AIR : Registries.ITEM.get(parsed);
    }

    @Override
    public boolean shouldPause() {
        return false;
    }
}
