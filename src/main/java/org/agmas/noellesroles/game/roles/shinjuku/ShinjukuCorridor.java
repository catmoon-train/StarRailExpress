package org.agmas.noellesroles.game.roles.shinjuku;

import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.content.block.SmallDoorBlock;
import io.wifi.starrailexpress.content.block_entity.SmallDoorBlockEntity;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMSounds;
import net.minecraft.sounds.SoundSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

/** 遗体落点与房门共用房号匹配。仅五条真实遗体允许触发破门。 */
final class ShinjukuCorridor {
    private ShinjukuCorridor() { }

    /** 处决前只确定落点，拿到属于本人的真实遗体后才撬门。 */
    record Landing(UUID owner, Vec3 feet, @Nullable BlockPos door) {
        void pryRoom(ServerLevel level, ServerPlayer p) {
            Integer number = GameUtils.roomToPlayer.get(owner);
            if (number == null || !owner.equals(p.getUUID())) return;
            if (door != null && pry(level, door, number)) return;
            Vec3 room = GameUtils.getPlayerRoomSpawnPos(p);
            if (room != null) pryNearest(level, room, number);
        }
    }

    static Vec3 find(ServerLevel level, ServerPlayer p) {
        return locate(level, p, null).feet();
    }

    static Landing locate(ServerLevel level, ServerPlayer p, @Nullable Vec3 entry) {
        AABB play = AreasWorldComponent.KEY.get(level).getPlayArea();
        Vec3 room = level == p.serverLevel() ? GameUtils.getPlayerRoomSpawnPos(p) : null;
        Integer number = GameUtils.roomToPlayer.get(p.getUUID());
        if (room != null) {
            // MapScanner 的 7 类为带钥匙的门下半部。按实际钥匙确认，不能把相邻包厢当成本人的门。
            if (number != null && GameUtils.taskBlocks != null) {
                var doors = GameUtils.taskBlocks.entrySet().stream().filter(e -> e.getValue() == 7)
                        .map(Map.Entry::getKey).filter(pos -> Vec3.atCenterOf(pos).distanceToSqr(room) <= 24 * 24)
                        .sorted(Comparator.comparingDouble(pos -> Vec3.atCenterOf(pos).distanceToSqr(room))).toList();
                for (BlockPos pos : doors) {
                    if (level.getBlockEntity(pos) instanceof SmallDoorBlockEntity door
                            && ShinjukuPassage.matches(door.getKeyName(), number)) {
                        Vec3 outside = outside(level, play, room, pos);
                        if (outside != null) return new Landing(p.getUUID(), outside, pos.immutable());
                    }
                }
            }
            // 未扫描的地图再查房间附近的实物门；无钥匙的门仅作次选。
            Vec3 unkeyed = null;
            for (BlockPos pos : BlockPos.withinManhattan(BlockPos.containing(room), 9, 2, 9)) {
                BlockState state = level.getBlockState(pos);
                if (!door(state) || state.getValue(SmallDoorBlock.HALF) != DoubleBlockHalf.LOWER) continue;
                String key = level.getBlockEntity(pos) instanceof SmallDoorBlockEntity door ? door.getKeyName() : "";
                boolean owned = ShinjukuPassage.matches(key, number);
                if (!owned && (unkeyed != null || !key.isEmpty())) continue;
                Vec3 outside = outside(level, play, room, pos);
                if (outside == null) continue;
                if (owned) return new Landing(p.getUUID(), outside, pos.immutable());
                unkeyed = outside;
            }
            if (unkeyed != null) return new Landing(p.getUUID(), unkeyed, null);
        }
        return new Landing(p.getUUID(), fallback(level, p, play, room, entry), null);
    }

    private static Vec3 fallback(ServerLevel level, ServerPlayer p, @Nullable AABB play,
                                 @Nullable Vec3 room, @Nullable Vec3 entry) {
        // 缺房间、无门或门外封死：优先用车上活人能走到的位置。
        if (play != null) {
            for (ServerPlayer other : level.players()) {
                if (other == p || other.isSpectator() || !other.isAlive() || !play.contains(other.position())) continue;
                Vec3 point = nearby(level, other.position(), 1);
                if (point != null && play.contains(point)) return point;
            }
        }
        // 单人留车或无人留车时，入场前的列车脚点比几何中心、世界出生点更可靠。
        Vec3 point = atAnchor(play, room, entry, floor -> standingOn(level, floor));
        if (point != null) return point;
        if (play != null) {
            // 大地图的游玩区中心可能在车顶上方几十格；从下往上找车内的地板。
            int bottom = Math.max(level.getMinBuildHeight(), (int) Math.floor(play.minY) - 1);
            int top = Math.min(level.getMaxBuildHeight(), (int) Math.ceil(play.maxY));
            BlockPos center = BlockPos.containing(play.getCenter());
            for (int y = bottom; y < top; y++) {
                BlockPos layer = new BlockPos(center.getX(), y, center.getZ());
                for (BlockPos floor : BlockPos.withinManhattan(layer, 3, 0, 3)) {
                    Vec3 stand = standingOn(level, floor);
                    if (stand != null && play.contains(stand)) return stand;
                }
            }
        }
        Vec3 spawn = Vec3.atBottomCenterOf(level.getSharedSpawnPos());
        point = nearby(level, spawn, 6);
        if (point != null) return point;
        for (int y = level.getMaxBuildHeight() - 2; y >= level.getMinBuildHeight(); y--) {
            point = standingOn(level, BlockPos.containing(spawn.x, y, spawn.z));
            if (point != null) return point;
        }
        // 彻底空白且未配置任何有效锚点的维度无法凭空提供支撑，保持只读并返回公共出生点。
        return spawn;
    }

    static @Nullable Vec3 atAnchor(@Nullable AABB play, @Nullable Vec3 room, @Nullable Vec3 entry,
                                   Function<BlockPos, Vec3> standing) {
        for (Vec3 anchor : new Vec3[]{room, entry}) {
            if (anchor == null) continue;
            for (BlockPos floor : BlockPos.withinManhattan(BlockPos.containing(anchor), 3, 2, 3)) {
                Vec3 feet = standing.apply(floor);
                if (feet != null && (play == null || play.contains(feet))) return feet;
            }
        }
        return null;
    }

    /** 列车死亡可能发生在别人的包厢，不能用死者自己的钥匙，更不能只看最近的一扇门。 */
    static void pryAtBody(ServerLevel level, Vec3 body, Vec3 victim) {
        var areas = AreasWorldComponent.KEY.get(level);
        AABB play = areas.getPlayArea();
        if (play != null && !play.contains(victim)) return;
        var heights = new HashMap<BlockPos, Double>();
        // 引擎向视线前方偏移一格生成遗体，若刚好插进墙里，退回到死亡脚点。
        BlockPos start = BlockPos.containing(body);
        if (!Double.isFinite(floorAt(level, start, victim.y))) start = BlockPos.containing(victim);
        final BlockPos origin = start;
        ShinjukuPassage.Floor floor = (x,z) -> heights.computeIfAbsent(origin.offset(x,0,z),
                feet -> floorAt(level, feet, victim.y));
        Integer found = null;
        for (var e : areas.getRoomPositions().entrySet()) {
            Vec3 room = e.getValue();
            if (room == null || Math.abs(room.y + 1 - victim.y) > 1.6) continue;
            BlockPos at = BlockPos.containing(room);
            if (!ShinjukuPassage.sharesRoom(at.getX()-origin.getX(), at.getZ()-origin.getZ(), floor)) continue;
            if (found != null) return;
            found = e.getKey();
        }
        if (found != null) pryNearest(level, areas.getRoomPosition(found), found);
    }

    private static double floorAt(ServerLevel level, BlockPos feet, double y) {
        if (door(level.getBlockState(feet)) || door(level.getBlockState(feet.above()))) return Double.NaN;
        for (int dy = 0; dy <= 2; dy++) {
            Vec3 spot = standingOn(level, feet.below(dy));
            if (spot != null && Math.abs(spot.y-y) <= 1.35) return spot.y;
        }
        return Double.NaN;
    }

    private static void pryNearest(ServerLevel level, Vec3 room, int number) {
        if (GameUtils.taskBlocks != null) {
            var known = GameUtils.taskBlocks.entrySet().stream().filter(e -> e.getValue() == 7)
                    .map(Map.Entry::getKey).filter(pos -> Vec3.atCenterOf(pos).distanceToSqr(room) <= 24*24)
                    .sorted(Comparator.comparingDouble(pos -> Vec3.atCenterOf(pos).distanceToSqr(room))).toList();
            for (BlockPos pos : known) if (pry(level, pos, number)) return;
        }
        for (BlockPos pos : BlockPos.withinManhattan(BlockPos.containing(room), 9, 2, 9)) {
            if (pry(level, pos, number)) return;
        }
    }

    private static boolean pry(ServerLevel level, BlockPos pos, int number) {
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof SmallDoorBlock) || state.getValue(SmallDoorBlock.HALF) != DoubleBlockHalf.LOWER
                || !(level.getBlockEntity(pos) instanceof SmallDoorBlockEntity door)
                || !ShinjukuPassage.matches(door.getKeyName(), number)) return false;
        if (!door.isBlasted()) {
            door.blast();
            level.playSound(null, pos, TMMSounds.ITEM_CROWBAR_PRY, SoundSource.BLOCKS, 2.5f, 1f);
        }
        // 双扇门仅处理同房号、反朝向的另一扇，不能把隔壁门切换为关闭。
        Direction facing = state.getValue(SmallDoorBlock.FACING);
        BlockPos other = pos.relative(facing.getCounterClockWise());
        BlockState pair = level.getBlockState(other);
        if (pair.is(state.getBlock()) && pair.getValue(SmallDoorBlock.FACING) == facing.getOpposite()
                && level.getBlockEntity(other) instanceof SmallDoorBlockEntity second
                && ShinjukuPassage.matches(second.getKeyName(), number)) second.blast();
        return true;
    }

    private static @Nullable Vec3 outside(ServerLevel level, @Nullable AABB play, Vec3 room, BlockPos door) {
        BlockState state = level.getBlockState(door);
        if (!door(state)) return null;
        Direction normal = state.getValue(SmallDoorBlock.FACING);
        Direction side = normal.getClockWise();
        double offset = (room.x - door.getX() - 0.5) * normal.getStepX()
                + (room.z - door.getZ() - 0.5) * normal.getStepZ();
        var cache = new HashMap<BlockPos, Double>();
        var spot = ShinjukuPassage.outside(offset, (n, l) -> cache.computeIfAbsent(door.relative(normal, n).relative(side, l), feet -> {
            // 兼容地毯、压力板与半砖，但不从另一层楼找地板。
            for (int dy = 0; dy <= 1; dy++) {
                Vec3 stand = standingOn(level, feet.below(dy));
                if (stand != null && Math.abs(stand.y - door.getY()) <= 0.6 && (play == null || play.contains(stand))) {
                    return stand.y;
                }
            }
            return Double.NaN;
        }));
        if (spot == null) return null;
        BlockPos at = door.relative(normal, spot.normal()).relative(side, spot.lateral());
        return new Vec3(at.getX() + 0.5, spot.y(), at.getZ() + 0.5);
    }

    static @Nullable Vec3 nearby(ServerLevel level, Vec3 anchor, int radius) {
        for (BlockPos floor : BlockPos.withinManhattan(BlockPos.containing(anchor), radius, 2, radius)) {
            Vec3 result = standingOn(level, floor);
            if (result != null) return result;
        }
        return null;
    }

    private static @Nullable Vec3 standingOn(ServerLevel level, BlockPos floor) {
        double y = top(level, floor);
        if (!Double.isFinite(y)) return null;
        Vec3 pos = new Vec3(floor.getX() + 0.5, y, floor.getZ() + 0.5);
        return clear(level, pos, 0.5) ? pos : null;
    }

    static boolean canLand(ServerLevel level, Vec3 feet) {
        double ground = top(level, BlockPos.containing(feet.add(0, -0.001, 0)));
        return Math.abs(feet.y - ground) < 0.001 && clear(level, feet, 0.3);
    }

    private static double top(ServerLevel level, BlockPos floor) {
        if (level.isOutsideBuildHeight(floor) || !level.getWorldBorder().isWithinBounds(floor)) return Double.NaN;
        BlockState state = level.getBlockState(floor);
        if (state.isAir() || unsafe(state)) return Double.NaN;
        var shape = state.getCollisionShape(level, floor);
        if (shape.isEmpty()) return Double.NaN;
        var box = shape.bounds();
        if (box.minX > 0.2 || box.minZ > 0.2 || box.maxX < 0.8 || box.maxZ < 0.8 || box.maxY > 1) return Double.NaN;
        return floor.getY() + box.maxY;
    }

    private static boolean clear(ServerLevel level, Vec3 pos, double radius) {
        if (pos.y + 1.8 > level.getMaxBuildHeight()) return false;
        BlockPos feet = BlockPos.containing(pos);
        return !unsafe(level.getBlockState(feet)) && !unsafe(level.getBlockState(feet.above()))
                && level.noCollision(new AABB(pos.x - radius, pos.y, pos.z - radius,
                        pos.x + radius, pos.y + 1.8, pos.z + radius));
    }

    private static boolean door(BlockState state) {
        return state.getBlock() instanceof SmallDoorBlock || state.getBlock() instanceof DoorBlock;
    }

    private static boolean unsafe(BlockState state) {
        return door(state) || !state.getFluidState().isEmpty() || state.is(BlockTags.FIRE)
                || state.is(Blocks.MAGMA_BLOCK) || state.is(Blocks.CACTUS) || state.is(Blocks.POWDER_SNOW)
                || state.is(Blocks.CAMPFIRE) || state.is(Blocks.SOUL_CAMPFIRE) || state.is(Blocks.SWEET_BERRY_BUSH);
    }
}
