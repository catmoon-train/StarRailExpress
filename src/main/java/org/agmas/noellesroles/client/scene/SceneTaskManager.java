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

package org.agmas.noellesroles.client.scene;

import io.wifi.starrailexpress.api.RoleMethodDispatcher;
import io.wifi.starrailexpress.cca.SREPlayerTaskComponent;
import io.wifi.starrailexpress.ramfair.RamFairBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.agmas.noellesroles.content.block.scene.StatueBlock;

import java.util.*;

/**
 * 独立场景任务系统（不进入随机任务池）。任务由任务点方块交互或指令指派，完成后走现有任务奖励流程。
 *
 * <p>
 * 状态表按「玩家 → 任务类型 → 状态」两级登记。并列任务机制会让玩家同时挂上两个场景任务
 * （例如「运送物资」与「取暖」），因此每个玩家必须能同时持有多条场景任务状态；
 * 早前用「一个玩家一条状态」实现时，后派发的场景任务会顶掉先派发的那条，
 * 被顶掉的任务从此再也接不到方块交互上报（运输取不了货 / 炉灶写不进锚点），表现为「怎么都完成不了」。
 */
public final class SceneTaskManager {
    private SceneTaskManager() {
    }

    /**
     * 场景任务完成回调接口。
     * 当任意场景任务完成时触发，用于 SREPlayerTaskComponent 等外部系统监听任务完成事件。
     */
    @FunctionalInterface
    public interface SceneTaskCompletionCallback {
        /**
         * @param player 完成任务的玩家
         * @param type   完成的任务类型
         */
        void onSceneTaskCompleted(ServerPlayer player, Type type);
    }

    /** 已注册的任务完成回调列表。 */
    private static final List<SceneTaskCompletionCallback> COMPLETION_CALLBACKS = new ArrayList<>();

    /** 注册场景任务完成回调。 */
    public static void registerCompletionCallback(SceneTaskCompletionCallback callback) {
        COMPLETION_CALLBACKS.add(callback);
    }

    /** 取消注册场景任务完成回调。 */
    public static void unregisterCompletionCallback(SceneTaskCompletionCallback callback) {
        COMPLETION_CALLBACKS.remove(callback);
    }

    public enum Type {
        LIGHT_STOVE, CLEAN_DUST, BE_ALONE, TRANSPORT, PRAY, PRUNE_BUSH, HARVEST_CROP
    }

    /** 5 秒。 */
    private static final int STOVE_TICKS = 100;
    private static final int PRAY_TICKS = 100;
    /** 6 秒。 */
    private static final int ALONE_TICKS = 120;
    private static final double ALONE_RADIUS = 4.0;
    private static final double STOVE_RADIUS = 4.0;
    private static final int CROP_BOUNCES = 4;
    private static final int DUST_STROKES = 4;

    private static final class State {
        Type type;
        int timer;
        int counter;
        boolean carrying;
        BlockPos anchor;
    }

    /**
     * 玩家 → (场景任务类型 → 状态)。
     * <p>
     * 用 {@link EnumMap} 保证同一玩家可以同时持有多个场景任务（并列任务：运输 + 取暖等），
     * 且按类型取状态是 O(1)，不会互相覆盖。
     */
    private static final Map<UUID, EnumMap<Type, State>> ACTIVE = new HashMap<>();

    /**
     * 该类型是否由任务组件（{@code SREPlayerTaskComponent}）驱动。
     * <p>
     * BE_ALONE 只是借表登记、实际计时由任务组件自己的 BeAloneTask 完成，
     * 所以不参与「以任务组件为权威」的自愈对齐，避免被误删。
     */
    private static boolean isComponentDriven(Type type) {
        return type != Type.BE_ALONE;
    }

    /** 取该玩家指定类型的场景任务状态；没有则返回 null。 */
    private static State stateOf(Player player, Type type) {
        EnumMap<Type, State> states = ACTIVE.get(player.getUUID());
        return states == null ? null : states.get(type);
    }

    /** 新建一条状态并登记到该玩家名下对应类型（同类型已有的进度会被替换）。 */
    private static State putFresh(Player player, Type type) {
        EnumMap<Type, State> states = ACTIVE.computeIfAbsent(player.getUUID(),
                k -> new EnumMap<>(Type.class));
        State s = new State();
        s.type = type;
        states.put(type, s);
        return s;
    }

    /** 指派一个场景任务（只覆盖同类型状态，不会顶掉玩家身上其它场景任务）。 */
    public static void assign(Player player, Type type) {
        if (player == null || type == null) {
            return;
        }
        putFresh(player, type);
    }

    /** 清空该玩家的全部场景任务状态。 */
    public static void clear(Player player) {
        ACTIVE.remove(player.getUUID());
    }

    /** 只清理该玩家指定类型的场景任务状态（其它场景任务保留）。 */
    public static void clear(Player player, Type type) {
        EnumMap<Type, State> states = ACTIVE.get(player.getUUID());
        if (states == null) {
            return;
        }
        states.remove(type);
        if (states.isEmpty()) {
            ACTIVE.remove(player.getUUID());
        }
    }

    /** 该玩家当前挂着的场景任务类型（没有则返回 null；多个时返回任意一个，仅用于兼容旧调用）。 */
    public static Type getType(Player player) {
        EnumMap<Type, State> states = ACTIVE.get(player.getUUID());
        if (states == null || states.isEmpty()) {
            return null;
        }
        return states.keySet().iterator().next();
    }

    /** 该玩家当前挂着的全部场景任务类型。 */
    public static Set<Type> getTypes(Player player) {
        EnumMap<Type, State> states = ACTIVE.get(player.getUUID());
        if (states == null || states.isEmpty()) {
            return EnumSet.noneOf(Type.class);
        }
        return EnumSet.copyOf(states.keySet());
    }

    public static boolean hasTransportTask(Player player) {
        return stateOf(player, Type.TRANSPORT) != null;
    }

    // ───────────── 与任务组件的对齐（自愈） ─────────────

    /**
     * 取玩家任务组件里挂着的全部场景任务类型。
     * <p>
     * 并列任务机制下可能有多个场景任务同时存在，这里必须全部返回，不能只取第一个。
     */
    private static EnumSet<Type> sceneTaskTypesInComponent(ServerPlayer player) {
        EnumSet<Type> found = EnumSet.noneOf(Type.class);
        SREPlayerTaskComponent comp = SREPlayerTaskComponent.KEY.get(player);
        if (comp == null || comp.tasks == null) {
            return found;
        }
        for (SREPlayerTaskComponent.TrainTask task : comp.tasks.values()) {
            if (task instanceof SREPlayerTaskComponent.SceneTriggeredTask) {
                try {
                    found.add(Type.valueOf(task.getName().toUpperCase(Locale.ROOT)));
                } catch (IllegalArgumentException ignored) {
                    // 非场景任务名，忽略
                }
            }
        }
        return found;
    }

    /**
     * 确保 ACTIVE 里有该玩家对应场景任务的条目；缺失时重建（锚点/计时清零）。
     *
     * @return 可用的 State；玩家组件里没有该场景任务时返回 null
     */
    private static State ensureStateFor(Player player, Type expected) {
        State s = stateOf(player, expected);
        if (s != null) {
            return s;
        }
        if (!(player instanceof ServerPlayer sp)) {
            return null;
        }
        // 组件里确实挂着该场景任务才允许补登记，避免凭交互凭空造任务
        if (!sceneTaskTypesInComponent(sp).contains(expected)) {
            return null;
        }
        return putFresh(player, expected);
    }

    /**
     * 以任务组件为权威，把 ACTIVE 与之对齐：
     * <ul>
     * <li>组件里有场景任务、ACTIVE 里没有 → 补登记条目；</li>
     * <li>组件里没有场景任务、ACTIVE 里却还挂着 → 清理残留（否则任务已结束后仍能被交互触发）。</li>
     * </ul>
     * 多条场景任务同时存在时逐条对齐，不会互相顶掉。
     */
    private static void selfHealWithTaskComponent(ServerLevel level) {
        for (ServerPlayer player : level.players()) {
            EnumSet<Type> expected = sceneTaskTypesInComponent(player);
            EnumMap<Type, State> states = ACTIVE.get(player.getUUID());
            if (states == null) {
                if (expected.isEmpty()) {
                    continue;
                }
                states = new EnumMap<>(Type.class);
                ACTIVE.put(player.getUUID(), states);
            }
            // 组件里已经没有的场景任务 → 清理残留（BE_ALONE 不参与对齐）
            states.keySet().removeIf(type -> isComponentDriven(type) && !expected.contains(type));
            // 组件里有、表里没有 → 补登记
            for (Type type : expected) {
                if (!states.containsKey(type)) {
                    State fresh = new State();
                    fresh.type = type;
                    states.put(type, fresh);
                }
            }
            if (states.isEmpty()) {
                ACTIVE.remove(player.getUUID());
            }
        }
    }

    // ───────────── 交互型任务上报 ─────────────

    public static void reportStoveLit(Player player, BlockPos stove) {
        // 兜底：任务组件里有该任务、但 ACTIVE 记录丢失（亡命徒回溯 / 重连）时补登记，
        // 否则这次右键写不进锚点，任务将永远无法完成。
        State s = ensureStateFor(player, Type.LIGHT_STOVE);
        if (s == null) {
            return;
        }
        s.anchor = stove.immutable();
    }

    /** 返回是否需要清理玩家快捷栏的刷子（任务完成）。 */
    public static void reportDustStroke(ServerPlayer player, boolean blockCleaned) {
        State s = stateOf(player, Type.CLEAN_DUST);
        if (s != null) {
            s.counter++;
            if (blockCleaned || s.counter >= DUST_STROKES) {
                // 清理快捷栏中的刷子
                net.minecraft.world.entity.player.Inventory inv = player.getInventory();
                for (int i = 0; i < inv.getContainerSize(); i++) {
                    if (inv.getItem(i).is(net.minecraft.world.item.Items.BRUSH)) {
                        inv.setItem(i, net.minecraft.world.item.ItemStack.EMPTY);
                    }
                }
                complete(player, Type.CLEAN_DUST);
            }
        } else if (blockCleaned && hasSceneTask(player, Type.CLEAN_DUST)) {
            removeInventoryItem(player, net.minecraft.world.item.Items.BRUSH);
            notifyTaskComponent(player, Type.CLEAN_DUST);
        }
    }

    public static void reportTransportPickup(ServerPlayer player) {
        State s = stateOf(player, Type.TRANSPORT);
        if (s != null) {
            s.carrying = true;
            player.displayClientMessage(Component.translatable("message.noellesroles.scene_task.transport_pickup"), true);
        }
    }

    public static void reportTransportDeliver(ServerPlayer player) {
        State s = stateOf(player, Type.TRANSPORT);
        if (s == null) {
            return;
        }
        // 手上确实拿着运输物品就算送达：状态里的 carrying 可能因为回溯 / 重连 / 状态重建丢失，
        // 只认标记会出现「物品被收走但任务没完成」的死局（再取货又被 already_has 挡住）。
        if (s.carrying || carriesTransportPackage(player)) {
            complete(player, Type.TRANSPORT);
        }
    }

    /** 背包里是否还有运输物品。 */
    private static boolean carriesTransportPackage(ServerPlayer player) {
        net.minecraft.world.entity.player.Inventory inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (inv.getItem(i).is(org.agmas.noellesroles.init.ModItems.TRANSPORT_PACKAGE)) {
                return true;
            }
        }
        return false;
    }

    public static void reportBushPruned(ServerPlayer player) {
        State s = stateOf(player, Type.PRUNE_BUSH);
        if (s != null) {
            // 清理快捷栏中的剪刀
            net.minecraft.world.entity.player.Inventory inv = player.getInventory();
            for (int i = 0; i < inv.getContainerSize(); i++) {
                if (inv.getItem(i).is(net.minecraft.world.item.Items.SHEARS)) {
                    inv.setItem(i, net.minecraft.world.item.ItemStack.EMPTY);
                }
            }
            complete(player, Type.PRUNE_BUSH);
        } else if (hasSceneTask(player, Type.PRUNE_BUSH)) {
            removeInventoryItem(player, net.minecraft.world.item.Items.SHEARS);
            notifyTaskComponent(player, Type.PRUNE_BUSH);
        }
    }

    public static void reportCropBounce(ServerPlayer player) {
        State s = stateOf(player, Type.HARVEST_CROP);
        if (s != null) {
            s.counter++;
            if (s.counter >= CROP_BOUNCES) {
                complete(player, Type.HARVEST_CROP);
            }
        } else if (hasSceneTask(player, Type.HARVEST_CROP)) {
            notifyTaskComponent(player, Type.HARVEST_CROP);
        }
    }

    // ───────────── 定时型任务（每世界 tick） ─────────────

    /** 自愈检查的节流计数（每 20 tick ≈ 每秒对齐一次）。 */
    private static int selfHealCounter = 0;

    public static void tick(ServerLevel level) {
        // 任务组件会被 TimeRewind 回溯（亡命徒时刻结束时整局回滚），而 ACTIVE 是静态表、
        // 不参与回溯，回溯后两者会失联：组件里还挂着场景任务、ACTIVE 里却没有对应条目，
        // 于是 reportXxx 写不进锚点、tickXxx 直接 return，任务永远无法完成。
        // 这里以任务组件为权威周期性对齐，保证任何原因导致的失联都能自愈。
        if (++selfHealCounter >= 20) {
            selfHealCounter = 0;
            selfHealWithTaskComponent(level);
        }

        if (ACTIVE.isEmpty()) {
            return;
        }
        Iterator<Map.Entry<UUID, EnumMap<Type, State>>> playerIt = ACTIVE.entrySet().iterator();
        while (playerIt.hasNext()) {
            Map.Entry<UUID, EnumMap<Type, State>> playerEntry = playerIt.next();
            if (!(level.getPlayerByUUID(playerEntry.getKey()) instanceof ServerPlayer player)) {
                continue; // 玩家不在此维度
            }
            EnumMap<Type, State> states = playerEntry.getValue();
            // 同一玩家可能同时挂着多个场景任务，逐条推进各自的计时
            Iterator<Map.Entry<Type, State>> stateIt = states.entrySet().iterator();
            while (stateIt.hasNext()) {
                State s = stateIt.next().getValue();
                switch (s.type) {
                    case LIGHT_STOVE -> tickStove(level, player, s, stateIt);
                    case PRAY -> tickPray(level, player, s, stateIt);
                    case BE_ALONE -> tickAlone(level, player, s, stateIt);
                    default -> {
                    }
                }
            }
            if (states.isEmpty()) {
                playerIt.remove();
            }
        }
    }

    private static void tickStove(ServerLevel level, ServerPlayer player, State s,
            Iterator<Map.Entry<Type, State>> it) {
        if (s.anchor == null) {
            return;
        }
        // 锚点位置的炉灶在回溯后可能已经不是炉灶方块了，这时清掉锚点让玩家重新点燃一次，
        // 否则 tick 永远卡在 lit=false，任务无法完成。
        if (!(level.getBlockState(s.anchor).getBlock()
                instanceof org.agmas.noellesroles.content.block.scene.StoveBlock)) {
            s.anchor = null;
            s.timer = 0;
            return;
        }
        boolean lit = level.getBlockState(s.anchor)
                .getValue(org.agmas.noellesroles.content.block.scene.StoveBlock.LIT);
        if (lit && player.distanceToSqr(s.anchor.getX() + 0.5, s.anchor.getY() + 0.5,
                s.anchor.getZ() + 0.5) <= STOVE_RADIUS * STOVE_RADIUS) {
            if (++s.timer >= STOVE_TICKS) {
                it.remove();
                completeNoRemove(player, s.type);
            }
        } else {
            s.timer = 0;
        }
    }

    private static void tickPray(ServerLevel level, ServerPlayer player, State s,
            Iterator<Map.Entry<Type, State>> it) {
        HitResult hit = player.pick(6.0, 1.0F, false);
        boolean looking = false;
        if (hit instanceof BlockHitResult bhr) {
            BlockPos pos = bhr.getBlockPos();
            var state = level.getBlockState(pos);
            looking = state.getBlock() instanceof StatueBlock || RamFairBlock.isPrayerTarget(level, pos, state);
        }
        if (looking) {
            if (++s.timer >= PRAY_TICKS) {
                it.remove();
                completeNoRemove(player, s.type);
            }
        } else {
            s.timer = 0;
        }
    }

    private static void tickAlone(ServerLevel level, ServerPlayer player, State s,
            Iterator<Map.Entry<Type, State>> it) {
        AABB box = player.getBoundingBox().inflate(ALONE_RADIUS);
        boolean someoneNear = level.getEntitiesOfClass(Player.class, box,
                other -> other != player && other.isAlive() && !other.isSpectator()).size() > 0;
        if (!someoneNear) {
            if (++s.timer >= ALONE_TICKS) {
                it.remove();
                completeNoRemove(player, s.type);
            }
        } else {
            s.timer = 0;
        }
    }

    // ───────────── 完成 ─────────────

    /** 完成该玩家当前挂着的全部场景任务（一般只在调试/兜底路径使用）。 */
    public static void complete(ServerPlayer player) {
        EnumMap<Type, State> states = ACTIVE.get(player.getUUID());
        if (states == null || states.isEmpty()) {
            return;
        }
        EnumSet<Type> completed = EnumSet.copyOf(states.keySet());
        ACTIVE.remove(player.getUUID());
        for (Type type : completed) {
            completeNoRemove(player, type);
        }
    }

    /** 只完成指定类型的场景任务，其它场景任务的状态保留。 */
    public static void complete(ServerPlayer player, Type type) {
        EnumMap<Type, State> states = ACTIVE.get(player.getUUID());
        if (states == null || states.remove(type) == null) {
            return;
        }
        if (states.isEmpty()) {
            ACTIVE.remove(player.getUUID());
        }
        completeNoRemove(player, type);
    }

    private static void completeNoRemove(ServerPlayer player, Type completedType) {
        if (!hasSceneTask(player, completedType)) {
            RoleMethodDispatcher.callOnFinishQuest(player, "scene_task", 0, false);
        }
        // 触发所有已注册的场景任务完成回调
        notifyTaskComponent(player, completedType);
        if (player.level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER,
                    player.getX(), player.getY() + 1.0, player.getZ(), 20, 0.4, 0.6, 0.4, 0.0);
        }
        player.displayClientMessage(Component.translatable("message.noellesroles.scene_task.complete"), true);
    }

    private static void notifyTaskComponent(ServerPlayer player, Type completedType) {
        if (!COMPLETION_CALLBACKS.isEmpty()) {
            for (SceneTaskCompletionCallback callback : COMPLETION_CALLBACKS) {
                callback.onSceneTaskCompleted(player, completedType);
            }
        }
    }

    private static boolean hasSceneTask(ServerPlayer player, Type type) {
        SREPlayerTaskComponent.Task taskType = switch (type) {
            case LIGHT_STOVE -> SREPlayerTaskComponent.Task.LIGHT_STOVE;
            case CLEAN_DUST -> SREPlayerTaskComponent.Task.CLEAN_DUST;
            case TRANSPORT -> SREPlayerTaskComponent.Task.TRANSPORT;
            case PRAY -> SREPlayerTaskComponent.Task.PRAY;
            case PRUNE_BUSH -> SREPlayerTaskComponent.Task.PRUNE_BUSH;
            case HARVEST_CROP -> SREPlayerTaskComponent.Task.HARVEST_CROP;
            case BE_ALONE -> SREPlayerTaskComponent.Task.BE_ALONE;
        };
        SREPlayerTaskComponent comp = SREPlayerTaskComponent.KEY.get(player);
        return comp != null && comp.tasks.get(taskType) instanceof SREPlayerTaskComponent.SceneTriggeredTask;
    }

    private static void removeInventoryItem(ServerPlayer player, net.minecraft.world.item.Item item) {
        net.minecraft.world.entity.player.Inventory inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (inv.getItem(i).is(item)) {
                inv.setItem(i, net.minecraft.world.item.ItemStack.EMPTY);
                return;
            }
        }
    }
}
