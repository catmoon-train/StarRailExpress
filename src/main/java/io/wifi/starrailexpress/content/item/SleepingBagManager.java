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
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.Display.ItemDisplay;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import com.mojang.math.Transformation;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 睡袋躺卧会话管理：玩家用睡袋右键后，在原地铺开一个睡袋模型（{@link ItemDisplay}）并让玩家保持
 * {@link Pose#SLEEPING} 躺在地上，持续 {@link #SLEEP_DURATION_TICKS}；受到攻击、按下潜行、被传送或离开维度会提前结束。
 *
 * <p>姿态维持沿用举重小游戏的方案（见 {@code WeightliftingPoseMixin}）：原版 {@code Player.updatePlayerPose}
 * 每 tick 都会把姿态改回去，所以用 {@code SleepingBagPoseMixin} 在 {@code isLying} 时接管；
 * 两端都靠 {@link #isLying} 判断，服务端查会话表，客户端查 {@link #CLIENT_LYING}，
 * 由 {@link SleepingBagPosePayload} 同步。</p>
 */
public final class SleepingBagManager {
    /** 躺下持续时间（tick）：30 秒。 */
    public static final int SLEEP_DURATION_TICKS = 30 * 20;
    /** 使用后的冷却（tick）：30 秒，从<b>起身</b>那一刻开始计算。 */
    public static final int COOLDOWN_TICKS = 30 * 20;
    /** 地上睡袋模型的缩放：模型本身长 1 格，放大后约 1.4 格，足够让躺下的玩家盖住。 */
    private static final float BAG_SCALE = 1.4F;
    /** 模型底部在方块空间 y = 6/16 处，抬高 6/16 让它贴地。 */
    private static final float BAG_LIFT = 6F / 16F;
    /** 玩家偏离躺下位置超过这个距离（平方）就被视为被传送走，不再拉回而是直接起身。 */
    private static final double TELEPORT_AWAY_DISTANCE_SQR = 9.0D;
    /** 躺卧时的位置容差：超过这个距离（平方）才拉回，避免每 tick 传送导致身体旋转（陀螺）。 */
    private static final double SNAP_DISTANCE_SQR = 0.0625D;
    /** 每隔多少 tick 重新广播一次姿态，让中途进入视野的客户端也能正确显示躺姿。 */
    private static final int REBROADCAST_INTERVAL = 20;

    private SleepingBagManager() {
    }

    /** 一次躺卧会话（仅服务端）。 */
    private record Session(ResourceKey<Level> dimension, Vec3 pos, float yRot, float xRot, int remainingTicks,
            @Nullable ItemDisplay bag, boolean hadNoGravity) {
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
        // 玩家和睡袋模型都放在这个锚点上，躺下后不会一半压在方块外面。
        BlockPos ground = player.getOnPos();
        Vec3 pos = new Vec3(ground.getX() + 0.5D, player.getY(), ground.getZ() + 0.5D);
        float yRot = player.getYRot();
        Session session = new Session(player.level().dimension(), pos, yRot, 0.0F, SLEEP_DURATION_TICKS,
                spawnBag(player.serverLevel(), pos, yRot), player.isNoGravity());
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
        UUID id = player.getUUID();
        Session session = SESSIONS.remove(id);
        if (session == null) {
            return;
        }
        discardBag(session.bag());
        player.setNoGravity(session.hadNoGravity());
        player.setPose(Pose.STANDING);
        player.refreshDimensions();
        broadcastPose(player.serverLevel(), id, false);
        applyWakeCooldown(player);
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
                // 下线 / 死亡：清掉地上的睡袋；玩家在线时还要通知客户端恢复站姿
                iterator.remove();
                discardBag(session.bag());
                if (player != null) {
                    broadcastPose(player.serverLevel(), entry.getKey(), false);
                }
                continue;
            }
            if (player.level().dimension() != session.dimension()) {
                end(iterator, player, session, null);
                continue;
            }
            if (player.hurtTime > 0 || player.getVehicle() != null) {
                end(iterator, player, session,
                        Component.translatable("message.sleeping_bag.hurt").withStyle(ChatFormatting.DARK_RED));
                continue;
            }
            if (player.isShiftKeyDown()) {
                end(iterator, player, session,
                        Component.translatable("message.sleeping_bag.wake").withStyle(ChatFormatting.AQUA));
                continue;
            }
            if (player.position().distanceToSqr(session.pos()) > TELEPORT_AWAY_DISTANCE_SQR) {
                end(iterator, player, session, null);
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
                end(iterator, player, session,
                        Component.translatable("message.sleeping_bag.finished").withStyle(ChatFormatting.AQUA));
                continue;
            }
            entry.setValue(new Session(session.dimension(), session.pos(), session.yRot(), session.xRot(), remaining,
                    session.bag(), session.hadNoGravity()));
            if (remaining % REBROADCAST_INTERVAL == 0) {
                broadcastPose(player.serverLevel(), entry.getKey(), true);
            }
        }
    }

    private static void end(Iterator<Map.Entry<UUID, Session>> iterator, ServerPlayer player, Session session,
            @Nullable Component message) {
        iterator.remove();
        discardBag(session.bag());
        player.setNoGravity(session.hadNoGravity());
        player.setPose(Pose.STANDING);
        player.refreshDimensions();
        broadcastPose(player.serverLevel(), player.getUUID(), false);
        applyWakeCooldown(player);
        if (message != null) {
            player.displayClientMessage(message, true);
        }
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

    /** 在玩家脚下生成一个平铺的睡袋模型（用睡袋物品的 3D 物品模型直接当作地上的模型渲染）。 */
    @Nullable
    private static ItemDisplay spawnBag(ServerLevel level, Vec3 pos, float yRot) {
        ItemDisplay display = EntityType.ITEM_DISPLAY.create(level);
        if (display == null) {
            return null;
        }
        display.setItemStack(new ItemStack(TMMItems.SLEEPING_BAG));
        // 模型枕头朝 +z（实体朝向 yaw=0 时的正南方），这里按玩家朝向绕 Y 轴旋转，让枕头对着玩家头部方向
        display.setItemTransform(ItemDisplayContext.NONE);
        display.setTransformation(new Transformation(
                new Vector3f(0.0F, BAG_LIFT, 0.0F),
                new Quaternionf().rotationY((float) Math.toRadians(-yRot)),
                new Vector3f(BAG_SCALE, BAG_SCALE, BAG_SCALE),
                new Quaternionf()));
        display.setPos(pos.x, pos.y, pos.z);
        display.setNoGravity(true);
        display.setInvulnerable(true);
        level.addFreshEntity(display);
        return display;
    }

    private static void discardBag(@Nullable ItemDisplay bag) {
        if (bag != null && bag.isAlive()) {
            bag.discard();
        }
    }

    private static void broadcastPose(ServerLevel level, UUID playerId, boolean lying) {
        SleepingBagPosePayload payload = new SleepingBagPosePayload(playerId, lying);
        for (ServerPlayer viewer : level.players()) {
            ServerPlayNetworking.send(viewer, payload);
        }
    }
}
