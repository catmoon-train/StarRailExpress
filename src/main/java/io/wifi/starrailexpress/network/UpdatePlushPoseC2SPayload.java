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
import io.wifi.starrailexpress.plush.PlushPoseManager;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * 客户端同步本地保存的 Fumo 佩戴位置与姿势配置给服务端（C2S）。
 */
public record UpdatePlushPoseC2SPayload(PlushPoseConfig pose) implements CustomPacketPayload {
    public static final Type<UpdatePlushPoseC2SPayload> ID = new Type<>(
            ResourceLocation.fromNamespaceAndPath("starrailexpress", "update_plush_pose"));
    public static final StreamCodec<FriendlyByteBuf, UpdatePlushPoseC2SPayload> CODEC = StreamCodec
            .ofMember(UpdatePlushPoseC2SPayload::encode, UpdatePlushPoseC2SPayload::decode);

    public void encode(FriendlyByteBuf buf) {
        (pose == null ? PlushPoseConfig.DEFAULT : pose).encode(buf);
    }

    public static UpdatePlushPoseC2SPayload decode(FriendlyByteBuf buf) {
        return new UpdatePlushPoseC2SPayload(PlushPoseConfig.decode(buf));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }

    public static void registerReceiver() {
        ServerPlayNetworking.registerGlobalReceiver(ID, (payload, context) ->
                context.server().execute(() ->
                        PlushPoseManager.updatePlayerPose(context.player(), payload.pose())));
    }
}
