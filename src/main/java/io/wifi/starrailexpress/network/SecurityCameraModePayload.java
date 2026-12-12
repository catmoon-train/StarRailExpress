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

import io.wifi.starrailexpress.client.SecurityCameraClientState;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public record SecurityCameraModePayload(
        boolean enable,
        BlockPos cameraPos,
        BlockPos monitorPos,
        float yaw,
        int cameraId,
        boolean arenaViewer,
        int portableEntityId,
        double exactX,
        double exactY,
        double exactZ,
        float pitch,
        boolean hasMonitorFeed) implements CustomPacketPayload {
    public SecurityCameraModePayload(boolean enable, BlockPos cameraPos, BlockPos monitorPos, float yaw, int cameraId) {
        this(enable, cameraPos, monitorPos, yaw, cameraId, false, -1, 0.0D, 0.0D, 0.0D, 0.0F, true);
    }

    public SecurityCameraModePayload(boolean enable, BlockPos cameraPos, BlockPos monitorPos, float yaw,
            int cameraId, boolean arenaViewer) {
        this(enable, cameraPos, monitorPos, yaw, cameraId, arenaViewer, -1, 0.0D, 0.0D, 0.0D, 0.0F, !arenaViewer);
    }

    public static SecurityCameraModePayload portable(int entityId, BlockPos blockPos,
            @Nullable BlockPos monitorPos, Vec3 eyePos, float yaw, float pitch, int cameraId) {
        return new SecurityCameraModePayload(
                true,
                blockPos,
                monitorPos != null ? monitorPos : BlockPos.ZERO,
                yaw,
                cameraId,
                false,
                entityId,
                eyePos.x,
                eyePos.y,
                eyePos.z,
                pitch,
                monitorPos != null);
    }

    public static final Type<SecurityCameraModePayload> ID = new Type<>(ResourceLocation.fromNamespaceAndPath("starrailexpress", "security_camera_mode"));
    public static final StreamCodec<FriendlyByteBuf, SecurityCameraModePayload> CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeBoolean(payload.enable());
                BlockPos.STREAM_CODEC.encode(buf, payload.cameraPos());
                BlockPos.STREAM_CODEC.encode(buf, payload.monitorPos());
                buf.writeFloat(payload.yaw());
                buf.writeVarInt(payload.cameraId());
                buf.writeBoolean(payload.arenaViewer());
                buf.writeVarInt(payload.portableEntityId());
                buf.writeDouble(payload.exactX());
                buf.writeDouble(payload.exactY());
                buf.writeDouble(payload.exactZ());
                buf.writeFloat(payload.pitch());
                buf.writeBoolean(payload.hasMonitorFeed());
            },
            buf -> new SecurityCameraModePayload(
                    buf.readBoolean(),
                    BlockPos.STREAM_CODEC.decode(buf),
                    BlockPos.STREAM_CODEC.decode(buf),
                    buf.readFloat(),
                    buf.readVarInt(),
                    buf.readBoolean(),
                    buf.readVarInt(),
                    buf.readDouble(),
                    buf.readDouble(),
                    buf.readDouble(),
                    buf.readFloat(),
                    buf.readBoolean()));

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return ID;
    }

    public static class ClientReceiver implements ClientPlayNetworking.PlayPayloadHandler<SecurityCameraModePayload>  {



        @Override
        public void receive(SecurityCameraModePayload payload, ClientPlayNetworking.Context context) {
            context.client().execute(() -> {
                if (payload.enable()) {
                    // 进入监控模式
                    SecurityCameraClientState.setCurrentCameraPos(payload.cameraPos());
                    // 监控台自身位置：小窗相机的基准点，已由服务端算过相对偏移；无监控台时不启用小窗
                    SecurityCameraClientState.setCurrentMonitorPos(payload.hasMonitorFeed() ? payload.monitorPos() : null);
                    SecurityCameraClientState.setPortableCamera(
                            payload.portableEntityId(),
                            payload.portableEntityId() >= 0
                                    ? new Vec3(payload.exactX(), payload.exactY(), payload.exactZ())
                                    : null,
                            payload.pitch());
                    SecurityCameraClientState.setHasMonitorFeed(payload.hasMonitorFeed());
                    SecurityCameraClientState.setSecurityMode(true);
                    // 设置初始视角角度
                    SecurityCameraClientState.setCurrentYaw(payload.yaw());
                    SecurityCameraClientState.setArenaViewer(payload.arenaViewer());
                    // 换摄像头时动态模块偏移归零，避免带着上一台摄像头的视角
                    SecurityCameraClientState.resetViewOffset();
                    SecurityCameraClientState.lastCameraId = payload.cameraId();
                    if (!payload.arenaViewer()) {
                        context.client().options.setCameraType(CameraType.THIRD_PERSON_BACK);
                    }
                } else if (payload.arenaViewer()) {
                    if (SecurityCameraClientState.isArenaViewer()) SecurityCameraClientState.clearView();
                } else if (!SecurityCameraClientState.isArenaViewer()) {
                    SecurityCameraClientState.clearView();
                    context.client().options.setCameraType(CameraType.FIRST_PERSON);
                }
            });
        }
    }
    
    public static class ServerReceiver {
        // 服务端接收来自客户端的包（如果需要的话）
    }
}