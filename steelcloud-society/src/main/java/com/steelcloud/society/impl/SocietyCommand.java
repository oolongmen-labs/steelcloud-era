package com.steelcloud.society.impl;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.steelcloud.core.api.SteelCloudServices;
import com.steelcloud.core.api.currency.CurrencyService;
import com.steelcloud.core.api.currency.CurrencySpec;
import com.steelcloud.core.api.currency.PaymentResult;
import com.steelcloud.core.api.currency.PaymentService;
import com.steelcloud.core.api.trade.TradeOutcome;
import com.steelcloud.core.api.trade.TradeService;
import com.steelcloud.core.api.economy.EconomyService;
import com.steelcloud.core.api.market.ItemKnowledgeService;
import com.steelcloud.core.api.market.SalePolicyService;
import com.steelcloud.core.api.society.CompanyRecord;
import com.steelcloud.core.api.society.CompanyService;
import com.steelcloud.core.api.society.SalespersonService;
import com.steelcloud.society.SocietyConfig;
import com.steelcloud.society.SocietyIds;
import com.steelcloud.society.content.BusinessLicenseItem;
import com.steelcloud.society.entity.SalespersonEntity;
import com.steelcloud.society.net.SocietyNet;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.command.argument.IdentifierArgumentType;
import net.minecraft.entity.Entity;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

/**
 * 社会模块调试命令：/steelcloud society ...
 *
 * <p>文案策略：调试命令暂时不做语言文件，直接**中英双语硬编码**（中文为主、灰色英文跟在后面），
 * 这样任何人看日志都能读懂，也不会因为客户端语言不同而对不上。玩家玩法文案仍在
 * {@code lang/*.json}，由 {@link SocietyActions} 统一给出。
 */
public final class SocietyCommand {
    private SocietyCommand() {}

    /** 调试输出：一行里同时给中文与英文，英文用灰色区分。 */
    private static Text bi(String zh, String en) {
        return Text.literal(zh).append(Text.literal(" §8/ §7" + en));
    }

    /** 调试输出：双语前缀 + 一段可翻译明细（例如支付失败原因）。 */
    private static Text biAppend(String zh, String en, Text detail) {
        return bi(zh, en).copy().append(detail);
    }

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                dispatcher.register(root()));
    }

    private static LiteralArgumentBuilder<ServerCommandSource> root() {
        LiteralArgumentBuilder<ServerCommandSource> society = CommandManager.literal("society")
                .requires(src -> src.hasPermissionLevel(2));

        society.then(clerk());
        society.then(trade());
        society.then(money());
        society.then(company());
        society.then(policy());
        society.then(CommandManager.literal("reload").executes(ctx -> {
            SocietyConfig cfg = SocietyConfig.reload();
            DebugFlags.syncFromConfig();
            int n = SteelCloudServices.get(SalePolicyService.class).reload();
            ctx.getSource().sendFeedback(() -> bi(
                    "配置已重载；白名单物品 " + n + " 项（market.window=" + cfg.marketWindow + "）",
                    "Config reloaded; whitelisted " + n + " items (market.window=" + cfg.marketWindow + ")"), false);
            return n;
        }));
        society.then(CommandManager.literal("limits")
                .then(CommandManager.argument("item", StringArgumentType.string())
                        .executes(ctx -> {
                            ServerPlayerEntity player = ctx.getSource().getPlayerOrThrow();
                            Identifier id = Identifier.tryParse(
                                    StringArgumentType.getString(ctx, "item"));
                            Item item = id == null ? net.minecraft.item.Items.AIR
                                    : Registries.ITEM.get(id);
                            var quota = SteelCloudServices.find(
                                    com.steelcloud.core.api.trade.TradeQuotaService.class).orElse(null);
                            if (quota == null || item == net.minecraft.item.Items.AIR) {
                                ctx.getSource().sendError(bi("名额服务未加载或物品未知",
                                        "Quota service missing or unknown item"));
                                return 0;
                            }
                            int capBuy = quota.dailyLimitBuy(item);
                            int capSell = quota.dailyLimitSell(item);
                            int usedBuy = TradeQuotaServiceImpl.usedToday(player, item, true);
                            int usedSell = TradeQuotaServiceImpl.usedToday(player, item, false);
                            ctx.getSource().sendFeedback(() -> bi(
                                    Registries.ITEM.getId(item) + " 第 " + TradeQuotaServiceImpl.today(
                                            ctx.getSource().getServer()) + " 日：买 "
                                            + usedBuy + "/" + capBuy + "，卖 " + usedSell + "/" + capSell,
                                    Registries.ITEM.getId(item) + " day "
                                            + TradeQuotaServiceImpl.today(ctx.getSource().getServer())
                                            + ": bought " + usedBuy + "/" + capBuy
                                            + ", sold " + usedSell + "/" + capSell), false);
                            return 1;
                        })));
        society.then(CommandManager.literal("price")
                .then(CommandManager.argument("item", StringArgumentType.string())
                        .executes(ctx -> {
                            Identifier id = Identifier.tryParse(
                                    StringArgumentType.getString(ctx, "item"));
                            Item item = id == null ? net.minecraft.item.Items.AIR
                                    : Registries.ITEM.get(id);
                            if (item == net.minecraft.item.Items.AIR) {
                                ctx.getSource().sendError(bi("未知物品", "Unknown item"));
                                return 0;
                            }
                            var table = SteelCloudServices.find(
                                    com.steelcloud.core.api.economy.PriceTableService.class).orElse(null);
                            if (table == null) {
                                ctx.getSource().sendError(bi("物价表未加载", "Price table not loaded"));
                                return 0;
                            }
                            var stack = new net.minecraft.item.ItemStack(item);
                            var buyOpt = table.getBuyPrice(stack);
                            var sellOpt = table.getSellPrice(stack);
                            String buyText = buyOpt.isPresent() ? Long.toString(buyOpt.getAsLong()) : "不卖";
                            String sellText = sellOpt.isPresent() ? Long.toString(sellOpt.getAsLong()) : "不收";
                            ctx.getSource().sendFeedback(() -> bi(
                                    Registries.ITEM.getId(item) + "：政府卖价 " + buyText
                                            + " / 收购价 " + sellText
                                            + "（表 v" + table.getTableVersion() + "）",
                                    Registries.ITEM.getId(item) + ": gov sells " + buyText
                                            + " / buys " + sellText
                                            + " (table v" + table.getTableVersion() + ")"), false);
                            return 1;
                        })));
        society.then(CommandManager.literal("unlock")
                .executes(ctx -> {
                    var server = ctx.getSource().getServer();
                    var candidates = UnlockScheduler.candidates(server);
                    ctx.getSource().sendFeedback(() -> bi(
                            "候选 " + candidates.size() + " 项", candidates.size() + " candidates"), false);
                    return candidates.size();
                })
                .then(CommandManager.literal("interval")
                        .then(CommandManager.argument("ticks", LongArgumentType.longArg(200L, 20_000_000L))
                                .executes(ctx -> {
                                    long ticks = LongArgumentType.getLong(ctx, "ticks");
                                    SocietyConfig updated = SocietyConfig.setUnlockInterval(ticks);
                                    UnlockScheduler.resetTimer();
                                    ctx.getSource().sendFeedback(() -> bi(
                                            "定时解锁周期已设为 " + updated.unlockIntervalTicks
                                                    + " tick 并写入配置文件",
                                            "Unlock interval set to " + updated.unlockIntervalTicks
                                                    + " ticks (saved to config)"), true);
                                    return 1;
                                })))
                .then(CommandManager.literal("force").executes(ctx -> {
                    var picked = UnlockScheduler.unlockOne(ctx.getSource().getServer());
                    if (picked == null) {
                        ctx.getSource().sendError(bi("没有可解锁的候选", "No candidates to unlock"));
                        return 0;
                    }
                    ctx.getSource().sendFeedback(() -> bi(
                            "已解锁 " + Registries.ITEM.getId(picked),
                            "Unlocked " + Registries.ITEM.getId(picked)), false);
                    return 1;
                })));
        society.then(CommandManager.literal("config").executes(ctx -> {
            for (String line : SocietyConfig.get().describe()) {
                ctx.getSource().sendFeedback(() -> Text.literal(line), false);
            }
            return 1;
        }));
        society.then(CommandManager.literal("debug")
                .then(CommandManager.literal("known").executes(ctx -> {
                    int n = SteelCloudServices.get(ItemKnowledgeService.class).knownCount();
                    ctx.getSource().sendFeedback(() -> bi("已知物品：" + n, "Known items: " + n), false);
                    return n;
                }))
                .then(CommandManager.literal("know")
                        .then(CommandManager.argument("item", StringArgumentType.string())
                                .executes(ctx -> {
                                    Identifier id = Identifier.tryParse(
                                            StringArgumentType.getString(ctx, "item"));
                                    Item item = id == null ? net.minecraft.item.Items.AIR
                                            : Registries.ITEM.get(id);
                                    if (item == net.minecraft.item.Items.AIR) {
                                        ctx.getSource().sendError(bi("未知物品",
                                                "Unknown item"));
                                        return 0;
                                    }
                                    SteelCloudServices.get(ItemKnowledgeService.class).markKnown(item);
                                    ctx.getSource().sendFeedback(() -> bi(
                                            "已标记已知：" + Registries.ITEM.getId(item),
                                            "Marked known: " + Registries.ITEM.getId(item)), false);
                                    return 1;
                                })))
                .then(CommandManager.literal("sell")
                        .executes(ctx -> {
                            ctx.getSource().sendFeedback(() -> bi(
                                    "售卖列表调试：" + (DebugFlags.sellList() ? "开" : "关")
                                            + "（/steelcloud society debug sell on|off）",
                                    "Sell-list debug: " + (DebugFlags.sellList() ? "on" : "off")
                                            + " (/steelcloud society debug sell on|off)"), false);
                            return 1;
                        })
                        .then(CommandManager.literal("on").executes(ctx -> setSellDebug(ctx, true)))
                        .then(CommandManager.literal("off").executes(ctx -> setSellDebug(ctx, false))))
                .then(CommandManager.literal("highlight")
                        .executes(ctx -> {
                            ctx.getSource().sendFeedback(() -> bi(
                                    "方块高亮：/steelcloud society debug highlight on|off（仅对自己生效）",
                                    "Block highlight: /steelcloud society debug highlight on|off (self only)"), false);
                            return 1;
                        })
                        .then(CommandManager.literal("on").executes(ctx -> setHighlight(ctx, true)))
                        .then(CommandManager.literal("off").executes(ctx -> setHighlight(ctx, false)))));

        return CommandManager.literal("steelcloud").then(society);
    }

    private static int setSellDebug(CommandContext<ServerCommandSource> ctx, boolean on) {
        DebugFlags.setSellList(on);
        ctx.getSource().sendFeedback(() -> bi(
                "售卖列表调试已" + (on ? "开启" : "关闭")
                        + "（日志前缀 [sell-debug]，不影响玩法；/reload 会回到配置 debug.sell_list）",
                "Sell-list debug " + (on ? "enabled" : "disabled")
                        + " (log prefix [sell-debug]; /reload restores debug.sell_list)"), true);
        return 1;
    }

    private static int setHighlight(CommandContext<ServerCommandSource> ctx, boolean on)
            throws CommandSyntaxException {
        ServerPlayerEntity player = ctx.getSource().getPlayerOrThrow();
        DebugFlags.setHighlighted(player.getUuid(), on);
        SocietyNet.sendHighlight(player, on);
        ctx.getSource().sendFeedback(() -> bi(
                on ? "已在该玩家视角中高亮售货员的工作方块与柜台（附魔纹理）" : "已关闭方块高亮",
                on ? "Highlighted clerk workstation and counter (enchanted glint)"
                        : "Block highlight off"), false);
        return 1;
    }

    private static LiteralArgumentBuilder<ServerCommandSource> clerk() {
        return CommandManager.literal("clerk")
                .then(CommandManager.literal("spawn")
                        // 政府售货员：/steelcloud society clerk spawn treasury
                        .then(CommandManager.literal(SocietyIds.DEPT_TREASURY)
                                .executes(ctx -> spawnClerk(ctx, SocietyIds.DEPT_TREASURY, null)))
                        // 企业售货员：/steelcloud society clerk spawn company <企业名|UUID>
                        .then(CommandManager.literal(SocietyIds.DEPT_COMPANY)
                                .then(CommandManager.argument("company", StringArgumentType.string())
                                        .suggests(SocietyCommand::suggestCompanies)
                                        .executes(ctx -> spawnClerk(ctx, SocietyIds.DEPT_COMPANY,
                                                StringArgumentType.getString(ctx, "company"))))))
                .then(CommandManager.literal("list").executes(SocietyCommand::listClerks))
                .then(CommandManager.literal("restock")
                        .then(CommandManager.argument("id", StringArgumentType.word())
                                .executes(SocietyCommand::restockClerk)))
                .then(CommandManager.literal("remove")
                        .then(CommandManager.argument("id", StringArgumentType.word())
                                .executes(SocietyCommand::removeClerk)));
    }

    /** 企业参数：名称或 UUID，带补全。 */
    private static RequiredArgumentBuilder<ServerCommandSource, String> companyArg() {
        return CommandManager.argument("company", StringArgumentType.string())
                .suggests(SocietyCommand::suggestCompanies);
    }

    private static LiteralArgumentBuilder<ServerCommandSource> company() {
        return CommandManager.literal("company")
                .then(CommandManager.literal("create")
                        .then(CommandManager.argument("name", StringArgumentType.word())
                                .then(CommandManager.argument("capital", LongArgumentType.longArg(0))
                                        .executes(SocietyCommand::createCompany))))
                .then(CommandManager.literal("create-free")
                        .then(CommandManager.argument("name", StringArgumentType.word())
                                .then(CommandManager.argument("capital", LongArgumentType.longArg(0))
                                        .executes(SocietyCommand::createCompanyFree))))
                .then(CommandManager.literal("list").executes(ctx -> {
                    var all = SteelCloudServices.get(CompanyService.class).getAll();
                    for (var c : all) {
                        ctx.getSource().sendFeedback(() -> Text.literal(
                                c.name() + " | 资产/assets " + c.assets() + " | 所有者/owner " + c.owner()
                                        + " | id " + c.id()),
                                false);
                    }
                    return all.size();
                }))
                // 发一张营业执照给自己：/steelcloud society company license <企业名|UUID>
                .then(CommandManager.literal("license")
                        .then(companyArg()
                                .executes(SocietyCommand::giveLicense)))
                // ---- 以下为企业相关的测试/运维命令，全部要求 OP ----
                .then(CommandManager.literal("info")
                        .then(companyArg()
                                .executes(SocietyCommand::companyInfo)))
                .then(CommandManager.literal("assets")
                        .then(companyArg()
                                .then(CommandManager.literal("add")
                                        .then(CommandManager.argument("amount", LongArgumentType.longArg(0))
                                                .executes(ctx -> changeAssets(ctx, true))))
                                .then(CommandManager.literal("remove")
                                        .then(CommandManager.argument("amount", LongArgumentType.longArg(0))
                                                .executes(ctx -> changeAssets(ctx, false))))))
                .then(CommandManager.literal("stock")
                        .then(companyArg()
                                .then(CommandManager.argument("item", IdentifierArgumentType.identifier())
                                        .then(CommandManager.literal("add")
                                                .then(CommandManager.argument("count", LongArgumentType.longArg(1))
                                                        .executes(ctx -> changeStock(ctx, true))))
                                        .then(CommandManager.literal("remove")
                                                .then(CommandManager.argument("count", LongArgumentType.longArg(1))
                                                        .executes(ctx -> changeStock(ctx, false)))))))
                .then(CommandManager.literal("price")
                        .then(companyArg()
                                .then(CommandManager.argument("item", IdentifierArgumentType.identifier())
                                        .then(CommandManager.argument("price", LongArgumentType.longArg(0))
                                                .executes(SocietyCommand::setCompanyPrice)))));
    }

    /** 白名单：add / remove / list / reload。 */
    private static LiteralArgumentBuilder<ServerCommandSource> policy() {
        return CommandManager.literal("policy")
                .then(CommandManager.literal("add")
                        .then(CommandManager.argument("itemId", IdentifierArgumentType.identifier())
                                .executes(ctx -> {
                                    Identifier id = IdentifierArgumentType.getIdentifier(ctx, "itemId");
                                    SteelCloudServices.get(SalePolicyService.class).addItem(id);
                                    ctx.getSource().sendFeedback(() -> bi(
                                            "已加入白名单（仅本次运行）：" + id,
                                            "Added to whitelist (this session only): " + id), false);
                                    return 1;
                                })))
                .then(CommandManager.literal("remove")
                        .then(CommandManager.argument("itemId", IdentifierArgumentType.identifier())
                                .executes(ctx -> {
                                    Identifier id = IdentifierArgumentType.getIdentifier(ctx, "itemId");
                                    boolean ok = SteelCloudServices.get(SalePolicyService.class).removeItem(id);
                                    ctx.getSource().sendFeedback(() -> bi(
                                            ok ? "已从白名单移除：" + id : "该 id 不在白名单里：" + id,
                                            ok ? "Removed from whitelist: " + id
                                                    : "Id not whitelisted: " + id), false);
                                    return ok ? 1 : 0;
                                })))
                .then(CommandManager.literal("list").executes(ctx -> {
                    var items = SteelCloudServices.get(SalePolicyService.class).whitelistedItems();
                    ctx.getSource().sendFeedback(() -> bi(
                            "白名单物品共 " + items.size() + " 项",
                            "Whitelisted items: " + items.size()), false);
                    for (Identifier id : items) {
                        ctx.getSource().sendFeedback(() -> Text.literal("  " + id), false);
                    }
                    return items.size();
                }))
                .then(CommandManager.literal("reload").executes(ctx -> {
                    int n = SteelCloudServices.get(SalePolicyService.class).reload();
                    ctx.getSource().sendFeedback(() -> bi(
                            "白名单已重载，物品条目 " + n + " 项",
                            "Whitelist reloaded: " + n + " items"), false);
                    return n;
                }));
    }

    /**
     * 钱相关的调试入口，等价于 GUI 里能看到/能做到的三件事：
     * 看自己还有多少钱、看政府账上有多少钱、拿一笔测试用的钱。
     */
    private static LiteralArgumentBuilder<ServerCommandSource> money() {
        return CommandManager.literal("money")
                .then(CommandManager.literal("balance").executes(SocietyCommand::showBalance))
                .then(CommandManager.literal("treasury").executes(SocietyCommand::showTreasury))
                .then(CommandManager.literal("give")
                        .then(CommandManager.argument("amount", LongArgumentType.longArg(1, 100_000))
                                .executes(SocietyCommand::giveMoney)));
    }

    private static int showBalance(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
        ServerPlayerEntity player = ctx.getSource().getPlayerOrThrow();
        long account = 0L;
        var economy = SteelCloudServices.find(EconomyService.class);
        if (economy.isPresent() && economy.get().hasAccount(player.getUuid())) {
            account = economy.get().getBalance(player.getUuid());
        }
        long cash = cashInHand(player);
        final long acc = account;
        final long hand = cash;
        ctx.getSource().sendFeedback(() -> bi(
                "账面 " + acc + " CHB；手上现金 " + hand + " CHB；合计 " + (acc + hand),
                "Account " + acc + " CHB; cash " + hand + " CHB; total " + (acc + hand)), false);
        return 1;
    }

    private static int showTreasury(CommandContext<ServerCommandSource> ctx) {
        var economy = SteelCloudServices.find(EconomyService.class);
        long balance = economy.map(service -> {
            service.ensureAccount(SocietyIds.GOVERNMENT);
            return service.getBalance(SocietyIds.GOVERNMENT);
        }).orElse(0L);
        ctx.getSource().sendFeedback(() -> bi("政府账户：" + balance + " CHB",
                "Treasury: " + balance + " CHB"), false);
        return 1;
    }

    private static int giveMoney(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
        ServerPlayerEntity player = ctx.getSource().getPlayerOrThrow();
        long amount = LongArgumentType.getLong(ctx, "amount");
        PaymentResult result = SteelCloudServices.get(PaymentService.class)
                .refund(player, SocietyIds.CURRENCY, amount, "debug-give");
        if (!(result instanceof PaymentResult.Success)) {
            ctx.getSource().sendError(biAppend("发放失败：", "Grant failed: ",
                    SteelCloudServices.get(TradeService.class).describe(result)));
            return 0;
        }
        ctx.getSource().sendFeedback(() -> bi("已发放 " + amount + " CHB（现金）",
                "Granted " + amount + " CHB (cash)"), false);
        return 1;
    }

    /** 手上现金总额，按当前货币的实物面额统计。 */
    private static long cashInHand(ServerPlayerEntity player) {
        CurrencySpec spec = SteelCloudServices.get(CurrencyService.class)
                .getCurrency(SocietyIds.CURRENCY).orElse(null);
        if (spec == null) {
            return 0L;
        }
        return com.steelcloud.core.impl.currency.Wallet.scan(player.getInventory(), spec).totalValue();
    }

    /**
     * 交易调试入口：{@code /steelcloud society trade [list]} 看货架，{@code trade buy <物品> <数量>} 下单。
     *
     * <p>服务端交易逻辑（{@link TradeService}）与 GUI 走的是同一条路径，所以这里下单能完整验证
     * 定价、收款、找零、扣库存、入账五件事，GUI 上线后命令仍保留作回归手段。
     */
    private static LiteralArgumentBuilder<ServerCommandSource> trade() {
        LiteralArgumentBuilder<ServerCommandSource> trade = CommandManager.literal("trade")
                .executes(SocietyCommand::shelf)
                .then(CommandManager.literal("list").executes(SocietyCommand::shelf))
                .then(CommandManager.literal("buy")
                        .then(CommandManager.argument("item", StringArgumentType.string())
                                .suggests((ctx, builder) -> {
                                    SalespersonEntity clerk = nearestClerkQuietly(ctx.getSource());
                                    if (clerk != null) {
                                        clerk.stock().keySet().forEach(item ->
                                                builder.suggest(Registries.ITEM.getId(item).toString()));
                                    }
                                    return builder.buildFuture();
                                })
                                .then(CommandManager.argument("count", IntegerArgumentType.integer(1, 4096))
                                        .executes(SocietyCommand::buy))))
                .then(CommandManager.literal("sell")
                        .then(CommandManager.argument("item", StringArgumentType.string())
                                .suggests((ctx, builder) -> {
                                    SalespersonEntity clerk = nearestClerkQuietly(ctx.getSource());
                                    if (clerk != null) {
                                        clerk.stock().keySet().forEach(item ->
                                                builder.suggest(Registries.ITEM.getId(item).toString()));
                                    }
                                    return builder.buildFuture();
                                })
                                .then(CommandManager.argument("count", IntegerArgumentType.integer(1, 4096))
                                        .executes(SocietyCommand::sell))))
                .then(CommandManager.literal("price")
                        .then(CommandManager.argument("item", StringArgumentType.string())
                                .executes(SocietyCommand::price)));
        return trade;
    }

    private static int shelf(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
        ServerPlayerEntity player = ctx.getSource().getPlayerOrThrow();
        SalespersonEntity clerk = nearestClerk(ctx.getSource());
        if (clerk == null) {
            ctx.getSource().sendError(bi("附近 8 格内没有售货员", "No salesperson within 8 blocks"));
            return 0;
        }
        SteelCloudServices.get(TradeService.class).sendShelf(player, clerk);
        return 1;
    }

    private static int buy(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
        ServerPlayerEntity player = ctx.getSource().getPlayerOrThrow();
        SalespersonEntity clerk = nearestClerk(ctx.getSource());
        if (clerk == null) {
            ctx.getSource().sendError(bi("附近 8 格内没有售货员", "No salesperson within 8 blocks"));
            return 0;
        }
        Identifier id = Identifier.tryParse(StringArgumentType.getString(ctx, "item"));
        Item item = id == null ? net.minecraft.item.Items.AIR : Registries.ITEM.get(id);
        if (item == net.minecraft.item.Items.AIR) {
            ctx.getSource().sendError(bi("未知物品：" + StringArgumentType.getString(ctx, "item"),
                    "Unknown item: " + StringArgumentType.getString(ctx, "item")));
            return 0;
        }
        int count = IntegerArgumentType.getInteger(ctx, "count");
        TradeOutcome outcome = SteelCloudServices.get(TradeService.class)
                .buy(player, clerk, item, count);
        if (!outcome.ok()) {
            ctx.getSource().sendError(biAppend("交易失败：", "Trade failed: ", outcome.detail()));
            return 0;
        }
        ctx.getSource().sendFeedback(() -> bi("成交 " + outcome.count() + " 件，单价 "
                        + outcome.unitPrice() + "，合计 " + outcome.total()
                        + "（剩余库存 " + clerk.stockOf(item) + "）",
                "Bought " + outcome.count() + " @ " + outcome.unitPrice()
                        + " = " + outcome.total() + " (stock left " + clerk.stockOf(item) + ")"), false);
        return 1;
    }

    /** 收购：把背包里的物品按物价表 sell 价卖给柜台（会校验「曾经拥有过」与政府账面）。 */
    private static int sell(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
        ServerPlayerEntity player = ctx.getSource().getPlayerOrThrow();
        SalespersonEntity clerk = nearestClerk(ctx.getSource());
        if (clerk == null) {
            ctx.getSource().sendError(bi("附近 8 格内没有售货员", "No salesperson within 8 blocks"));
            return 0;
        }
        Identifier id = Identifier.tryParse(StringArgumentType.getString(ctx, "item"));
        Item item = id == null ? net.minecraft.item.Items.AIR : Registries.ITEM.get(id);
        if (item == net.minecraft.item.Items.AIR) {
            ctx.getSource().sendError(bi("未知物品：" + StringArgumentType.getString(ctx, "item"),
                    "Unknown item: " + StringArgumentType.getString(ctx, "item")));
            return 0;
        }
        int count = IntegerArgumentType.getInteger(ctx, "count");
        TradeOutcome outcome = SteelCloudServices.get(TradeService.class)
                .sell(player, clerk, item, count);
        if (!outcome.ok()) {
            ctx.getSource().sendError(biAppend("收购失败：", "Purchase failed: ", outcome.detail()));
            return 0;
        }
        ctx.getSource().sendFeedback(() -> bi("收购 " + outcome.count() + " 件，单价 "
                        + outcome.unitPrice() + "，合计 " + outcome.total(),
                "Sold " + outcome.count() + " @ " + outcome.unitPrice()
                        + " = " + outcome.total()), false);
        return 1;
    }

    /** 查一件物品在柜台的买价 / 收购价（物价表口径）。 */
    private static int price(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
        SalespersonEntity clerk = nearestClerk(ctx.getSource());
        if (clerk == null) {
            ctx.getSource().sendError(bi("附近 8 格内没有售货员", "No salesperson within 8 blocks"));
            return 0;
        }
        Identifier id = Identifier.tryParse(StringArgumentType.getString(ctx, "item"));
        Item item = id == null ? net.minecraft.item.Items.AIR : Registries.ITEM.get(id);
        if (item == net.minecraft.item.Items.AIR) {
            ctx.getSource().sendError(bi("未知物品：" + StringArgumentType.getString(ctx, "item"),
                    "Unknown item: " + StringArgumentType.getString(ctx, "item")));
            return 0;
        }
        var trade = SteelCloudServices.get(TradeService.class);
        long buyPrice = trade.unitPrice(clerk, item);
        long sellPrice = trade.sellPrice(clerk, item);
        ctx.getSource().sendFeedback(() -> bi("买价 " + buyPrice + " / 收购价 " + sellPrice,
                "Buy " + buyPrice + " / Sell " + sellPrice), false);
        return 1;
    }

    /** 最近 8 格内的售货员；没有返回 null。 */
    private static SalespersonEntity nearestClerk(ServerCommandSource source) throws CommandSyntaxException {
        ServerPlayerEntity player = source.getPlayerOrThrow();
        return nearestClerk(player);
    }

    private static SalespersonEntity nearestClerkQuietly(ServerCommandSource source) {
        ServerPlayerEntity player = source.getPlayer();
        return player == null ? null : nearestClerk(player);
    }

    private static SalespersonEntity nearestClerk(ServerPlayerEntity player) {
        SalespersonEntity best = null;
        double bestDistance = 64.0D; // 8 格
        for (Entity entity : player.getServerWorld().iterateEntities()) {
            if (entity instanceof SalespersonEntity clerk) {
                double distance = clerk.squaredDistanceTo(player);
                if (distance <= bestDistance) {
                    bestDistance = distance;
                    best = clerk;
                }
            }
        }
        return best;
    }

    private static int spawnClerk(CommandContext<ServerCommandSource> ctx, String department,
                                   String companyRaw) throws CommandSyntaxException {
        ServerPlayerEntity player = ctx.getSource().getPlayerOrThrow();
        BlockPos workstation = player.getBlockPos().down();
        BlockPos counter = workstation.east(2);

        UUID companyId = null;
        if (SocietyIds.DEPT_COMPANY.equals(department)) {
            CompanyRecord company = resolveCompanyForPlayer(ctx, companyRaw);
            companyId = company.id();
        }

        UUID id = SteelCloudServices.get(SalespersonService.class)
                .spawn(player.getServerWorld(), workstation, counter, department, companyId);
        if (id == null) {
            ctx.getSource().sendError(bi("生成失败", "Spawn failed"));
            return 0;
        }
        String owner = SocietyIds.DEPT_COMPANY.equals(department)
                ? "company " + companyId : "government";
        ctx.getSource().sendFeedback(() -> bi("已生成售货员 " + id + "（归属：" + owner + "）",
                "Spawned salesperson " + id + " (owner: " + owner + ")"), false);
        return 1;
    }

    /** 企业参数的补全：所有企业名。 */
    private static java.util.concurrent.CompletableFuture<com.mojang.brigadier.suggestion.Suggestions>
            suggestCompanies(CommandContext<ServerCommandSource> ctx,
                             com.mojang.brigadier.suggestion.SuggestionsBuilder builder) {
        for (CompanyRecord r : SteelCloudServices.get(CompanyService.class).getAll()) {
            builder.suggest(r.name());
        }
        return builder.buildFuture();
    }

    /** 解析企业参数（名称或 UUID），顺带做操作权限校验；失败时直接抛命令异常并列出候选。 */
    private static CompanyRecord resolveCompanyForPlayer(CommandContext<ServerCommandSource> ctx,
                                                         String raw) throws CommandSyntaxException {
        Optional<CompanyRecord> found = ((CompanyServiceImpl) SteelCloudServices.get(CompanyService.class))
                .resolve(raw);
        if (found.isEmpty()) {
            StringBuilder sb = new StringBuilder();
            for (CompanyRecord r : SteelCloudServices.get(CompanyService.class).getAll()) {
                sb.append(r.name()).append(' ');
            }
            throw new net.minecraft.command.CommandException(
                    bi("找不到企业「" + raw + "」，现有：", "Company not found: " + raw + "; existing: ")
                            .copy().append(Text.literal(sb.toString().trim())));
        }
        ServerPlayerEntity player = ctx.getSource().getPlayerOrThrow();
        if (!CompanyAccess.canOperate(player, found.get())) {
            throw new net.minecraft.command.CommandException(
                    bi("你不是「" + found.get().name() + "」的创建者，不能操作它",
                            "You are not the founder of " + found.get().name()));
        }
        return found.get();
    }

    private static int companyInfo(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
        CompanyRecord c = resolveCompanyForPlayer(ctx, StringArgumentType.getString(ctx, "company"));
        var service = SteelCloudServices.get(CompanyService.class);
        int stockTotal = 0;
        StringBuilder stock = new StringBuilder();
        for (net.minecraft.item.Item item : net.minecraft.registry.Registries.ITEM) {
            int n = service.stockOf(c.id(), item);
            if (n > 0) {
                stockTotal += n;
                if (stock.length() < 120) {
                    stock.append(net.minecraft.registry.Registries.ITEM.getId(item).getPath())
                            .append('×').append(n).append(' ');
                }
            }
        }
        final int total = stockTotal;
        final String head = stock.toString().trim();
        ctx.getSource().sendFeedback(() -> Text.literal(
                "企业/company " + c.name() + "｜id " + c.id() + "｜所有者/owner " + c.owner()
                        + "｜账面资产/assets " + c.assets() + "｜库存/stock " + total
                        + (head.isEmpty() ? "" : "（" + head + "…）")), false);
        return 1;
    }

    private static int changeAssets(CommandContext<ServerCommandSource> ctx, boolean add)
            throws CommandSyntaxException {
        CompanyRecord c = resolveCompanyForPlayer(ctx, StringArgumentType.getString(ctx, "company"));
        long amount = LongArgumentType.getLong(ctx, "amount");
        boolean ok = add
                ? SteelCloudServices.get(CompanyService.class).depositAssets(c.id(), amount)
                : SteelCloudServices.get(CompanyService.class).withdrawAssets(c.id(), amount);
        long now = SteelCloudServices.get(CompanyService.class).assets(c.id());
        ctx.getSource().sendFeedback(() -> bi(
                (ok ? "已" : "未") + (add ? "增加" : "减少") + " " + amount
                        + "，当前账面资产 " + now,
                (ok ? "Done: " : "Failed: ") + (add ? "added " : "removed ") + amount
                        + ", assets now " + now), false);
        return ok ? 1 : 0;
    }

    private static int changeStock(CommandContext<ServerCommandSource> ctx, boolean add)
            throws CommandSyntaxException {
        CompanyRecord c = resolveCompanyForPlayer(ctx, StringArgumentType.getString(ctx, "company"));
        Identifier itemId = IdentifierArgumentType.getIdentifier(ctx, "item");
        int count = (int) Math.min(Integer.MAX_VALUE, LongArgumentType.getLong(ctx, "count"));
        net.minecraft.item.Item item = net.minecraft.registry.Registries.ITEM.get(itemId);
        if (item == net.minecraft.item.Items.AIR) {
            ctx.getSource().sendError(bi("未知物品：" + itemId, "Unknown item: " + itemId));
            return 0;
        }
        var service = SteelCloudServices.get(CompanyService.class);
        boolean ok = add ? service.addStock(c.id(), item, count) : service.removeStock(c.id(), item, count);
        int now = service.stockOf(c.id(), item);
        ctx.getSource().sendFeedback(() -> bi(
                (ok ? "已" : "未") + (add ? "入" : "出") + "库 " + itemId + " ×" + count
                        + "，当前 " + now,
                (ok ? "Stocked " : "Failed to stock ") + itemId + " ×" + count
                        + ", now " + now), false);
        return ok ? 1 : 0;
    }

    private static int setCompanyPrice(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
        CompanyRecord c = resolveCompanyForPlayer(ctx, StringArgumentType.getString(ctx, "company"));
        Identifier itemId = IdentifierArgumentType.getIdentifier(ctx, "item");
        long price = LongArgumentType.getLong(ctx, "price");
        net.minecraft.item.Item item = net.minecraft.registry.Registries.ITEM.get(itemId);
        if (item == net.minecraft.item.Items.AIR) {
            ctx.getSource().sendError(bi("未知物品：" + itemId, "Unknown item: " + itemId));
            return 0;
        }
        SteelCloudServices.get(CompanyService.class).setPrice(c.id(), item, price);
        ctx.getSource().sendFeedback(() -> bi(
                "已设 " + c.name() + " 的 " + itemId + " 自定价为 " + price,
                "Set price of " + itemId + " for " + c.name() + " to " + price), false);
        return 1;
    }

    private static int removeClerk(CommandContext<ServerCommandSource> ctx) {
        UUID id;
        try {
            id = UUID.fromString(StringArgumentType.getString(ctx, "id"));
        } catch (IllegalArgumentException e) {
            ctx.getSource().sendError(bi("UUID 格式不对", "Malformed UUID"));
            return 0;
        }
        boolean ok = SteelCloudServices.get(SalespersonService.class).remove(id);
        ctx.getSource().sendFeedback(() -> bi(ok ? "已移除售货员 " + id : "未找到该售货员",
                ok ? "Removed salesperson " + id : "Salesperson not found"), false);
        return ok ? 1 : 0;
    }

    private static int listClerks(CommandContext<ServerCommandSource> ctx) {
        var list = SteelCloudServices.get(SalespersonService.class).list();
        ctx.getSource().sendFeedback(() -> bi("售货员共 " + list.size() + " 个",
                "Salespersons: " + list.size()), false);
        for (var s : list) {
            ctx.getSource().sendFeedback(() -> Text.literal(s.id() + " | " + s.department()
                    + " | 工位/workstation " + s.workstation().toShortString()
                    + " | 柜台/counter " + s.counter().toShortString()
                    + " | 在售/on-sale " + s.stockKinds()), false);
        }
        return list.size();
    }

    private static int restockClerk(CommandContext<ServerCommandSource> ctx) {
        UUID id;
        try {
            id = UUID.fromString(StringArgumentType.getString(ctx, "id"));
        } catch (IllegalArgumentException e) {
            ctx.getSource().sendError(bi("UUID 格式不对", "Malformed UUID"));
            return 0;
        }
        boolean ok = SteelCloudServices.get(SalespersonService.class).restockNow(id);
        ctx.getSource().sendFeedback(() -> bi(ok ? "已补货" : "未找到该售货员",
                ok ? "Restocked" : "Salesperson not found"), false);
        return ok ? 1 : 0;
    }

    private static int giveLicense(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
        CompanyRecord c = resolveCompanyForPlayer(ctx, StringArgumentType.getString(ctx, "company"));
        ServerPlayerEntity player = ctx.getSource().getPlayerOrThrow();
        SocietyActions.Result result = SocietyActions.issueLicense(player, c.id());
        if (!result.ok()) {
            ctx.getSource().sendError(result.text());
            return 0;
        }
        ctx.getSource().sendFeedback(result::text, false);
        return 1;
    }

    /** 与 GUI「创建企业」完全等效：同样的校验、同样的扣款与退款。 */
    private static int createCompany(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
        return createCompany(ctx, true);
    }

    /** 管理员造测试企业：与上面同一用例，只跳过“从玩家身上扣起始资金”这一步。 */
    private static int createCompanyFree(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
        return createCompany(ctx, false);
    }

    private static int createCompany(CommandContext<ServerCommandSource> ctx, boolean charge)
            throws CommandSyntaxException {
        ServerPlayerEntity player = ctx.getSource().getPlayerOrThrow();
        SocietyActions.Result result = SocietyActions.createCompany(player,
                StringArgumentType.getString(ctx, "name"), LongArgumentType.getLong(ctx, "capital"), charge);
        if (!result.ok()) {
            ctx.getSource().sendError(result.text());
            return 0;
        }
        ctx.getSource().sendFeedback(result::text, false);
        return 1;
    }
}
