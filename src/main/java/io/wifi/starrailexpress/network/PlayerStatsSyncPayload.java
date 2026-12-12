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

package io.wifi.starrailexpress.network;

import io.netty.buffer.Unpooled;
import io.wifi.starrailexpress.stats.PlayerStats;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 紧凑二进制玩家统计同步包：bitmask + VarInt/VarLong 稀疏编码，并压缩常见职业命名空间。 */
public record PlayerStatsSyncPayload(
        UUID playerUuid,
        long updatedAt,
        long totalPlayTime,
        int totalGamesPlayed,
        int totalKills,
        int totalDeaths,
        int totalWins,
        int totalLosses,
        int totalTeamKills,
        int totalLoversWins,
        int totalMvps,
        int totalCivilianGames,
        int totalCivilianWins,
        int totalCivilianKills,
        int totalCivilianDeaths,
        int totalKillerGames,
        int totalKillerWins,
        int totalKillerKills,
        int totalKillerDeaths,
        int totalNeutralGames,
        int totalNeutralWins,
        int totalNeutralKills,
        int totalNeutralDeaths,
        int totalSheriffGames,
        int totalSheriffWins,
        int totalSheriffKills,
        int totalSheriffDeaths,
        List<RoleEntry> roleStats
) implements CustomPacketPayload {

    public static final Type<PlayerStatsSyncPayload> ID =
            new Type<>(ResourceLocation.fromNamespaceAndPath("starrailexpress", "player_stats_sync"));
    public static final StreamCodec<FriendlyByteBuf, PlayerStatsSyncPayload> CODEC =
            CustomPacketPayload.codec(PlayerStatsSyncPayload::write, PlayerStatsSyncPayload::new);

    private static final int NS_OTHER = 0;
    private static final int NS_SRE = 1;
    private static final int NS_NOELLESROLES = 2;
    private static final int NS_WATHE = 3;
    private static final int NS_STUPID_EXPRESS = 4;

    public PlayerStatsSyncPayload {
        roleStats = roleStats == null ? List.of() : List.copyOf(roleStats);
    }

    public record RoleEntry(
            ResourceLocation roleId,
            int timesPlayed,
            int kills,
            int deaths,
            int wins,
            int losses,
            int teamKills,
            int mvps
    ) {
        public boolean isAllZero() {
            return timesPlayed == 0 && kills == 0 && deaths == 0 && wins == 0
                    && losses == 0 && teamKills == 0 && mvps == 0;
        }
    }

    public static PlayerStatsSyncPayload fromStats(PlayerStats stats, long updatedAt) {
        List<RoleEntry> nonZeroRoles = new ArrayList<>();
        for (Map.Entry<ResourceLocation, PlayerStats.RoleStats> entry : stats.getRoleStats().entrySet()) {
            ResourceLocation id = entry.getKey();
            PlayerStats.RoleStats rs = entry.getValue();
            if (id == null || rs == null) {
                continue;
            }
            RoleEntry roleEntry = new RoleEntry(
                    id,
                    rs.getTimesPlayed(),
                    rs.getKillsAsRole(),
                    rs.getDeathsAsRole(),
                    rs.getWinsAsRole(),
                    rs.getLossesAsRole(),
                    rs.getTeamKillsAsRole(),
                    rs.getMvpsAsRole());
            if (!roleEntry.isAllZero()) {
                nonZeroRoles.add(roleEntry);
            }
        }
        return new PlayerStatsSyncPayload(
                stats.getPlayerUuid(),
                Math.max(0L, updatedAt),
                stats.getTotalPlayTime(),
                stats.getTotalGamesPlayed(),
                stats.getTotalKills(),
                stats.getTotalDeaths(),
                stats.getTotalWins(),
                stats.getTotalLosses(),
                stats.getTotalTeamKills(),
                stats.getTotalLoversWins(),
                stats.getTotalMvps(),
                stats.getTotalCivilianGames(),
                stats.getTotalCivilianWins(),
                stats.getTotalCivilianKills(),
                stats.getTotalCivilianDeaths(),
                stats.getTotalKillerGames(),
                stats.getTotalKillerWins(),
                stats.getTotalKillerKills(),
                stats.getTotalKillerDeaths(),
                stats.getTotalNeutralGames(),
                stats.getTotalNeutralWins(),
                stats.getTotalNeutralKills(),
                stats.getTotalNeutralDeaths(),
                stats.getTotalSheriffGames(),
                stats.getTotalSheriffWins(),
                stats.getTotalSheriffKills(),
                stats.getTotalSheriffDeaths(),
                nonZeroRoles);
    }

    public void applyTo(PlayerStats target) {
        if (target == null) {
            return;
        }
        Map<ResourceLocation, int[]> roles = new LinkedHashMap<>(roleStats.size());
        for (RoleEntry entry : roleStats) {
            if (entry != null && entry.roleId() != null && !entry.isAllZero()) {
                roles.put(entry.roleId(), new int[] {
                        entry.timesPlayed(),
                        entry.kills(),
                        entry.deaths(),
                        entry.wins(),
                        entry.losses(),
                        entry.teamKills(),
                        entry.mvps()
                });
            }
        }
        target.applySyncedSnapshot(
                totalPlayTime,
                totalGamesPlayed, totalKills, totalDeaths, totalWins, totalLosses, totalTeamKills, totalLoversWins, totalMvps,
                totalCivilianGames, totalCivilianWins, totalCivilianKills, totalCivilianDeaths,
                totalKillerGames, totalKillerWins, totalKillerKills, totalKillerDeaths,
                totalNeutralGames, totalNeutralWins, totalNeutralKills, totalNeutralDeaths,
                totalSheriffGames, totalSheriffWins, totalSheriffKills, totalSheriffDeaths,
                roles);
    }

    /** 仅在流量计量开启或单元测试时用于获取实际编码字节数。 */
    public int encodedSizeBytes() {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer(128));
        try {
            write(buf);
            return buf.readableBytes();
        } finally {
            buf.release();
        }
    }

    private PlayerStatsSyncPayload(FriendlyByteBuf buffer) {
        this(readInternal(buffer));
    }

    private PlayerStatsSyncPayload(Decoded d) {
        this(
                d.playerUuid,
                d.updatedAt,
                d.totalPlayTime,
                d.summary[0], d.summary[1], d.summary[2], d.summary[3], d.summary[4], d.summary[5], d.summary[6], d.summary[7],
                d.summary[8], d.summary[9], d.summary[10], d.summary[11],
                d.summary[12], d.summary[13], d.summary[14], d.summary[15],
                d.summary[16], d.summary[17], d.summary[18], d.summary[19],
                d.summary[20], d.summary[21], d.summary[22], d.summary[23],
                d.roles);
    }

    private static Decoded readInternal(FriendlyByteBuf buffer) {
        UUID playerUuid = buffer.readUUID();
        long updatedAt = buffer.readVarLong();
        long totalPlayTime = buffer.readVarLong();

        int[] summary = new int[24];
        int summaryMask = buffer.readVarInt();
        for (int i = 0; i < 24; i++) {
            if ((summaryMask & (1 << i)) != 0) {
                summary[i] = buffer.readVarInt();
            }
        }

        int roleCount = Math.max(0, buffer.readVarInt());
        List<RoleEntry> roles = new ArrayList<>(Math.min(roleCount, 512));
        for (int i = 0; i < roleCount; i++) {
            ResourceLocation roleId = readRoleId(buffer);
            int mask = buffer.readUnsignedByte();
            int timesPlayed = (mask & 0x01) != 0 ? buffer.readVarInt() : 0;
            int kills = (mask & 0x02) != 0 ? buffer.readVarInt() : 0;
            int deaths = (mask & 0x04) != 0 ? buffer.readVarInt() : 0;
            int wins = (mask & 0x08) != 0 ? buffer.readVarInt() : 0;
            int losses = (mask & 0x10) != 0 ? buffer.readVarInt() : 0;
            int teamKills = (mask & 0x20) != 0 ? buffer.readVarInt() : 0;
            int mvps = (mask & 0x40) != 0 ? buffer.readVarInt() : 0;
            if (roleId != null) {
                roles.add(new RoleEntry(roleId, timesPlayed, kills, deaths, wins, losses, teamKills, mvps));
            }
        }
        return new Decoded(playerUuid, updatedAt, totalPlayTime, summary, roles);
    }

    public void write(FriendlyByteBuf buffer) {
        buffer.writeUUID(playerUuid);
        buffer.writeVarLong(Math.max(0L, updatedAt));
        buffer.writeVarLong(Math.max(0L, totalPlayTime));

        int[] summary = new int[] {
                totalGamesPlayed, totalKills, totalDeaths, totalWins, totalLosses, totalTeamKills, totalLoversWins, totalMvps,
                totalCivilianGames, totalCivilianWins, totalCivilianKills, totalCivilianDeaths,
                totalKillerGames, totalKillerWins, totalKillerKills, totalKillerDeaths,
                totalNeutralGames, totalNeutralWins, totalNeutralKills, totalNeutralDeaths,
                totalSheriffGames, totalSheriffWins, totalSheriffKills, totalSheriffDeaths
        };
        int summaryMask = 0;
        for (int i = 0; i < 24; i++) {
            if (summary[i] != 0) {
                summaryMask |= (1 << i);
            }
        }
        buffer.writeVarInt(summaryMask);
        for (int i = 0; i < 24; i++) {
            if ((summaryMask & (1 << i)) != 0) {
                buffer.writeVarInt(summary[i]);
            }
        }

        List<RoleEntry> nonZeroRoles = new ArrayList<>(roleStats.size());
        for (RoleEntry entry : roleStats) {
            if (entry != null && entry.roleId() != null && !entry.isAllZero()) {
                nonZeroRoles.add(entry);
            }
        }
        buffer.writeVarInt(nonZeroRoles.size());
        for (RoleEntry entry : nonZeroRoles) {
            writeRoleId(buffer, entry.roleId());
            int mask = 0;
            if (entry.timesPlayed() != 0) mask |= 0x01;
            if (entry.kills() != 0) mask |= 0x02;
            if (entry.deaths() != 0) mask |= 0x04;
            if (entry.wins() != 0) mask |= 0x08;
            if (entry.losses() != 0) mask |= 0x10;
            if (entry.teamKills() != 0) mask |= 0x20;
            if (entry.mvps() != 0) mask |= 0x40;
            buffer.writeByte(mask);
            if ((mask & 0x01) != 0) buffer.writeVarInt(entry.timesPlayed());
            if ((mask & 0x02) != 0) buffer.writeVarInt(entry.kills());
            if ((mask & 0x04) != 0) buffer.writeVarInt(entry.deaths());
            if ((mask & 0x08) != 0) buffer.writeVarInt(entry.wins());
            if ((mask & 0x10) != 0) buffer.writeVarInt(entry.losses());
            if ((mask & 0x20) != 0) buffer.writeVarInt(entry.teamKills());
            if ((mask & 0x40) != 0) buffer.writeVarInt(entry.mvps());
        }
    }

    private static void writeRoleId(FriendlyByteBuf buffer, ResourceLocation id) {
        int tag = switch (id.getNamespace()) {
            case "starrailexpress" -> NS_SRE;
            case "noellesroles" -> NS_NOELLESROLES;
            case "wathe" -> NS_WATHE;
            case "stupid_express" -> NS_STUPID_EXPRESS;
            default -> NS_OTHER;
        };
        buffer.writeByte(tag);
        if (tag == NS_OTHER) {
            buffer.writeResourceLocation(id);
        } else {
            buffer.writeUtf(id.getPath(), 128);
        }
    }

    private static ResourceLocation readRoleId(FriendlyByteBuf buffer) {
        int tag = buffer.readUnsignedByte();
        if (tag == NS_OTHER) {
            return buffer.readResourceLocation();
        }
        String path = buffer.readUtf(128);
        String namespace = switch (tag) {
            case NS_SRE -> "starrailexpress";
            case NS_NOELLESROLES -> "noellesroles";
            case NS_WATHE -> "wathe";
            case NS_STUPID_EXPRESS -> "stupid_express";
            default -> null;
        };
        return namespace == null ? null : ResourceLocation.tryBuild(namespace, path);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }

    private record Decoded(UUID playerUuid, long updatedAt, long totalPlayTime, int[] summary, List<RoleEntry> roles) {
    }
}
