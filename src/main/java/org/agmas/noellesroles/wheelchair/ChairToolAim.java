package org.agmas.noellesroles.wheelchair;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.Noellesroles;

/** 抓钩与电击枪共用的瞄准 HUD 状态包，服务端只在状态变化时发送。 */
public final class ChairToolAim {
    private ChairToolAim() {}

    public static final byte GRAPPLE = 0;
    public static final byte SHOCK_GUN = 1;

    /**
     * @param part        模块实体 id，负数表示结束瞄准
     * @param tool        {@link #GRAPPLE} 或 {@link #SHOCK_GUN}
     * @param cooldownEnd 冷却 / 充能结束的游戏刻，客户端据此显示剩余秒数
     * @param attached    抓钩是否已固定
     * @param charge      电击枪自身存储电量
     */
    public record State(int part, byte tool, long cooldownEnd, boolean attached, int charge) implements CustomPacketPayload {
        public static final Type<State> ID = new Type<>(Noellesroles.id("chair_tool_aim"));
        static final StreamCodec<RegistryFriendlyByteBuf, State> CODEC = StreamCodec.of(
            (buf, msg) -> {
                buf.writeVarInt(msg.part);
                buf.writeByte(msg.tool);
                buf.writeLong(msg.cooldownEnd);
                buf.writeBoolean(msg.attached);
                buf.writeVarInt(msg.charge);
            },
            buf -> new State(buf.readVarInt(), buf.readByte(), buf.readLong(), buf.readBoolean(), buf.readVarInt()));
        public Type<State> type() { return ID; }
    }

    public static final State CLOSED = new State(-1, (byte) -1, -1L, false, 0);

    public static void register() {
        PayloadTypeRegistry.playS2C().register(State.ID, State.CODEC);
    }

    public static void send(ServerPlayer player, State state) {
        ServerPlayNetworking.send(player, state);
    }
}
