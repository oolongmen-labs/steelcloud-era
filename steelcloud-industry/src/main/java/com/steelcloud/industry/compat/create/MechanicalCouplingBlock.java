package com.steelcloud.industry.compat.create;

import com.steelcloud.industry.content.DriveShaftBlock;
import com.steelcloud.industry.content.MechanicalPortBlock;
import com.simibubi.create.content.kinetics.base.IRotate;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.block.BlockWithEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityTicker;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.EnumProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;
import net.minecraft.world.WorldView;
import org.jetbrains.annotations.Nullable;

/**
 * 机械联轴器方块：钢云传动轴 → Create 动力学的转接件。
 *
 * <p>它是「单向门」：钢云的能量能出去，Create 的能量进不来。
 * 方块自身带一个轴向属性，只有轴向两面能对接轴，所以贴墙、立着装都可以。
 */
public class MechanicalCouplingBlock extends BlockWithEntity implements IRotate, MechanicalPortBlock {
    public static final EnumProperty<Direction.Axis> AXIS = Properties.AXIS;

    public MechanicalCouplingBlock(Settings settings) {
        super(settings);
        setDefaultState(getDefaultState().with(AXIS, Direction.Axis.Y));
    }

    @Override
    protected void appendProperties(StateManager.Builder<net.minecraft.block.Block, BlockState> builder) {
        builder.add(AXIS);
    }

    // ------------------------------------------------------------------ 放置

    @Override
    public @Nullable BlockState getPlacementState(ItemPlacementContext ctx) {
        World world = ctx.getWorld();
        BlockPos pos = ctx.getBlockPos();
        // 1) 贴着 Create 的动力学方块放：直接用那根轴的轴向
        for (Direction direction : Direction.values()) {
            if (world.getBlockEntity(pos.offset(direction)) instanceof KineticBlockEntity) {
                return getDefaultState().with(AXIS, direction.getAxis());
            }
        }
        // 2) 贴着钢云传动轴放：跟着传动轴走
        for (Direction direction : Direction.values()) {
            BlockState neighbor = world.getBlockState(pos.offset(direction));
            if (neighbor.getBlock() instanceof DriveShaftBlock && neighbor.contains(DriveShaftBlock.property(direction.getOpposite()))
                    && neighbor.get(DriveShaftBlock.property(direction.getOpposite()))) {
                return getDefaultState().with(AXIS, direction.getAxis());
            }
        }
        // 3) 都没有：按玩家水平朝向定轴，玩家可以之后用扳手转
        Direction facing = ctx.getHorizontalPlayerFacing();
        return getDefaultState().with(AXIS, facing.getAxis());
    }

    @Override
    public void onBlockAdded(BlockState state, World world, BlockPos pos, BlockState oldState, boolean notify) {
        super.onBlockAdded(state, world, pos, oldState, notify);
        // Create 的动力学方块就是在这里 attachKinetics 的：/setblock 不会触发 onPlaced，
        // 但一定会触发 onBlockAdded，所以两者都挂上，联轴器才不会「有方块却没进网络」。
        if (!world.isClient && world.getBlockEntity(pos) instanceof MechanicalCouplingBlockEntity coupling) {
            coupling.attachKinetics();
            coupling.reActivateSource = true;
            coupling.updateGeneratedRotation();
        }
    }

    @Override
    public void onPlaced(World world, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack itemStack) {
        super.onPlaced(world, pos, state, placer, itemStack);
        if (!world.isClient && world.getBlockEntity(pos) instanceof MechanicalCouplingBlockEntity coupling) {
            coupling.reActivateSource = true;
        }
    }

    @Override
    public void onStateReplaced(BlockState state, World world, BlockPos pos, BlockState newState, boolean moved) {
        if (!world.isClient && !state.isOf(newState.getBlock())
                && world.getBlockEntity(pos) instanceof KineticBlockEntity kinetic) {
            kinetic.detachKinetics();
            kinetic.removeSource();
        }
        super.onStateReplaced(state, world, pos, newState, moved);
    }

    // ------------------------------------------------------------------ 方块实体

    @Override
    public BlockRenderType getRenderType(BlockState state) {
        return BlockRenderType.MODEL;
    }

    @Override
    public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new MechanicalCouplingBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(World world, BlockState state, BlockEntityType<T> type) {
        return checkType(type, CreateCompat.MECHANICAL_COUPLING_ENTITY, MechanicalCouplingBlockEntity::tick);
    }

    // ------------------------------------------------------------------ Create 动力学接口

    @Override
    public boolean hasShaftTowards(WorldView world, BlockPos pos, BlockState state, Direction face) {
        return face.getAxis() == state.get(AXIS);
    }

    @Override
    public Direction.Axis getRotationAxis(BlockState state) {
        return state.get(AXIS);
    }

    // ------------------------------------------------------------------ 交互

    @Override
    public ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player,
                              Hand hand, BlockHitResult hit) {
        if (world.isClient) {
            return ActionResult.SUCCESS;
        }
        if (world.getBlockEntity(pos) instanceof MechanicalCouplingBlockEntity coupling
                && player instanceof ServerPlayerEntity serverPlayer) {
            serverPlayer.sendMessage(Text.translatable("message.steelcloud-industry.mechanical_coupling.header")
                    .formatted(Formatting.AQUA), false);
            for (Text line : coupling.statusLines()) {
                serverPlayer.sendMessage(line, false);
            }
        }
        return ActionResult.CONSUME;
    }
}
