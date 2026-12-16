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

package io.wifi.starrailexpress.content.item;

import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.network.original.SleepingBagPosePayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.Level;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 睡袋躺卧会话管理：玩家用睡袋右键后，直接在原地保持 {@link Pose#SLEEPING} 躺在地上睡觉，
 * 持续 {@link #SLEEP_DURATION_TICKS}；受到攻击、按下潜行、被传送或离开维度会提前结束。
 *
 * <p>躺卧期间不生成任何地上的模型实体，只在客户端播放躺姿，所以不会在场景里留下东西。
 * 服务端靠会话表让 {@link Player#isSleeping()} 保持为真（见 {@link Pose#SLEEPING} 与
 * {@code SleepingBagPoseMixin}），因此普通「睡觉」任务可以被睡袋完成。</p>
 *
 * <p>姿态维持沿用举重小游戏的方案（见 {@code WeightliftingPoseMixin}）：原版 {@code Player.updatePlayerPose}
 * 每 tick 都会把姿态改回去，所以用 {@code SleepingBagPoseMixin} 在 {@code isLying} 时接管；
 * 两端都靠 {@link #isLying} 判断，服务端查会话表，客户端查 {@link #CLIENT_LYING}，
 * 由 {@link SleepingBagPosePayload} 同步。</p>
 *
 * <p>受击判定：{@link Pose#SLEEPING} 的原版碰撞箱只有 0.2×0.2×0.2 且贴在脚部锚点上，
 * 覆盖不到平躺的身体，刀、枪等射线判定几乎打不中；因此命中判定统一走 {@link #clipLyingHitBox}
 * 的躺卧受击盒（见 {@code ProjectileUtilMixin}），物理碰撞箱保持原样不动。
 */
public final class SleepingBagManager {
    /** 躺下持续时间（tick）：30 秒。 */
    public static final int SLEEP_DURATION_TICKS = 30 * 20;
    /** 使用后的冷却（tick）：30 秒，从<b>起身</b>那一刻开始计算。 */
    public static final int COOLDOWN_TICKS = 30 * 20;
    /** 玩家偏离躺下位置超过这个距离（平方）就被视为被传送走，不再拉回而是直接起身。 */
    private static final double TELEPORT_AWAY_DISTANCE_SQR = 9.0D;
    /** 躺卧时的位置容差：超过这个距离（平方）才拉回，避免每 tick 传送导致身体旋转（陀螺）。 */
    private static final double SNAP_DISTANCE_SQR = 0.0625D;
    /** 每隔多少 tick 重新广播一次姿态，让中途进入视野的客户端也能正确显示躺姿。 */
    private static final int REBROADCAST_INTERVAL = 20;
    /** 躺卧受击盒：自脚部锚点沿身体（脚 → 头）方向的长度；原版睡姿渲染的身体约 1.76 格。 */
    public static final double LYING_HIT_LENGTH = 1.8D;
    /** 躺卧受击盒：横向半宽。 */
    public static final double LYING_HIT_HALF_WIDTH = 0.3D;
    /** 躺卧受击盒：自地面（脚部锚点）起算的高度。 */
    public static final double LYING_HIT_HEIGHT = 0.45D;

    private SleepingBagManager() {
    }

    /** 一次躺卧会话（仅服务端）。 */
    private record Session(ResourceKey<Level> dimension, Vec3 pos, float yRot, int remainingTicks) {
    }

    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    private static final Set<UUID> CLIENT_LYING = ConcurrentHashMap.newKeySet();
    /** 客户端：躺下时固定住的朝向，用来锁住模型不让它跟着视角转（否则会像陀螺一样旋转）。 */
    private static final Map<UUID, Float> CLIENT_LYING_YAW = new ConcurrentHashMap<>();

    /** 两端通用：该玩家此刻是否正躺在睡袋里。 */
    public static boolean isLying(net.minecraft.world.entity.player.Player player) {
        if (player == null) {
            return false;
        }
        if (player.level().isClientSide) {
            return CLIENT_LYING.contains(player.getUUID());
        }
        return SESSIONS.containsKey(player.getUUID());
    }

    /** 客户端：由 {@link SleepingBagPosePayload} 的接收器调用，记录某玩家是否处于躺卧状态。 */
    public static void setClientLying(UUID playerId, boolean lying) {
        if (lying) {
            CLIENT_LYING.add(playerId);
            // 服务端每 20 tick 会重播一次躺卧姿态；重播时不能再刷新朝向，
            // 否则玩家转视角会把「躺下那一刻锁定的朝向」改成当前视角，身体就会跟着转。
            if (CLIENT_LYING_YAW.containsKey(playerId)) {
                return;
            }
            var level = net.minecraft.client.Minecraft.getInstance().level;
            var player = level == null ? null : level.getPlayerByUUID(playerId);
            if (player != null) {
                CLIENT_LYING_YAW.put(playerId, player.getYRot());
            }
        } else {
            CLIENT_LYING.remove(playerId);
            CLIENT_LYING_YAW.remove(playerId);
        }
    }

    /**
     * 客户端：躺卧时应该固定住的朝向；不在躺卧返回 {@code null}。
     *
     * <p>玩家躺下后身体必须保持这个朝向，否则跟着视角转就会像陀螺一样旋转。
     */
    @Nullable
    public static Float getClientLyingYaw(net.minecraft.world.entity.player.Player player) {
        return player == null ? null : CLIENT_LYING_YAW.get(player.getUUID());
    }

    // ------------------------------------------------------------------
    // 两端通用：躺卧受击盒（供射线命中判定使用）
    // ------------------------------------------------------------------

    /**
     * 所有正在躺卧的玩家；绝大多数时刻为空，射线检测据此零开销跳过躺卧受击盒那一轮。
     */
    public static List<Player> lyingPlayers(Level level) {
        if (level == null) {
            return List.of();
        }
        boolean anyLying = level.isClientSide() ? !CLIENT_LYING.isEmpty() : !SESSIONS.isEmpty();
        if (!anyLying) {
            return List.of();
        }
        List<Player> lying = new ArrayList<>(1);
        for (Player player : level.players()) {
            if (isLying(player)) {
                lying.add(player);
            }
        }
        return lying;
    }

    /**
     * 两端通用：躺卧朝向（度）。躺下后锁定为入睡那一刻的朝向，不跟着视角转；
     * 未躺卧时退化为玩家当前朝向。
     */
    public static float getLyingYaw(Player player) {
        if (player == null) {
            return 0.0F;
        }
        if (player.level().isClientSide()) {
            Float locked = CLIENT_LYING_YAW.get(player.getUUID());
            return locked != null ? locked : player.getYRot();
        }
        Session session = SESSIONS.get(player.getUUID());
        return session != null ? session.yRot() : player.getYRot();
    }

    /**
     * 射线与躺卧受击盒求交，返回世界坐标命中点；未躺卧或没打中返回 {@code null}。
     *
     * <p>受击盒是一根沿身体平放的长方体：自脚部锚点（实体坐标，即躺下时的站立位置）
     * 沿「脚 → 头」方向延伸 {@link #LYING_HIT_LENGTH}，横向宽 2×{@link #LYING_HIT_HALF_WIDTH}，
     * 自锚点起算高 {@link #LYING_HIT_HEIGHT}。原版 {@code Pose.SLEEPING} 的碰撞箱只有
     * 0.2×0.2×0.2 且贴在脚部锚点上，躺着的身体基本覆盖不到，刀、枪这类射线判定几乎打不中。
     *
     * <p>「脚 → 头」方向取 {@code (-cos yaw, 0, sin yaw)}：与客户端
     * {@code LivingEntityRenderer#setupRotations} 的睡姿变换一致（无床时旋转角直接取
     * {@code yBodyRot}，模型自实体坐标起沿该方向平躺约 1.76 格）。
     */
    @Nullable
    public static Vec3 clipLyingHitBox(Player player, Vec3 from, Vec3 to) {
        if (player == null || from == null || to == null || !isLying(player)) {
            return null;
        }
        Vec3 anchor = player.position();
        double rad = Math.toRadians(getLyingYaw(player));
        // 身体（脚 → 头）方向的水平单位向量。
        double dirX = -Math.cos(rad);
        double dirZ = Math.sin(rad);

        // 转到身体局部坐标：x 沿身体方向，z 为水平垂直方向，y 保持世界坐标。
        Vec3 localFrom = toLyingLocal(anchor, dirX, dirZ, from);
        Vec3 localTo = toLyingLocal(anchor, dirX, dirZ, to);
        AABB localBox = new AABB(0.0D, anchor.y, -LYING_HIT_HALF_WIDTH,
                LYING_HIT_LENGTH, anchor.y + LYING_HIT_HEIGHT, LYING_HIT_HALF_WIDTH);
        var hit = localBox.clip(localFrom, localTo);
        if (hit.isEmpty()) {
            return null;
        }
        Vec3 localHit = hit.get();
        return new Vec3(anchor.x + localHit.x * dirX - localHit.z * dirZ, localHit.y,
                anchor.z + localHit.x * dirZ + localHit.z * dirX);
    }

    /** 世界坐标 → 躺卧身体局部坐标（x 沿身体方向，z 为水平垂直方向，y 不变）。 */
    private static Vec3 toLyingLocal(Vec3 anchor, double dirX, double dirZ, Vec3 point) {
        double dx = point.x - anchor.x;
        double dz = point.z - anchor.z;
        return new Vec3(dx * dirX + dz * dirZ, point.y, -dx * dirZ + dz * dirX);
    }

    // ------------------------------------------------------------------
    // 服务端：开始 / 结束
    // ------------------------------------------------------------------

    /**
     * 让玩家在原地躺下睡觉（服务端 Only）。
     *
     * @return 成功开始返回 true；不满足条件时会给玩家一条提示并返回 false
     */
    public static boolean startSleeping(ServerPlayer player) {
        UUID id = player.getUUID();
        if (SESSIONS.containsKey(id)) {
            return false;
        }
        if (!player.isAlive() || player.isSpectator() || player.getVehicle() != null) {
            return false;
        }
        if (player.isInWater() || player.isInLava()) {
            player.displayClientMessage(
                    Component.translatable("message.sleeping_bag.in_liquid").withStyle(ChatFormatting.DARK_RED), true);
            return false;
        }
        if (!player.onGround()) {
            player.displayClientMessage(
                    Component.translatable("message.sleeping_bag.not_on_ground").withStyle(ChatFormatting.DARK_RED),
                    true);
            return false;
        }

        // 位置：站立方块的正中央（水平居中）、脚底保持当前地面高度。
        // 玩家站在这个锚点上躺下，不会一半压在方块外面（不再生成地上的睡袋模型）。
        BlockPos ground = player.getOnPos();
        Vec3 pos = new Vec3(ground.getX() + 0.5D, player.getY(), ground.getZ() + 0.5D);
        float yRot = player.getYRot();
        Session session = new Session(player.level().dimension(), pos, yRot, SLEEP_DURATION_TICKS);
        SESSIONS.put(id, session);

        // 躺卧期间取消重力：不会缓慢下坠，也就不需要每 tick 传送把玩家拉回来。
        player.setNoGravity(true);
        player.setDeltaMovement(Vec3.ZERO);
        player.teleportTo(player.serverLevel(), pos.x, pos.y, pos.z, yRot, 0.0F);
        applyLyingPose(player, yRot);
        broadcastPose(player.serverLevel(), id, true);
        player.displayClientMessage(Component.translatable("message.sleeping_bag.started",
                SLEEP_DURATION_TICKS / 20).withStyle(ChatFormatting.AQUA), true);
        return true;
    }

    /** 结束玩家的躺卧（服务端 Only）；玩家当前没在躺卧时什么都不做。 */
    public static void stopSleeping(ServerPlayer player, @Nullable Component message) {
        if (SESSIONS.remove(player.getUUID()) == null) {
            return;
        }
        endSleep(player);
        if (message != null) {
            player.displayClientMessage(message, true);
        }
    }

    /** 当前是否正在躺卧（服务端）。 */
    public static boolean isSleeping(UUID playerId) {
        return SESSIONS.containsKey(playerId);
    }

    // ------------------------------------------------------------------
    // 服务端：每 tick 结算（由 SREEventRegister 的 END_SERVER_TICK 统一调用）
    // ------------------------------------------------------------------

    public static void tick(MinecraftServer server) {
        if (SESSIONS.isEmpty()) {
            return;
        }
        Iterator<Map.Entry<UUID, Session>> iterator = SESSIONS.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, Session> entry = iterator.next();
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            Session session = entry.getValue();
            if (player == null || !player.isAlive() || player.isRemoved()) {
                // 下线 / 死亡：玩家还在线时通知客户端恢复站姿
                iterator.remove();
                if (player != null) {
                    broadcastPose(player.serverLevel(), entry.getKey(), false);
                }
                continue;
            }
            if (player.level().dimension() != session.dimension()) {
                end(iterator, player, null);
                continue;
            }
            if (player.hurtTime > 0 || player.getVehicle() != null) {
                end(iterator, player,
                        Component.translatable("message.sleeping_bag.hurt").withStyle(ChatFormatting.DARK_RED));
                continue;
            }
            if (player.isShiftKeyDown()) {
                end(iterator, player,
                        Component.translatable("message.sleeping_bag.wake").withStyle(ChatFormatting.AQUA));
                continue;
            }
            if (player.position().distanceToSqr(session.pos()) > TELEPORT_AWAY_DISTANCE_SQR) {
                end(iterator, player, null);
                continue;
            }
            // 固定在躺下的位置：无重力 + 清速度。
            // 只有被外力明显推走才拉回去——以前每 tick 都传送，会不停重算身体朝向，
            // 表现就是躺下的玩家像陀螺一样旋转。
            player.setNoGravity(true);
            player.setDeltaMovement(Vec3.ZERO);
            if (player.position().distanceToSqr(session.pos()) > SNAP_DISTANCE_SQR) {
                player.teleportTo(player.serverLevel(), session.pos().x, session.pos().y, session.pos().z,
                        session.yRot(), player.getXRot());
            }
            // 身体 / 头部朝向都固定为躺下那一刻的方向，不跟着视角转。
            // Player.serverAiStep 每 tick 会把 yHeadRot 改成 getYRot()，所以这里必须覆盖回去；
            // 否则其他玩家会看到躺着的人头部（连带身体观感）跟着视角转。
            float lockedYaw = session.yRot();
            player.setYBodyRot(lockedYaw);
            player.yBodyRotO = lockedYaw;
            player.setYHeadRot(lockedYaw);
            player.yHeadRotO = lockedYaw;

            int remaining = session.remainingTicks() - 1;
            if (remaining <= 0) {
                end(iterator, player,
                        Component.translatable("message.sleeping_bag.finished").withStyle(ChatFormatting.AQUA));
                continue;
            }
            entry.setValue(new Session(session.dimension(), session.pos(), session.yRot(), remaining));
            if (remaining % REBROADCAST_INTERVAL == 0) {
                broadcastPose(player.serverLevel(), entry.getKey(), true);
            }
        }
    }

    /** 起身：先恢复站姿，再同步「不再躺卧」，最后开始冷却。 */
    private static void endSleep(ServerPlayer player) {
        player.setNoGravity(false);
        player.setPose(Pose.STANDING);
        player.refreshDimensions();
        broadcastPose(player.serverLevel(), player.getUUID(), false);
        applyWakeCooldown(player);
    }

    /** 起身时开始计冷却：冷却从躺卧结束那一刻算起，而不是从按下右键算起。 */
    private static void applyWakeCooldown(ServerPlayer player) {
        player.getCooldowns().addCooldown(TMMItems.SLEEPING_BAG, COOLDOWN_TICKS);
    }

    private static void applyLyingPose(ServerPlayer player, float yRot) {
        player.setPose(Pose.SLEEPING);
        player.setYBodyRot(yRot);
        player.refreshDimensions();
    }

    /** 起身（服务端）：清会话、恢复站姿、同步客户端，被中断时再补一条提示。 */
    private static void end(Iterator<Map.Entry<UUID, Session>> iterator, ServerPlayer player,
            @Nullable Component message) {
        iterator.remove();
        endSleep(player);
        if (message != null) {
            player.displayClientMessage(message, true);
        }
    }

    private static void broadcastPose(ServerLevel level, UUID playerId, boolean lying) {
        SleepingBagPosePayload payload = new SleepingBagPosePayload(playerId, lying);
        for (ServerPlayer viewer : level.players()) {
            ServerPlayNetworking.send(viewer, payload);
        }
    }
}
