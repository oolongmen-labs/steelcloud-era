package com.steelcloud.industry.content;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.ShapeContext;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;
import net.minecraft.world.WorldAccess;

/**
 * 六向自动连接的细杆类方块（水管、传动轴）的共同实现。
 *
 * <p>子类只负责三件事：声明自己的六个 BooleanProperty、定义「能和谁连」、给出杆的粗细。
 * 连接状态会在放置与邻居变化时自动刷新，形状按连接位掩码缓存 64 份，避免每次射线检测都做并集。
 */
public abstract class ConnectorBlock extends Block {
    private final double coreMin;
    private final double coreMax;
    private final VoxelShape[] shapeCache = new VoxelShape[64];

    protected ConnectorBlock(Settings settings, double coreMin, double coreMax) {
        super(settings);
        this.coreMin = coreMin;
        this.coreMax = coreMax;
        BlockState state = getDefaultState();
        for (Direction direction : Direction.values()) {
            state = state.with(propertyFor(direction), false);
        }
        setDefaultState(state);
    }

    /** 子类返回自己的静态属性实例（必须是静态字段，构造期就会被调用）。 */
    protected abstract BooleanProperty propertyFor(Direction direction);

    /** 邻居状态是否应该与本体相连。 */
    protected abstract boolean connectsTo(BlockState neighbor);

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        for (Direction direction : Direction.values()) {
            builder.add(propertyFor(direction));
        }
    }

    @Override
    public BlockState getPlacementState(ItemPlacementContext ctx) {
        BlockView world = ctx.getWorld();
        BlockPos pos = ctx.getBlockPos();
        BlockState state = getDefaultState();
        for (Direction direction : Direction.values()) {
            state = state.with(propertyFor(direction), connectsTo(world.getBlockState(pos.offset(direction))));
        }
        return state;
    }

    @Override
    public BlockState getStateForNeighborUpdate(BlockState state, Direction direction, BlockState neighborState,
                                                WorldAccess world, BlockPos pos, BlockPos neighborPos) {
        return state.with(propertyFor(direction), connectsTo(neighborState));
    }

    @Override
    public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        int mask = 0;
        for (Direction direction : Direction.values()) {
            if (state.get(propertyFor(direction))) {
                mask |= 1 << direction.ordinal();
            }
        }
        VoxelShape shape = shapeCache[mask];
        if (shape == null) {
            shape = buildShape(mask);
            shapeCache[mask] = shape;
        }
        return shape;
    }

    private VoxelShape buildShape(int mask) {
        VoxelShape shape = Block.createCuboidShape(coreMin, coreMin, coreMin, coreMax, coreMax, coreMax);
        for (Direction direction : Direction.values()) {
            if ((mask & (1 << direction.ordinal())) == 0) {
                continue;
            }
            VoxelShape arm = switch (direction) {
                case NORTH -> Block.createCuboidShape(coreMin, coreMin, 0.0, coreMax, coreMax, coreMin);
                case SOUTH -> Block.createCuboidShape(coreMin, coreMin, coreMax, coreMax, coreMax, 16.0);
                case WEST -> Block.createCuboidShape(0.0, coreMin, coreMin, coreMin, coreMax, coreMax);
                case EAST -> Block.createCuboidShape(coreMax, coreMin, coreMin, 16.0, coreMax, coreMax);
                case DOWN -> Block.createCuboidShape(coreMin, 0.0, coreMin, coreMax, coreMin, coreMax);
                case UP -> Block.createCuboidShape(coreMin, coreMax, coreMin, coreMax, 16.0, coreMax);
            };
            shape = VoxelShapes.union(shape, arm);
        }
        return shape;
    }
}
