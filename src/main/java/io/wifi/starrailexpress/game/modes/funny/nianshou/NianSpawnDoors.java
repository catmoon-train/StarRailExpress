package io.wifi.starrailexpress.game.modes.funny.nianshou;

import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.content.block.SmallDoorBlock;
import io.wifi.starrailexpress.content.block_entity.SmallDoorBlockEntity;
import io.wifi.starrailexpress.event.DisallowPlayerOpenDoor;
import io.wifi.starrailexpress.index.TMMSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 首次出战按实际落点找包厢，选点编号和玩家原有房号都不能拿来当钥匙。 */
final class NianSpawnDoors {
    private static final int RANGE = 12;

    private NianSpawnDoors() {}

    record Door(BlockPos pos, Direction facing, String key) {
        boolean borders(Set<BlockPos> floor) {
            // 双扇门朝向相反。只看法线两侧，不把贴着侧墙的邻室门算作出口。
            return touches(floor, pos.relative(facing)) != touches(floor, pos.relative(facing.getOpposite()));
        }
    }

    static void open(ServerLevel level, List<ServerPlayer> beasts) {
        var areas = AreasWorldComponent.KEY.get(level);
        var world = new NianSpawnScan.World(level, beasts);
        Set<Set<BlockPos>> rooms = new HashSet<>();
        for (var beast : beasts) {
            if (DisallowPlayerOpenDoor.EVENT.invoker().cantOpen(beast)) continue;
            Vec3 feet = beast.position();
            List<Door> nearby = nearby(level, BlockPos.containing(feet));
            if (nearby.isEmpty()) continue;
            var floor = NianSpawnSpace.roomFloor(world, areas.getPlayArea(), feet, RANGE);
            rooms.add(exits(floor, areas.getRoomPositions(), areas.getRoomCount(), areas.areasSettings.randomTrain, nearby));
        }
        // 先确定所有房界，再逐扇按撬棍破门。即使刚刚关门或正在倒计时，也不会被交互冷却拦住。
        for (var exits : rooms) {
            boolean sounded = false;
            for (BlockPos pos : exits) {
                var door = NianRoarDoors.ordinaryDoor(level, pos);
                if (door == null) continue;
                door.blast();
                if (!sounded && door.isBlasted()) {
                    level.playSound(null, pos, TMMSounds.ITEM_CROWBAR_PRY, SoundSource.BLOCKS, 2.5f, 1f);
                    sounded = true;
                }
            }
        }
    }

    private static List<Door> nearby(ServerLevel level, BlockPos center) {
        var doors = new ArrayList<Door>();
        for (int x = (center.getX() - RANGE) >> 4; x <= (center.getX() + RANGE) >> 4; x++) {
            for (int z = (center.getZ() - RANGE) >> 4; z <= (center.getZ() + RANGE) >> 4; z++) {
                var chunk = level.getChunkSource().getChunkNow(x, z);
                if (chunk == null) continue;
                for (var entity : chunk.getBlockEntities().values()) {
                    if (!(entity instanceof SmallDoorBlockEntity door) || door.isRemoved() || door.isBlasted()
                            || !(door.getBlockState().getBlock() instanceof SmallDoorBlock)) continue;
                    BlockPos pos = door.getBlockPos();
                    if (Math.abs(pos.getY() - center.getY()) <= 1 && Math.abs(pos.getX() - center.getX()) <= RANGE
                            && Math.abs(pos.getZ() - center.getZ()) <= RANGE) {
                        doors.add(new Door(pos, door.getFacing(), door.getKeyName()));
                    }
                }
            }
        }
        return doors;
    }

    private static boolean touches(Set<BlockPos> floor, BlockPos pos) {
        return floor.contains(pos) || floor.contains(pos.below()) || floor.contains(pos.above());
    }

    static Set<BlockPos> exits(Set<BlockPos> floor, Map<Integer, Vec3> rooms, int roomCount,
                               boolean randomTrain, List<Door> doors) {
        int room = 0;
        for (var entry : rooms.entrySet()) {
            Integer id = entry.getKey();
            if (id == null || id < 1 || id > roomCount || entry.getValue() == null) continue;
            var anchor = BlockPos.containing(entry.getValue()).above(randomTrain ? 0 : 1);
            if (!touches(floor, anchor)) continue;
            if (room != 0) return Set.of(); // 多个可达房号，不能替玩家猜哪间房。
            room = id;
        }
        if (room == 0) return Set.of();
        String key = "Room " + room;
        var named = new HashSet<BlockPos>();
        var plain = new ArrayList<Door>();
        for (var door : doors) {
            if (!door.borders(floor)) continue;
            if (key.equals(door.key)) named.add(door.pos);
            else if ("".equals(door.key)) plain.add(door);
        }
        if (!named.isEmpty()) return named;
        // 旧图也可能只有一组不带钥匙的普通房门。多组无房号的门不做范围开门。
        if (plain.size() == 1) return Set.of(plain.getFirst().pos);
        if (plain.size() == 2) {
            var a = plain.getFirst();
            var b = plain.getLast();
            if (a.facing.getOpposite() == b.facing && a.pos.relative(a.facing.getCounterClockWise()).equals(b.pos))
                return Set.of(a.pos, b.pos);
        }
        return Set.of();
    }
}
