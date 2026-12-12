package io.wifi.starrailexpress.network;

import io.netty.buffer.Unpooled;
import io.wifi.starrailexpress.stats.PlayerStats;
import io.wifi.starrailexpress.util.PlayerStatsSerializer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class PlayerStatsSyncPayloadTest {

    @Test
    void binaryRoundTripPreservesAllCountersAndDropsZeroRoles() {
        UUID uuid = UUID.randomUUID();
        PlayerStats original = new PlayerStats(uuid);
        original.addPlayTime(123_456L);
        original.setTotalGamesPlayed(42);
        original.setTotalKills(19);
        original.setTotalDeaths(15);
        original.setTotalWins(24);
        original.setTotalLosses(18);
        original.setTotalTeamKills(2);
        original.setTotalLoversWins(3);
        original.setTotalMvps(7);

        for (int i = 0; i < 10; i++) original.incrementTotalCivilianGames();
        for (int i = 0; i < 6; i++) original.incrementTotalCivilianWins();
        original.incrementTotalCivilianKills();
        original.incrementTotalCivilianDeaths();

        for (int i = 0; i < 12; i++) original.incrementTotalKillerGames();
        for (int i = 0; i < 8; i++) original.incrementTotalKillerWins();
        for (int i = 0; i < 14; i++) original.incrementTotalKillerKills();
        original.incrementTotalKillerDeaths();

        original.incrementTotalNeutralGames();
        original.incrementTotalNeutralWins();
        original.incrementTotalNeutralKills();
        original.incrementTotalNeutralDeaths();

        original.incrementTotalSheriffGames();
        original.incrementTotalSheriffWins();
        original.incrementTotalSheriffKills();
        original.incrementTotalSheriffDeaths();

        ResourceLocation r1 = ResourceLocation.tryParse("starrailexpress:detective");
        ResourceLocation r2 = ResourceLocation.tryParse("noellesroles:vulture");
        ResourceLocation r3 = ResourceLocation.tryParse("stupid_express:amnesiac");
        ResourceLocation r4 = ResourceLocation.tryParse("custom_mod:observer");
        ResourceLocation zeroRole = ResourceLocation.tryParse("starrailexpress:empty_role");
        assertNotNull(r1);
        assertNotNull(r2);
        assertNotNull(r3);
        assertNotNull(r4);
        assertNotNull(zeroRole);

        PlayerStats.RoleStats rs1 = original.getOrCreateRoleStats(r1);
        rs1.setTimesPlayed(15);
        rs1.setKillsAsRole(4);
        rs1.setDeathsAsRole(3);
        rs1.setWinsAsRole(10);
        rs1.setLossesAsRole(5);
        rs1.setTeamKillsAsRole(1);
        rs1.setMvpsAsRole(3);

        PlayerStats.RoleStats rs2 = original.getOrCreateRoleStats(r2);
        rs2.setTimesPlayed(6);
        rs2.setWinsAsRole(2);

        PlayerStats.RoleStats rs3 = original.getOrCreateRoleStats(r3);
        rs3.setTimesPlayed(3);
        rs3.setLossesAsRole(3);

        PlayerStats.RoleStats rs4 = original.getOrCreateRoleStats(r4);
        rs4.setTimesPlayed(2);
        rs4.setMvpsAsRole(1);

        // 全 0 职业条目应被自动忽略以节省流量
        original.getOrCreateRoleStats(zeroRole);

        long updatedAt = 1_765_000_123_456L;
        PlayerStatsSyncPayload outgoing = PlayerStatsSyncPayload.fromStats(original, updatedAt);

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            PlayerStatsSyncPayload.CODEC.encode(buf, outgoing);
            PlayerStatsSyncPayload decoded = PlayerStatsSyncPayload.CODEC.decode(buf);

            assertEquals(updatedAt, decoded.updatedAt());
            assertEquals(uuid, decoded.playerUuid());

            PlayerStats restored = new PlayerStats(uuid);
            decoded.applyTo(restored);

            assertEquals(original.getTotalPlayTime(), restored.getTotalPlayTime());
            assertEquals(original.getTotalGamesPlayed(), restored.getTotalGamesPlayed());
            assertEquals(original.getTotalKills(), restored.getTotalKills());
            assertEquals(original.getTotalDeaths(), restored.getTotalDeaths());
            assertEquals(original.getTotalWins(), restored.getTotalWins());
            assertEquals(original.getTotalLosses(), restored.getTotalLosses());
            assertEquals(original.getTotalTeamKills(), restored.getTotalTeamKills());
            assertEquals(original.getTotalLoversWins(), restored.getTotalLoversWins());
            assertEquals(original.getTotalMvps(), restored.getTotalMvps());
            assertEquals(original.getTotalKillerKills(), restored.getTotalKillerKills());
            assertEquals(original.getTotalSheriffWins(), restored.getTotalSheriffWins());

            assertEquals(4, restored.getRoleStats().size());
            assertNull(restored.getRoleStats().get(zeroRole));

            PlayerStats.RoleStats restoredR1 = restored.getRoleStats().get(r1);
            assertNotNull(restoredR1);
            assertEquals(15, restoredR1.getTimesPlayed());
            assertEquals(4, restoredR1.getKillsAsRole());
            assertEquals(3, restoredR1.getDeathsAsRole());
            assertEquals(10, restoredR1.getWinsAsRole());
            assertEquals(5, restoredR1.getLossesAsRole());
            assertEquals(1, restoredR1.getTeamKillsAsRole());
            assertEquals(3, restoredR1.getMvpsAsRole());

            PlayerStats.RoleStats restoredR4 = restored.getRoleStats().get(r4);
            assertNotNull(restoredR4);
            assertEquals(2, restoredR4.getTimesPlayed());
            assertEquals(1, restoredR4.getMvpsAsRole());
        } finally {
            buf.release();
        }
    }

    @Test
    void binaryEncodingIsMuchSmallerThanLegacyJson() {
        UUID uuid = UUID.randomUUID();
        PlayerStats stats = new PlayerStats(uuid);
        stats.addPlayTime(500_000L);
        stats.setTotalGamesPlayed(200);
        stats.setTotalWins(110);
        stats.setTotalLosses(90);
        stats.setTotalKills(85);
        stats.setTotalDeaths(70);
        stats.setTotalMvps(25);
        for (int i = 0; i < 20; i++) {
            ResourceLocation id = ResourceLocation.tryParse("noellesroles:role_sample_" + i);
            assertNotNull(id);
            PlayerStats.RoleStats rs = stats.getOrCreateRoleStats(id);
            rs.setTimesPlayed(i + 1);
            rs.setWinsAsRole(i / 2 + 1);
            rs.setKillsAsRole(i);
        }

        int jsonBytes = PlayerStatsSerializer.toJson(stats, 999_999L).getBytes(StandardCharsets.UTF_8).length;
        int binaryBytes = PlayerStatsSyncPayload.fromStats(stats, 999_999L).encodedSizeBytes();

        assertTrue(binaryBytes < jsonBytes * 0.30,
                "Expected binary payload (" + binaryBytes + " B) to be <30% of JSON (" + jsonBytes + " B)");
    }

    @Test
    void requestPayloadRoundTripHandlesMissingAndKnownVersion() {
        UUID target = UUID.randomUUID();
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            RequestPlayerStatsPayload unknown = new RequestPlayerStatsPayload(target, -1L);
            RequestPlayerStatsPayload.CODEC.encode(buf, unknown);
            int unknownBytes = buf.readableBytes();
            assertEquals(17, unknownBytes);
            RequestPlayerStatsPayload decodedUnknown = RequestPlayerStatsPayload.CODEC.decode(buf);
            assertEquals(target, decodedUnknown.targetPlayerUuid());
            assertEquals(-1L, decodedUnknown.knownUpdatedAt());

            buf.clear();
            RequestPlayerStatsPayload known = new RequestPlayerStatsPayload(target, 123456789L);
            RequestPlayerStatsPayload.CODEC.encode(buf, known);
            RequestPlayerStatsPayload decodedKnown = RequestPlayerStatsPayload.CODEC.decode(buf);
            assertEquals(target, decodedKnown.targetPlayerUuid());
            assertEquals(123456789L, decodedKnown.knownUpdatedAt());
        } finally {
            buf.release();
        }
    }
}
