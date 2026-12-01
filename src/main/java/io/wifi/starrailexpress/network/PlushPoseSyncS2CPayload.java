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

import io.wifi.starrailexpress.plush.PlushPoseConfig;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Fumo 姿势与佩戴位置同步包（S2C）：按玩家 UUID 广播当前 Fumo 姿势配置。
 */
public record PlushPoseSyncS2CPayload(boolean fullSync, Map<UUID, PlushPoseConfig> entries)
        implements CustomPacketPayload {
    public static final Type<PlushPoseSyncS2CPayload> ID = new Type<>(
            ResourceLocation.fromNamespaceAndPath("starrailexpress", "plush_pose_sync"));
    public static final StreamCodec<FriendlyByteBuf, PlushPoseSyncS2CPayload> CODEC = StreamCodec
            .ofMember(PlushPoseSyncS2CPayload::encode, PlushPoseSyncS2CPayload::decode);

    public static PlushPoseSyncS2CPayload full(Map<UUID, PlushPoseConfig> entries) {
        return new PlushPoseSyncS2CPayload(true, entries);
    }

    public static PlushPoseSyncS2CPayload incremental(Map<UUID, PlushPoseConfig> entries) {
        return new PlushPoseSyncS2CPayload(false, entries);
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeBoolean(fullSync);
        buf.writeVarInt(entries.size());
        for (Map.Entry<UUID, PlushPoseConfig> entry : entries.entrySet()) {
            buf.writeUUID(entry.getKey());
            PlushPoseConfig pose = entry.getValue();
            (pose == null ? PlushPoseConfig.DEFAULT : pose).encode(buf);
        }
    }

    public static PlushPoseSyncS2CPayload decode(FriendlyByteBuf buf) {
        boolean full = buf.readBoolean();
        int size = buf.readVarInt();
        Map<UUID, PlushPoseConfig> entries = new HashMap<>(Math.min(size, 64));
        for (int i = 0; i < size; i++) {
            UUID uuid = buf.readUUID();
            entries.put(uuid, PlushPoseConfig.decode(buf));
        }
        return new PlushPoseSyncS2CPayload(full, entries);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
