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
public class SteamEngineCoreBlockEntity extends BlockEntity implements MechanicalEnergyStorage {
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
    private double transferLoss;
    private final List<BlockPos> energyConsumers = new ArrayList<>();
    private byte stateCode;
    private double producedSinceReport;
    private double powerKjPerSecond;
    private int lastSettleTick = -1000;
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
        }
        core.transferEnergy();
        core.stateCode = core.computeState();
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

        ShaftNetwork.Result shaftNetwork = ShaftNetwork.scan(world, pos);
        shaftCount = shaftNetwork.shafts();
        energyConsumers.clear();
        energyConsumers.addAll(shaftNetwork.consumers());
        transferLoss = SteamEngineSpec.transferLoss(shaftCount);

        WaterNetwork.Result network = WaterNetwork.scan(world, pos);
        intakeCount = network.intakes().size();
        pipeCount = network.pipes();
        com.steelcloud.industry.SteelCloudIndustry.LOGGER.debug(
                "steam core {} refresh: pipes={} intakes={} furnaces={}",
                pos.toShortString(), pipeCount, intakeCount, furnaceCount);
        networkCauldrons.clear();
        networkCauldrons.addAll(network.cauldrons());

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

    private void refillWater() {
        if (world == null) {
            return;
        }
        // ① 相邻炼药锅：手动/应急水箱（抽 1 级 = 1000 单位）
        for (Direction direction : Direction.values()) {
            if (water >= SteamEngineSpec.WATER_CAPACITY) {
                break;
            }
            BlockPos cauldronPos = pos.offset(direction);
            int level = cauldronLevel(world.getBlockState(cauldronPos));
            if (level > 0) {
                setCauldronLevel(cauldronPos, level - 1);
                water = Math.min(SteamEngineSpec.WATER_CAPACITY,
                        water + SteamEngineSpec.WATER_UNITS_PER_LEVEL);
            }
        }
        // ② 管网：只要有合法取水口就稳定供水，并把管网旁的炼药锅补满（可视水箱）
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

    public boolean hasWater() {
        return water > 0;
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

        waterDebt += produced;
        double units = SteamEngineSpec.waterUnitsForKj(waterDebt);
        int whole = (int) Math.floor(units);
        if (whole > 0) {
            int consumed = Math.min(whole, water);
            water -= consumed;
            waterDebt -= consumed * SteamEngineSpec.KJ_PER_WATER_LEVEL / SteamEngineSpec.WATER_UNITS_PER_LEVEL;
            if (consumed < whole) {
                waterDebt = 0.0;
            }
        }
    }

    /**
     * 每 tick 把缓冲里的能量按传动轴网络推给负载。
     *
     * <p>先按「每个负载均分本 tick 预算」算毛额，再按损耗率折算实际送达量，
     * 所以轴上损耗掉的部分是从核心账上真实扣掉的，不会凭空回到缓冲。
     */
    private void transferEnergy() {
        if (world == null || energy <= 0.0 || energyConsumers.isEmpty()) {
            return;
        }
        double budget = Math.min(energy, SteamEngineSpec.TRANSFER_KJ_PER_SECOND / 20.0);
        if (budget <= 1.0e-6) {
            return;
        }
        double factor = Math.max(0.1, 1.0 - transferLoss);
        double share = budget / energyConsumers.size();
        double spent = 0.0;
        for (BlockPos consumerPos : energyConsumers) {
            BlockEntity entity = world.getBlockEntity(consumerPos);
            if (!(entity instanceof MechanicalEnergyConsumer consumer)) {
                continue;
            }
            double gross = Math.min(share, energy - spent);
            if (gross <= 0.0) {
                break;
            }
            long deliverable = (long) Math.floor(gross * factor);
            if (deliverable <= 0L) {
                continue;
            }
            long accepted = consumer.acceptEnergy(deliverable, false);
            if (accepted > 0L) {
                spent += accepted / factor;
            }
        }
        if (spent > 0.0) {
            energy = Math.max(0.0, energy - spent);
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
        if (water <= 0 && intakeCount == 0) {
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
        return energyConsumers.size();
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
                water, SteamEngineSpec.WATER_CAPACITY, getWaterLevels()));
        lines.add(Text.translatable("message.steelcloud-industry.steam.status.intake", pipeCount, intakeCount));
        lines.add(Text.translatable("message.steelcloud-industry.steam.status.shaft",
                shaftCount, energyConsumers.size(),
                String.format(java.util.Locale.ROOT, "%.1f", transferLoss * 100.0)));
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
}
