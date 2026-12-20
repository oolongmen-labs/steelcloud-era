package com.steelcloud.industry.command;

import com.mojang.brigadier.context.CommandContext;
import com.steelcloud.industry.content.DriveShaftBlockEntity;
import com.steelcloud.industry.content.FlywheelBlockEntity;
import com.steelcloud.industry.content.HydraulicPressBlockEntity;
import com.steelcloud.industry.content.MechanicalPort;
import com.steelcloud.industry.content.SteamEngineCoreBlockEntity;
import com.steelcloud.industry.content.SteamFurnace;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.command.argument.BlockPosArgumentType;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;

import java.util.List;

/**
 * 调试命令：
 * <pre>
 *   /steelcloud industry steam &lt;x y z&gt;   打印核心状态
 *   /steelcloud industry steam here       打印脚下/视线附近的核心状态
 * </pre>
 */
public final class IndustryCommand {
    private IndustryCommand() {}

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            var industry = CommandManager.literal("industry");
            industry.then(CommandManager.literal("steam")
                    .then(CommandManager.argument("pos", BlockPosArgumentType.blockPos())
                            .executes(ctx -> report(ctx, BlockPosArgumentType.getBlockPos(ctx, "pos"))))
                    .then(CommandManager.literal("here")
                            .executes(ctx -> report(ctx, BlockPos.ofFloored(ctx.getSource().getPosition())))));
            industry.then(CommandManager.literal("coupling")
                    .then(CommandManager.argument("pos", BlockPosArgumentType.blockPos())
                            .executes(ctx -> reportCoupling(ctx, BlockPosArgumentType.getBlockPos(ctx, "pos")))));
            industry.then(CommandManager.literal("flywheel")
                    .then(CommandManager.argument("pos", BlockPosArgumentType.blockPos())
                            .executes(ctx -> reportFlywheel(ctx, BlockPosArgumentType.getBlockPos(ctx, "pos")))));
            industry.then(CommandManager.literal("shaft")
                    .then(CommandManager.argument("pos", BlockPosArgumentType.blockPos())
                            .executes(ctx -> reportShaft(ctx, BlockPosArgumentType.getBlockPos(ctx, "pos")))));
            industry.then(CommandManager.literal("probe")
                    .then(CommandManager.argument("pos", BlockPosArgumentType.blockPos())
                            .executes(ctx -> reportProbe(ctx, BlockPosArgumentType.getBlockPos(ctx, "pos")))));
            industry.then(CommandManager.literal("press")
                    .then(CommandManager.literal("recipes")
                            .executes(ctx -> reportPressRecipes(ctx, BlockPos.ofFloored(ctx.getSource().getPosition()), true, 40)))
                    .then(CommandManager.argument("pos", BlockPosArgumentType.blockPos())
                            .executes(ctx -> reportPress(ctx, BlockPosArgumentType.getBlockPos(ctx, "pos")))
                            .then(CommandManager.literal("recipes")
                                    .executes(ctx -> reportPressRecipes(ctx,
                                            BlockPosArgumentType.getBlockPos(ctx, "pos"), false, 40)))));
            dispatcher.register(CommandManager.literal("steelcloud").then(industry));
        });
    }

    private static int reportFlywheel(CommandContext<ServerCommandSource> ctx, BlockPos pos) {
        ServerCommandSource source = ctx.getSource();
        if (!(source.getWorld().getBlockEntity(pos) instanceof FlywheelBlockEntity flywheel)) {
            source.sendError(Text.translatable("message.steelcloud-industry.command.no_flywheel", pos.toShortString()));
            return 0;
        }
        for (Text line : flywheel.statusLines()) {
            source.sendFeedback(() -> line, false);
        }
        return 1;
    }

    private static int reportProbe(CommandContext<ServerCommandSource> ctx, BlockPos pos) {
        ServerCommandSource source = ctx.getSource();
        List<net.minecraft.text.Text> lines = com.steelcloud.industry.net.IndustryProbe.collect(source.getWorld(), pos);
        if (lines.isEmpty()) {
            source.sendError(Text.translatable("message.steelcloud-industry.command.no_diagnostic", pos.toShortString()));
            return 0;
        }
        for (Text line : lines) {
            source.sendFeedback(() -> line, false);
        }
        return 1;
    }

    private static int reportShaft(CommandContext<ServerCommandSource> ctx, BlockPos pos) {
        ServerCommandSource source = ctx.getSource();
        if (!(source.getWorld().getBlockEntity(pos) instanceof DriveShaftBlockEntity shaft)) {
            source.sendError(Text.translatable("message.steelcloud-industry.command.no_shaft", pos.toShortString()));
            return 0;
        }
        for (Text line : shaft.statusLines()) {
            source.sendFeedback(() -> line, false);
        }
        return 1;
    }

    private static int reportPressRecipes(CommandContext<ServerCommandSource> ctx, BlockPos pos,
                                          boolean onlyMatching, int limit) {
        ServerCommandSource source = ctx.getSource();
        // 站在液压机旁：读它输入槽来过滤；不在旁边：直接列全部配方
        List<Text> lines;
        if (source.getWorld().getBlockEntity(pos) instanceof HydraulicPressBlockEntity press) {
            lines = press.recipeLines(onlyMatching, limit);
        } else {
            lines = HydraulicPressBlockEntity.recipeLines(source.getWorld(),
                    net.minecraft.item.ItemStack.EMPTY, false, limit);
        }
        for (Text line : lines) {
            source.sendFeedback(() -> line, false);
        }
        return lines.isEmpty() ? 0 : 1;
    }

    private static int reportPress(CommandContext<ServerCommandSource> ctx, BlockPos pos) {
        ServerCommandSource source = ctx.getSource();
        if (!(source.getWorld().getBlockEntity(pos) instanceof HydraulicPressBlockEntity press)) {
            source.sendError(Text.translatable("message.steelcloud-industry.command.no_press", pos.toShortString()));
            return 0;
        }
        for (Text line : press.statusLines()) {
            source.sendFeedback(() -> line, false);
        }
        return 1;
    }

    private static int reportCoupling(CommandContext<ServerCommandSource> ctx, BlockPos pos) {
        ServerCommandSource source = ctx.getSource();
        if (!(source.getWorld().getBlockEntity(pos) instanceof MechanicalPort port)) {
            source.sendError(Text.translatable("message.steelcloud-industry.command.no_coupling", pos.toShortString()));
            return 0;
        }
        source.sendFeedback(() -> Text.translatable("message.steelcloud-industry.mechanical_coupling.header")
                .formatted(Formatting.AQUA), false);
        for (Text line : port.statusLines()) {
            source.sendFeedback(() -> line, false);
        }
        return 1;
    }

    private static int report(CommandContext<ServerCommandSource> ctx, BlockPos pos) {
        ServerCommandSource source = ctx.getSource();
        if (!(source.getWorld().getBlockEntity(pos) instanceof SteamEngineCoreBlockEntity core)) {
            // 对锅炉使用同一条命令：直接读绑定关系，排查「为什么没有产出」时很有用
            if (source.getWorld().getBlockEntity(pos) instanceof SteamFurnace furnace) {
                BlockPos bound = furnace.steelcloud$getCorePos();
                source.sendFeedback(() -> bound == null
                        ? Text.translatable("message.steelcloud-industry.command.furnace_unbound")
                        : Text.translatable("message.steelcloud-industry.command.furnace_bound", bound.toShortString()),
                        false);
                return 1;
            }
            source.sendError(Text.translatable("message.steelcloud-industry.command.no_core", pos.toShortString()));
            return 0;
        }
        core.refreshStructure();
        source.sendFeedback(() -> Text.translatable("message.steelcloud-industry.steam.header")
                .formatted(Formatting.AQUA), false);
        for (Text line : core.statusLines()) {
            source.sendFeedback(() -> line, false);
        }
        return 1;
    }
}
