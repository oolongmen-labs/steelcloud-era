package com.steelcloud.core.impl.trade;

import com.steelcloud.core.api.SteelCloudServices;
import com.steelcloud.core.api.currency.PaymentResult;
import com.steelcloud.core.api.currency.PaymentService;
import com.steelcloud.core.api.economy.EconomyService;
import com.steelcloud.core.api.economy.PriceTableService;
import com.steelcloud.core.api.market.ItemOwnershipService;
import com.steelcloud.core.api.market.MarketPriceService;
import com.steelcloud.core.api.trade.TradeCounter;
import com.steelcloud.core.api.trade.TradeOutcome;
import com.steelcloud.core.api.trade.TradeQuote;
import com.steelcloud.core.api.trade.TradeService;
import com.steelcloud.core.api.trade.TradeQuotaService;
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
import java.util.UUID;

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
        // 政府柜台：物价表就是终价，不读近期成交、也不回写市场
        if (counter.usesPriceTable()) {
            OptionalLong table = tableBuyPrice(item);
            if (table.isPresent()) {
                return table.getAsLong();
            }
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

        Optional<TradeQuotaService> quota = SteelCloudServices.find(TradeQuotaService.class);
        if (quota.isPresent()) {
            int left = quota.get().remainingBuy(player, item);
            if (left >= 0 && count > left) {
                return new TradeOutcome(TradeStatus.LIMIT_REACHED, item, count, total, price,
                        Text.translatable("steelcloud.trade.limit_buy", left));
            }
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

        // 政府不参与市场：物价表定价的柜台成交不回写「近期成交均价」
        if (!counter.usesPriceTable()) {
            SteelCloudServices.find(MarketPriceService.class)
                    .ifPresent(market -> market.recordTrade(item, price));
        }

        quota.ifPresent(q -> q.consumeBuy(player, item, count));
        counter.receiveRevenue(total, "counter-sale");

        SteelCloudCore.LOGGER.debug("成交 {} ×{} @{} = {}（柜台 {}）",
                Registries.ITEM.getId(item), count, price, total, counter.id());
        return new TradeOutcome(TradeStatus.SUCCESS, item, count, total, price, Text.empty());
    }

    @Override
    public long sellPrice(TradeCounter counter, Item item) {
        OptionalLong own = counter.sellPrice(item);
        if (own.isPresent()) {
            return Math.max(0L, own.getAsLong());
        }
        if (counter.usesPriceTable()) {
            OptionalLong table = tableSellPrice(item);
            if (table.isPresent()) {
                return table.getAsLong();
            }
        }
        return 0L;
    }

    @Override
    public TradeOutcome sell(ServerPlayerEntity seller, TradeCounter counter, Item item, int count) {
        if (count <= 0) {
            return new TradeOutcome(TradeStatus.NOT_ENOUGH_ITEMS, item, count, 0L, 0L,
                    Text.translatable("steelcloud.trade.qty.invalid"));
        }
        // 收购清单：柜台每轮只收抽中的那些物品（空清单 = 政府柜台还没补货）
        java.util.List<Item> wanted = counter.purchaseList();
        boolean restricted = !wanted.isEmpty() || counter.usesPriceTable();
        if (restricted && !wanted.contains(item)) {
            return new TradeOutcome(TradeStatus.NOT_WANTED, item, count, 0L, 0L,
                    Text.translatable("steelcloud.trade.not_wanted"));
        }
        long price = sellPrice(counter, item);
        if (price <= 0L) {
            return new TradeOutcome(TradeStatus.NO_PRICE, item, count, 0L, 0L,
                    Text.translatable("steelcloud.trade.no_buy_price"));
        }
        long total = price * count;
        if (total > MAX_ORDER_VALUE) {
            return new TradeOutcome(TradeStatus.TOO_EXPENSIVE, item, count, total, price,
                    Text.translatable("steelcloud.trade.order_limit", MAX_ORDER_VALUE));
        }
        int held = countInInventory(seller, item);
        if (held < count) {
            return new TradeOutcome(TradeStatus.NOT_ENOUGH_ITEMS, item, count, total, price,
                    Text.translatable("steelcloud.trade.not_enough", held));
        }
        // 门槛：必须曾经在背包里出现过（配方书见过不算）
        Optional<ItemOwnershipService> ownership = SteelCloudServices.find(ItemOwnershipService.class);
        if (ownership.isPresent() && !ownership.get().wasOwned(item)) {
            return new TradeOutcome(TradeStatus.NOT_OWNED, item, count, total, price,
                    Text.translatable("steelcloud.trade.not_owned"));
        }

        Optional<TradeQuotaService> quota = SteelCloudServices.find(TradeQuotaService.class);
        if (quota.isPresent()) {
            int left = quota.get().remainingSell(seller, item);
            if (left >= 0 && count > left) {
                return new TradeOutcome(TradeStatus.LIMIT_REACHED, item, count, total, price,
                        Text.translatable("steelcloud.trade.limit_sell", left));
            }
        }

        // 政府拿账面上的钱收，不允许凭空印钞；账上不够就拒收
        UUID payer = counter.payerAccount();
        EconomyService economy = SteelCloudServices.find(EconomyService.class).orElse(null);
        if (payer != null && economy != null) {
            economy.ensureAccount(payer);
            if (!economy.hasAccount(payer) || economy.getBalance(payer) < total) {
                return new TradeOutcome(TradeStatus.TREASURY_EMPTY, item, count, total, price,
                        Text.translatable("steelcloud.trade.treasury_empty"));
            }
            if (!economy.withdraw(payer, total, "counter-purchase:" + counter.id())) {
                return new TradeOutcome(TradeStatus.TREASURY_EMPTY, item, count, total, price,
                        Text.translatable("steelcloud.trade.treasury_empty"));
            }
        }

        removeFromInventory(seller, item, count);
        PaymentService payments = SteelCloudServices.get(PaymentService.class);
        PaymentResult paid = payments.refund(seller, counter.currencyId(), total,
                "counter-purchase:" + counter.id());
        if (!(paid instanceof PaymentResult.Success)) {
            // 付款失败：货还回去，钱也退回政府账面
            deliver(seller, item, count);
            if (payer != null && economy != null) {
                economy.deposit(payer, total, "counter-purchase-refund:" + counter.id());
            }
            return new TradeOutcome(TradeStatus.PAYMENT_FAILED, item, count, total, price,
                    describe(paid));
        }

        quota.ifPresent(q -> q.consumeSell(seller, item, count));
        counter.setStock(item, counter.stockOf(item) + count);
        SteelCloudCore.LOGGER.debug("收购 {} ×{} @{} = {}（柜台 {}）",
                Registries.ITEM.getId(item), count, price, total, counter.id());
        return new TradeOutcome(TradeStatus.SUCCESS, item, count, total, price, Text.empty());
    }

    private static OptionalLong tableBuyPrice(Item item) {
        Optional<PriceTableService> table = SteelCloudServices.find(PriceTableService.class);
        return table.isEmpty() ? OptionalLong.empty()
                : table.get().getBuyPrice(new ItemStack(item));
    }

    private static OptionalLong tableSellPrice(Item item) {
        Optional<PriceTableService> table = SteelCloudServices.find(PriceTableService.class);
        return table.isEmpty() ? OptionalLong.empty()
                : table.get().getSellPrice(new ItemStack(item));
    }

    /** 背包里的件数（主背包 + 副手，不含护甲槽）。 */
    private static int countInInventory(ServerPlayerEntity player, Item item) {
        int total = 0;
        var inv = player.getInventory();
        for (int i = 0; i < inv.size(); i++) {
            ItemStack stack = inv.getStack(i);
            if (stack.isOf(item)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    /** 从背包里精确扣掉 count 件；调用前必须已确认件数足够。 */
    private static void removeFromInventory(ServerPlayerEntity player, Item item, int count) {
        var inv = player.getInventory();
        int remaining = count;
        for (int i = 0; i < inv.size() && remaining > 0; i++) {
            ItemStack stack = inv.getStack(i);
            if (!stack.isOf(item)) {
                continue;
            }
            int take = Math.min(remaining, stack.getCount());
            stack.decrement(take);
            remaining -= take;
            if (stack.isEmpty()) {
                inv.setStack(i, ItemStack.EMPTY);
            }
        }
        inv.markDirty();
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
