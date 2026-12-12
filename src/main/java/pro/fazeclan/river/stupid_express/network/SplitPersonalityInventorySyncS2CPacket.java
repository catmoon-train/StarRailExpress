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

import java.util.ArrayList;
import java.util.List;

/**
 * 服务端 -> 合体副人格客户端的完整身体背包（41格）与物品冷却同步包。
 */
public record SplitPersonalityInventorySyncS2CPacket(
        int selectedSlot,
        List<ItemStack> items,
        List<CooldownEntry> cooldowns) implements CustomPacketPayload {

    public static final int TOTAL_SLOTS = 41; // 36 主背包(0..8快捷栏 + 9..35背包) + 4 护甲 + 1 副手

    public record CooldownEntry(ResourceLocation itemId, int remainingTicks) {
    }

    public static final ResourceLocation PAYLOAD_ID =
            ResourceLocation.fromNamespaceAndPath("stupid_express", "split_personality_inv_sync");
    public static final Type<SplitPersonalityInventorySyncS2CPacket> ID = new Type<>(PAYLOAD_ID);
    public static final StreamCodec<RegistryFriendlyByteBuf, SplitPersonalityInventorySyncS2CPacket> CODEC =
            StreamCodec.ofMember(SplitPersonalityInventorySyncS2CPacket::write,
                    SplitPersonalityInventorySyncS2CPacket::read);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }

    public void write(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(selectedSlot);
        int itemCount = Math.min(TOTAL_SLOTS, items.size());
        buf.writeVarInt(itemCount);
        for (int i = 0; i < itemCount; i++) {
            ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, items.get(i));
        }
        int cdCount = cooldowns.size();
        buf.writeVarInt(cdCount);
        for (int i = 0; i < cdCount; i++) {
            CooldownEntry entry = cooldowns.get(i);
            buf.writeResourceLocation(entry.itemId());
            buf.writeVarInt(entry.remainingTicks());
        }
    }

    public static SplitPersonalityInventorySyncS2CPacket read(RegistryFriendlyByteBuf buf) {
        int slot = buf.readVarInt();
        int itemCount = Math.min(TOTAL_SLOTS, Math.max(0, buf.readVarInt()));
        List<ItemStack> itemList = new ArrayList<>(TOTAL_SLOTS);
        for (int i = 0; i < itemCount; i++) {
            itemList.add(ItemStack.OPTIONAL_STREAM_CODEC.decode(buf));
        }
        while (itemList.size() < TOTAL_SLOTS) {
            itemList.add(ItemStack.EMPTY);
        }
        int cdCount = Math.min(256, Math.max(0, buf.readVarInt()));
        List<CooldownEntry> cdList = new ArrayList<>(cdCount);
        for (int i = 0; i < cdCount; i++) {
            ResourceLocation id = buf.readResourceLocation();
            int ticks = buf.readVarInt();
            cdList.add(new CooldownEntry(id, ticks));
        }
        return new SplitPersonalityInventorySyncS2CPacket(slot, itemList, cdList);
    }
}
