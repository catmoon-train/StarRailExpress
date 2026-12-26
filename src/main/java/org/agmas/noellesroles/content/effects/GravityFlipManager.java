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

package org.agmas.noellesroles.content.effects;

import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.event.OnGameStarted;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModSceneBlocks;
import org.agmas.noellesroles.packet.GravityFlipS2CPacket;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 反重力方块的重力翻转管理。
 *
 * <p>不经过药水效果（药水会被牛奶、清除类机制抹掉），而是由本类在双端直接维护
 * 「谁正处于反重力」：
 * <ul>
 *     <li>服务端权威：每 tick 扫描玩家是否接触 {@code ANTI_GRAVITY_BLOCK}，
 *     边沿触发 + 2.5 秒冷却，每次触发翻转该玩家的重力方向；</li>
 *     <li>保护机制：因反重力向天上坠落超过 30 格自动解除；</li>
 *     <li>清理：玩家死亡、游戏模式不是冒险/创造、游戏结束/开始时自动解除；</li>
 *     <li>客户端通过 {@link GravityFlipS2CPacket} 同步，供本地物理预测、
 *     模型倒立与相机翻转读取（见 {@code GravityFlipEffect#isFlipped}）。</li>
 * </ul>
 *
 * <p>接触判定用 AABB 扫描而非碰撞事件：方块本身无碰撞，玩家是「穿过」它的。
 * 采用边沿触发（离开后再次进入才算新接触），站在方块里不会反复翻转。
 *
 * <p>双生之子 / 咖啡师抱人这类叠体组合按「一个整体」翻转：叠体中的任意一方接触方块都会
 * 翻转整组的方向，状态变化时对双方一起下发同步包，客户端无需知道配对关系。
 */
public final class GravityFlipManager {

    /** 同一玩家两次触发反重力方块的最小间隔（tick）：2.5 秒。 */
    public static final int TOUCH_COOLDOWN_TICKS = 50;
    /** 向上坠落保护阈值（格）：因反重力上升超过该距离自动解除。 */
    public static final double MAX_UPWARD_FALL = 30.0;

    private static final class State {
        /** 当前是否处于反重力（重力方向已翻转）。 */
        boolean flipped;
        /** 本次反重力开始时的 Y，用于 30 格上抛保护。 */
        double startY;
        /** 上次成功触发（翻转）的游戏时间，用于 2.5 秒冷却。 */
        long lastTriggerTime = Long.MIN_VALUE;
        /** 上一 tick 是否接触方块（边沿触发用）。 */
        boolean touching;
    }

    /** 服务端权威状态。 */
    private static final Map<UUID, State> SERVER_STATES = new ConcurrentHashMap<>();
    /** 客户端同步来的反重力玩家集合（渲染 / 本地物理 / 相机）。 */
    private static final Set<UUID> CLIENT_FLIPPED = ConcurrentHashMap.newKeySet();

    private GravityFlipManager() {
    }

    public static void register() {
        ServerTickEvents.END_WORLD_TICK.register(GravityFlipManager::serverTick);
        ServerPlayConnectionEvents.DISCONNECT.register(
                (handler, server) -> {
                    SERVER_STATES.remove(handler.getPlayer().getUUID());
                    GravityFlipDomainHandler.clear(handler.getPlayer().getUUID());
                });
        // 游戏结束 / 开始：清空所有反重力状态
        OnGameEnd.EVENT.register((world, game) -> clearAll(world));
        OnGameStarted.EVENT.register(GravityFlipManager::clearAll);
        GravityFlipEntityHandler.register();
    }

    // ─────────────────────────── 客户端 ───────────────────────────

    /** 客户端收到同步包后更新集合。 */
    public static void setClientFlipped(UUID playerId, boolean flipped) {
        if (flipped) {
            CLIENT_FLIPPED.add(playerId);
        } else {
            CLIENT_FLIPPED.remove(playerId);
        }
    }

    public static void clearClient() {
        CLIENT_FLIPPED.clear();
    }

    // ─────────────────────────── 双端查询 ───────────────────────────

    /** 该实体是否正处于反重力（客户端查同步集合，服务端查权威状态）。 */
    public static boolean isFlipped(Entity entity) {
        if (entity == null) {
            return false;
        }
        if (entity.level().isClientSide()) {
            // 客户端按 UUID 查同步集合：玩家与玩家傀儡实体都用同一个集合。
            return CLIENT_FLIPPED.contains(entity.getUUID());
        }
        if (!(entity instanceof ServerPlayer player)) {
            return false;
        }
        State state = SERVER_STATES.get(player.getUUID());
        return state != null && state.flipped;
    }

    // ─────────────────────────── 服务端 ───────────────────────────

    private static void serverTick(ServerLevel world) {
        if (world.players().isEmpty()) {
            return;
        }
        long now = world.getGameTime();
        for (ServerPlayer player : world.players()) {
            // 领域期间反重力被暂停：连方块接触扫描也跳过，退出领域后由 DomainMarkEffect 恢复。
            if (GravityFlipDomainHandler.isSuspended(player.getUUID())) {
                continue;
            }
            State state = SERVER_STATES.get(player.getUUID());
            if (state == null) {
                // 尚未接触过反重力方块的玩家：只有真正接触时才建立状态并首次触发
                if (isTouchingBlock(player)) {
                    state = new State();
                    state.touching = true;
                    SERVER_STATES.put(player.getUUID(), state);
                    triggerLinkedFlip(player, state, now);
                }
                continue;
            }
            // 清理条件：死亡 / 实体移除 / 非冒险非创造模式
            if (!player.isAlive() || player.isRemoved() || !isSupportedGameMode(player)) {
                if (state.flipped) {
                    setFlipped(world, player, state, false, now);
                }
                state.touching = false;
                continue;
            }
            // 接触扫描：边沿触发（离开后再次进入才算新接触）
            boolean touching = isTouchingBlock(player);
            if (touching && !state.touching && cooldownElapsed(state, now)) {
                // 整组一起翻转：同伴也可能正是触发者（例如叠体被翻过去后由上方玩家踩回正常重力）
                triggerLinkedFlip(player, state, now);
            }
            state.touching = touching;
            // 30 格上抛保护
            if (state.flipped && player.getY() - state.startY > MAX_UPWARD_FALL) {
                setFlipped(world, player, state, false, now);
            }
            // 没有任何进行中的状态（未反重力、未接触、冷却已过）时移除条目，避免堆积
            if (!state.flipped && !state.touching && cooldownElapsed(state, now)) {
                SERVER_STATES.remove(player.getUUID(), state);
            }
        }
    }

    /** 切换（或设置）玩家的反重力状态并广播给全世界。 */
    private static void setFlipped(ServerLevel world, ServerPlayer player, State state, boolean flipped, long now) {
        if (state.flipped == flipped) {
            return;
        }
        state.flipped = flipped;
        state.startY = player.getY();
        syncFlipState(player);
    }

    /**
     * 反重力方块接触触发：按「整组」翻转重力方向。
     *
     * <p>{@link GravityFlipEffect#isFlipped} 把双生之子 / 咖啡师抱人这类叠体组合视为一个整体
     * （任一方持有方块反重力状态即全组反重力），所以翻转必须整组一起做：只改触发者自己的状态时，
     * 同伴身上残留的状态会把「或」关系一直锁在 true，出现「下面那位翻过去之后，上面那位
     * 踩到方块也翻不回来」的问题。翻转后整组只由触发者持有方块状态，同伴一侧一律清零，
     * 这样叠体中的任意一方再次接触方块都能把整组翻回正常重力。
     */
    private static void triggerLinkedFlip(ServerPlayer player, State state, long now) {
        ServerPlayer partner = GravityFlipEffect.linkedPartner(player);
        if (partner != null && GravityFlipDomainHandler.isSuspended(partner.getUUID())) {
            // 领域暂停中的同伴不参与方块路径（其状态由领域处理器托管）
            partner = null;
        }
        State partnerState = partner == null ? null : SERVER_STATES.get(partner.getUUID());
        boolean flippedNow = state.flipped || (partnerState != null && partnerState.flipped);
        boolean target = !flippedNow;
        state.lastTriggerTime = now;
        applyFlipped(state, player, target);
        if (partner != null) {
            if (partnerState != null && partnerState.flipped) {
                // 清掉同伴残留的状态，否则整组的「或」关系无法翻回 false
                applyFlipped(partnerState, partner, false);
            }
            if (isTouchingBlock(partner)) {
                // 同伴此刻也压在方块上：标记为已接触，必须离开后重新进入才算新的触发，
                // 免得同一瞬间两人互相把对方翻回去。
                if (partnerState == null) {
                    partnerState = new State();
                    SERVER_STATES.put(partner.getUUID(), partnerState);
                }
                partnerState.touching = true;
            }
        }
        // 整组状态确定后一次性同步（客户端只看「任一方为真」，不需要知道配对关系）
        syncFlipState(player);
    }

    /** 只写入方块路径的状态（不触发同步，由调用方在整组状态确定后统一下发）。 */
    private static void applyFlipped(State state, ServerPlayer player, boolean flipped) {
        state.flipped = flipped;
        state.startY = player.getY();
    }

    /**
     * 触发冷却是否已过。
     *
     * <p>默认值 {@link Long#MIN_VALUE} 表示「从未触发」，直接与当前时间相减会溢出成负数，
     * 因此「从未触发」必须单独放行。
     */
    private static boolean cooldownElapsed(State state, long now) {
        return state.lastTriggerTime == Long.MIN_VALUE
                || now - state.lastTriggerTime >= TOUCH_COOLDOWN_TICKS;
    }

    /**
     * 领域进入 / 退出时直接设置方块路径的反重力状态（不经过接触冷却）。
     */
    public static void setBlockFlipped(ServerPlayer player, boolean flipped) {
        if (player == null) {
            return;
        }
        State state = SERVER_STATES.computeIfAbsent(player.getUUID(), id -> new State());
        if (state.flipped == flipped) {
            return;
        }
        state.flipped = flipped;
        state.startY = player.getY();
    }

    /**
     * 把玩家（以及其叠体同伴）的当前反重力状态同步给所有客户端。
     *
     * <p>药水路径与方块路径都调用这里，客户端只需按 UUID 维护一个集合，
     * 不需要知道双生 / 咖啡师的配对关系。
     */
    public static void syncFlipState(ServerPlayer player) {
        if (player == null || player.level().isClientSide()) {
            return;
        }
        Map<UUID, Boolean> states = new HashMap<>();
        ServerPlayer partner = GravityFlipEffect.linkedPartner(player);
        boolean selfRaw = GravityFlipEffect.isFlippedRaw(player);
        boolean partnerRaw = partner != null && GravityFlipEffect.isFlippedRaw(partner);
        boolean linkedFlip = selfRaw || partnerRaw;
        states.put(player.getUUID(), !GravityFlipEffect.isInDomain(player) && linkedFlip);
        if (partner != null) {
            states.put(partner.getUUID(), !GravityFlipEffect.isInDomain(partner) && linkedFlip);
        }
        for (ServerPlayer viewer : player.server.getPlayerList().getPlayers()) {
            states.forEach((id, flipped) ->
                    ServerPlayNetworking.send(viewer, new GravityFlipS2CPacket(id, flipped)));
        }
    }

    /** 玩家的碰撞箱是否与反重力方块重叠（无碰撞方块用 AABB 扫描判定「接触」）。 */
    private static boolean isTouchingBlock(ServerPlayer player) {
        AABB box = player.getBoundingBox().inflate(0.05D);
        Level level = player.level();
        int x0 = (int) Math.floor(box.minX), x1 = (int) Math.floor(box.maxX);
        int y0 = (int) Math.floor(box.minY), y1 = (int) Math.floor(box.maxY);
        int z0 = (int) Math.floor(box.minZ), z1 = (int) Math.floor(box.maxZ);
        for (int x = x0; x <= x1; x++) {
            for (int y = y0; y <= y1; y++) {
                for (int z = z0; z <= z1; z++) {
                    if (level.getBlockState(new BlockPos(x, y, z)).is(ModSceneBlocks.ANTI_GRAVITY_BLOCK)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** 反重力只在冒险 / 创造模式下维持，其余模式（生存 / 旁观）立即解除。 */
    private static boolean isSupportedGameMode(ServerPlayer player) {
        GameType type = player.gameMode.getGameModeForPlayer();
        return type == GameType.ADVENTURE || type == GameType.CREATIVE;
    }

    /** 清空所有反重力状态（游戏结束 / 开始时调用），并广播给客户端。 */
    public static void clearAll(ServerLevel world) {
        for (Map.Entry<UUID, State> entry : SERVER_STATES.entrySet()) {
            if (entry.getValue().flipped) {
                for (ServerPlayer viewer : world.players()) {
                    ServerPlayNetworking.send(viewer, new GravityFlipS2CPacket(entry.getKey(), false));
                }
            }
        }
        SERVER_STATES.clear();
        GravityFlipDomainHandler.clearAll();
        GravityFlipEntityHandler.clearAll();
    }

    /**
     * 清空所有玩家的反重力：药水路径与方块路径一并抹掉（含领域暂停快照），并同步给客户端。
     *
     * <p>用于 486 位置回溯这类「全员重置」场景：玩家被传送回房间时如果还处于反重力，
     * 会被继续往天上抛 / 倒挂判定。这里先移除药水效果（其结束回调会下发一次同步），
     * 再借 {@link #clearAll(ServerLevel)} 清掉方块路径状态并广播 false。
     */
    public static void clearAllPlayers(ServerLevel world) {
        for (ServerPlayer player : world.players()) {
            if (player.hasEffect(ModEffects.GRAVITY_FLIP)) {
                player.removeEffect(ModEffects.GRAVITY_FLIP);
            }
        }
        clearAll(world);
    }
}
