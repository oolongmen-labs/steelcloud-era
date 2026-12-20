package com.steelcloud.industry.content;

import net.minecraft.block.AbstractCauldronBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.FluidFillable;
import net.minecraft.fluid.Fluid;
import net.minecraft.fluid.FluidState;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.BlockView;
import net.minecraft.world.WorldAccess;

/**
 * 铜水管：六面自动互连，贴到蒸汽机核心或炼药锅时表现为一个端口。
 *
 * <p>方块本身没有方块实体，也不做流体模拟；连通性与取水口由核心在结构变化时扫描。
 */
public class WaterPipeBlock extends ConnectorBlock implements FluidFillable {
    public static final BooleanProperty NORTH = BooleanProperty.of("north");
    public static final BooleanProperty EAST = BooleanProperty.of("east");
    public static final BooleanProperty SOUTH = BooleanProperty.of("south");
    public static final BooleanProperty WEST = BooleanProperty.of("west");
    public static final BooleanProperty UP = BooleanProperty.of("up");
    public static final BooleanProperty DOWN = BooleanProperty.of("down");

    public WaterPipeBlock(Settings settings) {
        super(settings, 6.0, 10.0);
    }

    @Override
    protected BooleanProperty propertyFor(Direction direction) {
        return switch (direction) {
            case NORTH -> NORTH;
            case EAST -> EAST;
            case SOUTH -> SOUTH;
            case WEST -> WEST;
            case UP -> UP;
            case DOWN -> DOWN;
        };
    }

    @Override
    protected boolean connectsTo(BlockState neighbor) {
        return connectsTo(neighbor.getBlock());
    }

    /** 与同类管道、蒸汽机核心、炼药锅相连。 */
    public static boolean connectsTo(Block block) {
        return block instanceof WaterPipeBlock
                || block instanceof SteamEngineCoreBlock
                || block instanceof AbstractCauldronBlock;
    }

    /** 已连接的方向（给检测仪读表用）。 */
    public static java.util.List<Direction> connectedFaces(BlockState state) {
        java.util.List<Direction> faces = new java.util.ArrayList<>(6);
        if (state.get(NORTH)) {
            faces.add(Direction.NORTH);
        }
        if (state.get(SOUTH)) {
            faces.add(Direction.SOUTH);
        }
        if (state.get(WEST)) {
            faces.add(Direction.WEST);
        }
        if (state.get(EAST)) {
            faces.add(Direction.EAST);
        }
        if (state.get(UP)) {
            faces.add(Direction.UP);
        }
        if (state.get(DOWN)) {
            faces.add(Direction.DOWN);
        }
        return faces;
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
}
