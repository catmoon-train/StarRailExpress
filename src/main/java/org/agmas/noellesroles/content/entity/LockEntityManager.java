/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package org.agmas.noellesroles.content.entity;

import io.wifi.starrailexpress.content.block_entity.DoorBlockEntity;
import io.wifi.starrailexpress.index.TMMItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

import org.agmas.noellesroles.init.FunnyItems;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.utils.BlockUtils;
import org.agmas.noellesroles.utils.Pair;

import java.util.*;

/**
 * 锁实体管理器单例
 * - 管理锁实体与门之间的关系
 * - 使用方式：使用撬锁器开门时查询是否被锁实体影响
 * - NOTE :
 * 该管理器并不会在关闭地图(也可能是游戏？)后保存数据，总之就是重启之后所有锁实体将不会影响到门，但是考虑到游戏也不会在关闭后继续，所以没必要管
 */
public class LockEntityManager {
    private LockEntityManager() {
        // 在此处添加锁实体影响的物品
        canBeAffectedItems.add(TMMItems.KEY);
        canBeAffectedItems.add(TMMItems.LOCKPICK);
        canBeAffectedItems.add(ModItems.INFERIOR_LOCKPICK);
        canBeAffectedItems.add(ModItems.MASTER_KEY);
        canBeAffectedItems.add(ModItems.MASTER_KEY_P);
        canBeAffectedItems.add(ModItems.NOELL_PAPERCLIP);
        canBeAffectedItems.add(ModItems.DREAM_PICKAXE);
        canBeAffectedItems.add(FunnyItems.BOWEN_BADGE);
        // 在此处添加可以撬锁的物品
        canBeUsedToUnLock.add(TMMItems.LOCKPICK);
        canBeUsedToUnLock.add(ModItems.MASTER_KEY);
        canBeUsedToUnLock.add(ModItems.MASTER_KEY_P);
        canBeUsedToUnLock.add(ModItems.NOELL_PAPERCLIP);

    };

    public static LockEntityManager getInstance() {
        return instance;
    }

    /** 重置锁实体映射 */
    public void resetLockEntities() {
        // 清理所有已删除的锁实体
        cleanDeadEntities();
        // 清理仍然存在的锁实体
        lockEntities.values().forEach(stack -> stack.forEach(Entity::discard));
        lockEntities.clear();
    }

    /** 清理所有已删除的锁实体，由于锁操作不多，每次操作的时候清理一下最方便快捷，对性能也没啥影响 */
    public void cleanDeadEntities() {
        lockEntities.values().forEach(stack -> stack.removeIf(entity -> entity == null || entity.isRemoved()));
        lockEntities.entrySet().removeIf(entry -> entry.getValue().isEmpty());
    }

    /** 清理指定位置的已删除的锁实体，有更好的性能 */
    public void cleanStackDeadEntities(Vec3i pos) {
        Stack<LockEntity> stack;
        if (lockEntities.containsKey(pos))
            stack = lockEntities.get(pos);
        else
            return;

        stack.removeIf(entity -> entity == null || entity.isRemoved());

        if (stack.isEmpty())
            lockEntities.remove(pos);
    }

    /** 获取对应位置的锁实体 */
    public LockEntity getLockEntity(Vec3i pos) {
        return getLockEntity(pos, null);
    }

    /** 不同维度的同一坐标共用一个栈，门交互只认本世界的锁。 */
    public LockEntity getLockEntity(Vec3i pos, Level world) {
        if (pos == null) return null;
        cleanStackDeadEntities(pos);
        Stack<LockEntity> stack = lockEntities.get(pos);
        if (stack == null) return null;
        for (int i = stack.size() - 1; i >= 0; i--) {
            LockEntity lock = stack.get(i);
            if (world == null || lock.level() == world) return lock;
        }
        return null;
    }

    /** 添加锁实体 */
    public void addLockEntity(Vec3i pos, LockEntity lockEntity) {
        cleanStackDeadEntities(pos);
        if (!lockEntities.containsKey(pos)) {
            Stack<LockEntity> stack = new Stack<>();
            lockEntities.put(pos, stack);
        }
        lockEntities.get(pos).push(lockEntity);
    }

    /**
     * 移除栈顶锁实体
     * <p>
     * 移除锁实体时，会自动移除栈顶锁实体，如果栈为空则移除整个位置
     * </p>
     * 
     * @param pos 锁实体的位置
     */
    public void removeLockEntity(Vec3i pos) {
        cleanStackDeadEntities(pos);
        if (lockEntities.containsKey(pos)) {
            lockEntities.get(pos).peek().discard();
            lockEntities.get(pos).pop();
            if (lockEntities.get(pos).isEmpty()) {
                lockEntities.remove(pos);
            }
        }
    }

    /**
     * 移除指定锁实体
     * 
     * @param pos        锁实体的位置
     * @param lockEntity 目标锁实体
     */
    public void removeLockEntity(Vec3i pos, LockEntity lockEntity) {
        cleanStackDeadEntities(pos);
        if (lockEntities.containsKey(pos)) {
            lockEntities.get(pos).remove(lockEntity);
            if (lockEntity != null)
                lockEntity.discard();

            if (lockEntities.get(pos).isEmpty()) {
                lockEntities.remove(pos);
            }
        }
    }

    public void removeLockEntity(Vec3i pos, int entityId) {
        cleanStackDeadEntities(pos);
        if (lockEntities.containsKey(pos)) {
            // 使用迭代器寻找目标实体调用销毁函数并移出队列
            Iterator<LockEntity> iterator = lockEntities.get(pos).iterator();
            while (iterator.hasNext()) {
                LockEntity entity = iterator.next();
                if (entity.getId() == entityId) {
                    // 析构实体
                    entity.discard();
                    // 从队列移除
                    iterator.remove();
                    break;
                }
            }
            if (lockEntities.get(pos).isEmpty()) {
                lockEntities.remove(pos);
            }
        }
    }

    /**
     * 获取附近锁实体的位置
     * <p>
     * - 优先查找当前位置（应为门的上半部分位置）是否有锁实体，没有的话再查找左右两边
     * </p>
     * 
     * @param checkPos 检查点位置
     * @param world    当前世界
     * @return 最近锁实体的位置
     */
    public BlockPos getNearByLockPos(BlockPos checkPos, Level world) {
        if (getLockEntity(checkPos, world) != null) return checkPos;
        if (!(world.getBlockEntity(checkPos.below()) instanceof DoorBlockEntity door)) return null;
        BlockPos first, second;
        switch (door.getFacing()) {
            case NORTH, SOUTH -> {
                first = checkPos.east();
                second = checkPos.west();
            }
            case EAST, WEST -> {
                first = checkPos.north();
                second = checkPos.south();
            }
            default -> { return null; }
        }
        if (getLockEntity(first, world) != null) return first;
        return getLockEntity(second, world) != null ? second : null;
    }

    /** 双扇门的挂锁侧不一定是点击侧，按安装位置还原同一组门的钥匙名。 */
    public void breakPlayerLock(Level world, DoorBlockEntity door) {
        if (world.isClientSide || door.getLevel() != world) return;
        BlockPos lockPos = getNearByLockPos(door.getBlockPos().above(), world);
        if (lockPos == null || !(world.getBlockEntity(lockPos.below()) instanceof DoorBlockEntity anchor)) return;
        // 回溯可能只恢复门的 NBT，按实际挂锁及其安装范围判断，不依赖 locked: 标记。
        if (anchor != door) {
            var neighbors = BlockUtils.getNeighbourDoor(anchor, world);
            if (neighbors.first != door && neighbors.second != door) return;
        }
        LockEntity lock = getLockEntity(lockPos, world);
        if (lock == null) return;
        removeLockEntity(lockPos, lock);
        lockNearByDoors(anchor, world, false);
    }

    /**
     * 使锁能锁门
     * <p>
     * - 如果进行上锁，则会直接上锁：使乘客钥匙无效
     * - 如果解锁时门上仍然有锁则无法解锁
     * </p>
     */
    public static void setDoorLocked(Level world, DoorBlockEntity doorEntity, boolean trapped) {
        String key = doorEntity.getKeyName();
        if (key == null) key = "";
        if (trapped) {
            // 相邻两把锁可能作用于同一扇门，标记只写一次。
            if (!key.contains("locked:")) doorEntity.setKeyNameAndSync("locked:" + key);
            return;
        }
        if (getInstance().getNearByLockPos(doorEntity.getBlockPos().above(), world) != null) return;
        int index = key.indexOf("locked:");
        if (index >= 0) {
            doorEntity.setKeyNameAndSync(key.substring(0, index) + key.substring(index + "locked:".length()));
        }
    }

    /**
     * 门是否已经上锁
     * 
     * @param door 当前门实体
     */
    public static boolean isDoorLocked(DoorBlockEntity door) {
        // 锁门：包括临近的门
        return door.getKeyName().contains("locked:");
    }

    /**
     * 锁门及左右的门
     * 
     * @param door    当前门实体
     * @param world   当前世界
     * @param trapped 是否锁门
     */
    public static void lockNearByDoors(DoorBlockEntity door, Level world, boolean trapped) {
        // 锁门：包括临近的门
        Pair<DoorBlockEntity, DoorBlockEntity> nearByDoors = BlockUtils.getNeighbourDoor(door, world);
        if (nearByDoors.first != null) {
            LockEntityManager.setDoorLocked(world, nearByDoors.first, trapped);
        }
        if (nearByDoors.second != null) {
            LockEntityManager.setDoorLocked(world, nearByDoors.second, trapped);
        }
        LockEntityManager.setDoorLocked(world, door, trapped);
    }

    public ArrayList<Item> getCanBeAffectedItems() {
        return canBeAffectedItems;
    }

    public ArrayList<Item> getCanBeUsedToUnLock() {
        return canBeUsedToUnLock;
    }

    private static final LockEntityManager instance = new LockEntityManager();
    // 使用位置与锁列表对应：每个格子可以匹配多个锁实体
    private static final Map<Vec3i, Stack<LockEntity>> lockEntities = new HashMap<>();
    private final ArrayList<Item> canBeAffectedItems = new ArrayList<>();
    private final ArrayList<Item> canBeUsedToUnLock = new ArrayList<>();
}
