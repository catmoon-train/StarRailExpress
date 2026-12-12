package org.agmas.noellesroles.game.roles.killer.scatterer;

import io.wifi.starrailexpress.network.PacketTracker;
import io.wifi.starrailexpress.network.packet.CustomParticleS2CPayload;
import io.wifi.starrailexpress.util.ParticleFx;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;

import java.util.List;
import java.util.UUID;
import java.util.function.ToIntFunction;

/** 散相客视觉入口：服务端只发一个自定义形状包，形状由客户端生成。 */
public final class ScattererVisuals {
    public static final ResourceLocation FX = Noellesroles.id("scatterer_voxels");
    public static final ResourceLocation ECHO = Noellesroles.id("scatterer_echo");
    private static volatile ToIntFunction<Player> clientHitboxResolver = p -> -1;

    private ScattererVisuals() {
    }

    public static void setClientHitboxResolver(ToIntFunction<Player> resolver) {
        clientHitboxResolver = resolver != null ? resolver : p -> -1;
    }

    public static int resolveClientHitbox(Player player) {
        return clientHitboxResolver.applyAsInt(player);
    }

    /** 广播散相状态或场景演出；附身视效仅发给作为 owner 的目标。 */
    public static void send(ServerPlayer owner, int mode, Vec3 point, int ticks) {
        send(owner, mode, point, ticks, 0);
    }

    public static void send(ServerPlayer owner, int mode, Vec3 point, int ticks, int extra) {
        if (owner == null || point == null) return;
        float[] params = encode(owner.getId(), owner.getUUID(), owner.getYRot(), owner.getXRot(), mode, extra);
        if (mode == 0 || mode == 1 || mode == 4 || mode >= 5 && mode <= 15) {
            var payload = new CustomParticleS2CPayload(List.of(CustomParticleS2CPayload.Entry.at(
                    FX, point.x, point.y, point.z, ticks, params)));
            if (mode == 7 || mode == 8) {
                PacketTracker.sendToClient(owner, payload);
            } else {
                // 持续外观和清除不受距离裁切，玩家走进/走出视野后仍可正确显示与复原。
                for (ServerPlayer viewer : owner.serverLevel().players()) PacketTracker.sendToClient(viewer, payload);
            }
        } else {
            ParticleFx.sendCustom(owner.serverLevel(), FX, point, ticks, params);
        }
    }

    public static void sendToViewer(ServerPlayer viewer, ServerPlayer owner, int mode, Vec3 point, int ticks, int extra) {
        if (viewer == null || owner == null || point == null) return;
        float[] params = encode(owner.getId(), owner.getUUID(), owner.getYRot(), owner.getXRot(), mode, extra);
        PacketTracker.sendToClient(viewer, new CustomParticleS2CPayload(List.of(CustomParticleS2CPayload.Entry.at(
                FX, point.x, point.y, point.z, ticks, params))));
    }

    /** 发送已由服务端延迟的一拍重演；客户端只负责插值，不重复延迟。 */
    public static void sendEcho(ServerPlayer owner, ServerPlayer model, Vec3 point, float yaw, float pitch, int flags) {
        if (model != null) sendEcho(owner, model.getUUID(), point, yaw, pitch, flags);
    }

    /** 目标离线后仍用原身份选择黑影模型和皮肤。 */
    public static void sendEcho(ServerPlayer owner, UUID model, Vec3 point, float yaw, float pitch, int flags) {
        if (owner == null || model == null || point == null) return;
        ParticleFx.sendCustom(owner.serverLevel(), ECHO, point, 0,
                encode(owner.getId(), model, yaw, pitch, flags & 7, 0));
    }

    // 所有分片严格保持在 IEEE-754 float 24-bit 精确整数尾数范围内（<= 16,777,215）。
    public static float[] encode(int owner, UUID skin, float yaw, float pitch, int mode, int extra) {
        int y = Math.round(yaw * 512 / 360) & 511;
        int p = Math.round((Math.clamp(pitch, -90F, 90F) + 90) * 511 / 180);
        int packed = (mode & 15) | y << 4 | p << 13 | (extra & 3) << 22;
        long hi = skin.getMostSignificantBits(), lo = skin.getLeastSignificantBits();
        return new float[] {owner, packed,
                hi & 0x3FFFFF, hi >>> 22 & 0x3FFFFF, hi >>> 44,
                lo & 0x3FFFFF, lo >>> 22 & 0x3FFFFF, lo >>> 44};
    }

    public static UUID skinId(float[] packet) {
        return new UUID((long) packet[2] | (long) packet[3] << 22 | (long) packet[4] << 44,
                (long) packet[5] | (long) packet[6] << 22 | (long) packet[7] << 44);
    }

    public static float yaw(int packed) { return (packed >>> 4 & 511) * 360F / 512; }
    public static float pitch(int packed) { return (packed >>> 13 & 511) * 180F / 511 - 90F; }
    public static int extra(int packed) { return packed >>> 22 & 3; }
}
