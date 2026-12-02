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

package io.wifi.starrailexpress.content.anniversary;

import io.wifi.starrailexpress.SRE;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 同步周年庆糖果实时视觉与输入状态，以及地面大便实体列表。
 */
public record AnniversaryCandySyncPayload(
        List<PlayerCandyState> players,
        List<PoopPileState> poops
) implements CustomPacketPayload {

    public static final Type<AnniversaryCandySyncPayload> ID = new Type<>(SRE.id("anniversary_candy_sync"));
    public static final StreamCodec<FriendlyByteBuf, AnniversaryCandySyncPayload> CODEC = StreamCodec.of(
            AnniversaryCandySyncPayload::write,
            AnniversaryCandySyncPayload::read
    );

    public record PlayerCandyState(
            UUID playerId,
            int redFireTicks,
            int orangeGlowTicks,
            int yellowSprintTicks,
            int cyanRainbowTicks,
            int blueEspInvertTicks,
            int purpleHeliTicks,
            int whiteAscendTicks,
            int whiteWingsTicks,
            int pinkSpiralTicks,
            int bleedTicks,
            float redShrinkProgress
    ) {
    }

    public record PoopPileState(
            double x,
            double y,
            double z,
            int remainingTicks
    ) {
    }

    private static AnniversaryCandySyncPayload read(FriendlyByteBuf buf) {
        int playerCount = buf.readVarInt();
        List<PlayerCandyState> players = new ArrayList<>(playerCount);
        for (int i = 0; i < playerCount; i++) {
            players.add(new PlayerCandyState(
                    buf.readUUID(),
                    buf.readVarInt(),
                    buf.readVarInt(),
                    buf.readVarInt(),
                    buf.readVarInt(),
                    buf.readVarInt(),
                    buf.readVarInt(),
                    buf.readVarInt(),
                    buf.readVarInt(),
                    buf.readVarInt(),
                    buf.readVarInt(),
                    buf.readFloat()
            ));
        }
        int poopCount = buf.readVarInt();
        List<PoopPileState> poops = new ArrayList<>(poopCount);
        for (int i = 0; i < poopCount; i++) {
            poops.add(new PoopPileState(
                    buf.readDouble(),
                    buf.readDouble(),
                    buf.readDouble(),
                    buf.readVarInt()
            ));
        }
        return new AnniversaryCandySyncPayload(players, poops);
    }

    private static void write(FriendlyByteBuf buf, AnniversaryCandySyncPayload payload) {
        buf.writeVarInt(payload.players().size());
        for (PlayerCandyState s : payload.players()) {
            buf.writeUUID(s.playerId());
            buf.writeVarInt(s.redFireTicks());
            buf.writeVarInt(s.orangeGlowTicks());
            buf.writeVarInt(s.yellowSprintTicks());
            buf.writeVarInt(s.cyanRainbowTicks());
            buf.writeVarInt(s.blueEspInvertTicks());
            buf.writeVarInt(s.purpleHeliTicks());
            buf.writeVarInt(s.whiteAscendTicks());
            buf.writeVarInt(s.whiteWingsTicks());
            buf.writeVarInt(s.pinkSpiralTicks());
            buf.writeVarInt(s.bleedTicks());
            buf.writeFloat(s.redShrinkProgress());
        }
        buf.writeVarInt(payload.poops().size());
        for (PoopPileState p : payload.poops()) {
            buf.writeDouble(p.x());
            buf.writeDouble(p.y());
            buf.writeDouble(p.z());
            buf.writeVarInt(p.remainingTicks());
        }
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
