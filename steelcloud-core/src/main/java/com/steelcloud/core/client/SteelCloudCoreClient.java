package com.steelcloud.core.client;

import com.steelcloud.core.api.SteelCloudServices;
import com.steelcloud.core.api.currency.CurrencyService;
import com.steelcloud.core.api.currency.CurrencySpec;
import com.steelcloud.core.impl.content.currency.RainbowCurrency;
import com.steelcloud.core.impl.content.currency.WalletInventory;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

/** 核心模块客户端入口：货币与钱包的物品提示框。 */
public class SteelCloudCoreClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ItemTooltipCallback.EVENT.register((stack, context, lines) -> {
            if (stack.isEmpty()) {
                return;
            }
            CurrencySpec spec = SteelCloudServices.get(CurrencyService.class)
                    .getCurrency(RainbowCurrency.CHB_ID).orElse(null);

            // 彩虹币：把面额写进提示框（同一物品靠 NBT 区分 1/5/10/20/50/100）
            if (spec != null && spec.matchesItem(stack.getItem())) {
                int denom = spec.denominationValueOf(stack);
                if (denom > 0) {
                    lines.add(Text.translatable("item.caihongcity.chb.tooltip.denomination", denom)
                            .formatted(Formatting.GOLD));
                } else {
                    lines.add(Text.translatable("item.caihongcity.chb.tooltip.unknown")
                            .formatted(Formatting.DARK_GRAY));
                }
                return;
            }

            // 钱包：把内容物（面额 × 张数，以及总余额）列出来
            if (RainbowCurrency.WALLET != null && stack.isOf(RainbowCurrency.WALLET)) {
                java.util.List<Text> contents = WalletInventory.describe(stack);
                if (contents.isEmpty()) {
                    lines.add(Text.translatable("item.steelcloud.wallet.tooltip.empty")
                            .formatted(Formatting.DARK_GRAY));
                } else {
                    for (Text line : contents) {
                        lines.add(line.copy().formatted(Formatting.GRAY));
                    }
                }
            }
        });
    }
}
