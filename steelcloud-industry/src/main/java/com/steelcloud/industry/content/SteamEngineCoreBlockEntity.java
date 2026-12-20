package com.steelcloud.industry.content;

import com.steelcloud.industry.water.WaterNetwork;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.LeveledCauldronBlock;
import net.minecraft.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 蒸汽机核心：把相邻熔炉/高炉的「燃烧 + 进度条」翻译成机械能。
 *
 * <p>分工——核心是发动机，相邻炉子是锅炉，炼药锅是给水箱：
 * <ul>
 *   <li>燃料仍由原版熔炉吃（燃料槽、燃烧时间、岩浆桶返还都不变）；</li>
 *   <li>每走完一圈进度条，由核心结算 {@link SteamEngineSpec#CYCLE_KJ} kJ × 效率；</li>
 *   <li>炉子越多，单圈产出越高（η(N) = 1 + 0.15 × (N − 1)，最多 6 台）；</li>
 *   <li>水从相邻炼药锅抽，或由连接的水管从「开放水域」自动补；</li>
 *   <li>能量到达上限后继续产出直接损耗。</li>
 * </ul>
 */
public class SteamEngineCoreBlockEntity extends BlockEntity implements MechanicalEnergyStorage, MechanicalEnergyProvider, DiagnosticProvider {
    // ---- 持久化状态 ----
    private double energy;
    private double overflowLoss;
    private int water;
    private double waterDebt;
    private final Set<BlockPos> boundFurnaces = new HashSet<>();

    // ---- 运行时缓存（不持久化，重算即可）----
    private int ticks;
    private boolean needsRefresh = true;
    private int furnaceCount;
    private float efficiency = 1.0f;
    private int intakeCount;
    private int pipeCount;
    private int shaftCount;
    private byte stateCode;
    private double producedSinceReport;
    private double powerKjPerSecond;
    private int lastSettleTick = -1000;
    /** 六面相邻炼药锅的水位总和（缓存，每 20 tick 刷新一次）。 */
    private int cauldronLevels;
    private final List<BlockPos> networkCauldrons = new ArrayList<>();

    public SteamEngineCoreBlockEntity(BlockPos pos, BlockState state) {
        super(IndustryContent.STEAM_ENGINE_CORE_ENTITY, pos, state);
    }

    // ------------------------------------------------------------------
    // tick
    // ------------------------------------------------------------------

    public static void tick(World world, BlockPos pos, BlockState state, SteamEngineCoreBlockEntity core) {
        if (world.isClient) {
            return;
        }
        core.ticks++;
        if (core.needsRefresh) {
            core.refreshStructure();
        }
        if (core.ticks % SteamEngineSpec.REFILL_INTERVAL == 0) {
            core.refillWater();
        }        core.stateCode = core.computeState();
        if (core.ticks % 200 == 0) {
            // 5 秒滚动窗口，读数不会因为刚好错过一次结算而显示 0
            core.powerKjPerSecond = core.producedSinceReport / 10.0;
            core.producedSinceReport = 0.0;
        }
        if (core.ticks % 20 == 0) {
            core.markDirty();
        }
    }

    /**
     * 重新扫描相邻炉子与水管网络。只在放置、邻居变化、加载时调用，不在每 tick 跑。
     */
    public void refreshStructure() {
        needsRefresh = false;
        if (world == null || world.isClient) {
            return;
        }

        Set<BlockPos> found = new HashSet<>();
        for (Direction direction : Direction.values()) {
            BlockPos furnacePos = pos.offset(direction);
            BlockEntity neighbor = world.getBlockEntity(furnacePos);
            if (!(neighbor instanceof AbstractFurnaceBlockEntity furnace) || !(furnace instanceof SteamFurnace steamFurnace)) {
                continue;
            }
            BlockPos claimed = steamFurnace.steelcloud$getCorePos();
            if (claimed == null) {
                steamFurnace.steelcloud$setCorePos(pos.toImmutable());
                furnace.markDirty();
            } else if (!claimed.equals(pos)) {
                // 一台炉子只归一个核心：已归属别的核心就跳过
                continue;
            }
            found.add(furnacePos.toImmutable());
        }

        for (BlockPos old : boundFurnaces) {
            if (found.contains(old)) {
                continue;
            }
            BlockEntity neighbor = world.getBlockEntity(old);
            if (neighbor instanceof SteamFurnace steamFurnace && pos.equals(steamFurnace.steelcloud$getCorePos())) {
                steamFurnace.steelcloud$setCorePos(null);
                neighbor.markDirty();
            }
        }

        boundFurnaces.clear();
        boundFurnaces.addAll(found);
        furnaceCount = found.size();
        efficiency = (float) SteamEngineSpec.efficiency(furnaceCount);

        // 只数「贴着核心、轴向对着核心」的传动轴端点：能量是它们来拉的，不需要提前找下游
        shaftCount = 0;
        for (Direction direction : Direction.values()) {
            BlockState neighbor = world.getBlockState(pos.offset(direction));
            if (neighbor.getBlock() instanceof DriveShaftBlock
                    && neighbor.get(DriveShaftBlock.AXIS) == direction.getAxis()) {
                shaftCount++;
            }
        }

        WaterNetwork.Result network = WaterNetwork.scan(world, pos);
        intakeCount = network.intakes().size();
        pipeCount = network.pipes();
        com.steelcloud.industry.SteelCloudIndustry.LOGGER.debug(
                "steam core {} refresh: pipes={} intakes={} furnaces={}",
                pos.toShortString(), pipeCount, intakeCount, furnaceCount);
        networkCauldrons.clear();
        networkCauldrons.addAll(network.cauldrons());
        refreshCauldrons();

        markDirty();
    }

    /** 核心被拆除/替换时解除对所有炉子的绑定。 */
    public void detach() {
        if (world != null) {
            for (BlockPos furnacePos : boundFurnaces) {
                BlockEntity neighbor = world.getBlockEntity(furnacePos);
                if (neighbor instanceof SteamFurnace steamFurnace && pos.equals(steamFurnace.steelcloud$getCorePos())) {
                    steamFurnace.steelcloud$setCorePos(null);
                    neighbor.markDirty();
                }
            }
        }
        boundFurnaces.clear();
        furnaceCount = 0;
        efficiency = 1.0f;
    }

    public void requestRefresh() {
        needsRefresh = true;
    }

    // ------------------------------------------------------------------
    // 水
    // ------------------------------------------------------------------

    /**
     * 每秒一次的补水与「可视水箱」同步。
     *
     * <p>0.1.0 的做法是先把相邻炼药锅的水抽进内部缓冲，导致锅已经见底、面板却还在显示有水，
     * 玩家看到的就是「锅空了还在正常工作，过一会突然缺水」（问题②⑥）。
     * 现在改成两个独立的水位：
     * <ul>
     *   <li>相邻炼药锅 = <b>可视水箱</b>，结算时按级直接扣，不提前搬进内部；</li>
     *   <li>内部水 = 只由合法取水口补给（相当于管网瞬时供水），上限 3 级。</li>
     * </ul>
     * 这样锅空了、也没有取水口，就是真的没水，面板与现场一致。
     */
    private void refillWater() {
        if (world == null) {
            return;
        }
        refreshCauldrons();
        // 有合法取水口：按 1 级/秒稳定供水，并把管网旁的炼药锅补满（当作可视水箱）
        if (intakeCount > 0) {
            for (BlockPos cauldronPos : networkCauldrons) {
                if (cauldronLevel(world.getBlockState(cauldronPos)) < 3) {
                    setCauldronLevel(cauldronPos, 3);
                }
            }
            if (water < SteamEngineSpec.WATER_CAPACITY) {
                water = Math.min(SteamEngineSpec.WATER_CAPACITY,
                        water + SteamEngineSpec.WATER_UNITS_PER_LEVEL);
            }
        }
    }

    /** 重新统计六面相邻炼药锅的水位总和。 */
    private void refreshCauldrons() {
        if (world == null) {
            cauldronLevels = 0;
            return;
        }
        int total = 0;
        for (Direction direction : Direction.values()) {
            total += cauldronLevel(world.getBlockState(pos.offset(direction)));
        }
        cauldronLevels = total;
    }

    private static int cauldronLevel(BlockState state) {
        if (state.getBlock() instanceof LeveledCauldronBlock && state.contains(LeveledCauldronBlock.LEVEL)) {
            return state.get(LeveledCauldronBlock.LEVEL);
        }
        return 0;
    }

    private void setCauldronLevel(BlockPos cauldronPos, int level) {
        BlockState state = world.getBlockState(cauldronPos);
        if (level <= 0) {
            world.setBlockState(cauldronPos, Blocks.CAULDRON.getDefaultState(), 3);
        } else if (state.contains(LeveledCauldronBlock.LEVEL)) {
            world.setBlockState(cauldronPos, state.with(LeveledCauldronBlock.LEVEL, level), 3);
        }
    }

    /** 从相邻炼药锅里挖走 1 级水；没有就返回 false。 */
    private boolean drawLevelFromCauldron() {
        if (world == null) {
            return false;
        }
        for (Direction direction : Direction.values()) {
            BlockPos cauldronPos = pos.offset(direction);
            int level = cauldronLevel(world.getBlockState(cauldronPos));
            if (level > 0) {
                setCauldronLevel(cauldronPos, level - 1);
                refreshCauldrons();
                return true;
            }
        }
        return false;
    }

    /**
     * 能不能工作：锅里有水、内部有存水、或挂着合法取水口，三者任一即可。
     *
     * <p>每 tick 会被相邻炉子调用，所以只看缓存值，不做世界扫描。
     */
    public boolean hasWater() {
        return water > 0 || cauldronLevels > 0 || intakeCount > 0;
    }

    public int getCauldronLevels() {
        return cauldronLevels;
    }

    // ------------------------------------------------------------------
    // 能量结算
    // ------------------------------------------------------------------

    /**
     * 一台炉子走完一圈时由 Mixin 调用：结算产出、扣水。
     */
    public void settleCycle() {
        double produced = SteamEngineSpec.CYCLE_KJ * efficiency;
        addEnergy(produced);
        producedSinceReport += produced;
        lastSettleTick = ticks;

        consumeWater(produced);
    }

    /**
     * 扣水：先挖相邻炼药锅（可视水箱），再扣内部存水，最后才是取水口兜底。
     *
     * <p>账面按 1 级 = {@link SteamEngineSpec#WATER_UNITS_PER_LEVEL} 单位、
     * 1 级 = {@link SteamEngineSpec#KJ_PER_WATER_LEVEL} kJ 折算，零头留在 {@code waterDebt} 里。
     */
    private void consumeWater(double producedKj) {
        waterDebt += producedKj;
        int units = (int) Math.floor(SteamEngineSpec.waterUnitsForKj(waterDebt));
        if (units <= 0) {
            return;
        }
        int remaining = units;
        while (remaining >= SteamEngineSpec.WATER_UNITS_PER_LEVEL && drawLevelFromCauldron()) {
            remaining -= SteamEngineSpec.WATER_UNITS_PER_LEVEL;
        }
        if (remaining > 0 && water > 0) {
            int taken = Math.min(remaining, water);
            water -= taken;
            remaining -= taken;
        }
        int paid = units - remaining;
        if (paid > 0) {
            waterDebt -= paid * SteamEngineSpec.KJ_PER_WATER_LEVEL
                    / SteamEngineSpec.WATER_UNITS_PER_LEVEL;
        }
        if (remaining > 0) {
            // 有取水口就当场补上，不留欠账；否则这一圈的水没着落，账也不该继续累积
            waterDebt = 0.0;
        }
    }

    private void addEnergy(double kj) {
        double next = energy + kj;
        if (next > SteamEngineSpec.CAPACITY_KJ) {
            overflowLoss += next - SteamEngineSpec.CAPACITY_KJ;
            energy = SteamEngineSpec.CAPACITY_KJ;
        } else {
            energy = next;
        }
    }

    /** 超出上限被损耗的能量（供调试与后续仪表使用）。 */
    public double getOverflowLoss() {
        return overflowLoss;
    }

    private byte computeState() {
        if (furnaceCount == 0) {
            return 4;
        }
        if (!hasWater()) {
            return 2;
        }
        if (energy >= SteamEngineSpec.CAPACITY_KJ) {
            return 3;
        }
        if (anyFurnaceBurning()) {
            return 1;
        }
        return 0;
    }

    private boolean anyFurnaceBurning() {
        if (world == null) {
            return false;
        }
        for (BlockPos furnacePos : boundFurnaces) {
            if (world.getBlockEntity(furnacePos) instanceof SteamFurnace steamFurnace
                    && steamFurnace.steelcloud$isBurning()) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------
    // 对外读数
    // ------------------------------------------------------------------

    public int getFurnaceCount() {
        return furnaceCount;
    }

    public float getEfficiency() {
        return efficiency;
    }

    public int getIntakeCount() {
        return intakeCount;
    }

    public int getPipeCount() {
        return pipeCount;
    }

    public int getShaftCount() {
        return shaftCount;
    }

    public int getConsumerCount() {
        return shaftCount;
    }

    public int getWater() {
        return water;
    }

    public int getWaterLevels() {
        return water / SteamEngineSpec.WATER_UNITS_PER_LEVEL;
    }

    public byte getStateCode() {
        return stateCode;
    }

    public double getPowerKjPerSecond() {
        return powerKjPerSecond;
    }

    public List<Text> statusLines() {
        List<Text> lines = new ArrayList<>();
        lines.add(Text.translatable("message.steelcloud-industry.steam.status.energy",
                Math.round(energy), SteamEngineSpec.CAPACITY_KJ,
                String.format(java.util.Locale.ROOT, "%.1f", powerKjPerSecond)).formatted(Formatting.GOLD));
        lines.add(Text.translatable("message.steelcloud-industry.steam.status.furnaces",
                furnaceCount, String.format(java.util.Locale.ROOT, "%.2f", efficiency)));
        lines.add(Text.translatable("message.steelcloud-industry.steam.status.water",
                water, SteamEngineSpec.WATER_CAPACITY, getWaterLevels(), cauldronLevels));
        lines.add(Text.translatable("message.steelcloud-industry.steam.status.intake", pipeCount, intakeCount));
        lines.add(Text.translatable("message.steelcloud-industry.steam.status.shaft_link",
                shaftCount, String.format(java.util.Locale.ROOT, "%.1f", speedRpm())));
        lines.add(Text.translatable("message.steelcloud-industry.steam.state." + stateKey()).formatted(color()));
        return lines;
    }

    private String stateKey() {
        return switch (stateCode) {
            case 1 -> "running";
            case 2 -> "dry";
            case 3 -> "full";
            case 4 -> "no_furnace";
            default -> "idle";
        };
    }

    private Formatting color() {
        return switch (stateCode) {
            case 1 -> Formatting.GREEN;
            case 2, 3 -> Formatting.RED;
            case 4 -> Formatting.YELLOW;
            default -> Formatting.GRAY;
        };
    }

    // ------------------------------------------------------------------
    // MechanicalEnergyStorage
    // ------------------------------------------------------------------

    @Override
    public long getEnergy() {
        return (long) Math.floor(energy);
    }

    @Override
    public long getCapacity() {
        return SteamEngineSpec.CAPACITY_KJ;
    }

    @Override
    public long insert(long amountKj, boolean simulate) {
        if (amountKj <= 0L) {
            return 0L;
        }
        long accepted = (long) Math.min(amountKj, SteamEngineSpec.CAPACITY_KJ - energy);
        accepted = Math.max(0L, accepted);
        if (!simulate) {
            energy += accepted;
        }
        return accepted;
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

    // ------------------------------------------------------------------
    // MechanicalEnergyProvider：下游来拉时才结算
    // ------------------------------------------------------------------

    @Override
    public long provideEnergy(long maxKj, boolean simulate) {
        return extract(maxKj, simulate);
    }

    @Override
    public float speedRpm() {
        // 只有真的有能量可送时才报转速：轴上的「在转」指示与核心是否出力保持一致，
        // 不会出现「核心空转、传动轴却在转」的假象。
        return energy > 0.0 ? SteamEngineSpec.SPEED_RPM : 0.0f;
    }

    // ------------------------------------------------------------------
    // NBT
    // ------------------------------------------------------------------

    @Override
    protected void writeNbt(NbtCompound nbt) {
        super.writeNbt(nbt);
        nbt.putDouble("steelcloud:steam_energy", energy);
        nbt.putInt("steelcloud:steam_water", water);
        nbt.putDouble("steelcloud:steam_water_debt", waterDebt);
        long[] furnaces = new long[boundFurnaces.size()];
        int index = 0;
        for (BlockPos furnacePos : boundFurnaces) {
            furnaces[index++] = furnacePos.asLong();
        }
        nbt.putLongArray("steelcloud:steam_furnaces", furnaces);
    }

    @Override
    public void readNbt(NbtCompound nbt) {
        super.readNbt(nbt);
        energy = Math.min(SteamEngineSpec.CAPACITY_KJ, nbt.getDouble("steelcloud:steam_energy"));
        water = Math.min(SteamEngineSpec.WATER_CAPACITY, nbt.getInt("steelcloud:steam_water"));
        waterDebt = nbt.getDouble("steelcloud:steam_water_debt");
        boundFurnaces.clear();
        for (long packed : nbt.getLongArray("steelcloud:steam_furnaces")) {
            boundFurnaces.add(BlockPos.fromLong(packed));
        }
        needsRefresh = true;
    }

    @Override
    public List<Text> diagnosticLines() {
        return statusLines();
    }
}
