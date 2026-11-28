package org.agmas.noellesroles.packet;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;

/**
 * 新版 Him（白瞳神明 / 虚空雷霆）专用客户端演出同步包。
 * 单个轻量包承载所有 3D 几何特效、虚影分身、领域光幕、处决雷柱与威压同步。
 */
public record HimFxS2CPacket(
        byte kind,
        double x1,
        double y1,
        double z1,
        double x2,
        double y2,
        double z2,
        float param1,
        float param2,
        int durationTicks,
        int entityId) implements CustomPacketPayload {

    public static final byte VOID_BLINK = 1;
    public static final byte SPEAR_VOLLEY = 2;
    public static final byte METEOR_STRIKE = 3;
    public static final byte VOID_DOMAIN = 4;
    public static final byte JUDGMENT_BOLT = 5;
    public static final byte EXECUTION_ASCENSION = 6;
    public static final byte MARK_STATE = 7;
    public static final byte CLEAR_ALL = 8;

    public static final Type<HimFxS2CPacket> ID = new Type<>(
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "him_fx"));

    public static final StreamCodec<RegistryFriendlyByteBuf, HimFxS2CPacket> CODEC = StreamCodec
            .ofMember(HimFxS2CPacket::write, HimFxS2CPacket::read);

    public void write(FriendlyByteBuf buf) {
        buf.writeByte(this.kind);
        buf.writeDouble(this.x1);
        buf.writeDouble(this.y1);
        buf.writeDouble(this.z1);
        buf.writeDouble(this.x2);
        buf.writeDouble(this.y2);
        buf.writeDouble(this.z2);
        buf.writeFloat(this.param1);
        buf.writeFloat(this.param2);
        buf.writeVarInt(this.durationTicks);
        buf.writeVarInt(this.entityId);
    }

    private static HimFxS2CPacket read(FriendlyByteBuf buf) {
        return new HimFxS2CPacket(
                buf.readByte(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readFloat(),
                buf.readFloat(),
                buf.readVarInt(),
                buf.readVarInt());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
