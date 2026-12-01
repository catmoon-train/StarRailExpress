package io.wifi.starrailexpress.network;

import io.wifi.starrailexpress.SRE;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 玩家真正死亡转入旁观瞬间下发的死亡演出数据包：
 * 通知客户端播放心脏骤停 -> 黑屏 -> 聚焦自身尸体 -> 眨眼转旁观动画。
 */
public record DeathCinematicPayload(
        int corpseEntityId,
        double deathX,
        double deathY,
        double deathZ,
        boolean hasCorpse
) implements CustomPacketPayload {

    public static final Type<DeathCinematicPayload> ID = new Type<>(SRE.id("death_cinematic"));
    public static final StreamCodec<FriendlyByteBuf, DeathCinematicPayload> CODEC = StreamCodec.of(
            DeathCinematicPayload::write,
            DeathCinematicPayload::read
    );

    private static DeathCinematicPayload read(FriendlyByteBuf buf) {
        int corpseId = buf.readVarInt();
        double x = buf.readDouble();
        double y = buf.readDouble();
        double z = buf.readDouble();
        boolean hasCorpse = buf.readBoolean();
        return new DeathCinematicPayload(corpseId, x, y, z, hasCorpse);
    }

    private static void write(FriendlyByteBuf buf, DeathCinematicPayload payload) {
        buf.writeVarInt(payload.corpseEntityId());
        buf.writeDouble(payload.deathX());
        buf.writeDouble(payload.deathY());
        buf.writeDouble(payload.deathZ());
        buf.writeBoolean(payload.hasCorpse());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
