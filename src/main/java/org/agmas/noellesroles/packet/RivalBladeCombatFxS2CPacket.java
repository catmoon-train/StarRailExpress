package org.agmas.noellesroles.packet;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;

import java.util.UUID;

/**
 * 广播「对立双刀」华丽刀光粒子、受击火花、闪避残影与镜头微震反馈。
 */
public record RivalBladeCombatFxS2CPacket(
        UUID actorId,
        int fxType,
        int colorRgb,
        double ox,
        double oy,
        double oz,
        double dx,
        double dy,
        double dz,
        float shakeIntensity
) implements CustomPacketPayload {
    public static final int FX_SWEEP = 0;
    public static final int FX_UP_SLASH = 1;
    public static final int FX_THRUST = 2;
    public static final int FX_CLEAVE = 3;
    public static final int FX_HEAVY = 4;
    public static final int FX_DODGE = 5;
    public static final int FX_PARRY = 6;
    public static final int FX_CLASH_SPARK = 7;
    public static final int FX_CLASH_FINISH = 8;

    public static final ResourceLocation PAYLOAD_ID = Noellesroles.id("rival_blade_combat_fx");
    public static final Type<RivalBladeCombatFxS2CPacket> ID = new Type<>(PAYLOAD_ID);
    public static final StreamCodec<RegistryFriendlyByteBuf, RivalBladeCombatFxS2CPacket> CODEC = StreamCodec.ofMember(
            (packet, buf) -> {
                buf.writeUUID(packet.actorId());
                buf.writeVarInt(packet.fxType());
                buf.writeInt(packet.colorRgb());
                buf.writeDouble(packet.ox());
                buf.writeDouble(packet.oy());
                buf.writeDouble(packet.oz());
                buf.writeDouble(packet.dx());
                buf.writeDouble(packet.dy());
                buf.writeDouble(packet.dz());
                buf.writeFloat(packet.shakeIntensity());
            },
            buf -> new RivalBladeCombatFxS2CPacket(
                    buf.readUUID(),
                    buf.readVarInt(),
                    buf.readInt(),
                    buf.readDouble(),
                    buf.readDouble(),
                    buf.readDouble(),
                    buf.readDouble(),
                    buf.readDouble(),
                    buf.readDouble(),
                    buf.readFloat()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
