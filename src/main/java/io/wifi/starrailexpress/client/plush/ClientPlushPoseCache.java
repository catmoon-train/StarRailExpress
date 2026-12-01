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

package io.wifi.starrailexpress.client.plush;

import io.wifi.starrailexpress.network.PlushPoseSyncS2CPayload;
import io.wifi.starrailexpress.network.UpdatePlushPoseC2SPayload;
import io.wifi.starrailexpress.plush.PlushPoseConfig;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 客户端 Fumo 姿势同步缓存（uuid → 姿势与佩戴位置配置）。
 */
@Environment(EnvType.CLIENT)
public final class ClientPlushPoseCache {
    private static final Map<UUID, PlushPoseConfig> POSES = new ConcurrentHashMap<>();
    private static volatile boolean anyBodyMounted = false;

    private ClientPlushPoseCache() {
    }

    public static void applySync(PlushPoseSyncS2CPayload payload) {
        if (payload == null) {
            return;
        }
        if (payload.fullSync()) {
            POSES.clear();
        }
        for (Map.Entry<UUID, PlushPoseConfig> entry : payload.entries().entrySet()) {
            apply(entry.getKey(), entry.getValue());
        }
        recomputeAnyBodyMounted();
    }

    /**
     * 进服时将本地保存的 Fumo 姿势同步给服务端，并在本地缓存立即生效。
     */
    public static void syncSavedPoseToServer() {
        PlushPoseConfig saved = ClientPlushPoseStorage.getActivePose();
        UUID localUuid = localPlayerUuid();
        if (localUuid != null) {
            apply(localUuid, saved);
            recomputeAnyBodyMounted();
        }
        if (ClientPlayNetworking.canSend(UpdatePlushPoseC2SPayload.ID)) {
            ClientPlayNetworking.send(new UpdatePlushPoseC2SPayload(saved));
        }
    }

    /**
     * 保存编辑后的姿势到本地文件、立即刷新本地缓存，并上报服务端广播给其他玩家。
     */
    public static void saveLocalPoseAndSync(PlushPoseConfig pose) {
        PlushPoseConfig sanitized = (pose == null ? PlushPoseConfig.DEFAULT : pose).sanitize();
        ClientPlushPoseStorage.saveActivePose(sanitized);
        UUID localUuid = localPlayerUuid();
        if (localUuid != null) {
            apply(localUuid, sanitized);
            recomputeAnyBodyMounted();
        }
        if (ClientPlayNetworking.canSend(UpdatePlushPoseC2SPayload.ID)) {
            ClientPlayNetworking.send(new UpdatePlushPoseC2SPayload(sanitized));
        }
    }

    public static PlushPoseConfig getPose(UUID uuid) {
        if (uuid == null) {
            return PlushPoseConfig.DEFAULT;
        }
        PlushPoseConfig synced = POSES.get(uuid);
        if (synced != null) {
            return synced;
        }
        UUID localUuid = localPlayerUuid();
        if (localUuid != null && localUuid.equals(uuid)) {
            return ClientPlushPoseStorage.getActivePose();
        }
        return PlushPoseConfig.DEFAULT;
    }

    public static boolean hasAnyBodyMounted() {
        if (anyBodyMounted) {
            return true;
        }
        return localPlayerUuid() != null && ClientPlushPoseStorage.getActivePose().slot().isBodyMounted();
    }

    public static void clear() {
        POSES.clear();
        anyBodyMounted = false;
    }

    private static void apply(UUID uuid, PlushPoseConfig pose) {
        if (uuid == null) {
            return;
        }
        PlushPoseConfig sanitized = (pose == null ? PlushPoseConfig.DEFAULT : pose).sanitize();
        if (sanitized.isDefault()) {
            POSES.remove(uuid);
        } else {
            POSES.put(uuid, sanitized);
        }
    }

    private static void recomputeAnyBodyMounted() {
        boolean found = false;
        for (PlushPoseConfig pose : POSES.values()) {
            if (pose.slot().isBodyMounted()) {
                found = true;
                break;
            }
        }
        anyBodyMounted = found;
    }

    private static UUID localPlayerUuid() {
        try {
            Minecraft client = Minecraft.getInstance();
            return client != null && client.player != null ? client.player.getUUID() : null;
        } catch (Throwable ignored) {
            return null;
        }
    }
}
