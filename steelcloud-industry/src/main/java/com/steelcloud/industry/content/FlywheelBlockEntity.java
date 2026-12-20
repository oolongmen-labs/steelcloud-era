package com.steelcloud.industry.content;

import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 飞轮：机械能的储能装置（也是链路里的“大缓冲”）。
 *
 * <p>契约（docs/INDUSTRY.md §10）：
 * <ul>
 *   <li>与传输装置一样从上游「拉」能量，但阈值大得多（20,000 kJ）；</li>
 *   <li>被红石充能时<b>不放出</b>能量，下游拉不到任何东西；未充能时正常放出；</li>
 *   <li>轴承有摩擦，每秒自放电 0.5 kJ。</li>
 * </ul>
 */
public class FlywheelBlockEntity extends BlockEntity implements MechanicalEnergyStorage, MechanicalEnergyConsumer, MechanicalEnergyProvider, DiagnosticProvider {
    public static final long CAPACITY_KJ = 20_000L;
    /** 轴上的标称转速（RPM），与蒸汽机一致。 */
    public static final float SPEED_RPM = 32.0f;
    /** 轴承摩擦：每秒损耗 0.5 kJ。 */
    public static final double BLEED_KJ_PER_SECOND = 0.5;
    /** 每股上游每 tick 最多拉多少 kJ。 */
    public static final double INTAKE_KJ_PER_TICK = 10.0;

    private double energy;
    private int ticks;
    private double lastWindowEnergy;
    private double inputKjPerSecond;
    private boolean locked;

    public FlywheelBlockEntity(BlockPos pos, BlockState state) {
        super(IndustryContent.FLYWHEEL_ENTITY, pos, state);
    }

    public static void tick(World world, BlockPos pos, BlockState state, FlywheelBlockEntity flywheel) {
        if (world.isClient) {
            return;
        }
        flywheel.ticks++;
        boolean nowLocked = world.isReceivingRedstonePower(pos);
        if (nowLocked != flywheel.locked) {
            flywheel.locked = nowLocked;
            flywheel.markDirty();
        }
        if (!flywheel.locked) {
            flywheel.intake(world);
        }
        if (flywheel.ticks % 20 == 0) {
            flywheel.energy = Math.max(0.0, flywheel.energy - BLEED_KJ_PER_SECOND);
            // 一秒窗口的净增量反推输入：上游按圈结算，单 tick 采样会跳成峰值
            flywheel.inputKjPerSecond = flywheel.energy > 0.0
                    ? Math.max(0.0, flywheel.energy - flywheel.lastWindowEnergy + BLEED_KJ_PER_SECOND)
                    : 0.0;
            flywheel.lastWindowEnergy = flywheel.energy;
            flywheel.markDirty();
        }
    }

    /** 从相邻的所有上游（传动轴端点、蒸汽机）各拉一点。 */
    private void intake(World world) {
        long room = CAPACITY_KJ - (long) Math.floor(energy);
        if (room <= 0L) {
            return;
        }
        long perSide = (long) INTAKE_KJ_PER_TICK;
        for (Direction direction : Direction.values()) {
            if (room <= 0L) {
                break;
            }
            BlockEntity neighbor = world.getBlockEntity(pos.offset(direction));
            if (!(neighbor instanceof MechanicalEnergyProvider provider) || neighbor instanceof FlywheelBlockEntity) {
                continue;
            }
            long got = provider.provideEnergy(direction.getOpposite(), Math.min(perSide, room), false);
            if (got > 0L) {
                energy += got;
                room -= got;
            }
        }
    }

    // ------------------------------------------------------------------

    @Override
    public long acceptEnergy(long amountKj, boolean simulate) {
        if (amountKj <= 0L || locked) {
            return 0L;
        }
        long accepted = (long) Math.min(amountKj, CAPACITY_KJ - Math.floor(energy));
        accepted = Math.max(0L, accepted);
        if (!simulate) {
            energy += accepted;
        }
        return accepted;
    }

    @Override
    public long provideEnergy(long maxKj, boolean simulate) {
        if (maxKj <= 0L || locked) {
            return 0L;
        }
        return extract(maxKj, simulate);
    }

    public boolean isLocked() {
        return locked;
    }

    /** 有储能就算「在转」：下游轴上会显示运转，储能空了立刻停。 */
    @Override
    public float speedRpm() {
        return energy > 0.0 ? SPEED_RPM : 0.0f;
    }

    public List<Text> statusLines() {
        List<Text> lines = new ArrayList<>();
        lines.add(Text.translatable("message.steelcloud-industry.flywheel.energy",
                Math.round(energy), CAPACITY_KJ,
                String.format(Locale.ROOT, "%.1f", inputKjPerSecond)).formatted(Formatting.GOLD));
        lines.add(Text.translatable("message.steelcloud-industry.flywheel.ratio",
                String.format(Locale.ROOT, "%.1f", getPressure() * 100.0f)).formatted(Formatting.GRAY));
        lines.add(Text.translatable(locked
                        ? "message.steelcloud-industry.flywheel.locked"
                        : "message.steelcloud-industry.flywheel.unlocked")
                .formatted(locked ? Formatting.RED : Formatting.GREEN));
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
        nbt.putBoolean("steelcloud:flywheel_locked", locked);
    }

    @Override
    public void readNbt(NbtCompound nbt) {
        super.readNbt(nbt);
        energy = Math.min(CAPACITY_KJ, Math.max(0.0, nbt.getDouble("steelcloud:flywheel_energy")));
        locked = nbt.getBoolean("steelcloud:flywheel_locked");
    }

    @Override
    public List<Text> diagnosticLines() {
        return statusLines();
    }
}
