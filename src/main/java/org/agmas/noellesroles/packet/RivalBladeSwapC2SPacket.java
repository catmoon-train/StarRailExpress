package org.agmas.noellesroles.packet;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;

/**
 * 客户端切换手上物品时上报「新一轮自动装备完成后的主手物品」：
 * <ul>
 * <li>{@code 0} = 普通切换（滚轮 / 数字键 / 拾取补充 / 任何非右键自动装备的切换）；</li>
 * <li>{@code 1} = 右键触发的自动装备（空手点右键会换回上一把用过的物品）。</li>
 * </ul>
 * 服务端据此判断对立双刃是否把左轮手枪换到了主手，并决定要不要施加切枪冷却。
 * 只上报 {@code 0/1} 这两个小整数，不携带物品或玩家数据。
 */
public record RivalBladeSwapC2SPacket(int kind) implements CustomPacketPayload {
    /** 滚轮 / 数字键 / 拾取等普通切换。 */
    public static final int KIND_NORMAL = 0;
    /** 右键自动装备（空手右键会换回上一把用过的物品）。 */
    public static final int KIND_RIGHT_CLICK_EQUIP = 1;

    public static final ResourceLocation PAYLOAD_ID = Noellesroles.id("rival_blade_swap");
    public static final Type<RivalBladeSwapC2SPacket> ID = new Type<>(PAYLOAD_ID);
    public static final StreamCodec<RegistryFriendlyByteBuf, RivalBladeSwapC2SPacket> CODEC = StreamCodec.ofMember(
            (packet, buf) -> buf.writeVarInt(packet.kind()),
            buf -> new RivalBladeSwapC2SPacket(buf.readVarInt()));

    public static RivalBladeSwapC2SPacket normal() {
        return new RivalBladeSwapC2SPacket(KIND_NORMAL);
    }

    public static RivalBladeSwapC2SPacket rightClickEquip() {
        return new RivalBladeSwapC2SPacket(KIND_RIGHT_CLICK_EQUIP);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
