package org.agmas.noellesroles.game.roles.neutral.cockroach;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.agmas.noellesroles.Noellesroles;

/** 只上传方向，由服务端限制移动速度和位置。 */
public record CockroachInput(byte side, byte vertical) implements CustomPacketPayload {
    public static final Type<CockroachInput> TYPE = new Type<>(Noellesroles.id("cockroach_input"));
    private static final StreamCodec<RegistryFriendlyByteBuf, CockroachInput> CODEC = StreamCodec.of(
            (buf, msg) -> buf.writeByte(msg.side).writeByte(msg.vertical),
            buf -> new CockroachInput(buf.readByte(), buf.readByte()));

    @Override public Type<CockroachInput> type() { return TYPE; }

    static void register() {
        PayloadTypeRegistry.playC2S().register(TYPE, CODEC);
        ServerPlayNetworking.registerGlobalReceiver(TYPE, (input, context) -> {
            var data = CockroachRole.data(context.player());
            if (data != null && data.crawling()) data.pounce.input(input);
        });
    }
}
