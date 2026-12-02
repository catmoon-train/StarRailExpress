package org.agmas.noellesroles.packet;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;

/**
 * 拼刀 AB 角力期间客户端上报按键：{@code 0} = A（左键），{@code 1} = B（右键）。
 */
public record RivalBladeClashInputC2SPacket(int input) implements CustomPacketPayload {
    public static final int INPUT_A = 0;
    public static final int INPUT_B = 1;

    public static final ResourceLocation PAYLOAD_ID = Noellesroles.id("rival_blade_clash_input");
    public static final Type<RivalBladeClashInputC2SPacket> ID = new Type<>(PAYLOAD_ID);
    public static final StreamCodec<RegistryFriendlyByteBuf, RivalBladeClashInputC2SPacket> CODEC = StreamCodec.ofMember(
            (packet, buf) -> buf.writeVarInt(packet.input()),
            buf -> new RivalBladeClashInputC2SPacket(buf.readVarInt()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
