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

package io.wifi.starrailexpress.network;

import io.wifi.starrailexpress.util.SREItemUtils;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.packet.CameraHelmetLookS2CPacket;
import org.agmas.noellesroles.packet.CameraHelmetWatchedS2CPacket;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 记者终端的服务端状态：谁在看谁、摄像头盔佩戴者的第一人称视角怎么转发。
 *
 * <p>
 * 这条链路的开销被刻意压到最低：
 * <ul>
 *   <li>没人观察时佩戴者一个包都不发（服务端用「被观察通知」告知佩戴者）；</li>
 *   <li>视角包只在角度真的变了才发，且一 tick 最多一次（客户端节流）；</li>
 *   <li>服务端只把视角转发给「确实在看这个人」的观察者，不做广播。</li>
 * </ul>
 *
 * <p>
 * 观察关系是低频数据（打开 / 切换 / 关闭终端时才变），用普通 Map 存着即可，断线时清理。
 */
public final class ReporterTerminalServerState {

    /** 观察者 -> 当前观察的佩戴者。 */
    private static final Map<UUID, UUID> VIEWER_TARGET = new HashMap<>();
    /** 佩戴者 -> 正在观察他的观察者集合。 */
    private static final Map<UUID, Set<UUID>> TARGET_VIEWERS = new HashMap<>();
    /** 佩戴者 -> 最近一次上报的第一人称视角（yaw / pitch）。 */
    private static final Map<UUID, float[]> LOOKS = new HashMap<>();
    /** 已经收到过「有人在看你」通知的佩戴者，避免重复发包。 */
    private static final Set<UUID> NOTIFIED_WATCHED = new HashSet<>();

    private ReporterTerminalServerState() {
    }

    /** 注册断线清理（由模组初始化调用一次）。 */
    public static void register() {
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> onPlayerDisconnect(handler.player));
    }

    /**
     * 记者终端的观察请求：开始看某人 / 停止看。
     *
     * <p>
     * 服务端会校验：观察者得带着记者终端，被观察者得真的戴着摄像头盔，
     * 否则一律当作无效请求（客户端会退回用实体自带的头部朝向兜底）。
     */
    public static void onWatchRequest(ServerPlayer viewer, boolean watching, UUID targetId) {
        if (viewer == null) {
            return;
        }
        if (!watching || targetId == null) {
            stopWatching(viewer);
            return;
        }
        if (!SREItemUtils.hasItem(viewer, ModItems.REPORTER_TERMINAL)) {
            stopWatching(viewer);
            return;
        }
        ServerPlayer target = resolveOnline(viewer, targetId);
        if (target == null || !wearsCameraHelmet(target)) {
            stopWatching(viewer);
            return;
        }
        UUID previous = VIEWER_TARGET.get(viewer.getUUID());
        if (targetId.equals(previous)) {
            // 已经在看同一个人，无需重建关系
            return;
        }
        stopWatching(viewer);
        VIEWER_TARGET.put(viewer.getUUID(), targetId);
        TARGET_VIEWERS.computeIfAbsent(targetId, key -> new HashSet<>()).add(viewer.getUUID());
        notifyWatched(target, true);
        // 把已知的最新视角立刻给观察者，省掉等待下一个上报的空窗
        float[] look = LOOKS.get(targetId);
        if (look != null) {
            ServerPlayNetworking.send(viewer, new CameraHelmetLookS2CPacket(targetId, look[0], look[1]));
        }
    }

    /**
     * 摄像头盔佩戴者上报自己的第一人称视角。
     *
     * <p>
     * 没人观察这个佩戴者时直接丢弃（不缓存、不转发），
     * 这样即使有客户端乱发包也造不成负担。
     */
    public static void onLookReport(ServerPlayer wearer, float yaw, float pitch) {
        if (wearer == null) {
            return;
        }
        Set<UUID> viewers = TARGET_VIEWERS.get(wearer.getUUID());
        if (viewers == null || viewers.isEmpty()) {
            return;
        }
        if (!wearsCameraHelmet(wearer)) {
            // 已经摘下头盔：不再转发，但保留观察关系，
            // 这样重新戴上后不用记者重新打开终端就能恢复画面。
            return;
        }
        float wrappedYaw = Mth.wrapDegrees(yaw);
        float clampedPitch = Mth.clamp(pitch, -90.0F, 90.0F);
        LOOKS.put(wearer.getUUID(), new float[]{wrappedYaw, clampedPitch});
        for (UUID viewerId : viewers) {
            ServerPlayer viewer = resolveOnline(wearer, viewerId);
            if (viewer == null) {
                continue;
            }
            ServerPlayNetworking.send(viewer,
                    new CameraHelmetLookS2CPacket(wearer.getUUID(), wrappedYaw, clampedPitch));
        }
    }

    /** 玩家退出游戏：清掉他的观察关系与被观察关系。 */
    public static void onPlayerDisconnect(ServerPlayer player) {
        if (player == null) {
            return;
        }
        stopWatching(player);
        UUID id = player.getUUID();
        TARGET_VIEWERS.remove(id);
        LOOKS.remove(id);
        NOTIFIED_WATCHED.remove(id);
    }

    /** 观察者停止观察（关闭终端 / 切换目标 / 断开）。 */
    private static void stopWatching(ServerPlayer viewer) {
        UUID previous = VIEWER_TARGET.remove(viewer.getUUID());
        if (previous == null) {
            return;
        }
        Set<UUID> viewers = TARGET_VIEWERS.get(previous);
        if (viewers == null) {
            return;
        }
        viewers.remove(viewer.getUUID());
        if (!viewers.isEmpty()) {
            return;
        }
        TARGET_VIEWERS.remove(previous);
        LOOKS.remove(previous);
        ServerPlayer wearer = resolveOnline(viewer, previous);
        if (wearer != null) {
            notifyWatched(wearer, false);
        }
    }

    /** 通知佩戴者「有没有人在看你」，只在状态翻转时发一次。 */
    private static void notifyWatched(ServerPlayer wearer, boolean watched) {
        boolean changed = watched ? NOTIFIED_WATCHED.add(wearer.getUUID()) : NOTIFIED_WATCHED.remove(wearer.getUUID());
        if (!changed) {
            return;
        }
        ServerPlayNetworking.send(wearer, new CameraHelmetWatchedS2CPacket(watched));
    }

    /** 目标玩家是否真的戴着摄像头盔（服务端权威判定，防止客户端伪造）。 */
    private static boolean wearsCameraHelmet(ServerPlayer player) {
        return player.getItemBySlot(EquipmentSlot.HEAD).is(ModItems.CAMERA_HELMET);
    }

    /** 按 UUID 找在线玩家。 */
    private static ServerPlayer resolveOnline(ServerPlayer reference, UUID id) {
        if (id == null || reference == null) {
            return null;
        }
        for (ServerPlayer player : reference.server.getPlayerList().getPlayers()) {
            if (player.getUUID().equals(id)) {
                return player;
            }
        }
        return null;
    }
}
