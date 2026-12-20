package com.steelcloud.industry.content;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;
import net.minecraft.world.chunk.WorldChunk;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 传动轴「段」的几何工具：找首尾、补/撤端点方块实体。
 *
 * <p>整条链不存列表，只由这里在<b>方块更新</b>时重新推导一次：
 * 从某个坐标沿轴双向走到头，得到一条直线段的全部坐标。
 * 段长上限 {@link #MAX_LENGTH}，超出的部分不视为同一段（防止跨区块无限扫描）。
 */
public final class ShaftSegments {
    /** 段长上限：一段最多 64 格。 */
    public static final int MAX_LENGTH = 64;

    /** 重入保护：改 blockstate 会触发邻居更新，不能让它回头再扫一遍。 */
    private static boolean refreshing;

    private ShaftSegments() {}

    public static boolean isShaft(World world, BlockPos pos) {
        return world.getBlockState(pos).getBlock() instanceof DriveShaftBlock;
    }

    /** 从任意一格传动轴出发，收集整段（含自身），按轴坐标升序。 */
    public static List<BlockPos> collect(World world, BlockPos from) {
        BlockState state = world.getBlockState(from);
        if (!(state.getBlock() instanceof DriveShaftBlock)) {
            return List.of();
        }
        Direction.Axis axis = state.get(DriveShaftBlock.AXIS);
        List<BlockPos> line = new ArrayList<>();
        line.add(from.toImmutable());

        for (Direction direction : new Direction[]{
                Direction.from(axis, Direction.AxisDirection.NEGATIVE),
                Direction.from(axis, Direction.AxisDirection.POSITIVE)}) {
            BlockPos.Mutable cursor = from.mutableCopy();
            for (int step = 0; step < MAX_LENGTH; step++) {
                cursor.move(direction);
                BlockState next = world.getBlockState(cursor);
                if (!(next.getBlock() instanceof DriveShaftBlock) || next.get(DriveShaftBlock.AXIS) != axis) {
                    break;
                }
                line.add(cursor.toImmutable());
            }
        }
        line.sort(Comparator.comparingInt(pos -> coordinate(pos, axis)));
        return line;
    }

    private static int coordinate(BlockPos pos, Direction.Axis axis) {
        return switch (axis) {
            case X -> pos.getX();
            case Y -> pos.getY();
            case Z -> pos.getZ();
        };
    }

    /**
     * 某个位置发生方块更新后调用：把它所在的（以及被它分成两段的）段全部重新判定首尾。
     *
     * <p>只扫「六邻居里是传动轴的那些」，所以一次更新最多处理 6 条段，而每条段只扫一次。
     */
    public static void refreshAround(World world, BlockPos pos) {
        if (world.isClient || refreshing) {
            return;
        }
        refreshing = true;
        try {
            Set<BlockPos> seen = new LinkedHashSet<>();
            // 自己这一格也算：单独一根 1 格轴没有“邻居是传动轴”，只能靠自己触发
            if (isShaft(world, pos)) {
                List<BlockPos> self = collect(world, pos);
                if (!self.isEmpty() && seen.addAll(self)) {
                    applySegment(world, self);
                }
            }
            for (Direction direction : Direction.values()) {
                BlockPos neighbor = pos.offset(direction);
                if (!isShaft(world, neighbor) || seen.contains(neighbor)) {
                    continue;
                }
                List<BlockPos> segment = collect(world, neighbor);
                if (segment.isEmpty() || !seen.addAll(segment)) {
                    // 这段已经处理过（addAll 返回 false 说明全部见过）
                    continue;
                }
                applySegment(world, segment);
            }
        } finally {
            refreshing = false;
        }
    }

    /** 强制刷新某一段（供刚放置的方块用）。 */
    public static void refreshSegmentAt(World world, BlockPos pos) {
        if (world.isClient) {
            return;
        }
        List<BlockPos> segment = collect(world, pos);
        if (!segment.isEmpty()) {
            applySegment(world, segment);
        }
    }

    /**
     * 把「本段在转/停转」写到整段的每个方块状态上（客户端据此换模型）。
     *
     * <p>从 {@code from} 沿轴走向 {@code peer}，一路上把所有传动轴格子的 RUNNING 对齐。
     * 只发监听者通知，不触发邻居更新，避免和 {@link #refreshing} 打架。
     */
    public static void publishWorking(World world, BlockPos from, BlockPos peer, boolean working) {
        if (world.isClient) {
            return;
        }
        BlockState origin = world.getBlockState(from);
        if (!(origin.getBlock() instanceof DriveShaftBlock)) {
            return;
        }
        Direction.Axis axis = origin.get(DriveShaftBlock.AXIS);
        Direction direction;
        if (peer == null || peer.equals(from)) {
            direction = Direction.from(axis, Direction.AxisDirection.POSITIVE);
        } else {
            direction = Direction.from(axis,
                    coordinate(peer, axis) >= coordinate(from, axis)
                            ? Direction.AxisDirection.POSITIVE
                            : Direction.AxisDirection.NEGATIVE);
        }
        BlockPos.Mutable cursor = from.mutableCopy();
        int limit = Math.max(1, collect(world, from).size());
        for (int step = 0; step <= limit; step++) {
            BlockState state = world.getBlockState(cursor);
            if (!(state.getBlock() instanceof DriveShaftBlock) || state.get(DriveShaftBlock.AXIS) != axis) {
                break;
            }
            if (state.get(DriveShaftBlock.RUNNING) != working) {
                world.setBlockState(cursor.toImmutable(),
                        state.with(DriveShaftBlock.RUNNING, working), Block.NOTIFY_LISTENERS);
            }
            if (peer != null && cursor.equals(peer)) {
                break;
            }
            cursor.move(direction);
        }
    }

    private static void applySegment(World world, List<BlockPos> segment) {
        BlockPos head = segment.get(0);
        BlockPos tail = segment.get(segment.size() - 1);
        int length = segment.size();

        for (int index = 0; index < length; index++) {
            BlockPos pos = segment.get(index);
            boolean shouldBeEnd = index == 0 || index == length - 1;
            BlockState state = world.getBlockState(pos);
            if (!(state.getBlock() instanceof DriveShaftBlock)) {
                continue;
            }
            if (state.get(DriveShaftBlock.END) != shouldBeEnd) {
                // 只发监听者通知，避免改状态时再触发一轮邻居更新
                world.setBlockState(pos, state.with(DriveShaftBlock.END, shouldBeEnd), Block.NOTIFY_LISTENERS);
            }
            if (shouldBeEnd) {
                ensureEntity(world, pos, head, tail, length);
            } else {
                dropEntity(world, pos);
            }
        }
    }

    private static void ensureEntity(World world, BlockPos pos, BlockPos head, BlockPos tail, int length) {
        DriveShaftBlockEntity shaft = null;
        if (world.getBlockEntity(pos) instanceof DriveShaftBlockEntity existing) {
            shaft = existing;
        } else {
            shaft = new DriveShaftBlockEntity(pos, world.getBlockState(pos));
            chunk(world, pos).addBlockEntity(shaft);
        }
        BlockPos peer = pos.equals(head) ? tail : head;
        shaft.updateSegment(peer, length);
    }

    private static void dropEntity(World world, BlockPos pos) {
        if (world.getBlockEntity(pos) != null) {
            chunk(world, pos).removeBlockEntity(pos);
        }
    }

    private static WorldChunk chunk(World world, BlockPos pos) {
        return (WorldChunk) world.getChunk(pos.getX() >> 4, pos.getZ() >> 4);
    }
}
