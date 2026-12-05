package com.steelcloud.industry.content;

import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 飞轮：传动轴网络的第一台负载，也是机械能的缓冲罐。
 *
 * <p>为什么先做飞轮：传动轴本身只是导线，需要一个能「看见能量流向」的负载才能验证传输；
 * 同时后续的机器（磨盘、锯、泵）都需要一个就近的能量缓冲，飞轮正是这个东西。
 *
 * <p>现实对照：飞轮有轴承摩擦，所以会缓慢自放电（0.5 kJ/s）；
 * 容量 20,000 kJ 大约相当于 10 个煤完全燃烧的能量。
 */
public class FlywheelBlockEntity extends BlockEntity implements MechanicalEnergyStorage, MechanicalEnergyConsumer {
    public static final long CAPACITY_KJ = 20_000L;
    /** 轴承摩擦：每秒损耗 0.5 kJ。 */
    public static final double BLEED_KJ_PER_SECOND = 0.5;

    private double energy;
    private int ticks;
    private double lastWindowEnergy;
    private double inputKjPerSecond;

    public FlywheelBlockEntity(BlockPos pos, BlockState state) {
        super(IndustryContent.FLYWHEEL_ENTITY, pos, state);
    }

    public static void tick(World world, BlockPos pos, BlockState state, FlywheelBlockEntity flywheel) {
        if (world.isClient) {
            return;
        }
        flywheel.ticks++;
        if (flywheel.ticks % 20 == 0) {
            flywheel.energy = Math.max(0.0, flywheel.energy - BLEED_KJ_PER_SECOND);
            // 用「一秒内的净增量」反推输入：蒸汽机按圈结算，瞬时接收量是脉冲式的，
            // 直接累计单 tick 会把峰值报成 180 kJ/s，这里做一秒平均更接近玩家观感。
            flywheel.inputKjPerSecond = Math.max(0.0, flywheel.energy - flywheel.lastWindowEnergy + BLEED_KJ_PER_SECOND);
            flywheel.lastWindowEnergy = flywheel.energy;
            flywheel.markDirty();
        }
    }

    // ------------------------------------------------------------------

    @Override
    public long acceptEnergy(long amountKj, boolean simulate) {
        if (amountKj <= 0L) {
            return 0L;
        }
        long accepted = (long) Math.min(amountKj, CAPACITY_KJ - energy);
        accepted = Math.max(0L, accepted);
        if (!simulate) {
            energy += accepted;
        }
        return accepted;
    }

    public List<Text> statusLines() {
        List<Text> lines = new ArrayList<>();
        lines.add(Text.translatable("message.steelcloud-industry.flywheel.energy",
                Math.round(energy), CAPACITY_KJ,
                String.format(Locale.ROOT, "%.1f", inputKjPerSecond)).formatted(Formatting.GOLD));
        lines.add(Text.translatable("message.steelcloud-industry.flywheel.ratio",
                String.format(Locale.ROOT, "%.1f", getPressure() * 100.0f)).formatted(Formatting.GRAY));
        return lines;
    }

    // ------------------------------------------------------------------

    @Override
    public long getEnergy() {
        return (long) Math.floor(energy);
    }

    @Override
    public long getCapacity() {
        return CAPACITY_KJ;
    }

    @Override
    public long insert(long amountKj, boolean simulate) {
        return acceptEnergy(amountKj, simulate);
    }

    @Override
    public long extract(long amountKj, boolean simulate) {
        if (amountKj <= 0L) {
            return 0L;
        }
        long taken = (long) Math.min(amountKj, Math.floor(energy));
        taken = Math.max(0L, taken);
        if (!simulate) {
            energy -= taken;
        }
        return taken;
    }

    @Override
    protected void writeNbt(NbtCompound nbt) {
        super.writeNbt(nbt);
        nbt.putDouble("steelcloud:flywheel_energy", energy);
    }

    @Override
    public void readNbt(NbtCompound nbt) {
        super.readNbt(nbt);
        energy = Math.min(CAPACITY_KJ, Math.max(0.0, nbt.getDouble("steelcloud:flywheel_energy")));
    }
}
