package org.agmas.noellesroles.packet;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.agmas.noellesroles.Noellesroles;

/** 背包只发送决斗武器编号，替换的物品与槽位由服务端决定。 */
public record RivalWeaponSelectC2SPacket(int kind) implements CustomPacketPayload {
    public static final Type<RivalWeaponSelectC2SPacket> ID = new Type<>(Noellesroles.id("rival_weapon_select"));
    public static final StreamCodec<RegistryFriendlyByteBuf, RivalWeaponSelectC2SPacket> CODEC = StreamCodec.ofMember(
            (packet, buf) -> buf.writeVarInt(packet.kind()), buf -> new RivalWeaponSelectC2SPacket(buf.readVarInt()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
