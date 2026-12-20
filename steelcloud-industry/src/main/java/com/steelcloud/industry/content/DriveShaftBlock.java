package com.steelcloud.industry.content;

import net.minecraft.block.Block;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.block.BlockWithEntity;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityTicker;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.state.property.EnumProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import net.minecraft.world.WorldAccess;

/**
 * 钢制传动轴：一段只能沿一条轴延伸，<b>只有两端的方块带方块实体</b>。
 *
 * <p>设计要点（见 docs/INDUSTRY.md §10）：
 * <ul>
 *   <li>只从两端接轴，四侧完全不连接——要转向必须用转向齿轮箱；</li>
 *   <li>两端对称，各是一个 BE，互存 {@code peer} 与段长，谁有上游谁当“首”；</li>
 *   <li>中途方块更新（放置/破坏/邻居变化）时，整段重新判定首尾：新端点补 BE，旧端点撤 BE；</li>
 *   <li>段长上限 {@link ShaftSegments#MAX_LENGTH}，超长不连接，提示改用齿轮箱中继。</li>
 * </ul>
 */
public class DriveShaftBlock extends BlockWithEntity {
    public static final EnumProperty<Direction.Axis> AXIS = Properties.AXIS;
    /** 该格是不是本段的端点（决定要不要方块实体）。只影响逻辑，不影响模型。 */
    public static final BooleanProperty END = BooleanProperty.of("end");
    /**
     * 本段是否在转：只用于客户端表现（换用带流动纹理的模型）。
     *
     * <p>原版方块模型不能做逐帧旋转，16×16 的对称圆柱转起来也看不出来，
     * 所以这里改用「转动纹理 + 状态切换」：running=true 时模型引用一张循环滚动的贴图，
     * 一眼就能看出这段轴在动还是在停。
     */
    public static final BooleanProperty RUNNING = BooleanProperty.of("running");

    private static final VoxelShape CORE = Block.createCuboidShape(6, 6, 6, 10, 10, 10);
    private static final VoxelShape SHAPE_Y = Block.createCuboidShape(6, 0, 6, 10, 16, 10);
    private static final VoxelShape SHAPE_X = Block.createCuboidShape(0, 6, 6, 16, 10, 10);
    private static final VoxelShape SHAPE_Z = Block.createCuboidShape(6, 6, 0, 10, 10, 16);

    public DriveShaftBlock(Settings settings) {
        super(settings);
        setDefaultState(getDefaultState().with(AXIS, Direction.Axis.Y).with(END, true).with(RUNNING, false));
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(AXIS, END, RUNNING);
    }

    @Override
    public BlockRenderType getRenderType(BlockState state) {
        return BlockRenderType.MODEL;
    }

    @Override
    public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return switch (state.get(AXIS)) {
            case X -> SHAPE_X;
            case Z -> SHAPE_Z;
            case Y -> SHAPE_Y;
        };
    }

    public static Direction outward(BlockState state) {
        return Direction.from(state.get(AXIS), Direction.AxisDirection.POSITIVE);
    }

    // ------------------------------------------------------------------ 放置与更新

    @Override
    public BlockState getPlacementState(ItemPlacementContext ctx) {
        Direction.Axis axis = null;
        for (Direction direction : Direction.values()) {
            BlockState neighbor = ctx.getWorld().getBlockState(ctx.getBlockPos().offset(direction));
            if (neighbor.getBlock() instanceof DriveShaftBlock) {
                axis = neighbor.get(AXIS);
                break;
            }
        }
        if (axis == null) {
            axis = ctx.getHorizontalPlayerFacing().getAxis();
        }
        return getDefaultState().with(AXIS, axis);
    }

    @Override
    public void onBlockAdded(BlockState state, World world, BlockPos pos, BlockState oldState, boolean notify) {
        super.onBlockAdded(state, world, pos, oldState, notify);
        if (!world.isClient) {
            ShaftSegments.refreshAround(world, pos);
        }
    }

    @Override
    public BlockState getStateForNeighborUpdate(BlockState state, Direction direction, BlockState neighborState,
                                                WorldAccess world, BlockPos pos, BlockPos neighborPos) {
        if (!world.isClient() && direction.getAxis() == state.get(AXIS)) {
            ShaftSegments.refreshAround((World) world, pos);
        }
        return state;
    }

    // ------------------------------------------------------------------ 方块实体

    @Override
    public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        // 中段不建 BE：原版只在 hasBlockEntity 且缺失时调用本方法，返回 null 就什么也不做
        return state.get(END) ? new DriveShaftBlockEntity(pos, state) : null;
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(World world, BlockState state, BlockEntityType<T> type) {
        if (world.isClient) {
            return null;
        }
        return checkType(type, IndustryContent.DRIVE_SHAFT_ENTITY, DriveShaftBlockEntity::tick);
    }

    @Override
    public ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player,
                              Hand hand, BlockHitResult hit) {
        if (world.isClient) {
            return ActionResult.SUCCESS;
        }
        if (!(player instanceof ServerPlayerEntity serverPlayer)) {
            return ActionResult.CONSUME;
        }
        if (world.getBlockEntity(pos) instanceof DriveShaftBlockEntity shaft) {
            serverPlayer.sendMessage(Text.translatable("message.steelcloud-industry.shaft.header")
                    .formatted(Formatting.AQUA), false);
            for (Text line : shaft.statusLines()) {
                serverPlayer.sendMessage(line, false);
            }
        } else {
            serverPlayer.sendMessage(Text.translatable("message.steelcloud-industry.shaft.middle")
                    .formatted(Formatting.GRAY), false);
        }
        return ActionResult.CONSUME;
    }
}
