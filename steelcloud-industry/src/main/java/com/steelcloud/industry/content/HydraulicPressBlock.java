package com.steelcloud.industry.content;

import net.minecraft.block.Block;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.block.BlockWithEntity;
import net.minecraft.block.HorizontalFacingBlock;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.BlockEntityTicker;
import net.minecraft.block.entity.BlockEntityType;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.state.property.DirectionProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.ItemScatterer;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;

/**
 * 液压机：机械能的第一个「加工型」耗能装置。
 *
 * <p>玩家操作链路：正面朝玩家放置 → 漏斗从上方/背面喂原料 → 侧面或背面接传动轴 →
 * 轴上游有待机能量的装置（蒸汽机/飞轮）→ 自动压制 → 漏斗从下方/正面抽成品。
 */
public class HydraulicPressBlock extends BlockWithEntity {
    public static final DirectionProperty FACING = HorizontalFacingBlock.FACING;
    public static final BooleanProperty ACTIVE = Properties.LIT;

    private static final VoxelShape SHAPE = Block.createCuboidShape(0, 0, 0, 16, 14, 16);

    public HydraulicPressBlock(Settings settings) {
        super(settings);
        setDefaultState(getDefaultState().with(FACING, Direction.NORTH).with(ACTIVE, false));
    }

    @Override
    protected void appendProperties(StateManager.Builder<Block, BlockState> builder) {
        builder.add(FACING, ACTIVE);
    }

    @Override
    public BlockRenderType getRenderType(BlockState state) {
        return BlockRenderType.MODEL;
    }

    @Override
    public VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return SHAPE;
    }

    @Override
    public BlockState getPlacementState(ItemPlacementContext ctx) {
        return getDefaultState().with(FACING, ctx.getHorizontalPlayerFacing().getOpposite());
    }

    @Override
    public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new HydraulicPressBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(World world, BlockState state, BlockEntityType<T> type) {
        if (world.isClient) {
            return null;
        }
        return checkType(type, IndustryContent.HYDRAULIC_PRESS_ENTITY, HydraulicPressBlockEntity::tick);
    }

    @Override
    public void onStateReplaced(BlockState state, World world, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.isOf(newState.getBlock())) {
            BlockEntity entity = world.getBlockEntity(pos);
            if (entity instanceof HydraulicPressBlockEntity press) {
                ItemScatterer.spawn(world, pos, press);
                world.updateComparators(pos, this);
            }
            super.onStateReplaced(state, world, pos, newState, moved);
        }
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
        ItemStack held = player.getStackInHand(hand);
        if (player.isSneaking() && held.isEmpty()) {
            // 空手潜行右键 = 打开「配方手册」：列出这台机器能压什么（问题⑩）
            if (world.getBlockEntity(pos) instanceof HydraulicPressBlockEntity press) {
                for (Text line : press.recipeLines(true, 12)) {
                    serverPlayer.sendMessage(line, false);
                }
            }
            return ActionResult.CONSUME;
        }
        if (!held.isEmpty()) {
            // 手持物品直接塞进输入槽，方便手测
            if (world.getBlockEntity(pos) instanceof HydraulicPressBlockEntity press) {
                ItemStack rest = press.insertInput(held);
                player.setStackInHand(hand, rest);
                return ActionResult.CONSUME;
            }
        }
        if (world.getBlockEntity(pos) instanceof HydraulicPressBlockEntity press) {
            serverPlayer.sendMessage(Text.translatable("message.steelcloud-industry.press.header")
                    .formatted(Formatting.AQUA), false);
            for (Text line : press.statusLines()) {
                serverPlayer.sendMessage(line, false);
            }
        }
        return ActionResult.CONSUME;
    }
}
