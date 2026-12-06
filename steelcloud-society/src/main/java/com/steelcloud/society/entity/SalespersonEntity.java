package com.steelcloud.society.entity;

import com.steelcloud.core.api.SteelCloudServices;
import com.steelcloud.core.api.economy.EconomyService;
import com.steelcloud.core.api.society.CompanyService;
import com.steelcloud.core.api.trade.TradeCounter;
import com.steelcloud.society.SocietyIds;
import net.minecraft.block.BlockState;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.data.DataTracker;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.data.TrackedDataHandlerRegistry;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.mob.PathAwareEntity;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.text.Text;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.registry.Registries;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.world.World;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.UUID;

/**
 * 售货员：玩家样式外观、无血量、不可推挤、不可被常规伤害击杀（/kill 仍有效）。
 * 绑定 Workstation（补货点）与 Counter（营业点），任一被拆/被改则自动移除。
 */
public class SalespersonEntity extends PathAwareEntity implements TradeCounter {
    public enum Phase {
        IDLE, TO_WORKSTATION, RESTOCKING, TO_COUNTER, AT_COUNTER
    }

    private String department = SocietyIds.DEPT_TREASURY;
    private UUID companyId;
    private BlockPos workstation = BlockPos.ORIGIN;
    private BlockPos counter = BlockPos.ORIGIN;
    private String workstationBlock = "";
    private String workstationState = "";
    private String counterBlock = "";
    private String counterState = "";

    /** 客户端要读绑定位置（调试高亮），所以额外同步一份；服务端仍以字段为准。 */
    private static final TrackedData<BlockPos> TRACKED_WORKSTATION =
            DataTracker.registerData(SalespersonEntity.class, TrackedDataHandlerRegistry.BLOCK_POS);
    private static final TrackedData<BlockPos> TRACKED_COUNTER =
            DataTracker.registerData(SalespersonEntity.class, TrackedDataHandlerRegistry.BLOCK_POS);

    private final Map<Item, Integer> stock = new LinkedHashMap<>();
    /** 本轮补货抽中的收购清单（政府按物价表收这些物品）。 */
    private final java.util.List<Item> purchaseList = new java.util.ArrayList<>();

    private Phase phase = Phase.IDLE;
    private long restockEndTick;
    private long lastRestockDay = -1;
    private long phaseStartTick = 0L;

    public SalespersonEntity(EntityType<? extends PathAwareEntity> type, World world) {
        super(type, world);
        this.setPersistent();
    }

    @Override
    protected void initDataTracker() {
        super.initDataTracker();
        this.dataTracker.startTracking(TRACKED_WORKSTATION, BlockPos.ORIGIN);
        this.dataTracker.startTracking(TRACKED_COUNTER, BlockPos.ORIGIN);
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return true;
    }

    @Override
    public boolean damage(DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean isCollidable() {
        return false;
    }

    /**
     * 右键柜台：把货架与单价清单打到聊天栏。
     *
     * <p>真实的交易界面在 GUI 批次接入；这里先保证交易、定价、入账逻辑能被命令与右键完整调试。
     */
    @Override
    public ActionResult interactMob(PlayerEntity player, Hand hand) {
        if (this.getWorld().isClient || hand != Hand.MAIN_HAND) {
            return ActionResult.PASS;
        }
        if (!(player instanceof ServerPlayerEntity server)) {
            return ActionResult.PASS;
        }
        // 右键直接打开交易界面：左侧上方是售卖、下方是收购，买/卖都在同一屏
        com.steelcloud.society.net.SocietyNet.sendOpenTrade(server, this);
        return ActionResult.SUCCESS;
    }

    @Override
    public boolean canBeLeashedBy(net.minecraft.entity.player.PlayerEntity player) {
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        if (this.getWorld().isClient) {
            return;
        }
        if (this.age % 20 == 0) {
            validateBindings();
        }
        // 单个售货员的异常不能拖垮整个服务器（实体会在 ServerWorld.tick 里被调用，异常会直接崩溃）
        try {
            com.steelcloud.society.impl.ClerkSchedule.tickEntity(this);
        } catch (Throwable t) {
            com.steelcloud.society.SteelCloudSociety.LOGGER.error(
                    "售货员 " + this.getUuid() + " 的排班 tick 失败，已跳过本 tick", t);
        }
    }

    public void validateBindings() {
        if (!blockMatches(workstation, workstationBlock, workstationState)
                || !blockMatches(counter, counterBlock, counterState)) {
            if (this.getWorld() instanceof net.minecraft.server.world.ServerWorld server) {
                server.spawnParticles(net.minecraft.particle.ParticleTypes.POOF,
                        getX(), getBodyY(0.5), getZ(), 12, 0.3, 0.3, 0.3, 0.01);
            }
            this.discard();
        }
    }

    private boolean blockMatches(BlockPos pos, String expectedBlock, String expectedState) {
        if (pos == null || expectedBlock.isEmpty()) {
            return false;
        }
        if (!this.getWorld().isChunkLoaded(pos.getX() >> 4, pos.getZ() >> 4)) {
            return true;
        }
        BlockState state = this.getWorld().getBlockState(pos);
        Identifier id = Registries.BLOCK.getId(state.getBlock());
        if (!id.toString().equals(expectedBlock)) {
            return false;
        }
        return expectedState.isEmpty() || state.toString().equals(expectedState);
    }

    public void startMovingTo(BlockPos target, double speed) {
        if (target == null) {
            return;
        }
        this.getNavigation().startMovingTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5, speed);
    }

    public boolean isNear(BlockPos target) {
        return target != null && this.getBlockPos().getSquaredDistance(target) <= 6.25;
    }

    public void teleportNear(BlockPos target) {
        if (target == null) {
            return;
        }
        this.teleport(target.getX() + 0.5, target.getY() + 1.0, target.getZ() + 0.5);
    }

    // ---- TradeCounter：柜台交易引擎只认这几个方法 ----

    @Override
    public UUID id() {
        return getUuid();
    }

    @Override
    public Map<Item, Integer> stock() {
        return stock;
    }

    @Override
    public java.util.List<Item> purchaseList() {
        return purchaseList;
    }

    /** 补货时整表替换收购清单。 */
    public void setPurchaseList(java.util.List<Item> items) {
        purchaseList.clear();
        if (items != null) {
            purchaseList.addAll(items);
        }
    }

    @Override
    public int stockOf(Item item) {
        return stock.getOrDefault(item, 0);
    }

    @Override
    public void setStock(Item item, int count) {
        if (count <= 0) {
            stock.remove(item);
        } else {
            stock.put(item, count);
        }
    }

    /** 政府柜台只认物价表，不读市场成交价、成交也不回写市场。 */
    @Override
    public boolean usesPriceTable() {
        return SocietyIds.DEPT_TREASURY.equals(department);
    }

    /** 收购价：政府按物价表 sell 价收；企业柜台暂不收购。 */
    @Override
    public OptionalLong sellPrice(Item item) {
        if (!usesPriceTable()) {
            return OptionalLong.empty();
        }
        var table = SteelCloudServices.find(com.steelcloud.core.api.economy.PriceTableService.class);
        return table.isEmpty() ? OptionalLong.empty()
                : table.get().getSellPrice(new net.minecraft.item.ItemStack(item));
    }

    /** 收购款从政府账面出（政府直营，不凭空印钞）。 */
    @Override
    public UUID payerAccount() {
        return usesPriceTable() ? SocietyIds.GOVERNMENT_ACCOUNT : null;
    }

    /** 企业自定价；政府柜台没有企业价。 */
    @Override
    public OptionalLong companyPrice(Item item) {
        UUID owner = this.companyId;
        if (owner == null) {
            return OptionalLong.empty();
        }
        Optional<CompanyService> company = SteelCloudServices.find(CompanyService.class);
        return company.isEmpty() ? OptionalLong.empty() : company.get().priceOf(owner, item);
    }

    @Override
    public Identifier currencyId() {
        return SocietyIds.CURRENCY;
    }

    /** 收入去处：政府柜台记政府账面，企业柜台记企业资产（现收现熔，柜身不存钱）。 */
    @Override
    public void receiveRevenue(long amount, String reason) {
        if (SocietyIds.DEPT_TREASURY.equals(department)) {
            SteelCloudServices.find(EconomyService.class).ifPresent(economy -> {
                economy.ensureAccount(SocietyIds.GOVERNMENT);
                economy.deposit(SocietyIds.GOVERNMENT, amount, reason);
            });
        } else if (companyId != null) {
            SteelCloudServices.find(CompanyService.class)
                    .ifPresent(company -> company.depositAssets(companyId, amount));
        }
    }

    @Override
    public Text shelfOwner() {
        return Text.translatable(SocietyIds.DEPT_TREASURY.equals(department)
                ? "society.trade.shelf.owner.gov" : "society.trade.shelf.owner.company");
    }

    @Override
    public void writeCustomDataToNbt(NbtCompound nbt) {
        super.writeCustomDataToNbt(nbt);
        nbt.putString(SocietyIds.NBT_DEPARTMENT, department);
        if (companyId != null) {
            nbt.putUuid(SocietyIds.NBT_COMPANY, companyId);
        }
        nbt.put(SocietyIds.NBT_WORKSTATION, writeBinding(workstation, workstationBlock, workstationState));
        nbt.put(SocietyIds.NBT_COUNTER, writeBinding(counter, counterBlock, counterState));

        NbtList purchase = new NbtList();
        for (Item item : purchaseList) {
            NbtCompound c = new NbtCompound();
            c.putString("Item", Registries.ITEM.getId(item).toString());
            purchase.add(c);
        }
        nbt.put("Purchase", purchase);

        NbtList stockList = new NbtList();
        for (Map.Entry<Item, Integer> e : stock.entrySet()) {
            NbtCompound c = new NbtCompound();
            c.putString("Item", Registries.ITEM.getId(e.getKey()).toString());
            c.putInt("Count", e.getValue());
            stockList.add(c);
        }
        nbt.put(SocietyIds.NBT_STOCK, stockList);

        nbt.putLong(SocietyIds.NBT_RESTOCK_DAY, lastRestockDay);
        nbt.putString(SocietyIds.NBT_PHASE, phase.name());
        nbt.putLong(SocietyIds.NBT_RESTOCK_END, restockEndTick);
    }

    @Override
    public void readCustomDataFromNbt(NbtCompound nbt) {
        super.readCustomDataFromNbt(nbt);
        department = nbt.getString(SocietyIds.NBT_DEPARTMENT);
        if (department.isEmpty()) {
            department = SocietyIds.DEPT_TREASURY;
        }
        companyId = nbt.containsUuid(SocietyIds.NBT_COMPANY) ? nbt.getUuid(SocietyIds.NBT_COMPANY) : null;

        NbtCompound work = nbt.getCompound(SocietyIds.NBT_WORKSTATION);
        workstation = readPos(work);
        workstationBlock = work.getString(SocietyIds.NBT_BLOCK);
        workstationState = work.getString(SocietyIds.NBT_STATE);

        NbtCompound counterNbt = nbt.getCompound(SocietyIds.NBT_COUNTER);
        counter = readPos(counterNbt);
        counterBlock = counterNbt.getString(SocietyIds.NBT_BLOCK);
        counterState = counterNbt.getString(SocietyIds.NBT_STATE);

        stock.clear();
        NbtList stockList = nbt.getList(SocietyIds.NBT_STOCK, NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < stockList.size(); i++) {
            NbtCompound c = stockList.getCompound(i);
            Identifier id = Identifier.tryParse(c.getString("Item"));
            if (id == null) {
                continue;
            }
            Item item = Registries.ITEM.get(id);
            if (item != Items.AIR) {
                stock.put(item, c.getInt("Count"));
            }
        }

        purchaseList.clear();
        NbtList purchase = nbt.getList("Purchase", NbtElement.COMPOUND_TYPE);
        for (int i = 0; i < purchase.size(); i++) {
            Identifier id = Identifier.tryParse(purchase.getCompound(i).getString("Item"));
            if (id == null) {
                continue;
            }
            Item item = Registries.ITEM.get(id);
            if (item != Items.AIR) {
                purchaseList.add(item);
            }
        }

        lastRestockDay = nbt.getLong(SocietyIds.NBT_RESTOCK_DAY);
        restockEndTick = nbt.getLong(SocietyIds.NBT_RESTOCK_END);
        try {
            phase = Phase.valueOf(nbt.getString(SocietyIds.NBT_PHASE));
        } catch (IllegalArgumentException e) {
            phase = Phase.IDLE;
        }
        syncBindings();
    }

    private static NbtCompound writeBinding(BlockPos pos, String block, String state) {
        NbtCompound c = new NbtCompound();
        if (pos != null) {
            c.putIntArray(SocietyIds.NBT_POS, new int[]{pos.getX(), pos.getY(), pos.getZ()});
        }
        c.putString(SocietyIds.NBT_BLOCK, block == null ? "" : block);
        c.putString(SocietyIds.NBT_STATE, state == null ? "" : state);
        return c;
    }

    private static BlockPos readPos(NbtCompound c) {
        if (!c.contains(SocietyIds.NBT_POS, NbtElement.INT_ARRAY_TYPE)) {
            return BlockPos.ORIGIN;
        }
        int[] arr = c.getIntArray(SocietyIds.NBT_POS);
        return arr.length == 3 ? new BlockPos(arr[0], arr[1], arr[2]) : BlockPos.ORIGIN;
    }

    public String department() { return department; }

    public void setDepartment(String department) { this.department = department; }

    public Optional<UUID> companyId() { return Optional.ofNullable(companyId); }

    public void setCompanyId(UUID companyId) { this.companyId = companyId; }

    public BlockPos workstation() {
        return this.getWorld().isClient ? this.dataTracker.get(TRACKED_WORKSTATION) : workstation;
    }

    public BlockPos counter() {
        return this.getWorld().isClient ? this.dataTracker.get(TRACKED_COUNTER) : counter;
    }

    public void bindWorkstation(BlockPos pos) {
        this.workstation = pos;
        this.workstationBlock = blockIdAt(pos);
        this.workstationState = blockStateAt(pos);
        syncBindings();
    }

    public void bindCounter(BlockPos pos) {
        this.counter = pos;
        this.counterBlock = blockIdAt(pos);
        this.counterState = blockStateAt(pos);
        syncBindings();
    }

    /** 把绑定位置同步给客户端（只在服务端调用有意义）。 */
    private void syncBindings() {
        if (this.getWorld() == null || this.getWorld().isClient) {
            return;
        }
        this.dataTracker.set(TRACKED_WORKSTATION, workstation == null ? BlockPos.ORIGIN : workstation);
        this.dataTracker.set(TRACKED_COUNTER, counter == null ? BlockPos.ORIGIN : counter);
    }

    private String blockIdAt(BlockPos pos) {
        return Registries.BLOCK.getId(getWorld().getBlockState(pos).getBlock()).toString();
    }

    private String blockStateAt(BlockPos pos) {
        return getWorld().getBlockState(pos).toString();
    }

    public Phase phase() { return phase; }

    public void setPhase(Phase phase) { this.phase = phase; }

    public long lastRestockDay() { return lastRestockDay; }

    public void setLastRestockDay(long day) { this.lastRestockDay = day; }

    public void beginRestocking(long endTick) {
        this.phase = Phase.RESTOCKING;
        this.restockEndTick = endTick;
    }

    public long restockEndTick() {
        return restockEndTick;
    }

    public boolean isRestocking() {
        return phase == Phase.RESTOCKING;
    }

    public long phaseStartTick() {
        return phaseStartTick;
    }

    public void beginPhase(Phase next, long now) {
        this.phase = next;
        this.phaseStartTick = now;
    }
}
