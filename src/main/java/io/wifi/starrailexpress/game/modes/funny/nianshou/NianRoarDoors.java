package io.wifi.starrailexpress.game.modes.funny.nianshou;

import io.wifi.starrailexpress.content.block.PlaneSmallDoorBlock;
import io.wifi.starrailexpress.content.block.SmallDoorBlock;
import io.wifi.starrailexpress.content.block.UpSmallDoorBlock;
import io.wifi.starrailexpress.content.block_entity.SmallDoorBlockEntity;
import io.wifi.starrailexpress.event.DisallowPlayerOpenDoor;
import io.wifi.starrailexpress.index.SREDoorBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.agmas.noellesroles.content.entity.LockEntityManager;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.regex.Pattern;

import static io.wifi.starrailexpress.game.modes.funny.nianshou.NianShouRules.ROAR_RADIUS;

/** 震吼只开本次可见的普通门扇，不破坏锁具，也不借双开门或卷帘门联动越过门禁。 */
final class NianRoarDoors {
    private static final Pattern ROOM_KEY = Pattern.compile("Room [1-9][0-9]*");

    private NianRoarDoors() {}

    static int open(ServerPlayer beast) {
        if (DisallowPlayerOpenDoor.EVENT.invoker().cantOpen(beast)) return 0;
        ServerLevel level = beast.serverLevel();
        Vec3 eye = beast.getEyePosition();
        var targets = targets(beast.position(), pos -> closedDoor(level, pos) != null,
                end -> level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER,
                        ClipContext.Fluid.NONE, CollisionContext.empty())));
        int opened = 0;
        for (BlockPos pos : targets) {
            var door = closedDoor(level, pos);
            if (door == null) continue;
            var expected = door.getBlockState().setValue(SmallDoorBlock.OPEN, true);
            door.toggle(false);
            // 同一个世界刻内的第二次切换可能被实体拒绝，不能按尝试次数记冷却。
            if (!door.isOpen() || level.getBlockState(pos) != expected
                    || level.getBlockState(pos.above()) != expected.setValue(SmallDoorBlock.HALF, DoubleBlockHalf.UPPER)) continue;
            door.setCooldown(SmallDoorBlock.INTERACTION_COOLDOWN);
            opened++;
        }
        return opened;
    }

    /** 与判伤一样按脚点算球距，射线指向门心。开第一扇门之前就确定所有射线的首个碰撞。 */
    static List<BlockPos> targets(Vec3 feet, Predicate<BlockPos> eligible, Function<Vec3, BlockHitResult> clip) {
        var result = new ArrayList<BlockPos>();
        BlockPos center = BlockPos.containing(feet);
        int r = ROAR_RADIUS;
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-r, -r, -r), center.offset(r, r, r))) {
            if (feet.distanceToSqr(pos.getX() + .5, pos.getY(), pos.getZ() + .5) > r * r || !eligible.test(pos)) continue;
            var hit = clip.apply(Vec3.atBottomCenterOf(pos).add(0, 1, 0));
            if (hit.getType() == HitResult.Type.BLOCK && (pos.equals(hit.getBlockPos()) || pos.above().equals(hit.getBlockPos())))
                result.add(pos.immutable());
        }
        return result;
    }

    private static SmallDoorBlockEntity closedDoor(ServerLevel level, BlockPos pos) {
        var door = ordinaryDoor(level, pos);
        if (door == null || door.isOpen() || door.getOpen() || door.getCooldown() != 0
                || door.getCloseCountdown() != 0) return null;
        return door;
    }

    /** 震吼和出生破门共用门禁检查。开合状态和交互冷却只限制普通震吼。 */
    static SmallDoorBlockEntity ordinaryDoor(ServerLevel level, BlockPos pos) {
        // 只读已加载的下半实体，不为缺实体的异常门补建一把空锁。
        var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk == null || !(chunk.getBlockEntities().get(pos) instanceof SmallDoorBlockEntity door)
                || door.isRemoved() || door.getLevel() != level || !pos.equals(door.getBlockPos())) return null;
        var state = level.getBlockState(pos);
        BlockPos upper = pos.above();
        if (!ordinary(state.getBlock().getClass(), door.getKeyName()) || state.is(SREDoorBlocks.REINFORCED_DOOR)
                || state.is(SREDoorBlocks.CHAINED_DOOR) || state != door.getBlockState() || !door.getType().isValid(state)
                || state.getValue(SmallDoorBlock.HALF) != DoubleBlockHalf.LOWER
                || state.getValue(SmallDoorBlock.POWERED) || chunk.getBlockEntities().containsKey(upper)
                || level.getBlockState(upper) != state.setValue(SmallDoorBlock.HALF, DoubleBlockHalf.UPPER)) return null;
        if (door.isBlasted() || door.getJammedTime() != 0
                || LockEntityManager.getInstance().getNearByLockPos(upper, level) != null) return null;
        return door;
    }

    /** 三种钢门分别继承这三个普通门类，故只接受确切类型和开局发放的普通房号钥匙。 */
    static boolean ordinary(Class<?> type, String key) {
        return (type == SmallDoorBlock.class || type == UpSmallDoorBlock.class || type == PlaneSmallDoorBlock.class)
                && key != null && (key.isEmpty() || ROOM_KEY.matcher(key).matches());
    }
}
