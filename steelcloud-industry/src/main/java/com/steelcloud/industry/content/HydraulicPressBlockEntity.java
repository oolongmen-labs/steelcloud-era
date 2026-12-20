package com.steelcloud.industry.content;

import net.minecraft.block.BlockState;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.inventory.Inventories;
import net.minecraft.inventory.SidedInventory;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.collection.DefaultedList;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 液压机方块实体。
 *
 * <p>能量口习性：
 * <ul>
 *   <li>只「拉」能量：每 tick 向相邻的 {@link MechanicalEnergyProvider}（传动轴端点/蒸汽机/飞轮）索要；</li>
 *   <li>相邻没有上游时停机，提示 {@code no_drive}；</li>
 *   <li>单件消耗 {@code energy_kj}，加工时间由转速决定：{@code ticks × 32 / RPM}。</li>
 * </ul>
 * 物品口习性（SidedInventory，原版漏斗可直接用）：
 * <ul>
 *   <li>输入槽：上方、背面可插入；</li>
 *   <li>输出槽：下方、正面可抽出。</li>
 * </ul>
 */
public class HydraulicPressBlockEntity extends BlockEntity implements SidedInventory, MechanicalEnergyConsumer, DiagnosticProvider {
    public static final int SLOT_INPUT = 0;
    public static final int SLOT_OUTPUT = 1;
    /** 每 tick 最多从上游拉多少 kJ（=200 kJ/s）。 */
    public static final double MAX_KJ_PER_TICK = 10.0;
    /** 没有读到转速时的默认值。 */
    private static final float DEFAULT_RPM = 32.0f;

    private final DefaultedList<ItemStack> items = DefaultedList.ofSize(2, ItemStack.EMPTY);
    private double buffer;
    private int progress;
    private int requiredTicks;
    private Identifier currentRecipeId;
    private boolean active;
    private boolean hasDrive;
    private float speedRpm;
    private int ticks;
    private double consumedWindow;
    private double consumedKjPerSecond;

    public HydraulicPressBlockEntity(BlockPos pos, BlockState state) {
        super(IndustryContent.HYDRAULIC_PRESS_ENTITY, pos, state);
    }

    // ------------------------------------------------------------------ tick

    public static void tick(World world, BlockPos pos, BlockState state, HydraulicPressBlockEntity press) {
        if (world.isClient) {
            return;
        }
        press.ticks++;
        press.resolveDrive(world);
        boolean nowActive = press.process(world);
        if (nowActive != press.active) {
            press.active = nowActive;
            BlockState updated = state.with(HydraulicPressBlock.ACTIVE, nowActive);
            if (world.getBlockState(pos) != updated) {
                world.setBlockState(pos, updated, net.minecraft.block.Block.NOTIFY_LISTENERS);
            }
        }
        if (press.ticks % 20 == 0) {
            press.consumedKjPerSecond = press.consumedWindow;
            press.consumedWindow = 0.0;
            press.markDirty();
        }
    }

    /** 找相邻的上游，取最大转速；没有就停机。 */
    private void resolveDrive(World world) {
        hasDrive = false;
        float best = 0.0f;
        for (Direction direction : Direction.values()) {
            BlockEntity neighbor = world.getBlockEntity(pos.offset(direction));
            if (neighbor instanceof MechanicalEnergyProvider provider
                    && provider.canConnect(direction.getOpposite())) {
                hasDrive = true;
                best = Math.max(best, provider.speedRpm());
            }
        }
        speedRpm = best > 0.0f ? best : (hasDrive ? DEFAULT_RPM : 0.0f);
    }

    private boolean process(World world) {
        PressingRecipe recipe = resolveRecipe(world);
        if (recipe == null) {
            progress = 0;
            requiredTicks = 0;
            currentRecipeId = null;
            return false;
        }
        if (!hasDrive) {
            requiredTicks = 0;
            return false;
        }
        float factor = Math.max(0.05f, speedRpm / DEFAULT_RPM);
        requiredTicks = Math.max(1, (int) Math.ceil(recipe.getTicks() / factor));
        double needPerTick = recipe.getEnergyKj() * (double) factor / Math.max(1, recipe.getTicks());
        double pulled = pullEnergy(world, Math.min(MAX_KJ_PER_TICK, Math.max(0.0, needPerTick - buffer + 0.001)));
        buffer += pulled;
        if (buffer + 1.0e-6 < needPerTick) {
            return false;
        }
        buffer -= needPerTick;
        consumedWindow += needPerTick;
        progress++;
        if (progress < requiredTicks) {
            return true;
        }
        // 完成：先确认输出放得下，再扣输入
        ItemStack result = recipe.getOutput(world.getRegistryManager()).copy();
        if (!canAcceptResult(result)) {
            progress = requiredTicks - 1;
            return true;
        }
        items.get(SLOT_INPUT).decrement(1);
        if (items.get(SLOT_OUTPUT).isEmpty()) {
            items.set(SLOT_OUTPUT, result);
        } else {
            items.get(SLOT_OUTPUT).increment(result.getCount());
        }
        progress = 0;
        markDirty();
        return true;
    }

    private double pullEnergy(World world, double want) {
        double got = 0.0;
        for (Direction direction : Direction.values()) {
            if (want - got <= 1.0e-6) {
                break;
            }
            BlockEntity neighbor = world.getBlockEntity(pos.offset(direction));
            if (!(neighbor instanceof MechanicalEnergyProvider provider)
                    || !provider.canConnect(direction.getOpposite())) {
                continue;
            }
            long ask = (long) Math.ceil(want - got);
            if (ask <= 0L) {
                break;
            }
            got += provider.provideEnergy(direction.getOpposite(), ask, false);
        }
        return got;
    }

    private PressingRecipe resolveRecipe(World world) {
        ItemStack input = items.get(SLOT_INPUT);
        if (input.isEmpty()) {
            return null;
        }
        SimpleInventory probe = new SimpleInventory(input.copyWithCount(1));
        return world.getRecipeManager().getFirstMatch(IndustryRecipes.PRESSING, probe, world).orElse(null);
    }

    private boolean canAcceptResult(ItemStack result) {
        ItemStack output = items.get(SLOT_OUTPUT);
        if (output.isEmpty()) {
            return result.getCount() <= result.getMaxCount();
        }
        return ItemStack.canCombine(output, result)
                && output.getCount() + result.getCount() <= output.getMaxCount();
    }

    // ------------------------------------------------------------------ 物品

    public ItemStack insertInput(ItemStack stack) {
        ItemStack input = items.get(SLOT_INPUT);
        if (input.isEmpty()) {
            items.set(SLOT_INPUT, stack.split(Math.min(stack.getCount(), stack.getMaxCount())));
            markDirty();
            return stack;
        }
        if (ItemStack.canCombine(input, stack)) {
            int room = input.getMaxCount() - input.getCount();
            int moved = Math.min(room, stack.getCount());
            input.increment(moved);
            stack.decrement(moved);
            markDirty();
        }
        return stack;
    }

    @Override
    public int[] getAvailableSlots(Direction side) {
        Direction facing = getCachedState().get(HydraulicPressBlock.FACING);
        if (side == Direction.UP || side == facing.getOpposite()) {
            return new int[]{SLOT_INPUT};
        }
        if (side == Direction.DOWN || side == facing) {
            return new int[]{SLOT_OUTPUT};
        }
        return new int[]{SLOT_INPUT, SLOT_OUTPUT};
    }

    @Override
    public boolean canInsert(int slot, ItemStack stack, Direction dir) {
        return slot == SLOT_INPUT;
    }

    @Override
    public boolean canExtract(int slot, ItemStack stack, Direction dir) {
        return slot == SLOT_OUTPUT;
    }

    @Override
    public boolean isValid(int slot, ItemStack stack) {
        return slot == SLOT_INPUT;
    }

    // ------------------------------------------------------------------ 读数

    public List<Text> statusLines() {
        List<Text> lines = new ArrayList<>();
        PressingRecipe recipe = world == null ? null : resolveRecipe(world);
        lines.add(Text.translatable("message.steelcloud-industry.press.drive",
                        hasDrive ? speedRpm : 0.0f,
                        String.format(Locale.ROOT, "%.1f", buffer),
                        String.format(Locale.ROOT, "%.1f", consumedKjPerSecond))
                .formatted(hasDrive ? Formatting.GREEN : Formatting.RED));
        if (recipe != null) {
            lines.add(Text.translatable("message.steelcloud-industry.press.progress",
                    progress, requiredTicks,
                    recipe.getEnergyKj(), recipe.getTicks()));
        } else {
            lines.add(Text.translatable("message.steelcloud-industry.press.no_recipe").formatted(Formatting.GRAY));
        }
        lines.add(Text.translatable("message.steelcloud-industry.press.slots",
                items.get(SLOT_INPUT).isEmpty() ? "-" : items.get(SLOT_INPUT).getName().getString(),
                items.get(SLOT_INPUT).getCount(),
                items.get(SLOT_OUTPUT).isEmpty() ? "-" : items.get(SLOT_OUTPUT).getName().getString(),
                items.get(SLOT_OUTPUT).getCount()));
        return lines;
    }

    public boolean hasDrive() {
        return hasDrive;
    }

    public float getSpeedRpm() {
        return speedRpm;
    }

    public int getProgress() {
        return progress;
    }

    public double getBuffer() {
        return buffer;
    }

    // ------------------------------------------------------------------ 配方手册

    /**
     * 列出压制配方（空手潜行右键 / {@code /steelcloud industry press recipes}）。
     *
     * <p>0.1.0 只有状态读数，看不到「这台机器到底能压什么」（问题⑩）。
     *
     * @param onlyMatching 只列与输入槽匹配的配方
     * @param limit        最多列多少条，超出部分给一行提示
     */
    public List<Text> recipeLines(boolean onlyMatching, int limit) {
        return recipeLines(world, onlyMatching ? items.get(SLOT_INPUT) : ItemStack.EMPTY, onlyMatching, limit);
    }

    /** 不依赖方块的配方列表（命令在没站在液压机旁也能查）。 */
    public static List<Text> recipeLines(net.minecraft.world.World world, ItemStack input,
                                         boolean onlyMatching, int limit) {
        List<Text> lines = new ArrayList<>();
        if (world == null) {
            return lines;
        }
        List<PressingRecipe> recipes = new ArrayList<>(world.getRecipeManager().listAllOfType(IndustryRecipes.PRESSING));
        recipes.sort(java.util.Comparator.comparing(recipe -> recipe.getId().toString()));
        if (onlyMatching && !input.isEmpty()) {
            recipes.removeIf(recipe -> !recipe.getIngredient().test(input));
        }
        lines.add(Text.translatable("message.steelcloud-industry.press.recipes.header",
                recipes.size(),
                onlyMatching && !input.isEmpty()
                        ? Text.translatable("message.steelcloud-industry.press.recipes.filtered")
                        : Text.empty()).formatted(Formatting.AQUA));
        if (recipes.isEmpty()) {
            lines.add(Text.translatable("message.steelcloud-industry.press.recipes.none").formatted(Formatting.GRAY));
            return lines;
        }
        int shown = 0;
        for (PressingRecipe recipe : recipes) {
            if (shown >= limit) {
                lines.add(Text.translatable("message.steelcloud-industry.press.recipes.more",
                        recipes.size() - shown).formatted(Formatting.DARK_GRAY));
                break;
            }
            ItemStack[] inputs = recipe.getIngredient().getMatchingStacks();
            String inputName = inputs.length == 0 ? "-" : inputs[0].getName().getString();
            ItemStack result = recipe.getOutput(world.getRegistryManager());
            lines.add(Text.translatable("message.steelcloud-industry.press.recipes.line",
                    inputName,
                    result.getName().getString(),
                    result.getCount(),
                    recipe.getEnergyKj(),
                    recipe.getTicks()).formatted(Formatting.GRAY));
            shown++;
        }
        return lines;
    }

    // ------------------------------------------------------------------ 兼容旧接口

    @Override
    public long acceptEnergy(long amountKj, boolean simulate) {
        if (amountKj <= 0L) {
            return 0L;
        }
        long accepted = Math.min(amountKj, (long) Math.ceil(MAX_KJ_PER_TICK));
        if (!simulate) {
            buffer += accepted;
        }
        return accepted;
    }

    // ------------------------------------------------------------------ NBT

    @Override
    protected void writeNbt(NbtCompound nbt) {
        super.writeNbt(nbt);
        Inventories.writeNbt(nbt, items);
        nbt.putDouble("steelcloud:press_buffer", buffer);
        nbt.putInt("steelcloud:press_progress", progress);
        nbt.putBoolean("steelcloud:press_active", active);
    }

    @Override
    public void readNbt(NbtCompound nbt) {
        super.readNbt(nbt);
        Inventories.readNbt(nbt, items);
        buffer = nbt.getDouble("steelcloud:press_buffer");
        progress = nbt.getInt("steelcloud:press_progress");
        active = nbt.getBoolean("steelcloud:press_active");
    }

    // ------------------------------------------------------------------ Inventory

    @Override
    public int size() {
        return items.size();
    }

    @Override
    public boolean isEmpty() {
        return items.stream().allMatch(ItemStack::isEmpty);
    }

    @Override
    public ItemStack getStack(int slot) {
        return items.get(slot);
    }

    @Override
    public ItemStack removeStack(int slot, int amount) {
        ItemStack stack = Inventories.splitStack(items, slot, amount);
        if (!stack.isEmpty()) {
            markDirty();
        }
        return stack;
    }

    @Override
    public ItemStack removeStack(int slot) {
        ItemStack stack = Inventories.removeStack(items, slot);
        markDirty();
        return stack;
    }

    @Override
    public void setStack(int slot, ItemStack stack) {
        items.set(slot, stack);
        markDirty();
    }

    @Override
    public void clear() {
        items.clear();
    }

    @Override
    public void markDirty() {
        super.markDirty();
    }

    @Override
    public boolean canPlayerUse(net.minecraft.entity.player.PlayerEntity player) {
        return true;
    }

    @Override
    public void onOpen(net.minecraft.entity.player.PlayerEntity player) {
    }

    @Override
    public void onClose(net.minecraft.entity.player.PlayerEntity player) {
    }


    @Override
    public List<Text> diagnosticLines() {
        return statusLines();
    }
}
