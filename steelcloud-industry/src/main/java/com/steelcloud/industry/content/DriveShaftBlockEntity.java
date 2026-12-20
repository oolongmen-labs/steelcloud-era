package com.steelcloud.industry.content;

import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 传动轴端点方块实体。
 *
 * <p>一段轴只有首尾两格有 BE，两者对称：各自记 {@code peer}（对端坐标）、
 * {@code length}（本段方块数）、{@code buffer}（本端暂存）、{@code speedRpm}。
 *
 * <p>「外侧」由对端位置推导：{@code outDir} 永远指向远离本段的那一面。
 * 两端因此真正对称 —— 产出装置和耗能装置都可以放在任意一端，
 * 而不是像 0.1.0 那样只有某一侧能接（问题：反着装就完全不出力）。
 *
 * <p>能量是<b>拉</b>的：相邻耗能装置向本端 {@link #provideEnergy} 索要，
 * 本端再向对端索要，对端向它那一侧的产出装置索要，损耗在交付时按段长一次扣掉。
 */
public class DriveShaftBlockEntity extends BlockEntity implements MechanicalEnergyProvider, DiagnosticProvider {
    /** 每端暂存上限（kJ）。 */
    public static final double BUFFER_KJ = 200.0;
    /** 每端每 tick 最多过手（kJ/tick）= 200 kJ/s。 */
    public static final double MAX_KJ_PER_TICK = 10.0;
    /** 每格损耗：0.2%。 */
    public static final double LOSS_PER_BLOCK = 0.002;
    /** 损耗封顶，避免超长段直接归零。 */
    public static final double LOSS_MAX = 0.60;
    /** 空转补料：每 tick 最多往缓冲里补多少 kJ。 */
    private static final double TRICKLE_KJ = 2.0;
    /** 转速低于这个值就算停转（RPM）。 */
    private static final float SPIN_THRESHOLD = 0.5f;

    private BlockPos peer;
    private int length = 1;
    private double buffer;
    private float speedRpm;
    private int ticks;
    /** 上次有人来要能量的 tick，用来判定“下游还在不在”。 */
    private int lastDemandTick = -1000;
    /** 段内损耗的不足 1 kJ 的零头，攒够 1 kJ 补回去，避免每 tick 截断吃掉半 kJ。 */
    private double lossCarry;
    /** 本端「朝外」的方向（远离本段那一面）；单格段或缺对端时为 null。 */
    private Direction outDir;
    /** 上一次同步到方块状态的运转标记，避免重复改状态刷客户端。 */
    private boolean publishedWorking;

    public DriveShaftBlockEntity(BlockPos pos, BlockState state) {
        super(IndustryContent.DRIVE_SHAFT_ENTITY, pos, state);
    }

    // ------------------------------------------------------------------ tick

    public static void tick(World world, BlockPos pos, BlockState state, DriveShaftBlockEntity shaft) {
        if (world.isClient) {
            return;
        }
        shaft.ticks++;
        shaft.refreshOutDir();

        // 转速：只要本端外侧挂着产出装置，就每 tick 跟着它走（停转也要跟着归零）。
        // 以前只在“拉到能量”时才赋值，导致没下游 / 接反方向时永远显示 0（问题③）。
        MechanicalEnergyProvider source = shaft.outsideProvider(world);
        if (source != null) {
            float upstream = source.speedRpm();
            if (Math.abs(upstream - shaft.speedRpm) > 0.01f) {
                shaft.speedRpm = upstream;
                shaft.pushSpeedToPeer(world);
            }
        }

        // 只有下游最近 10 tick 内真来要过能量，才预取补缓冲：不做无谓的空转损耗
        if (shaft.buffer < BUFFER_KJ && shaft.ticks - shaft.lastDemandTick < 10) {
            long want = (long) Math.min(TRICKLE_KJ, BUFFER_KJ - shaft.buffer);
            if (want > 0L) {
                shaft.prefetch(want);
            }
        }

        if (shaft.ticks % 10 == 0) {
            shaft.syncWorkingState(world);
        }
        if (shaft.ticks % 20 == 0) {
            shaft.markDirty();
        }
    }

    /** 视觉：整段一起亮/暗，两端都算「在转」才算转。 */
    private void syncWorkingState(World world) {
        boolean working = speedRpm > SPIN_THRESHOLD || buffer >= 1.0;
        if (peer != null && world.getBlockEntity(peer) instanceof DriveShaftBlockEntity other) {
            working |= other.speedRpm > SPIN_THRESHOLD || other.buffer >= 1.0;
        }
        if (working == publishedWorking) {
            return;
        }
        publishedWorking = working;
        ShaftSegments.publishWorking(world, pos, peer, working);
    }

    private void pushSpeedToPeer(World world) {
        if (peer != null && world.getBlockEntity(peer) instanceof DriveShaftBlockEntity other) {
            other.speedRpm = speedRpm;
        }
    }

    private Direction.Axis axis() {
        return getCachedState().get(DriveShaftBlock.AXIS);
    }

    /** 本端朝外的方向：指向远离对端的那一侧。 */
    public Direction outward() {
        refreshOutDir();
        if (outDir != null) {
            return outDir;
        }
        return Direction.from(axis(), Direction.AxisDirection.POSITIVE);
    }

    private void refreshOutDir() {
        if (peer == null || peer.equals(pos)) {
            if (length > 1) {
                outDir = null;
            }
            return;
        }
        Direction.Axis axis = axis();
        int mine = coordinate(pos, axis);
        int theirs = coordinate(peer, axis);
        if (mine > theirs) {
            outDir = Direction.from(axis, Direction.AxisDirection.POSITIVE);
        } else if (mine < theirs) {
            outDir = Direction.from(axis, Direction.AxisDirection.NEGATIVE);
        } else {
            outDir = null;
        }
    }

    private static int coordinate(BlockPos pos, Direction.Axis axis) {
        return switch (axis) {
            case X -> pos.getX();
            case Y -> pos.getY();
            case Z -> pos.getZ();
        };
    }

    // ------------------------------------------------------------------ 段信息

    public void updateSegment(BlockPos peer, int length) {
        this.peer = peer == null ? null : peer.toImmutable();
        this.length = Math.max(1, length);
        refreshOutDir();
        this.markDirty();
    }

    public BlockPos getPeer() {
        return peer;
    }

    public int getLength() {
        return length;
    }

    public double getBuffer() {
        return buffer;
    }

    @Override
    public float speedRpm() {
        return speedRpm;
    }

    public boolean isWorking() {
        return speedRpm > SPIN_THRESHOLD || buffer >= 1.0;
    }

    public double getLossRatio() {
        return Math.min(LOSS_MAX, LOSS_PER_BLOCK * length);
    }

    // ------------------------------------------------------------------ 能量：拉取

    /**
     * 只有本端「朝外」的那一面是真正的接口；四侧与对端都不许蹭。
     * 单格段两端都是外侧，两个轴向面都算接口。
     */
    @Override
    public boolean canConnect(Direction face) {
        Direction.Axis axis = axis();
        if (face.getAxis() != axis) {
            return false;
        }
        if (length <= 1) {
            return true;
        }
        return face == outward();
    }

    /**
     * 相邻耗能装置向本端索要能量（本端是“交付端”）。
     * 需要多少就向对端多要一点，用来补偿段内损耗。
     */
    @Override
    public long provideEnergy(long maxKj, boolean simulate) {
        if (maxKj <= 0L || world == null) {
            return 0L;
        }
        lastDemandTick = ticks;
        double loss = getLossRatio();
        long need = (long) Math.ceil(maxKj / (1.0 - loss));
        need = Math.min(need, (long) MAX_KJ_PER_TICK);
        if (need <= 0L) {
            return 0L;
        }
        long available;
        if (peer == null) {
            return 0L;
        }
        if (peer.equals(pos)) {
            // 单格段：本端既是首也是尾，直接从两侧找上游，不走对端
            available = fetchFromAxialSides(need, simulate);
        } else if (world.getBlockEntity(peer) instanceof DriveShaftBlockEntity other) {
            available = other.takeAtThisEnd(need, simulate);
        } else {
            return 0L;
        }
        double exact = available * (1.0 - loss) + lossCarry;
        long delivered = (long) Math.floor(exact);
        if (!simulate) {
            lossCarry = exact - delivered;
        }
        return Math.max(0L, Math.min(maxKj, delivered));
    }

    /**
     * 本端作为“上游端”被对端索要时：先吃自己的缓冲，再向本端外侧的产出装置要。
     * 这里不扣段内损耗（损耗在交付端统一扣）。
     */
    public long takeAtThisEnd(long maxKj, boolean simulate) {
        if (maxKj <= 0L || world == null) {
            return 0L;
        }
        long taken = 0L;
        if (buffer > 0.0) {
            taken = (long) Math.min(maxKj, Math.floor(buffer));
            if (!simulate && taken > 0L) {
                buffer -= taken;
            }
        }
        long remaining = maxKj - taken;
        if (remaining > 0L) {
            taken += fetchFromOutside(remaining, simulate);
        }
        return taken;
    }

    /** 只向本端外侧的产出装置要能量（不含缓冲）。 */
    private long fetchFromOutside(long maxKj, boolean simulate) {
        MechanicalEnergyProvider provider = outsideProvider(world);
        if (provider == null) {
            return 0L;
        }
        return provider.provideEnergy(outward().getOpposite(), maxKj, simulate);
    }

    /** 单格段专用：沿轴的两个面都可能是上游，谁给就吃谁。 */
    private long fetchFromAxialSides(long maxKj, boolean simulate) {
        if (world == null) {
            return 0L;
        }
        Direction positive = Direction.from(axis(), Direction.AxisDirection.POSITIVE);
        for (Direction direction : new Direction[]{positive, positive.getOpposite()}) {
            BlockEntity neighbor = world.getBlockEntity(pos.offset(direction));
            if (neighbor instanceof MechanicalEnergyProvider provider && !(neighbor instanceof DriveShaftBlockEntity)) {
                long got = provider.provideEnergy(direction.getOpposite(), maxKj, simulate);
                if (got > 0L) {
                    return got;
                }
            }
        }
        return 0L;
    }

    /** 预取一点能量进本端缓冲，供下游下一拍直接拿。 */
    private void prefetch(long want) {
        long got = fetchFromOutside(want, false);
        if (got > 0L) {
            buffer = Math.min(BUFFER_KJ, buffer + got);
        }
    }

    /** 本端外侧挂着的产出装置（不含另一段传动轴）。 */
    private MechanicalEnergyProvider outsideProvider(World world) {
        if (world == null) {
            return null;
        }
        refreshOutDir();
        if (outDir == null) {
            return null;
        }
        BlockEntity neighbor = world.getBlockEntity(pos.offset(outDir));
        if (neighbor instanceof MechanicalEnergyProvider provider && !(neighbor instanceof DriveShaftBlockEntity)) {
            return provider;
        }
        return null;
    }

    // ------------------------------------------------------------------ 读数

    public List<Text> statusLines() {
        List<Text> lines = new ArrayList<>();
        Direction out = outward();
        lines.add(Text.translatable("message.steelcloud-industry.shaft.status.end",
                peer == null ? "-" : peer.toShortString(), length));
        lines.add(Text.translatable("message.steelcloud-industry.shaft.status.side", out.asString())
                .formatted(Formatting.GRAY));
        boolean spinning = speedRpm > SPIN_THRESHOLD;
        lines.add(Text.translatable(spinning
                        ? "message.steelcloud-industry.shaft.status.spinning"
                        : "message.steelcloud-industry.shaft.status.idle",
                        String.format(Locale.ROOT, "%.1f", speedRpm))
                .formatted(spinning ? Formatting.GREEN : Formatting.GRAY));
        lines.add(Text.translatable("message.steelcloud-industry.shaft.status.energy",
                Math.round(buffer), Math.round(BUFFER_KJ),
                String.format(Locale.ROOT, "%.1f", speedRpm),
                String.format(Locale.ROOT, "%.1f", getLossRatio() * 100.0)));
        return lines;
    }

    public List<Text> commandLines() {
        return statusLines();
    }

    public void sendTo(ServerPlayerEntity player) {
        for (Text line : statusLines()) {
            player.sendMessage(line, false);
        }
    }

    // ------------------------------------------------------------------ NBT

    @Override
    protected void writeNbt(NbtCompound nbt) {
        super.writeNbt(nbt);
        if (peer != null) {
            nbt.putLong("steelcloud:peer", peer.asLong());
        }
        nbt.putInt("steelcloud:length", length);
        nbt.putDouble("steelcloud:buffer", buffer);
        nbt.putFloat("steelcloud:speed", speedRpm);
        nbt.putDouble("steelcloud:loss_carry", lossCarry);
    }

    @Override
    public void readNbt(NbtCompound nbt) {
        super.readNbt(nbt);
        peer = nbt.contains("steelcloud:peer") ? BlockPos.fromLong(nbt.getLong("steelcloud:peer")) : null;
        length = Math.max(1, nbt.getInt("steelcloud:length"));
        buffer = Math.min(BUFFER_KJ, nbt.getDouble("steelcloud:buffer"));
        speedRpm = nbt.getFloat("steelcloud:speed");
        lossCarry = nbt.getDouble("steelcloud:loss_carry");
        refreshOutDir();
    }

    @Override
    public List<Text> diagnosticLines() {
        return statusLines();
    }
}
