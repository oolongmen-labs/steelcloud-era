package com.steelcloud.core.impl.trade;

import com.steelcloud.core.api.SteelCloudServices;
import com.steelcloud.core.api.currency.PaymentResult;
import com.steelcloud.core.api.currency.PaymentService;
import com.steelcloud.core.api.market.MarketPriceService;
import com.steelcloud.core.api.trade.TradeCounter;
import com.steelcloud.core.api.trade.TradeOutcome;
import com.steelcloud.core.api.trade.TradeQuote;
import com.steelcloud.core.api.trade.TradeService;
import com.steelcloud.core.api.trade.TradeStatus;
import com.steelcloud.core.impl.SteelCloudCore;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;

/** 无状态的交易引擎实现：读柜台接口，调核心的支付与市场价服务。 */
public class TradeServiceImpl implements TradeService {

    @Override
    public List<TradeQuote> quotes(TradeCounter counter) {
        List<TradeQuote> out = new ArrayList<>();
        counter.stock().forEach((item, count) -> {
            if (count == null || count <= 0) {
                return;
            }
            out.add(new TradeQuote(item, unitPrice(counter, item), count));
        });
        out.sort(Comparator.comparing(q -> Registries.ITEM.getId(q.item()).toString()));
        return out;
    }

    @Override
    public long unitPrice(TradeCounter counter, Item item) {
        OptionalLong own = counter.companyPrice(item);
        if (own.isPresent()) {
            return Math.max(0L, own.getAsLong());
        }
        Optional<MarketPriceService> market = SteelCloudServices.find(MarketPriceService.class);
        OptionalLong price = market.isEmpty() ? OptionalLong.empty() : market.get().priceOf(item);
        return price.isPresent() ? Math.max(0L, price.getAsLong()) : 0L;
    }

    @Override
    public TradeOutcome buy(ServerPlayerEntity player, TradeCounter counter, Item item, int count) {
        if (count <= 0) {
            return new TradeOutcome(TradeStatus.NO_STOCK, item, count, 0L, 0L,
                    Text.translatable("steelcloud.trade.qty.invalid"));
        }
        int available = counter.stockOf(item);
        if (available <= 0) {
            return new TradeOutcome(TradeStatus.NO_STOCK, item, count, 0L, 0L,
                    Text.translatable("steelcloud.trade.no_stock"));
        }
        if (count > available) {
            return new TradeOutcome(TradeStatus.NO_STOCK, item, count, 0L, 0L,
                    Text.translatable("steelcloud.trade.stock_left", available));
        }

        long price = unitPrice(counter, item);
        if (price <= 0L) {
            return new TradeOutcome(TradeStatus.NO_PRICE, item, count, 0L, 0L,
                    Text.translatable("steelcloud.trade.no_price"));
        }
        long total = price * count;
        if (total > MAX_ORDER_VALUE) {
            return new TradeOutcome(TradeStatus.TOO_EXPENSIVE, item, count, total, price,
                    Text.translatable("steelcloud.trade.order_limit", MAX_ORDER_VALUE));
        }

        PaymentService payments = SteelCloudServices.get(PaymentService.class);
        PaymentResult paid = payments.payToVoidWithChange(player, counter.currencyId(), total,
                "counter-sale:" + counter.id());
        if (!(paid instanceof PaymentResult.Success)) {
            return new TradeOutcome(TradeStatus.PAYMENT_FAILED, item, count, total, price,
                    describe(paid));
        }

        // 付款已成功，后面必须把货交出去：一扣库存一交货，不能只做前者
        counter.setStock(item, available - count);
        deliver(player, item, count);

        SteelCloudServices.find(MarketPriceService.class)
                .ifPresent(market -> market.recordTrade(item, price));

        counter.receiveRevenue(total, "counter-sale");

        SteelCloudCore.LOGGER.debug("成交 {} ×{} @{} = {}（柜台 {}）",
                Registries.ITEM.getId(item), count, price, total, counter.id());
        return new TradeOutcome(TradeStatus.SUCCESS, item, count, total, price, Text.empty());
    }

    /** 把商品交到买家手里；背包塞不下时由原版逻辑掉在脚下，不会凭空消失。 */
    private static void deliver(ServerPlayerEntity player, Item item, int count) {
        int maxStack = Math.max(1, item.getMaxCount());
        int remaining = count;
        while (remaining > 0) {
            int chunk = Math.min(remaining, maxStack);
            player.getInventory().offerOrDrop(new ItemStack(item, chunk));
            remaining -= chunk;
        }
    }

    @Override
    public void sendShelf(ServerPlayerEntity player, TradeCounter counter) {
        List<TradeQuote> shelf = quotes(counter);
        player.sendMessage(Text.translatable("steelcloud.trade.shelf.header",
                counter.shelfOwner(), shelf.size()), false);
        int shown = 0;
        for (TradeQuote quote : shelf) {
            if (shown++ >= 12) {
                player.sendMessage(Text.translatable("steelcloud.trade.shelf.more",
                        shelf.size() - 12), false);
                break;
            }
            String id = Registries.ITEM.getId(quote.item()).getPath();
            player.sendMessage(Text.translatable("steelcloud.trade.shelf.line",
                    id, quote.stock(), quote.unitPrice()), false);
        }
    }

    @Override
    public Text describe(PaymentResult result) {
        if (result instanceof PaymentResult.Success success) {
            return Text.translatable("steelcloud.pay.success", success.amount());
        }
        if (result instanceof PaymentResult.InsufficientFunds funds) {
            return Text.translatable("steelcloud.pay.insufficient",
                    funds.required(), funds.available());
        }
        if (result instanceof PaymentResult.CannotMakeChange change) {
            return Text.translatable("steelcloud.pay.no_change",
                    change.amount(), change.maxPayable());
        }
        if (result instanceof PaymentResult.AmountTooLarge large) {
            return Text.translatable("steelcloud.pay.too_large", large.limit());
        }
        if (result instanceof PaymentResult.InvalidAmount invalid) {
            return Text.translatable("steelcloud.pay.invalid", invalid.amount());
        }
        if (result instanceof PaymentResult.CurrencyNotRegistered missing) {
            return Text.translatable("steelcloud.pay.currency_missing", missing.id());
        }
        return Text.translatable("steelcloud.pay.failed_plain");
    }
}
