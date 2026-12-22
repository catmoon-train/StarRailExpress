package org.agmas.noellesroles.vehicle;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RailBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;

/** 独立的临时铁轨，绝不靠原版铁轨的朝向或位置猜测归属。 */
public final class TrainRails extends RailBlock {
    public static final TrainRails RAIL = new TrainRails();
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private TrainRails() {
        super(BlockBehaviour.Properties.ofFullCopy(Blocks.RAIL).noLootTable().pushReaction(PushReaction.BLOCK));
    }

    // 不触发原版自动联轨，避免扳动附近地图作者铺的道岔。
    @Override protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
        if (!level.isClientSide && !old.is(this)) level.scheduleTick(pos, this, 60);
    }
    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {}
    @Override protected void updateState(BlockState state, Level level, BlockPos pos, Block block) {}

    @Override protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        // 轨道和车头跨区块分别卸载时，加载后仍能回收孤立轨道。
        if (occupied(level, pos)) level.scheduleTick(pos, this, 60);
        else clear(level, pos);
    }

    private static boolean occupied(ServerLevel level, BlockPos pos) {
        for (var car : level.getEntitiesOfClass(VehicleEntity.class, new AABB(pos).inflate(4))) {
            var train = car.rootCar().train;
            if (train != null && train.track.contains(pos)) return true;
        }
        return false;
    }

    private static void clear(ServerLevel level, BlockPos pos) {
        var state = level.getBlockState(pos);
        if (state.is(RAIL)) level.setBlock(pos, state.getFluidState().createLegacyBlock(), FLAGS);
    }

    static void release(ServerLevel level, Set<BlockPos> previous, Set<BlockPos> current) {
        for (var pos : previous) if (!current.contains(pos) && level.hasChunkAt(pos)
                && level.getBlockState(pos).is(RAIL) && !occupied(level, pos)) clear(level, pos);
    }

    static Set<BlockPos> lay(ServerLevel level, TrainPath path, int count) {
        var points = new ArrayList<BlockPos>();
        for (double d = -2.5; d <= count * TrainPath.SPACING + 2.51; d += .4) {
            Vec3 p = path.at(d);
            BlockPos pos = BlockPos.containing(p.x, p.y + .03, p.z);
            if (!points.isEmpty()) {
                var last = points.getLast();
                if (pos.equals(last)) continue;
                if (last.getX() != pos.getX() && last.getZ() != pos.getZ()) {
                    points.add(new BlockPos(pos.getX(), last.getY(), last.getZ()));
                }
            }
            points.add(pos);
        }
        var current = new HashSet<BlockPos>();
        for (int i = 0; i < points.size(); i++) {
            var pos = points.get(i);
            if (!level.hasChunkAt(pos) || !level.isInWorldBounds(pos) || !level.getWorldBorder().isWithinBounds(pos)) continue;
            var old = level.getBlockState(pos);
            if ((!old.isAir() && !old.is(RAIL)) || !Block.canSupportRigidBlock(level, pos.below())) continue;
            var prior = points.get(Math.max(0, i - 1));
            var next = points.get(Math.min(points.size() - 1, i + 1));
            RailShape turn = shape(prior.getX() + next.getX() - 2 * pos.getX(), prior.getZ() + next.getZ() - 2 * pos.getZ(),
                    prior.getX() != next.getX());
            var state = (old.is(RAIL) ? old : RAIL.defaultBlockState()).setValue(SHAPE, turn);
            if (old == state || level.setBlock(pos, state, FLAGS)) current.add(pos);
        }
        return current;
    }

    private static RailShape shape(int x, int z, boolean across) {
        if (x != 0 && z != 0) {
            if (x > 0) return z > 0 ? RailShape.SOUTH_EAST : RailShape.NORTH_EAST;
            return z > 0 ? RailShape.SOUTH_WEST : RailShape.NORTH_WEST;
        }
        return across ? RailShape.EAST_WEST : RailShape.NORTH_SOUTH;
    }
}
