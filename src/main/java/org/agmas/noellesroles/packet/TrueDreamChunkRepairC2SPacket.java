package org.agmas.noellesroles.packet;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.content.effects.TrueDreamChunkLoader;

/** 只描述梦境中心周围 3×3 的缺块，不替代原有的中心上报。 */
public record TrueDreamChunkRepairC2SPacket(int chunkX, int chunkZ, int mask) implements CustomPacketPayload {
    public static final Type<TrueDreamChunkRepairC2SPacket> ID = new Type<>(Noellesroles.id("true_dream_chunk_repair"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TrueDreamChunkRepairC2SPacket> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, TrueDreamChunkRepairC2SPacket::chunkX,
            ByteBufCodecs.VAR_INT, TrueDreamChunkRepairC2SPacket::chunkZ,
            ByteBufCodecs.VAR_INT, TrueDreamChunkRepairC2SPacket::mask,
            TrueDreamChunkRepairC2SPacket::new);

    public static int bit(int dx, int dz) {
        return 1 << ((dz + 1) * 3 + dx + 1);
    }

    public static void register() {
        PayloadTypeRegistry.playC2S().register(ID, CODEC);
        ServerPlayNetworking.registerGlobalReceiver(ID, (packet, context) ->
                context.server().execute(() -> TrueDreamChunkLoader.repairMissing(context.player(), packet)));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
