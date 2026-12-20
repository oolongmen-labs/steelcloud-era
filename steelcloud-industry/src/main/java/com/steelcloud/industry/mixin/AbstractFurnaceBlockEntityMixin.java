package com.steelcloud.industry.mixin;

import com.steelcloud.industry.content.SteamEngineCoreBlockEntity;
import com.steelcloud.industry.content.SteamEngineSpec;
import com.steelcloud.industry.content.SteamFurnace;
import net.minecraft.block.AbstractFurnaceBlock;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 把原版熔炉改造成「蒸汽锅炉」。
 *
 * <p>为什么整体接管 tick 而不是只改某一个方法：原版 {@code canAcceptRecipeOutput}
 * 是静态方法、只拿得到物品槽，拿不到方块实体本身，无法判断这台炉子是否绑定了核心；
 * 且空输入槽时它直接返回 false，进度条永远不会动。所以这里在 tick 的 HEAD 判断绑定关系，
 * 命中就完整跑蒸汽逻辑并取消原版 —— 燃料消耗、燃烧时间、岩浆桶返还仍按原版规则照抄。
 */
@Mixin(AbstractFurnaceBlockEntity.class)
public abstract class AbstractFurnaceBlockEntityMixin extends BlockEntity implements SteamFurnace {
    @Shadow
    private int burnTime;
    @Shadow
    private int fuelTime;
    @Shadow
    private int cookTime;
    @Shadow
    private int cookTimeTotal;

    @Shadow
    public abstract ItemStack getStack(int slot);

    @Shadow
    public abstract void setStack(int slot, ItemStack stack);

    @Shadow
    protected abstract int getFuelTime(ItemStack fuel);

    @Unique
    private BlockPos steelcloud$corePos;
    @Unique
    private SteamEngineCoreBlockEntity steelcloud$coreCache;

    protected AbstractFurnaceBlockEntityMixin(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private static void steelcloud$onTick(World world, BlockPos pos, BlockState state,
                                          AbstractFurnaceBlockEntity furnace, CallbackInfo ci) {
        if (world.isClient) {
            return;
        }
        if (!(furnace instanceof SteamFurnace steamFurnace) || steamFurnace.steelcloud$getCorePos() == null) {
            return;
        }
        SteamEngineCoreBlockEntity core = steamFurnace.steelcloud$resolveCore();
        if (core == null) {
            return;
        }
        steamFurnace.steelcloud$steamTick(world, pos, state, core);
        ci.cancel();
    }

    @Override
    public void steelcloud$steamTick(World world, BlockPos pos, BlockState state, SteamEngineCoreBlockEntity core) {
        boolean wasLit = this.burnTime > 0;
        boolean dirty = false;

        if (this.burnTime > 0) {
            --this.burnTime;
        }

        boolean canRun = core.hasWater();
        ItemStack fuel = this.getStack(1);

        // 点火：与原版一致（消耗 1 个燃料、岩浆桶返还空桶）
        if (this.burnTime <= 0 && canRun && !fuel.isEmpty()) {
            int fuelTicks = this.getFuelTime(fuel);
            if (fuelTicks > 0) {
                this.burnTime = fuelTicks;
                this.fuelTime = fuelTicks;
                Item item = fuel.getItem();
                fuel.decrement(1);
                if (fuel.isEmpty()) {
                    Item remainder = item.getRecipeRemainder();
                    this.setStack(1, remainder == null ? ItemStack.EMPTY : new ItemStack(remainder));
                }
                dirty = true;
            }
        }

        if (this.burnTime > 0 && canRun) {
            int cycle = steelcloud$cycleTicks(state);
            if (this.cookTimeTotal != cycle) {
                this.cookTimeTotal = cycle;
            }
            ++this.cookTime;
            if (this.cookTime >= this.cookTimeTotal) {
                this.cookTime = 0;
                core.settleCycle();
                dirty = true;
            }
        } else {
            if (this.cookTime != 0) {
                this.cookTime = 0;
                dirty = true;
            }
            // 缺水/无核心：紧急压火，避免继续空烧燃料
            if (this.burnTime > 0 && !canRun) {
                this.burnTime = 0;
                dirty = true;
            }
        }

        boolean lit = this.burnTime > 0;
        if (wasLit != lit) {
            world.setBlockState(pos, state.with(AbstractFurnaceBlock.LIT, lit), 3);
            dirty = true;
        }
        if (dirty) {
            this.markDirty();
        }
    }

    @Override
    public boolean steelcloud$isBurning() {
        return this.burnTime > 0;
    }

    @Override
    public int steelcloud$burnTicks() {
        return this.burnTime;
    }

    @Override
    public int steelcloud$cookTicks() {
        return this.cookTime;
    }

    @Override
    public int steelcloud$cookTotalTicks() {
        return this.cookTimeTotal;
    }

    @Unique
    private static int steelcloud$cycleTicks(BlockState state) {
        return state.isOf(Blocks.BLAST_FURNACE) || state.isOf(Blocks.SMOKER)
                ? SteamEngineSpec.FAST_CYCLE_TICKS
                : SteamEngineSpec.FURNACE_CYCLE_TICKS;
    }

    @Inject(method = "writeNbt", at = @At("TAIL"))
    private void steelcloud$writeCoreBinding(NbtCompound nbt, CallbackInfo ci) {
        if (this.steelcloud$corePos != null) {
            nbt.putLong("steelcloud:steam_core", this.steelcloud$corePos.asLong());
        }
    }

    @Inject(method = "readNbt", at = @At("TAIL"))
    private void steelcloud$readCoreBinding(NbtCompound nbt, CallbackInfo ci) {
        this.steelcloud$coreCache = null;
        this.steelcloud$corePos = nbt.contains("steelcloud:steam_core")
                ? BlockPos.fromLong(nbt.getLong("steelcloud:steam_core"))
                : null;
    }

    @Override
    @Nullable
    public BlockPos steelcloud$getCorePos() {
        return this.steelcloud$corePos;
    }

    @Override
    public void steelcloud$setCorePos(@Nullable BlockPos corePos) {
        this.steelcloud$corePos = corePos == null ? null : corePos.toImmutable();
        this.steelcloud$coreCache = null;
    }

    @Override
    @Nullable
    public SteamEngineCoreBlockEntity steelcloud$resolveCore() {
        if (this.steelcloud$corePos == null) {
            return null;
        }
        if (this.steelcloud$coreCache != null) {
            if (!this.steelcloud$coreCache.isRemoved()) {
                return this.steelcloud$coreCache;
            }
            this.steelcloud$coreCache = null;
        }
        if (this.world != null) {
            BlockEntity blockEntity = this.world.getBlockEntity(this.steelcloud$corePos);
            if (blockEntity instanceof SteamEngineCoreBlockEntity core) {
                this.steelcloud$coreCache = core;
                return core;
            }
        }
        // 核心没了：解绑，回到原版熔炉行为
        this.steelcloud$corePos = null;
        return null;
    }
}
