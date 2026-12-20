package com.steelcloud.industry.compat.create;

import com.steelcloud.industry.content.MechanicalEnergyConsumer;
import com.steelcloud.industry.content.MechanicalEnergyProvider;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.util.math.Direction;
import com.steelcloud.industry.content.MechanicalPort;
import com.steelcloud.industry.content.MechanicalPortBlock;
import com.simibubi.create.content.kinetics.base.GeneratingKineticBlockEntity;
import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 机械联轴器：把钢云的机械能（kJ）单向兑换成 Create 的应力（SU）。
 *
 * <p>三条红线（见 docs/INDUSTRY.md）：
 * <ol>
 *   <li>转换是单向的：只允许 kJ → SU，绝不把 Create 的白送动力回灌成 kJ；</li>
 *   <li>有上限：单台最多吃 100 kJ/s，换成 512 SU，再打 9 折（10% 机械损耗）；</li>
 *   <li>没有输入就没有输出：输入断掉的那一秒之后产能归零，Create 网络自己会因应力不足停摆。</li>
 * </ol>
 *
 * <p>为什么按「一秒窗口」结算：钢云侧是按圈脉冲送能量的，单 tick 取瞬时值会让应力跳变，
 * Create 的应力网络又会因此反复重算。这里攒 20 tick 再更新一次，观感与性能都更稳。
 */
public class MechanicalCouplingBlockEntity extends GeneratingKineticBlockEntity implements MechanicalEnergyConsumer, MechanicalPort {
    /** 固定输出转速，和钢云侧无关——钢云只决定「有多少能量」，转多快由联轴器齿轮比定死。 */
    public static final float SPEED_RPM = 32.0f;
    /** 单台最大输入，也是钢云管网对它的配额。 */
    public static final double MAX_KJ_PER_SECOND = 100.0;
    /** 换算率：100 kJ/s → 512 SU（每秒）。 */
    public static final double SU_PER_KJ = 5.12;
    /** 机械损耗：联轴器、轴承、密封件吃掉一成。 */
    public static final double LOSS = 0.10;
    /** 单 tick 最多接收的 kJ（= 100 kJ/s ÷ 20）。 */
    public static final double MAX_KJ_PER_TICK = MAX_KJ_PER_SECOND / 20.0;
    /** 采样窗口：20 tick = 1 秒。 */
    private static final int WINDOW_TICKS = 20;
    /**
     * 平滑窗口：10 秒。
     *
     * <p>蒸汽机是「按圈结算」的：每 10 秒才产出 250 kJ，中间几秒完全没有能量送过来。
     * 如果直接用 1 秒采样，应力会 460 → 0 → 460 地跳，Create 侧每几秒红一次。
     * 取 10 秒滑动平均后，容量就是稳定的长期功率（默认 1 台锅炉 ≈ 25 kJ/s ≈ 115 SU）。
     */
    private static final int SMOOTH_SECONDS = 10;

    private double tickKj;
    private double windowKj;
    private int windowTicks;
    private final double[] samples = new double[SMOOTH_SECONDS];
    private int sampleIndex;
    private double sampleSum;
    private double inputKjPerSecond;
    private float capacityPerRpm;
    /** 上一次真正广播给 Create 网络的容量值；网络换 id 时要强制重报。 */
    private float notifiedPerRpm = -1.0f;
    private Long notifiedNetwork;
    /** 当前是否真的在产出（有输入）。决定本方块是不是 Create 网络里的动力源。 */
    private boolean generating;

    public MechanicalCouplingBlockEntity(BlockPos pos, BlockState state) {
        super(CreateCompat.MECHANICAL_COUPLING_ENTITY, pos, state);
    }

    public static void tick(World world, BlockPos pos, BlockState state, MechanicalCouplingBlockEntity coupling) {
        coupling.tick();
    }

    @Override
    public void tick() {
        if (world == null || world.isClient) {
            return;
        }
        super.tick();
        // 本 tick 的接收配额清零，再主动向上游「拉」一次（拉力式能量：没人推）
        tickKj = 0.0;
        acceptEnergy(pullDemand(), false);
        windowTicks++;
        if (windowTicks < WINDOW_TICKS) {
            return;
        }
        sampleSum -= samples[sampleIndex];
        samples[sampleIndex] = windowKj;
        sampleSum += windowKj;
        sampleIndex = (sampleIndex + 1) % SMOOTH_SECONDS;
        inputKjPerSecond = Math.max(0.0, sampleSum / SMOOTH_SECONDS);
        windowKj = 0.0;
        windowTicks = 0;
        updateCapacity();
    }

    private void updateCapacity() {
        double suPerSecond = inputKjPerSecond * SU_PER_KJ * (1.0 - LOSS);
        float perRpm = (float) (suPerSecond / SPEED_RPM);

        // 没有输入就不是动力源：转速直接归零，Create 那边的轴也就跟着停。
        // 0.1.0 里 getGeneratedSpeed() 恒返回 32 RPM，导致「只要贴着联轴器，机械动力的轴就自己转」（问题⑦）。
        boolean nowGenerating = inputKjPerSecond > 0.5;
        if (nowGenerating != generating) {
            generating = nowGenerating;
            if (!nowGenerating) {
                capacityPerRpm = 0.0f;
                capacity = 0.0f;
                notifiedPerRpm = -1.0f;
                notifiedNetwork = null;
            }
            updateGeneratedRotation();
        }

        capacityPerRpm = perRpm;
        if (!hasNetwork()) {
            return;
        }
        // 网络是在方块放置时建立的，那时容量还是 0；只有「值变了」或「换了网络」才重报，
        // 否则开局那一次广播会被跳过，Create 侧永远读到 0 SU。
        if (notifiedNetwork != null && notifiedNetwork.equals(network)
                && Math.abs(perRpm - notifiedPerRpm) < 0.01f) {
            return;
        }
        // 通知 Create 的应力网络重算：断料时容量掉到 0，下游自然超载停机
        notifiedPerRpm = perRpm;
        notifiedNetwork = network;
        // Create 读的是 BE 自己的 capacity 字段（NBT / 护目镜都来自它），
        // notify 只负责把它推进网络，所以两边都要写
        capacity = perRpm;
        notifyStressCapacityChange(perRpm);
        markDirty();
    }

    /** 向上游索要本 tick 的配额。 */
    private long pullDemand() {
        if (world == null) {
            return 0L;
        }
        long want = (long) Math.ceil(MAX_KJ_PER_TICK);
        long got = 0L;
        for (Direction direction : Direction.values()) {
            if (got >= want) {
                break;
            }
            BlockEntity neighbor = world.getBlockEntity(pos.offset(direction));
            if (neighbor instanceof MechanicalEnergyProvider provider
                    && provider.canConnect(direction.getOpposite())) {
                got += provider.provideEnergy(direction.getOpposite(), want - got, false);
            }
        }
        return got;
    }

    // ------------------------------------------------------------------ 钢云侧

    @Override
    public long acceptEnergy(long amountKj, boolean simulate) {
        if (amountKj <= 0L) {
            return 0L;
        }
        double room = MAX_KJ_PER_TICK - tickKj;
        if (room < 1.0) {
            return 0L;
        }
        long accepted = (long) Math.min(amountKj, Math.floor(room));
        if (accepted <= 0L) {
            return 0L;
        }
        if (!simulate) {
            tickKj += accepted;
            windowKj += accepted;
        }
        return accepted;
    }

    // ------------------------------------------------------------------ Create 侧

    @Override
    public float getGeneratedSpeed() {
        if (world == null || world.isClient) {
            return SPEED_RPM;
        }
        return generating ? SPEED_RPM : 0.0f;
    }

    @Override
    public float calculateAddedStressCapacity() {
        return capacityPerRpm;
    }

    @Override
    public boolean addToGoggleTooltip(List<Text> tooltip, boolean isPlayerSneaking) {
        tooltip.add(Text.translatable("tooltip.steelcloud-industry.mechanical_coupling.header")
                .formatted(Formatting.GOLD));
        tooltip.add(Text.translatable("tooltip.steelcloud-industry.mechanical_coupling.input",
                String.format(Locale.ROOT, "%.1f", inputKjPerSecond),
                String.format(Locale.ROOT, "%.1f", MAX_KJ_PER_SECOND)).formatted(Formatting.GRAY));
        tooltip.add(Text.translatable("tooltip.steelcloud-industry.mechanical_coupling.output",
                String.format(Locale.ROOT, "%.0f", capacityPerRpm * SPEED_RPM),
                SPEED_RPM).formatted(Formatting.AQUA));
        tooltip.add(Text.translatable("tooltip.steelcloud-industry.mechanical_coupling.loss",
                Math.round(LOSS * 100)).formatted(Formatting.DARK_GRAY));
        return true;
    }

    @Override
    public List<Text> statusLines() {
        List<Text> lines = new ArrayList<>();
        lines.add(Text.translatable("tooltip.steelcloud-industry.mechanical_coupling.input",
                String.format(Locale.ROOT, "%.1f", inputKjPerSecond),
                String.format(Locale.ROOT, "%.1f", MAX_KJ_PER_SECOND)).formatted(Formatting.GRAY));
        lines.add(Text.translatable("tooltip.steelcloud-industry.mechanical_coupling.output",
                String.format(Locale.ROOT, "%.0f", capacityPerRpm * SPEED_RPM),
                SPEED_RPM).formatted(Formatting.AQUA));
        lines.add(Text.translatable("message.steelcloud-industry.mechanical_coupling.source",
                Text.translatable(generating
                        ? "message.steelcloud-industry.probe.yes"
                        : "message.steelcloud-industry.probe.no"))
                .formatted(generating ? Formatting.GREEN : Formatting.RED));
        return lines;
    }
}
