package org.agmas.noellesroles.packet;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;

/** 微型调查兵客户端立体机动控制状态包（脱索 / 按住空格加压 / 空中微喷）。 */
public record OdmScoutInputC2SPacket(boolean detach, boolean boostHold, boolean airHop) implements CustomPacketPayload {
    public static final ResourceLocation PAYLOAD_ID = ResourceLocation.fromNamespaceAndPath(
            Noellesroles.MOD_ID, "odm_scout_input");
    public static final Type<OdmScoutInputC2SPacket> ID = new Type<>(PAYLOAD_ID);
    public static final StreamCodec<RegistryFriendlyByteBuf, OdmScoutInputC2SPacket> CODEC = StreamCodec.ofMember(
            (packet, buf) -> {
                buf.writeBoolean(packet.detach());
                buf.writeBoolean(packet.boostHold());
                buf.writeBoolean(packet.airHop());
            },
            buf -> new OdmScoutInputC2SPacket(buf.readBoolean(), buf.readBoolean(), buf.readBoolean()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
