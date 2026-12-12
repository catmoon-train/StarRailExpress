package org.agmas.noellesroles.game.roles.killer.scatterer;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.role_data.killer.ScattererRoleData;

/** 客户端输入帧，仅传输序号、按键轴量与视角，不提交坐标。 */
public record ScattererInput(int seq, float side, float forward, byte buttons, float yaw, float pitch) implements CustomPacketPayload {
    public static final Type<ScattererInput> TYPE = new Type<>(Noellesroles.id("scatterer_input"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ScattererInput> CODEC = StreamCodec.of(
            (buf, msg) -> {
                buf.writeVarInt(msg.seq);
                buf.writeFloat(msg.side);
                buf.writeFloat(msg.forward);
                buf.writeByte(msg.buttons);
                buf.writeFloat(msg.yaw);
                buf.writeFloat(msg.pitch);
            },
            buf -> new ScattererInput(buf.readVarInt(), buf.readFloat(), buf.readFloat(),
                    buf.readByte(), buf.readFloat(), buf.readFloat()));

    public Type<ScattererInput> type() { return TYPE; }

    public static void register() {
        PayloadTypeRegistry.playC2S().register(TYPE, CODEC);
        ServerPlayNetworking.registerGlobalReceiver(TYPE, (msg, ctx) -> ctx.server().execute(() -> {
            var data = ScattererRoleData.get(ctx.player());
            if (data != null) data.input(msg.seq, msg.side, msg.forward, msg.buttons, msg.yaw, msg.pitch);
        }));
    }
}
