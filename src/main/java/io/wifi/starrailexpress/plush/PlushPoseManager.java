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

package io.wifi.starrailexpress.plush;

import io.wifi.starrailexpress.network.PlushPoseSyncS2CPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Fumo 姿势与佩戴位置的服务端同步管理器。
 * <p>
 * 姿势配置持久化在客户端本地，客户端进服与编辑保存时上报给本管理器；
 * 服务端校验限幅后缓存并广播给全体在线玩家，使他人观看与变形伪装都能完整同步。
 */
public final class PlushPoseManager {
    private static final Map<UUID, PlushPoseConfig> POSES = new ConcurrentHashMap<>();

    private PlushPoseManager() {
    }

    public static void registerEvents() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> sendFullSnapshot(handler.getPlayer()));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            UUID uuid = handler.getPlayer().getUUID();
            PlushPoseConfig removed = POSES.remove(uuid);
            if (removed != null && !removed.isDefault()) {
                broadcast(server, Map.of(uuid, PlushPoseConfig.DEFAULT));
            }
        });
    }

    public static PlushPoseConfig getServerPose(UUID uuid) {
        if (uuid == null) {
            return PlushPoseConfig.DEFAULT;
        }
        return POSES.getOrDefault(uuid, PlushPoseConfig.DEFAULT);
    }

    public static void updatePlayerPose(ServerPlayer player, PlushPoseConfig raw) {
        if (player == null) {
            return;
        }
        PlushPoseConfig sanitized = (raw == null ? PlushPoseConfig.DEFAULT : raw).sanitize();
        UUID uuid = player.getUUID();
        PlushPoseConfig previous = POSES.getOrDefault(uuid, PlushPoseConfig.DEFAULT);
        if (sanitized.isDefault()) {
            POSES.remove(uuid);
        } else {
            POSES.put(uuid, sanitized);
        }
        MinecraftServer server = player.getServer();
        if (server == null) {
            return;
        }
        // 即便数值相同，客户端刚加入时也可能需要确认或由其他端同步，只在变化时广播即可；
        // 但如果客户端先收到 fullSync（尚未含自己）再上报，服务端此时 previous 为 DEFAULT，变化必然触发广播。
        if (!sanitized.equals(previous)) {
            broadcast(server, Map.of(uuid, sanitized));
        }
    }

    public static void clearAll() {
        POSES.clear();
    }

    private static void sendFullSnapshot(ServerPlayer recipient) {
        MinecraftServer server = recipient.getServer();
        if (server == null || !ServerPlayNetworking.canSend(recipient, PlushPoseSyncS2CPayload.ID)) {
            return;
        }
        Map<UUID, PlushPoseConfig> snapshot = null;
        for (ServerPlayer online : server.getPlayerList().getPlayers()) {
            PlushPoseConfig pose = POSES.get(online.getUUID());
            if (pose == null || pose.isDefault()) {
                continue;
            }
            if (snapshot == null) {
                snapshot = new HashMap<>();
            }
            snapshot.put(online.getUUID(), pose);
        }
        if (snapshot != null && !snapshot.isEmpty()) {
            ServerPlayNetworking.send(recipient, PlushPoseSyncS2CPayload.full(snapshot));
        }
    }

    private static void broadcast(MinecraftServer server, Map<UUID, PlushPoseConfig> changes) {
        if (changes == null || changes.isEmpty()) {
            return;
        }
        PlushPoseSyncS2CPayload payload = PlushPoseSyncS2CPayload.incremental(changes);
        for (ServerPlayer recipient : server.getPlayerList().getPlayers()) {
            if (ServerPlayNetworking.canSend(recipient, PlushPoseSyncS2CPayload.ID)) {
                ServerPlayNetworking.send(recipient, payload);
            }
        }
    }
}
