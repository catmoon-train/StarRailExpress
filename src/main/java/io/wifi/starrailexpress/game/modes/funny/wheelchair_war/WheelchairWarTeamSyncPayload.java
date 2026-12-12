package io.wifi.starrailexpress.game.modes.funny.wheelchair_war;

import io.wifi.starrailexpress.SRE;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 同步轮椅大战当前局的队伍分配给客户端，用于队友蓝框/敌人红框高亮。
 */
public record WheelchairWarTeamSyncPayload(boolean active, Map<UUID, Integer> teams) implements CustomPacketPayload {
    public static final Type<WheelchairWarTeamSyncPayload> ID =
            new Type<>(SRE.id("wheelchair_war_team_sync"));

    public static final StreamCodec<FriendlyByteBuf, WheelchairWarTeamSyncPayload> CODEC =
            StreamCodec.of(WheelchairWarTeamSyncPayload::write, WheelchairWarTeamSyncPayload::read);

    private static void write(FriendlyByteBuf buf, WheelchairWarTeamSyncPayload payload) {
        buf.writeBoolean(payload.active);
        buf.writeVarInt(payload.teams.size());
        for (var entry : payload.teams.entrySet()) {
            buf.writeUUID(entry.getKey());
            buf.writeVarInt(entry.getValue());
        }
    }

    private static WheelchairWarTeamSyncPayload read(FriendlyByteBuf buf) {
        boolean active = buf.readBoolean();
        int size = buf.readVarInt();
        Map<UUID, Integer> teams = new HashMap<>(size);
        for (int i = 0; i < size; i++) {
            UUID uuid = buf.readUUID();
            int teamId = buf.readVarInt();
            teams.put(uuid, teamId);
        }
        return new WheelchairWarTeamSyncPayload(active, Map.copyOf(teams));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
