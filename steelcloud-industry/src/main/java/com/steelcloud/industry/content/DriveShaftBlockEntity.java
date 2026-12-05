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

    private BlockPos peer;
    private int length = 1;
    private double buffer;
    private float speedRpm;
    private int ticks;
    /** 上次有人来要能量的 tick，用来判定“下游还在不在”。 */
    private int lastDemandTick = -1000;
    /** 段内损耗的不足 1 kJ 的零头，攒够 1 kJ 补回去，避免每 tick 截断吃掉半 kJ。 */
    private double lossCarry;

    public DriveShaftBlockEntity(BlockPos pos, BlockState state) {
        super(IndustryContent.DRIVE_SHAFT_ENTITY, pos, state);
    }

    // ------------------------------------------------------------------ tick

    public static void tick(World world, BlockPos pos, BlockState state, DriveShaftBlockEntity shaft) {
        if (world.isClient) {
            return;
        }
        shaft.ticks++;
        // 转速：从上游装置学一次，之后沿段传递（将来变速齿轮箱才改它）
        if (shaft.speedRpm <= 0.0f) {
            MechanicalEnergyProvider upstream = shaft.upstreamProvider(world);
            if (upstream != null && upstream.speedRpm() > 0.0f) {
                shaft.speedRpm = upstream.speedRpm();
                shaft.pushSpeedToPeer(world);
            }
        }
        // 只有下游最近 10 tick 内真来要过能量，才预取补缓冲：不做无谓的空转损耗
        if (shaft.buffer < BUFFER_KJ && shaft.ticks - shaft.lastDemandTick < 10) {
            long want = (long) Math.min(TRICKLE_KJ, BUFFER_KJ - shaft.buffer);
            if (want > 0L) {
                shaft.pullFromUpstream(want, false);
            }
        }
        if (shaft.ticks % 20 == 0) {
            shaft.markDirty();
        }
    }

    private void pushSpeedToPeer(World world) {
        if (peer != null && world.getBlockEntity(peer) instanceof DriveShaftBlockEntity other) {
            other.speedRpm = speedRpm;
        }
    }

    private BlockPos outwardPos() {
        Direction outward = DriveShaftBlock.outward(getCachedState());
        return pos.offset(outward);
    }

    private BlockPos inwardPos() {
        Direction inward = DriveShaftBlock.outward(getCachedState()).getOpposite();
        return pos.offset(inward);
    }

    // ------------------------------------------------------------------ 段信息

    public void updateSegment(BlockPos peer, int length) {
        this.peer = peer == null ? null : peer.toImmutable();
        this.length = Math.max(1, length);
        if (this.speedRpm <= 0.0f) {
            this.speedRpm = 0.0f;
        }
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

    public double getLossRatio() {
        return Math.min(LOSS_MAX, LOSS_PER_BLOCK * length);
    }

    // ------------------------------------------------------------------ 能量：拉取

    /** 只有本端“朝外”的那一面是真正的接口；四侧与对端都不许蹭。 */
    @Override
    public boolean canConnect(Direction face) {
        return face == DriveShaftBlock.outward(getCachedState());
    }

    /**
     * 相邻耗能装置向本端索要能量（本端是“交付端”）。
     * 需要多少就向对端多要一点，用来补偿段内损耗。
     */
    @Override
    public long provideEnergy(long maxKj, boolean simulate) {
        if (maxKj <= 0L || peer == null || world == null) {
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
        if (world.getBlockEntity(peer) instanceof DriveShaftBlockEntity other) {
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
            taken += pullFromUpstream(remaining, simulate);
        }
        return taken;
    }

    /** 只向本端外侧的产出装置要能量（不含缓冲）。 */
    private long pullFromUpstream(long maxKj, boolean simulate) {
        if (world == null || maxKj <= 0L) {
            return 0L;
        }
        BlockEntity neighbor = world.getBlockEntity(inwardPos());
        if (!(neighbor instanceof MechanicalEnergyProvider provider) || neighbor instanceof DriveShaftBlockEntity) {
            return 0L;
        }
        // 上游只在“正对轴端”的那一面接，不能从侧面蹭
        Direction outward = DriveShaftBlock.outward(getCachedState());
        long got = provider.provideEnergy(outward, maxKj, simulate);
        if (!simulate && got > 0L && speedRpm <= 0.0f && provider.speedRpm() > 0.0f) {
            speedRpm = provider.speedRpm();
            pushSpeedToPeer(world);
        }
        return got;
    }

    private MechanicalEnergyProvider upstreamProvider(World world) {
        BlockEntity neighbor = world.getBlockEntity(inwardPos());
        if (neighbor instanceof MechanicalEnergyProvider provider && !(neighbor instanceof DriveShaftBlockEntity)) {
            return provider;
        }
        return null;
    }

    // ------------------------------------------------------------------ 读数

    public List<Text> statusLines() {
        List<Text> lines = new ArrayList<>();
        lines.add(Text.translatable("message.steelcloud-industry.shaft.status.end",
                peer == null ? "-" : peer.toShortString(), length));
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
    }

    @Override
    public List<Text> diagnosticLines() {
        return statusLines();
    }
}
