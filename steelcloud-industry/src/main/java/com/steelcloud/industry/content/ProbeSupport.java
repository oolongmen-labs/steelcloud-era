package com.steelcloud.industry.content;

import com.steelcloud.industry.water.OpenWaterCheck;
import com.steelcloud.industry.water.WaterNetwork;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.LeveledCauldronBlock;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;

/**
 * 没有方块实数的装置，也照样能被检测仪读到。
 *
 * <p>0.1.0 的检测仪只认 {@link DiagnosticProvider}（也就是只有带 BE 的装置），
 * 于是水管、传动轴中段、炼药锅、原版熔炉这些「没有 BE 但玩家一定会去照」的方块全是空白（问题⑧）。
 * 这里给它们补一份按需生成的读数：只在玩家真的指着它、且服务端限流通过时才算。
 */
public final class ProbeSupport {
    private ProbeSupport() {}

    /** 认不出来的方块返回 null。 */
    public static List<Text> describe(World world, BlockPos pos, BlockState state) {
        List<Text> lines = new ArrayList<>();
        if (state.getBlock() instanceof WaterPipeBlock) {
            describePipe(world, pos, state, lines);
            return lines;
        }
        if (state.getBlock() instanceof DriveShaftBlock && !(world.getBlockEntity(pos) instanceof DriveShaftBlockEntity)) {
            describeShaftMiddle(world, pos, state, lines);
            return lines;
        }
        if (state.getBlock() instanceof LeveledCauldronBlock || state.isOf(Blocks.CAULDRON)
                || state.isOf(Blocks.WATER_CAULDRON) || state.isOf(Blocks.LAVA_CAULDRON)
                || state.isOf(Blocks.POWDER_SNOW_CAULDRON)) {
            describeCauldron(world, pos, state, lines);
            return lines;
        }
        BlockEntity entity = world.getBlockEntity(pos);
        if (entity instanceof SteamFurnace furnace) {
            describeFurnace(world, pos, furnace, lines);
            return lines;
        }
        return null;
    }

    private static void describePipe(World world, BlockPos pos, BlockState state, List<Text> lines) {
        WaterNetwork.Result network = WaterNetwork.scan(world, pos);
        boolean touchesIntake = false;
        for (Direction direction : Direction.values()) {
            if (OpenWaterCheck.isIntake(world, pos.offset(direction))) {
                touchesIntake = true;
                break;
            }
        }
        if (!touchesIntake && !(world.getBlockState(pos.down(1)).getBlock() instanceof WaterPipeBlock)) {
            touchesIntake = OpenWaterCheck.isIntake(world, pos.down(2));
        }
        List<Direction> faces = WaterPipeBlock.connectedFaces(state);
        StringBuilder joined = new StringBuilder();
        for (Direction face : faces) {
            if (joined.length() > 0) {
                joined.append(", ");
            }
            joined.append(face.asString());
        }
        lines.add(Text.translatable("message.steelcloud-industry.probe.pipe",
                network.pipes(),
                yesNo(touchesIntake),
                network.intakes().size(),
                network.cauldrons().size()).formatted(Formatting.AQUA));
        lines.add(Text.translatable("message.steelcloud-industry.probe.pipe.faces",
                joined.length() == 0 ? "-" : joined.toString()).formatted(Formatting.GRAY));
    }

    private static void describeShaftMiddle(World world, BlockPos pos, BlockState state, List<Text> lines) {
        List<BlockPos> segment = ShaftSegments.collect(world, pos);
        String head = segment.isEmpty() ? "-" : segment.get(0).toShortString();
        String tail = segment.isEmpty() ? "-" : segment.get(segment.size() - 1).toShortString();
        boolean running = state.get(DriveShaftBlock.RUNNING);
        if (segment.size() > 1) {
            BlockPos last = segment.get(segment.size() - 1);
            if (world.getBlockEntity(last) instanceof DriveShaftBlockEntity end) {
                running |= end.speedRpm() > 0.5f;
            }
        }
        lines.add(Text.translatable("message.steelcloud-industry.probe.shaft.middle",
                segment.size(), head, tail, yesNo(running))
                .formatted(running ? Formatting.GREEN : Formatting.GRAY));
        lines.add(Text.translatable("message.steelcloud-industry.shaft.middle").formatted(Formatting.DARK_GRAY));
    }

    private static void describeCauldron(World world, BlockPos pos, BlockState state, List<Text> lines) {
        int level = state.contains(LeveledCauldronBlock.LEVEL) ? state.get(LeveledCauldronBlock.LEVEL) : 0;
        BlockPos core = null;
        for (Direction direction : Direction.values()) {
            if (world.getBlockEntity(pos.offset(direction)) instanceof SteamEngineCoreBlockEntity) {
                core = pos.offset(direction);
                break;
            }
        }
        lines.add(Text.translatable("message.steelcloud-industry.probe.cauldron",
                level, core == null ? no() : core.toShortString()).formatted(Formatting.AQUA));
    }

    private static void describeFurnace(World world, BlockPos pos, SteamFurnace furnace, List<Text> lines) {
        BlockPos core = furnace.steelcloud$getCorePos();
        lines.add(Text.translatable("message.steelcloud-industry.probe.furnace",
                furnace.steelcloud$burnTicks(),
                core == null ? no() : core.toShortString(),
                furnace.steelcloud$cookTicks(),
                furnace.steelcloud$cookTotalTicks(),
                yesNo(core != null)).formatted(core != null ? Formatting.GREEN : Formatting.GRAY));
    }

    private static Text yesNo(boolean value) {
        return Text.translatable(value
                ? "message.steelcloud-industry.probe.yes"
                : "message.steelcloud-industry.probe.no");
    }

    private static Text no() {
        return Text.translatable("message.steelcloud-industry.probe.none");
    }
}
