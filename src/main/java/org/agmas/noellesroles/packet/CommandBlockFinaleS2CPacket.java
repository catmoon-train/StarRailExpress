package org.agmas.noellesroles.packet;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;

/**
 * 命令方块模式结算演出的 S2C 同步包。
 *
 * <p>全场所有玩家（含存活、死亡旁观、创造）接收同一套空间锚点与时长，驱动完全一致的共享镜头、
 * 世界方块破碎/区块塌陷、后处理失真着色器与 HUD 演出。</p>
 *
 * @param kind          演出类型：{@link #KIND_STOP} 停止，{@link #KIND_DESTROYED} 命令方块破碎，{@link #KIND_VICTORY} 命令方块获胜
 * @param anchorX       天空命令方块核心 X
 * @param anchorY       天空命令方块核心 Y
 * @param anchorZ       天空命令方块核心 Z
 * @param groundX       场地地面中心 X
 * @param groundY       场地地面中心 Y
 * @param groundZ       场地地面中心 Z
 * @param arenaRadius   场地半径（用于相机轨道和世界破碎/区块塌陷范围）
 * @param durationTicks 演出总时长（tick）
 * @param holdsRound    是否为真实对局结算（true 时客户端同步按住 STOPPING 淡出，预览命令为 false）
 */
public record CommandBlockFinaleS2CPacket(
        int kind,
        double anchorX,
        double anchorY,
        double anchorZ,
        double groundX,
        double groundY,
        double groundZ,
        float arenaRadius,
        int durationTicks,
        boolean holdsRound) implements CustomPacketPayload {

    public static final int KIND_STOP = 0;
    public static final int KIND_DESTROYED = 1;
    public static final int KIND_VICTORY = 2;

    public static final Type<CommandBlockFinaleS2CPacket> ID = new Type<>(
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "command_block_finale"));

    public static final StreamCodec<RegistryFriendlyByteBuf, CommandBlockFinaleS2CPacket> CODEC = StreamCodec
            .ofMember(CommandBlockFinaleS2CPacket::write, CommandBlockFinaleS2CPacket::read);

    public static CommandBlockFinaleS2CPacket stop() {
        return new CommandBlockFinaleS2CPacket(KIND_STOP, 0.0D, 0.0D, 0.0D, 0.0D, 0.0D, 0.0D, 36.0F, 0, false);
    }

    private void write(FriendlyByteBuf buf) {
        buf.writeVarInt(kind);
        buf.writeDouble(anchorX);
        buf.writeDouble(anchorY);
        buf.writeDouble(anchorZ);
        buf.writeDouble(groundX);
        buf.writeDouble(groundY);
        buf.writeDouble(groundZ);
        buf.writeFloat(arenaRadius);
        buf.writeVarInt(durationTicks);
        buf.writeBoolean(holdsRound);
    }

    private static CommandBlockFinaleS2CPacket read(FriendlyByteBuf buf) {
        return new CommandBlockFinaleS2CPacket(
                buf.readVarInt(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readFloat(),
                buf.readVarInt(),
                buf.readBoolean());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
