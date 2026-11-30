package com.steelcloud.society.impl;

import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.steelcloud.core.api.SteelCloudServices;
import com.steelcloud.core.api.market.ItemKnowledgeService;
import com.steelcloud.core.api.market.SalePolicyService;
import com.steelcloud.core.api.society.CompanyService;
import com.steelcloud.core.api.society.SalespersonService;
import com.steelcloud.society.SocietyConfig;
import com.steelcloud.society.SocietyIds;
import com.steelcloud.society.content.BusinessLicenseItem;
import com.steelcloud.society.net.SocietyNet;
import java.util.UUID;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.command.argument.IdentifierArgumentType;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

/** 社会模块调试命令：/steelcloud society ... */
public final class SocietyCommand {
    private SocietyCommand() {}

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                dispatcher.register(root()));
    }

    private static LiteralArgumentBuilder<ServerCommandSource> root() {
        LiteralArgumentBuilder<ServerCommandSource> society = CommandManager.literal("society")
                .requires(src -> src.hasPermissionLevel(2));

        society.then(clerk());
        society.then(company());
        society.then(policy());
        society.then(CommandManager.literal("reload").executes(ctx -> {
            SocietyConfig cfg = SocietyConfig.reload();
            DebugFlags.syncFromConfig();
            int n = SteelCloudServices.get(SalePolicyService.class).reload();
            ctx.getSource().sendFeedback(() -> Text.literal(
                    "配置已重载；白名单物品 " + n + " 项（market.window=" + cfg.marketWindow + "）"), false);
            return n;
        }));
        society.then(CommandManager.literal("config").executes(ctx -> {
            for (String line : SocietyConfig.get().describe()) {
                ctx.getSource().sendFeedback(() -> Text.literal(line), false);
            }
            return 1;
        }));
        society.then(CommandManager.literal("debug")
                .then(CommandManager.literal("known").executes(ctx -> {
                    int n = SteelCloudServices.get(ItemKnowledgeService.class).knownCount();
                    ctx.getSource().sendFeedback(() -> Text.literal("已知物品：" + n), false);
                    return n;
                }))
                .then(CommandManager.literal("sell")
                        .executes(ctx -> {
                            ctx.getSource().sendFeedback(() -> Text.literal(
                                    "售卖列表调试：" + (DebugFlags.sellList() ? "开" : "关")
                                            + "（/steelcloud society debug sell on|off）"), false);
                            return 1;
                        })
                        .then(CommandManager.literal("on").executes(ctx -> setSellDebug(ctx, true)))
                        .then(CommandManager.literal("off").executes(ctx -> setSellDebug(ctx, false))))
                .then(CommandManager.literal("highlight")
                        .executes(ctx -> {
                            ctx.getSource().sendFeedback(() -> Text.literal(
                                    "方块高亮：/steelcloud society debug highlight on|off（仅对自己生效）"), false);
                            return 1;
                        })
                        .then(CommandManager.literal("on").executes(ctx -> setHighlight(ctx, true)))
                        .then(CommandManager.literal("off").executes(ctx -> setHighlight(ctx, false)))));

        return CommandManager.literal("steelcloud").then(society);
    }

    private static int setSellDebug(CommandContext<ServerCommandSource> ctx, boolean on) {
        DebugFlags.setSellList(on);
        ctx.getSource().sendFeedback(() -> Text.literal(
                "售卖列表调试已" + (on ? "开启" : "关闭")
                        + "（日志前缀 [sell-debug]，不影响玩法；/reload 会回到配置 debug.sell_list）"), true);
        return 1;
    }

    private static int setHighlight(CommandContext<ServerCommandSource> ctx, boolean on)
            throws CommandSyntaxException {
        ServerPlayerEntity player = ctx.getSource().getPlayerOrThrow();
        DebugFlags.setHighlighted(player.getUuid(), on);
        SocietyNet.sendHighlight(player, on);
        ctx.getSource().sendFeedback(() -> Text.literal(
                on ? "已在该玩家视角中高亮售货员的工作方块与柜台（附魔纹理）" : "已关闭方块高亮"), false);
        return 1;
    }

    private static LiteralArgumentBuilder<ServerCommandSource> clerk() {
        return CommandManager.literal("clerk")
                .then(CommandManager.literal("spawn")
                        .then(CommandManager.argument("department", StringArgumentType.word())
                                .executes(SocietyCommand::spawnClerk)))
                .then(CommandManager.literal("list").executes(SocietyCommand::listClerks))
                .then(CommandManager.literal("restock")
                        .then(CommandManager.argument("id", StringArgumentType.word())
                                .executes(SocietyCommand::restockClerk)));
    }

    private static LiteralArgumentBuilder<ServerCommandSource> company() {
        return CommandManager.literal("company")
                .then(CommandManager.literal("create")
                        .then(CommandManager.argument("name", StringArgumentType.word())
                                .then(CommandManager.argument("capital", LongArgumentType.longArg(0))
                                        .executes(SocietyCommand::createCompany))))
                .then(CommandManager.literal("list").executes(ctx -> {
                    var all = SteelCloudServices.get(CompanyService.class).getAll();
                    for (var c : all) {
                        ctx.getSource().sendFeedback(() -> Text.literal(
                                c.id() + " | " + c.name() + " | 资产 " + c.assets() + " | 所有者 " + c.owner()),
                                false);
                    }
                    return all.size();
                }))
                .then(CommandManager.literal("license")
                        .then(CommandManager.argument("companyId", StringArgumentType.word())
                                .executes(SocietyCommand::giveLicense)));
    }

    /** 白名单：add / remove / list / reload。 */
    private static LiteralArgumentBuilder<ServerCommandSource> policy() {
        return CommandManager.literal("policy")
                .then(CommandManager.literal("add")
                        .then(CommandManager.argument("itemId", IdentifierArgumentType.identifier())
                                .executes(ctx -> {
                                    Identifier id = IdentifierArgumentType.getIdentifier(ctx, "itemId");
                                    SteelCloudServices.get(SalePolicyService.class).addItem(id);
                                    ctx.getSource().sendFeedback(() -> Text.literal(
                                            "已加入白名单（仅本次运行）：" + id), false);
                                    return 1;
                                })))
                .then(CommandManager.literal("remove")
                        .then(CommandManager.argument("itemId", IdentifierArgumentType.identifier())
                                .executes(ctx -> {
                                    Identifier id = IdentifierArgumentType.getIdentifier(ctx, "itemId");
                                    boolean ok = SteelCloudServices.get(SalePolicyService.class).removeItem(id);
                                    ctx.getSource().sendFeedback(() -> Text.literal(
                                            ok ? "已从白名单移除：" + id : "该 id 不在白名单里：" + id), false);
                                    return ok ? 1 : 0;
                                })))
                .then(CommandManager.literal("list").executes(ctx -> {
                    var items = SteelCloudServices.get(SalePolicyService.class).whitelistedItems();
                    ctx.getSource().sendFeedback(() -> Text.literal(
                            "白名单物品共 " + items.size() + " 项"), false);
                    for (Identifier id : items) {
                        ctx.getSource().sendFeedback(() -> Text.literal("  " + id), false);
                    }
                    return items.size();
                }))
                .then(CommandManager.literal("reload").executes(ctx -> {
                    int n = SteelCloudServices.get(SalePolicyService.class).reload();
                    ctx.getSource().sendFeedback(() -> Text.literal(
                            "白名单已重载，物品条目 " + n + " 项"), false);
                    return n;
                }));
    }

    private static int spawnClerk(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
        ServerPlayerEntity player = ctx.getSource().getPlayerOrThrow();
        String department = StringArgumentType.getString(ctx, "department");
        BlockPos workstation = player.getBlockPos().down();
        BlockPos counter = workstation.east(2);
        UUID companyId = SocietyIds.DEPT_COMPANY.equals(department) ? UUID.randomUUID() : null;
        UUID id = SteelCloudServices.get(SalespersonService.class)
                .spawn(player.getServerWorld(), workstation, counter, department, companyId);
        if (id == null) {
            ctx.getSource().sendError(Text.literal("生成失败"));
            return 0;
        }
        ctx.getSource().sendFeedback(() -> Text.literal("已生成售货员 " + id), false);
        return 1;
    }

    private static int listClerks(CommandContext<ServerCommandSource> ctx) {
        var list = SteelCloudServices.get(SalespersonService.class).list();
        ctx.getSource().sendFeedback(() -> Text.literal("售货员共 " + list.size() + " 个"), false);
        for (var s : list) {
            ctx.getSource().sendFeedback(() -> Text.literal(s.id() + " | " + s.department()
                    + " | 工位 " + s.workstation().toShortString()
                    + " | 柜台 " + s.counter().toShortString()
                    + " | 现金 " + s.cashValue()), false);
        }
        return list.size();
    }

    private static int restockClerk(CommandContext<ServerCommandSource> ctx) {
        UUID id;
        try {
            id = UUID.fromString(StringArgumentType.getString(ctx, "id"));
        } catch (IllegalArgumentException e) {
            ctx.getSource().sendError(Text.literal("UUID 格式不对"));
            return 0;
        }
        boolean ok = SteelCloudServices.get(SalespersonService.class).restockNow(id);
        ctx.getSource().sendFeedback(() -> Text.literal(ok ? "已补货" : "未找到该售货员"), false);
        return ok ? 1 : 0;
    }

    private static int giveLicense(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
        UUID id = UUID.fromString(StringArgumentType.getString(ctx, "companyId"));
        ServerPlayerEntity player = ctx.getSource().getPlayerOrThrow();
        player.getInventory().offerOrDrop(BusinessLicenseItem.forCompany(id));
        ctx.getSource().sendFeedback(() -> Text.literal("已发放营业执照"), false);
        return 1;
    }

    private static int createCompany(CommandContext<ServerCommandSource> ctx) throws CommandSyntaxException {
        ServerPlayerEntity player = ctx.getSource().getPlayerOrThrow();
        String name = StringArgumentType.getString(ctx, "name");
        long capital = LongArgumentType.getLong(ctx, "capital");
        try {
            UUID id = SteelCloudServices.get(CompanyService.class)
                    .create(player.getUuid(), name, "", capital);
            player.getInventory().offerOrDrop(BusinessLicenseItem.forCompany(id));
            ctx.getSource().sendFeedback(() -> Text.literal("公司已创建：" + id), false);
            return 1;
        } catch (IllegalArgumentException e) {
            ctx.getSource().sendError(Text.literal(e.getMessage()));
            return 0;
        }
    }
}
