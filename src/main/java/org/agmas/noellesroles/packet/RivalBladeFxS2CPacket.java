package org.agmas.noellesroles.packet;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;

import java.util.UUID;

/**
 * 「对立双刀」对决专属演出与战斗反馈事件包。
 *
 * <p>与刀光粒子包 {@link RivalBladeCombatFxS2CPacket} 分开，因为这里承载的是「屏幕层面」的一次性事件：
 * 命中 / 受击 / 振刀 / 破盾的画面反馈、胜负定格演出、以及死者死亡粒子与胜者烟花胜利演出。
 * 服务端只发一个包，具体的屏幕震动、红字、黑屏与粒子由客户端按 {@code eventType} 自己生成，
 * 既避免每个观众各收一堆粒子包，也能让反馈与本地摄像机严格同步。</p>
 */
public record RivalBladeFxS2CPacket(
        int eventType,
        UUID actorId,
        double ox,
        double oy,
        double oz,
        double dx,
        double dy,
        double dz,
        float strength,
        int arg
) implements CustomPacketPayload {

    /** 攻击命中：{@code actorId} 为攻击者，{@code strength} 为反馈强度 0~1。 */
    public static final int EVENT_HIT = 0;
    /** 受到攻击：{@code actorId} 为攻击者，受击者由客户端自行判断是否为本地玩家。 */
    public static final int EVENT_HURT = 1;
    /** 振刀（格挡 / 拼刀 / 拼刀结算）：屏幕震动 + 火花定格。 */
    public static final int EVENT_PARRY = 2;
    /** 护盾破碎：更强的受击反馈。 */
    public static final int EVENT_SHIELD_BREAK = 3;
    /** 决胜演出（所有观众）：胜负双方与胜者颜色。 */
    public static final int EVENT_VICTORY = 4;
    /** 胜者身边的礼花与音效（所有观众均可见的全局声光）。 */
    public static final int EVENT_WINNER_FIREWORK = 5;
    /** 开场演出同步信号：{@code strength} 为「战斗开始」红字出现时刻的 tick。 */
    public static final int EVENT_INTRO_CUE = 6;

    public static final ResourceLocation PAYLOAD_ID = Noellesroles.id("rival_blade_fx");
    public static final Type<RivalBladeFxS2CPacket> ID = new Type<>(PAYLOAD_ID);
    public static final StreamCodec<RegistryFriendlyByteBuf, RivalBladeFxS2CPacket> CODEC = StreamCodec.ofMember(
            (packet, buf) -> {
                buf.writeVarInt(packet.eventType());
                buf.writeUUID(packet.actorId());
                buf.writeDouble(packet.ox());
                buf.writeDouble(packet.oy());
                buf.writeDouble(packet.oz());
                buf.writeDouble(packet.dx());
                buf.writeDouble(packet.dy());
                buf.writeDouble(packet.dz());
                buf.writeFloat(packet.strength());
                buf.writeInt(packet.arg());
            },
            buf -> new RivalBladeFxS2CPacket(
                    buf.readVarInt(),
                    buf.readUUID(),
                    buf.readDouble(),
                    buf.readDouble(),
                    buf.readDouble(),
                    buf.readDouble(),
                    buf.readDouble(),
                    buf.readDouble(),
                    buf.readFloat(),
                    buf.readInt()));

    /** 构建一个只带「人 + 位置」的事件，方向与夹带参数留空。 */
    public static RivalBladeFxS2CPacket at(int eventType, UUID actorId,
            double x, double y, double z, float strength) {
        return new RivalBladeFxS2CPacket(eventType, actorId, x, y, z, 0.0D, 0.0D, 0.0D, strength, 0);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
