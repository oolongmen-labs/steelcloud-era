package com.steelcloud.society.impl;

import com.steelcloud.core.api.SteelCloudServices;
import com.steelcloud.core.api.currency.PaymentResult;
import com.steelcloud.core.api.currency.PaymentService;
import com.steelcloud.core.api.economy.EconomyService;
import com.steelcloud.core.api.market.MarketPriceService;
import com.steelcloud.core.api.society.CompanyService;
import com.steelcloud.society.SocietyIds;
import com.steelcloud.society.entity.SalespersonEntity;
import net.minecraft.item.Item;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;

/**
 * 柜台交易：玩家付钱 → 扣货 → 入账。
 *
 * <p>资金模型是“现收现熔”：玩家的钱由 {@code payToVoidWithChange} 直接收进系统（找零由系统
 * 铸造），售货员身上不存任何货币，因此拆柜台/换班都不会牵涉现金。
 * 营业收入当场记进归属方账本——政府售货员记政府账户，企业售货员记企业资产，
 * 所以“现金消失”等价于“转成虚拟资产”，归属方资产不减少。
 *
 * <p>价格优先级：企业自定价 → 市场价（近期成交均价 → 基准价）。
 */
public final class TradeService {
    /** 单笔上限，与 {@code PaymentServiceImpl.MAX_AMOUNT} 保持一致。 */
    public static final long MAX_ORDER_VALUE = 100_000L;

    public enum Status {
        SUCCESS, NO_STOCK, NO_PRICE, TOO_EXPENSIVE, PAYMENT_FAILED
    }

    /** 一次成交的结果；{@code detail} 只在失败时给玩家看（可翻译文本）。 */
    public record Outcome(Status status, Item item, int count, long total, long unitPrice,
                          Text detail) {
        public boolean ok() {
            return status == Status.SUCCESS;
        }
    }

    /** 柜台货架上的一项：商品、单价、剩余件数。 */
    public record Quote(Item item, long unitPrice, int stock) {}

    private TradeService() {}

    /** 当前柜台的货架（按商品 ID 排序，便于 GUI 与命令列表稳定）。 */
    public static List<Quote> quotes(SalespersonEntity entity) {
        List<Quote> out = new ArrayList<>();
        entity.stock().forEach((item, count) -> {
            if (count <= 0) {
                return;
            }
            out.add(new Quote(item, unitPrice(entity, item), count));
        });
        out.sort(Comparator.comparing(q -> net.minecraft.registry.Registries.ITEM.getId(q.item()).toString()));
        return out;
    }

    /** 单价：企业自定价优先，否则走市场价；都没有返回 0（不可售）。 */
    public static long unitPrice(SalespersonEntity entity, Item item) {
        java.util.UUID companyId = entity.companyId().orElse(null);
        if (companyId != null) {
            Optional<CompanyService> companies = SteelCloudServices.find(CompanyService.class);
            if (companies.isPresent()) {
                OptionalLong companyPrice = companies.get().priceOf(companyId, item);
                if (companyPrice.isPresent()) {
                    return Math.max(0L, companyPrice.getAsLong());
                }
            }
        }
        Optional<MarketPriceService> markets = SteelCloudServices.find(MarketPriceService.class);
        if (markets.isPresent()) {
            OptionalLong marketPrice = markets.get().priceOf(item);
            if (marketPrice.isPresent()) {
                return Math.max(0L, marketPrice.getAsLong());
            }
        }
        return 0L;
    }

    /**
     * 买 {@code count} 件。服务端单线程调用，扣款与扣货之间不会被打断。
     *
     * <p>顺序刻意是“先算后扣”：所有校验（库存、价格、金额上限）都在动物品栏之前完成，
     * 付款失败时库存一件不动，付款成功后库存必减，不会出现钱货两空。
     */
    public static Outcome buy(ServerPlayerEntity player, SalespersonEntity entity,
                              Item item, int count) {
        if (count <= 0) {
            return new Outcome(Status.NO_STOCK, item, count, 0L, 0L,
                    Text.translatable("society.trade.qty.invalid"));
        }
        int available = entity.stockOf(item);
        if (available <= 0) {
            return new Outcome(Status.NO_STOCK, item, count, 0L, 0L,
                    Text.translatable("society.trade.no_stock"));
        }
        if (count > available) {
            return new Outcome(Status.NO_STOCK, item, count, 0L, 0L,
                    Text.translatable("society.trade.stock_left", available));
        }

        long price = unitPrice(entity, item);
        if (price <= 0L) {
            return new Outcome(Status.NO_PRICE, item, count, 0L, 0L,
                    Text.translatable("society.trade.no_price"));
        }
        long total = price * count;
        if (total > MAX_ORDER_VALUE) {
            return new Outcome(Status.TOO_EXPENSIVE, item, count, total, price,
                    Text.translatable("society.trade.order_limit", MAX_ORDER_VALUE));
        }

        PaymentService payments = SteelCloudServices.get(PaymentService.class);
        PaymentResult paid = payments.payToVoidWithChange(player, SocietyIds.CURRENCY, total,
                "clerk-sale:" + entity.getUuid());
        if (!(paid instanceof PaymentResult.Success)) {
            return new Outcome(Status.PAYMENT_FAILED, item, count, total, price, describe(paid));
        }

        // 付款已成功，后面必须把货交出去：一扣库存一交货，不能只做前者
        entity.setStock(item, available - count);
        deliver(player, item, count);

        SteelCloudServices.find(MarketPriceService.class)
                .ifPresent(market -> market.recordTrade(item, price));

        if (SocietyIds.DEPT_TREASURY.equals(entity.department())) {
            SteelCloudServices.find(EconomyService.class).ifPresent(economy -> {
                economy.ensureAccount(SocietyIds.GOVERNMENT);
                economy.deposit(SocietyIds.GOVERNMENT, total, "clerk-sale");
            });
        } else {
            entity.companyId().ifPresent(id -> SteelCloudServices.find(CompanyService.class)
                    .ifPresent(company -> company.depositAssets(id, total)));
        }

        DebugFlags.logSell("成交 {} ×{} @{} = {}（售货员 {}）", 
                net.minecraft.registry.Registries.ITEM.getId(item), count, price, total,
                entity.getUuid());
        return new Outcome(Status.SUCCESS, item, count, total, price, Text.empty());
    }

    /** 把商品交到买家手里；背包塞不下时由原版逻辑掉在脚下，不会凭空消失。 */
    private static void deliver(ServerPlayerEntity player, Item item, int count) {
        int maxStack = Math.max(1, item.getMaxCount());
        int remaining = count;
        while (remaining > 0) {
            int chunk = Math.min(remaining, maxStack);
            player.getInventory().offerOrDrop(new net.minecraft.item.ItemStack(item, chunk));
            remaining -= chunk;
        }
    }

    /** 把货架打到聊天栏：右键柜台与 {@code trade list} 共用。 */
    public static void sendShelf(net.minecraft.server.network.ServerPlayerEntity player,
                                 SalespersonEntity entity) {
        List<Quote> shelf = quotes(entity);
        Text owner = Text.translatable(SocietyIds.DEPT_TREASURY.equals(entity.department())
                ? "society.trade.shelf.owner.gov" : "society.trade.shelf.owner.company");
        player.sendMessage(Text.translatable("society.trade.shelf.header", owner, shelf.size()), false);
        int shown = 0;
        for (Quote quote : shelf) {
            if (shown++ >= 12) {
                player.sendMessage(Text.translatable("society.trade.shelf.more", shelf.size() - 12), false);
                break;
            }
            String id = net.minecraft.registry.Registries.ITEM.getId(quote.item()).getPath();
            player.sendMessage(Text.translatable("society.trade.shelf.line",
                    id, quote.stock(), quote.unitPrice()), false);
        }
    }

    /** 把支付失败原因翻译成给玩家看的一句话。 */
    public static Text describe(PaymentResult result) {
        if (result instanceof PaymentResult.Success success) {
            return Text.translatable("society.action.pay.success", success.amount());
        }
        if (result instanceof PaymentResult.InsufficientFunds funds) {
            return Text.translatable("society.action.pay.insufficient",
                    funds.required(), funds.available());
        }
        if (result instanceof PaymentResult.CannotMakeChange change) {
            return Text.translatable("society.action.pay.no_change",
                    change.amount(), change.maxPayable());
        }
        if (result instanceof PaymentResult.AmountTooLarge large) {
            return Text.translatable("society.action.pay.too_large", large.limit());
        }
        if (result instanceof PaymentResult.InvalidAmount invalid) {
            return Text.translatable("society.action.pay.invalid", invalid.amount());
        }
        if (result instanceof PaymentResult.CurrencyNotRegistered missing) {
            return Text.translatable("society.action.pay.currency_missing", missing.id());
        }
        return Text.translatable("society.action.pay.failed_plain");
    }
}
