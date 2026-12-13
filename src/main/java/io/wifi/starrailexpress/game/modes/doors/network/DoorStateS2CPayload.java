package io.wifi.starrailexpress.game.modes.doors.network;

import io.wifi.starrailexpress.SRE;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Door 模式客户端状态同步包。
 */
public record DoorStateS2CPayload(
        boolean active,
        int currentHighestDoor,
        int playerDoor,
        int totalKillerCores,
        int maxKillerCores,
        boolean killerManifestedNearby,
        int alertType,
        int alertTicks,
        boolean hidingInCloset,
        float health,
        float maxHealth,
        boolean isKiller,
        int voidLagThreshold) implements CustomPacketPayload {

    public static final int ALERT_NONE = 0;
    public static final int ALERT_VOID = 1;
    public static final int ALERT_HALT_TURN = 2;
    public static final int ALERT_SCREECH_PSST = 3;
    public static final int ALERT_MANIFEST_FLICKER = 4;
    public static final int ALERT_CRUCIFIX_BANISH = 5;
    public static final int ALERT_CLOSET_AMBUSH = 6;

    public static final Type<DoorStateS2CPayload> ID = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SRE.MOD_ID, "door_mode_state"));

    public static final StreamCodec<FriendlyByteBuf, DoorStateS2CPayload> CODEC = StreamCodec.ofMember(
            (packet, buf) -> {
                buf.writeBoolean(packet.active());
                buf.writeVarInt(packet.currentHighestDoor());
                buf.writeVarInt(packet.playerDoor());
                buf.writeVarInt(packet.totalKillerCores());
                buf.writeVarInt(packet.maxKillerCores());
                buf.writeBoolean(packet.killerManifestedNearby());
                buf.writeVarInt(packet.alertType());
                buf.writeVarInt(packet.alertTicks());
                buf.writeBoolean(packet.hidingInCloset());
                buf.writeFloat(packet.health());
                buf.writeFloat(packet.maxHealth());
                buf.writeBoolean(packet.isKiller());
                buf.writeVarInt(packet.voidLagThreshold());
            },
            buf -> new DoorStateS2CPayload(
                    buf.readBoolean(),
                    buf.readVarInt(),
                    buf.readVarInt(),
                    buf.readVarInt(),
                    buf.readVarInt(),
                    buf.readBoolean(),
                    buf.readVarInt(),
                    buf.readVarInt(),
                    buf.readBoolean(),
                    buf.readFloat(),
                    buf.readFloat(),
                    buf.readBoolean(),
                    buf.readVarInt()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
