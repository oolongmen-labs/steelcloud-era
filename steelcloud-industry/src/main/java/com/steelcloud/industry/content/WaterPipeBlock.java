package com.steelcloud.industry.content;

import net.minecraft.block.AbstractCauldronBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.FluidFillable;
import net.minecraft.fluid.Fluid;
import net.minecraft.fluid.FluidState;
import net.minecraft.block.ShapeContext;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import net.minecraft.world.WorldAccess;

/**
 * 铜水管：六面自动互连，贴到蒸汽机核心或炼药锅时表现为一个端口。
 *
 * <p>方块本身没有方块实体，也不做流体模拟；连通性与取水口由核心在结构变化时扫描。
 * 这样管道可以大量铺设而不产生每 tick 开销。
 */
public class WaterPipeBlock extends Block implements FluidFillable {
    public static final BooleanProperty NORTH = BooleanProperty.of("north");
    public static final BooleanProperty EAST = BooleanProperty.of("east");
    public static final BooleanProperty SOUTH = BooleanProperty.of("south");
    public static final BooleanProperty WEST = BooleanProperty.of("west");
    public static final BooleanProperty UP = BooleanProperty.of("up");
    public static final BooleanProperty DOWN = BooleanProperty.of("down");

    private static final VoxelShape CORE = Block.createCuboidShape(6.0, 6.0, 6.0, 10.0, 10.0, 10.0);
    private static final VoxelShape[] SHAPES = new VoxelShape[64];

    public WaterPipeBlock(Settings settings) {
        super(settings);
        BlockState state = getStateManager().getDefaultState();
        for (Direction direction : Direction.values()) {
            state = state.with(property(direction), false);
        }
        setDefaultState(state);
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(NORTH, EAST, SOUTH, WEST, UP, DOWN);
    }

    @Override
    public BlockState getPlacementState(ItemPlacementContext ctx) {
        BlockView world = ctx.getWorld();
        BlockPos pos = ctx.getBlockPos();
        BlockState state = getDefaultState();
        for (Direction direction : Direction.values()) {
            state = state.with(property(direction), connectsTo(world.getBlockState(pos.offset(direction))));
        }
        return state;
    }

    @Override
    public BlockState getStateForNeighborUpdate(BlockState state, Direction direction, BlockState neighborState,
                                                WorldAccess world, BlockPos pos, BlockPos neighborPos) {
        return state.with(property(direction), connectsTo(neighborState));
    }

    // 管道不接受流体填充：原版水流遇到 FluidFillable 只会调用这两个方法，
    // 返回 false 就等于「水绕开管道」，不会把方块替换成水。
    @Override
    public boolean canFillWithFluid(BlockView world, BlockPos pos, BlockState state, Fluid fluid) {
        return false;
    }

    @Override
    public boolean tryFillWithFluid(WorldAccess world, BlockPos pos, BlockState state, FluidState fluidState) {
        return false;
    }

    @Override
    public void onStateReplaced(BlockState state, World world, BlockPos pos, BlockState newState, boolean moved) {
        if (!world.isClient && !state.isOf(newState.getBlock())) {
            com.steelcloud.industry.SteelCloudIndustry.LOGGER.debug(
                    "water pipe at {} replaced by {} (fluid={})",
                    pos.toShortString(), newState.getBlock(), newState.getFluidState());
        }
        super.onStateReplaced(state, world, pos, newState, moved);
    }

    @Override
    public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        int mask = 0;
        for (Direction direction : Direction.values()) {
            if (state.get(property(direction))) {
                mask |= 1 << direction.ordinal();
            }
        }
        VoxelShape shape = SHAPES[mask];
        if (shape == null) {
            shape = buildShape(mask);
            SHAPES[mask] = shape;
        }
        return shape;
    }

    private static VoxelShape buildShape(int mask) {
        VoxelShape shape = CORE;
        for (Direction direction : Direction.values()) {
            if ((mask & (1 << direction.ordinal())) == 0) {
                continue;
            }
            VoxelShape arm = switch (direction) {
                case NORTH -> Block.createCuboidShape(6.0, 6.0, 0.0, 10.0, 10.0, 6.0);
                case SOUTH -> Block.createCuboidShape(6.0, 6.0, 10.0, 10.0, 10.0, 16.0);
                case WEST -> Block.createCuboidShape(0.0, 6.0, 6.0, 6.0, 10.0, 10.0);
                case EAST -> Block.createCuboidShape(10.0, 6.0, 6.0, 16.0, 10.0, 10.0);
                case DOWN -> Block.createCuboidShape(6.0, 0.0, 6.0, 10.0, 6.0, 10.0);
                case UP -> Block.createCuboidShape(6.0, 10.0, 6.0, 10.0, 16.0, 10.0);
            };
            shape = VoxelShapes.union(shape, arm);
        }
        return shape;
    }

    /** 与同类管道、蒸汽机核心、炼药锅相连。 */
    public static boolean connectsTo(BlockState neighbor) {
        Block block = neighbor.getBlock();
        return block instanceof WaterPipeBlock
                || block instanceof SteamEngineCoreBlock
                || block instanceof AbstractCauldronBlock;
    }

    public static BooleanProperty property(Direction direction) {
        return switch (direction) {
            case NORTH -> NORTH;
            case EAST -> EAST;
            case SOUTH -> SOUTH;
            case WEST -> WEST;
            case UP -> UP;
            case DOWN -> DOWN;
        };
    }
}
