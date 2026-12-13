package org.agmas.noellesroles.packet;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.agmas.noellesroles.Noellesroles;

public record TrueDreamActionC2SPacket(
        byte action,
        int chunkX,
        int chunkZ
) implements CustomPacketPayload {
    public static final byte ACTION_REPORT_CHUNK = 0;
    public static final byte ACTION_STIMULUS_MILD = 1;
    public static final byte ACTION_STIMULUS_SEVERE = 2;
    public static final byte ACTION_FLAW_FOUND = 3;
    // 光团阶段复用两个整数：量化后的水平移动方向与本轮令牌。
    public static final byte ACTION_ORB_MOVE = 4;

    public static final Type<TrueDreamActionC2SPacket> ID = new Type<>(
            Noellesroles.id("true_dream_action"));

    public static final StreamCodec<RegistryFriendlyByteBuf, TrueDreamActionC2SPacket> CODEC =
            StreamCodec.ofMember(TrueDreamActionC2SPacket::write, TrueDreamActionC2SPacket::read);

    private void write(FriendlyByteBuf buf) {
        buf.writeByte(action);
        buf.writeVarInt(chunkX);
        buf.writeVarInt(chunkZ);
    }

    private static TrueDreamActionC2SPacket read(FriendlyByteBuf buf) {
        return new TrueDreamActionC2SPacket(
                buf.readByte(),
                buf.readVarInt(),
                buf.readVarInt()
        );
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
