/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package pro.fazeclan.river.stupid_express.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import pro.fazeclan.river.stupid_express.StupidExpress;

import java.util.ArrayList;
import java.util.List;

/**
 * 服务端 -> 第二人格旁观客户端的快捷栏 9 格与当前选中槽位同步包。
 * 原版仅同步其他玩家的主手/副手，无法显示完整 9 格快捷栏。
 */
public record SplitPersonalityHotbarS2CPacket(
        int selectedSlot,
        List<ItemStack> items) implements CustomPacketPayload {

    public static final ResourceLocation PAYLOAD_ID = StupidExpress.id("split_personality_hotbar");
    public static final Type<SplitPersonalityHotbarS2CPacket> ID = new Type<>(PAYLOAD_ID);
    public static final StreamCodec<RegistryFriendlyByteBuf, SplitPersonalityHotbarS2CPacket> CODEC =
            StreamCodec.ofMember(SplitPersonalityHotbarS2CPacket::write, SplitPersonalityHotbarS2CPacket::read);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }

    public void write(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(selectedSlot);
        int count = Math.min(9, items.size());
        buf.writeVarInt(count);
        for (int i = 0; i < count; i++) {
            ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, items.get(i));
        }
    }

    public static SplitPersonalityHotbarS2CPacket read(RegistryFriendlyByteBuf buf) {
        int slot = buf.readVarInt();
        int count = Math.min(9, Math.max(0, buf.readVarInt()));
        List<ItemStack> list = new ArrayList<>(9);
        for (int i = 0; i < count; i++) {
            list.add(ItemStack.OPTIONAL_STREAM_CODEC.decode(buf));
        }
        while (list.size() < 9) {
            list.add(ItemStack.EMPTY);
        }
        return new SplitPersonalityHotbarS2CPacket(slot, list);
    }
}
