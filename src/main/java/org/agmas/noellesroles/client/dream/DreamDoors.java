package org.agmas.noellesroles.client.dream;

import io.wifi.starrailexpress.content.block.LockableButtonBlock;
import io.wifi.starrailexpress.content.block.MountableBlock;
import io.wifi.starrailexpress.content.block.SmallDoorBlock;
import io.wifi.starrailexpress.content.block.TMMButtonBlock;
import io.wifi.starrailexpress.content.block.UpSmallDoorBlock;
import io.wifi.starrailexpress.content.block_entity.SmallDoorBlockEntity;
import io.wifi.starrailexpress.index.TMMSounds;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import java.util.ArrayList;

import java.util.HashMap;
import java.util.Map;

import static net.minecraft.world.level.block.state.properties.BlockStateProperties.*;

/** 单次梦境的本地门状态。只改客户端碰撞和动画，不调用真实的按键、红石或门交互。 */
@Environment(EnvType.CLIENT)
final class DreamDoors {
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private record Change(BlockState original, BlockState local, int expires) {}
    private final Map<BlockPos, Change> changes = new HashMap<>();
    private final ClientLevel level;
    private int ticks;
    private int nextToggle;

    DreamDoors(ClientLevel level) {
        this.level = level;
    }

    boolean tryUse(DreamWalker walker, Vec3 eye, Vec3 look) {
        if (walker.isAbyssPlunging() || TrueDreamClient.replaying()) return false;
        var hit = level.clip(new ClipContext(eye, eye.add(look.scale(4.5)), ClipContext.Block.OUTLINE,
                ClipContext.Fluid.NONE, walker));
        if (hit.getType() != HitResult.Type.BLOCK) return false;
        BlockPos pos = hit.getBlockPos();
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof MountableBlock seat) {
            walker.trySit(pos, state, seat);
            // 即使座位被挡住，也消耗本次本地使用，不能继续点中后面的破绽。
            return true;
        }
        if (state.getBlock() instanceof ButtonBlock) {
            if (state.getValue(POWERED)) return true;
            if ((state.getBlock() instanceof TMMButtonBlock && !state.getValue(TMMButtonBlock.ACTIVE))
                    || (state.getBlock() instanceof LockableButtonBlock button && !button.canOpen(level, pos))) {
                TrueDreamClient.playDreamSound(TMMSounds.BLOCK_BUTTON_TOGGLE_NO_POWER, pos.getCenter(), 0.4F, 1);
                return true;
            }
            change(pos, state.setValue(POWERED, true), ticks + 12);
            TrueDreamClient.playDreamSound(TMMSounds.BLOCK_SPACE_BUTTON_TOGGLE, pos.getCenter(), 0.5F, 1);
            // 与 TMMButtonBlock.press 一致，按距离只触发一组门，不能直接在客户端调用 press。
            for (BlockPos near : BlockPos.withinManhattan(pos, 1, 1, 1)) {
                if (toggle(near.immutable(), walker)) break;
            }
            return true;
        }
        return toggle(pos, walker);
    }

    private boolean toggle(BlockPos hit, DreamWalker walker) {
        BlockState state = level.getBlockState(hit);
        if (!(state.getBlock() instanceof SmallDoorBlock || state.getBlock() instanceof DoorBlock)) return false;
        BlockPos lower = state.getValue(DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER ? hit.below() : hit;
        Direction facing = state.getValue(HORIZONTAL_FACING);
        boolean open = state.getValue(OPEN);
        if (ticks < nextToggle) return true;
        var leaves = new ArrayList<BlockPos>();
        if (!matches(lower, state, facing.getAxis(), open)) return false;
        leaves.add(lower);
        if (state.getBlock() instanceof UpSmallDoorBlock) {
            for (Direction side : new Direction[]{facing.getClockWise(), facing.getCounterClockWise()}) {
                for (int i = 1; i <= UpSmallDoorBlock.EXPAND_MAX; i++) {
                    BlockPos next = lower.relative(side, i);
                    if (!matches(next, state, facing.getAxis(), open)) break;
                    leaves.add(next);
                }
            }
        } else if (state.getBlock() instanceof SmallDoorBlock) {
            BlockPos other = lower.relative(facing.getCounterClockWise());
            if (level.getBlockState(other).getOptionalValue(HORIZONTAL_FACING).orElse(null) == facing.getOpposite()) {
                if (matches(other, state, facing.getAxis(), open)) leaves.add(other);
            }
        }
        for (BlockPos leaf : leaves) {
            if (blocksWalker(leaf, walker) || blocksWalker(leaf.above(), walker)) return true;
        }
        nextToggle = ticks + 10;
        for (BlockPos leaf : leaves) toggleLeaf(leaf, open);
        TrueDreamClient.playDreamSound(TMMSounds.BLOCK_DOOR_TOGGLE, lower.getCenter(), 0.65F, open ? 0.9F : 1);
        return true;
    }

    private boolean blocksWalker(BlockPos pos, DreamWalker walker) {
        BlockState next = level.getBlockState(pos).cycle(OPEN);
        var shape = next.getCollisionShape(level, pos, CollisionContext.of(walker));
        var box = walker.getBoundingBox().move(-pos.getX(), -pos.getY(), -pos.getZ());
        return shape.toAabbs().stream().anyMatch(box::intersects);
    }

    private boolean matches(BlockPos lower, BlockState source, Direction.Axis axis, boolean open) {
        BlockState bottom = level.getBlockState(lower);
        BlockState top = level.getBlockState(lower.above());
        if (!bottom.is(source.getBlock()) || !top.is(source.getBlock())
                || bottom.getValue(DOUBLE_BLOCK_HALF) != DoubleBlockHalf.LOWER
                || top.getValue(DOUBLE_BLOCK_HALF) != DoubleBlockHalf.UPPER
                || bottom.getValue(HORIZONTAL_FACING).getAxis() != axis
                || bottom.getValue(OPEN) != open || top.getValue(OPEN) != open) return false;
        return true;
    }

    private void toggleLeaf(BlockPos lower, boolean open) {
        BlockState bottom = level.getBlockState(lower);
        BlockState top = level.getBlockState(lower.above());
        change(lower, bottom.setValue(OPEN, !open), Integer.MAX_VALUE);
        change(lower.above(), top.setValue(OPEN, !open), Integer.MAX_VALUE);
        if (level.getBlockEntity(lower) instanceof SmallDoorBlockEntity entity) {
            entity.triggerEvent(1, open ? 0 : 1);
        }
    }

    private void change(BlockPos pos, BlockState next, int expires) {
        BlockState current = level.getBlockState(pos);
        Change prior = changes.get(pos);
        BlockState original = prior != null && prior.local() == current ? prior.original() : current;
        setLocal(pos, next);
        if (next == original) changes.remove(pos);
        else changes.put(pos, new Change(original, next, expires));
    }

    private void setLocal(BlockPos pos, BlockState state) {
        // 列车门是独立的方块实体模型，切换碰撞无需让区块网格反复重建。
        int flags = state.getBlock() instanceof SmallDoorBlock ? FLAGS | Block.UPDATE_INVISIBLE : FLAGS;
        level.setBlock(pos, state, flags);
    }

    // 即使服务端恰好更新成梦境相同的状态，醒后也不能再恢复旧快照。
    void forget(BlockPos pos) {
        changes.remove(pos);
    }

    void tick() {
        ticks++;
        changes.entrySet().removeIf(entry -> {
            BlockPos pos = entry.getKey();
            Change change = entry.getValue();
            if (!level.hasChunkAt(pos) || level.getBlockState(pos) != change.local()) return true;
            BlockState state = change.local();
            if (state.getBlock() instanceof SmallDoorBlock && state.getValue(DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER
                    && level.getBlockEntity(pos) instanceof SmallDoorBlockEntity door
                    && door.isOpen() != state.getValue(OPEN)) {
                // 方块实体的延迟同步可能覆盖本地动画，直接恢复稳定姿态，不重复触发开关。
                door.setOpen(state.getValue(OPEN));
                door.state.stop();
            }
            if (change.expires() > ticks) return false;
            revert(pos, change);
            return true;
        });
    }

    void restore() {
        changes.forEach(this::revert);
        changes.clear();
    }

    private void revert(BlockPos pos, Change change) {
        if (!level.hasChunkAt(pos) || level.getBlockState(pos) != change.local()) return;
        BlockState state = change.original();
        setLocal(pos, state);
        if (state.getBlock() instanceof SmallDoorBlock && level.getBlockEntity(pos) instanceof SmallDoorBlockEntity entity) {
            entity.setOpen(state.getValue(OPEN));
            entity.state.stop();
        }
    }
}
