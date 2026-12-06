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

package org.agmas.noellesroles.packet;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;

import java.util.HashMap;

public record ScanAllTaskPointsPayload(HashMap<BlockPos, Integer> taskBlocks) implements CustomPacketPayload {
    private static final int MAX_JSON_BYTES = 1_048_576;
    public static final ResourceLocation ABILITY_PAYLOAD_ID = ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID,
            "client_scan_task");
    public static final Type<ScanAllTaskPointsPayload> ID = new Type<>(ABILITY_PAYLOAD_ID);
    public static final StreamCodec<RegistryFriendlyByteBuf, ScanAllTaskPointsPayload> CODEC;

    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }

    public void write(FriendlyByteBuf buf) {
        String json = new TaskBlocksInfos(this.taskBlocks()).getStringBuf();
        buf.writeUtf(json, MAX_JSON_BYTES);
    }

    public static ScanAllTaskPointsPayload read(FriendlyByteBuf buf) {
        String data = buf.readUtf(MAX_JSON_BYTES);
        try {
            return new ScanAllTaskPointsPayload(new TaskBlocksInfos(data).getTaskBlockInfosMap());
        } catch (Exception e) {
            Noellesroles.LOGGER.warn("Failed to decode task points payload, ignoring it", e);
            return new ScanAllTaskPointsPayload(new HashMap<>());
        }
    }

    static {
        CODEC = StreamCodec.ofMember(ScanAllTaskPointsPayload::write, ScanAllTaskPointsPayload::read);
    }
}