package org.agmas.noellesroles.game.roles.killer.scatterer;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.role_data.killer.ScattererRoleData;

/** 四个轴量，不接受坐标或位移。 */
public record ScattererInput(float side, float forward, float yaw, float pitch) implements CustomPacketPayload {
    public static final Type<ScattererInput> TYPE = new Type<>(Noellesroles.id("scatterer_input"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ScattererInput> CODEC = StreamCodec.of(
            (buf, msg) -> { buf.writeFloat(msg.side); buf.writeFloat(msg.forward); buf.writeFloat(msg.yaw); buf.writeFloat(msg.pitch); },
            buf -> new ScattererInput(buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat()));
    public Type<ScattererInput> type() { return TYPE; }
    public static void register() {
        PayloadTypeRegistry.playC2S().register(TYPE, CODEC);
        ServerPlayNetworking.registerGlobalReceiver(TYPE, (msg, ctx) -> {
            var data = ScattererRoleData.get(ctx.player());
            if (data != null) data.input(msg.side, msg.forward, msg.yaw, msg.pitch);
        });
    }
}
