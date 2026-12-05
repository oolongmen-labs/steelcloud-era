package com.steelcloud.industry.content;

import net.minecraft.block.BlockState;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.util.math.Direction;

/**
 * 钢制传动轴：六面自动互连，把蒸汽机核心的机械能送到相邻的负载（飞轮等）。
 *
 * <p>轴本身不存能量、不做 tick——能量由核心按管网批量推送（见 {@link ShaftNetwork}），
 * 所以铺 100 段轴也只有核心一个方块实体在跑逻辑。
 */
public class DriveShaftBlock extends ConnectorBlock {
    public static final BooleanProperty NORTH = BooleanProperty.of("north");
    public static final BooleanProperty EAST = BooleanProperty.of("east");
    public static final BooleanProperty SOUTH = BooleanProperty.of("south");
    public static final BooleanProperty WEST = BooleanProperty.of("west");
    public static final BooleanProperty UP = BooleanProperty.of("up");
    public static final BooleanProperty DOWN = BooleanProperty.of("down");

    public DriveShaftBlock(Settings settings) {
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

    public static boolean connectsTo(net.minecraft.block.Block block) {
        return block instanceof DriveShaftBlock
                || block instanceof SteamEngineCoreBlock
                || block instanceof FlywheelBlock
                // 机械端口（Create 联轴器等）：主模块只认接口，兼容代码在加载 Create 时才注册
                || block instanceof MechanicalPortBlock;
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
