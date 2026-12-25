package org.agmas.noellesroles.game.roles.shinjuku;

import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.content.block.SmallDoorBlock;
import io.wifi.starrailexpress.content.block_entity.SmallDoorBlockEntity;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.modes.ProceduralMapPlacement;
import io.wifi.starrailexpress.training.TrainingRules;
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
import org.agmas.noellesroles.utils.BodyCleanupZones;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.IntUnaryOperator;

/** 遗体落点与房门共用房号匹配。仅五条真实遗体允许触发破门。 */
final class ShinjukuCorridor {
    private ShinjukuCorridor() { }

    /** 落点房号与死者的原房号无关。只在收到本人的真实遗体后撬开落点房门。 */
    record Landing(UUID owner, Vec3 feet, @Nullable Integer room) {
        void pryRoom(ServerLevel level, ServerPlayer p) {
            if (!owner.equals(p.getUUID())) return;
            Vec3 anchor = GameUtils.getSpawnPos(AreasWorldComponent.KEY.get(level), room);
            if (anchor != null) pryNearest(level, anchor, room);
            else pryAtBody(level, feet, feet);
        }
    }

    /** 只接受能容纳整具遗体和站立玩家的列车脚点。即使地图缺边界也不回程序化战场。 */
    static boolean inTrain(@Nullable AABB play, Vec3 feet) {
        if (!Double.isFinite(feet.x) || !Double.isFinite(feet.y) || !Double.isFinite(feet.z)) return false;
        BlockPos pos = BlockPos.containing(feet);
        if (ProceduralMapPlacement.isValidRegion(pos.getX(), pos.getX(), pos.getZ(), pos.getZ())) return false;
        return play == null || feet.x - .5 >= play.minX && feet.x + .5 <= play.maxX
                && feet.y >= play.minY && feet.y + 1.8 <= play.maxY
                && feet.z - .5 >= play.minZ && feet.z + .5 <= play.maxZ;
    }

    /** 房间存地面锚点，入场记录存玩家脚点。只在同层寻找支撑，不跳到上一层或车顶。 */
    private static @Nullable Vec3 floorNear(@Nullable AABB play, Vec3 feet, int radius, Function<BlockPos, Vec3> standing) {
        if (!inTrain(play, feet)) return null;
        for (BlockPos floor : BlockPos.withinManhattan(BlockPos.containing(feet).below(), radius, 1, radius)) {
            Vec3 point = standing.apply(floor);
            if (point != null && point.y >= feet.y - 1 && point.y <= feet.y + .6 && inTrain(play, point)) return point;
        }
        return null;
    }

    static @Nullable Vec3 atAnchor(@Nullable AABB play, @Nullable Vec3 room, @Nullable Vec3 entry,
                                   Function<BlockPos, Vec3> standing) {
        Vec3 point = room == null ? null : floorNear(play, room.add(0, 1, 0), 1, standing);
        if (point != null || entry == null) return point;
        return floorNear(play, entry, 1, standing);
    }

    private static @Nullable Vec3 trainFloor(ServerLevel level, BlockPos floor) {
        Vec3 pos = standingOn(level, floor);
        return pos == null || BodyCleanupZones.isInside(pos.x, pos.z) ? null : pos;
    }

    static @Nullable Vec3 atDeath(ServerLevel level, Vec3 feet) {
        return atAnchor(AreasWorldComponent.KEY.get(level).getPlayArea(), null, feet, floor -> trainFloor(level, floor));
    }

    static Map<Integer, Vec3> safeRooms(@Nullable AABB play, Map<Integer, Vec3> anchors, int count,
                                        Function<BlockPos, Vec3> standing) {
        var rooms = new HashMap<Integer, Vec3>();
        anchors.forEach((id, anchor) -> {
            if (id == null || id <= 0 || id > count || anchor == null) return;
            Vec3 feet = floorNear(play, anchor.add(0, 1, 0), 0, standing);
            if (feet != null) rooms.put(id, feet);
        });
        return rooms;
    }

    /** 从有效房间等概率抽取，优先避开刚落下的遗体；没有其它可用房间时才回本人房间。 */
    static @Nullable Integer chooseRoom(Map<Integer, Vec3> rooms, @Nullable Integer own, boolean random,
                                        @Nullable Vec3 reserved, IntUnaryOperator draw) {
        if (rooms.isEmpty()) return null;
        var choices = new ArrayList<>(rooms.keySet());
        if (reserved != null && choices.stream().anyMatch(id -> rooms.get(id).distanceToSqr(reserved) >= 4))
            choices.removeIf(id -> rooms.get(id).distanceToSqr(reserved) < 4);
        if (!random && choices.contains(own)) return own;
        if (choices.size() > 1) choices.remove(own);
        return choices.get(draw.applyAsInt(choices.size()));
    }

    /** 先验地板再选房，不能先把人传到未验证的锚点，再从那个位置寻找落脚处。 */
    static @Nullable Landing locate(ServerLevel level, ServerPlayer p, @Nullable Vec3 entry,
                                    boolean random, @Nullable Vec3 reserved) {
        var areas = AreasWorldComponent.KEY.get(level);
        AABB play = areas.getPlayArea();
        Vec3 home = GameUtils.getPlayerRoomSpawnPos(p);
        Integer own = GameUtils.roomToPlayer.get(p.getUUID());
        Function<BlockPos, Vec3> standing = floor -> trainFloor(level, floor);
        if (TrainingRules.botRoomSpawn(p) != null) {
            Vec3 feet = atAnchor(play, home, entry, standing);
            return feet == null ? null : new Landing(p.getUUID(), feet, null);
        }
        var rooms = safeRooms(play, areas.getRoomPositions(), areas.getRoomCount(), standing);
        Integer id = chooseRoom(rooms, own, random, reserved, p.getRandom()::nextInt);
        if (id != null) return new Landing(p.getUUID(), rooms.get(id), id);

        // 地图锚点全部失效时只认车内已知位置，不使用世界出生点或游玩区几何中心。
        Vec3 feet = atAnchor(play, home, entry, standing);
        if (feet != null) return new Landing(p.getUUID(), feet, null);
        if (play == null) return null;
        for (ServerPlayer other : level.players()) {
            if (other == p || !GameUtils.isPlayerAliveAndSurvival(other) || !play.contains(other.position())) continue;
            feet = atAnchor(play, null, other.position(), standing);
            if (feet != null) return new Landing(p.getUUID(), feet, null);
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

    /** 校验普通随机返房 API 可能选择的每个脚点；有坏锚点时必须走筛过的落点。 */
    static boolean standardRoomsSafe(ServerPlayer player) {
        if (TrainingRules.botRoomSpawn(player) != null) return false;
        ServerLevel level = player.serverLevel();
        var areas = AreasWorldComponent.KEY.get(level);
        boolean found = false;
        for (int id : areas.getRoomPositions().keySet()) {
            if (id <= 0 || id > areas.getRoomCount()) continue;
            Vec3 room = GameUtils.getSpawnPos(areas, id);
            if (room == null) continue;
            Vec3 feet = room.add(0, 1, 0);
            if (!inTrain(areas.getPlayArea(), feet) || BodyCleanupZones.isInside(feet.x, feet.z)
                    || !feet.equals(standingOn(level, BlockPos.containing(room)))) return false;
            found = true;
        }
        return found;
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
        for (AABB box : shape.toAabbs()) {
            if (box.minX <= .2 && box.minZ <= .2 && box.maxX >= .8 && box.maxZ >= .8 && box.maxY <= 1)
                return floor.getY() + box.maxY;
        }
        return Double.NaN;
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
                || state.is(Blocks.BARRIER) || state.is(Blocks.NETHER_PORTAL) || state.is(Blocks.END_PORTAL)
                || state.is(Blocks.END_GATEWAY) || state.is(Blocks.POINTED_DRIPSTONE) || state.is(Blocks.WITHER_ROSE)
                || state.is(Blocks.MAGMA_BLOCK) || state.is(Blocks.CACTUS) || state.is(Blocks.POWDER_SNOW)
                || state.is(Blocks.CAMPFIRE) || state.is(Blocks.SOUL_CAMPFIRE) || state.is(Blocks.SWEET_BERRY_BUSH);
    }
}
