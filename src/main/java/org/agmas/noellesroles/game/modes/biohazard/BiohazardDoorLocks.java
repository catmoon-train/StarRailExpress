package org.agmas.noellesroles.game.modes.biohazard;

import io.wifi.starrailexpress.content.block_entity.DoorBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.agmas.noellesroles.content.entity.LockEntityManager;
import org.agmas.noellesroles.utils.BlockUtils;

final class BiohazardDoorLocks {
    private BiohazardDoorLocks() {}

    static void breakPlayerLock(ServerLevel level, DoorBlockEntity door) {
        if (!LockEntityManager.isDoorLocked(door)) {
            return;
        }
        var locks = LockEntityManager.getInstance();
        BlockPos lockPos = locks.getNearByLockPos(door.getBlockPos().above(), level);
        if (lockPos == null || !(level.getBlockEntity(lockPos.below()) instanceof DoorBlockEntity anchor)) {
            return;
        }
        // 锁管理器按坐标而非维度索引，不能移除其他世界的同坐标锁。
        var lock = locks.getLockEntity(lockPos);
        if (lock == null || lock.level() != level) {
            return;
        }
        locks.removeLockEntity(lockPos, lock);
        // 与 LockItem 上锁时保持相同的作用范围，双扇门的挂锁侧不一定是点击侧。
        LockEntityManager.lockNearByDoors(anchor, level, false);
        anchor.setChanged();
        var neighbors = BlockUtils.getNeighbourDoor(anchor, level);
        if (neighbors.first != null) neighbors.first.setChanged();
        if (neighbors.second != null) neighbors.second.setChanged();
    }
}
