package io.wifi.starrailexpress.game.modes.funny;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.game.modes.funny.rotation.LightningDraftState;
import io.wifi.starrailexpress.game.modes.funny.volunteer.VolunteerDraftState;
import io.wifi.starrailexpress.game.utils.RoleInstance;
import io.wifi.starrailexpress.network.packet.RoleRotationSyncS2CPacket;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class DarkRoleRotationAndVolunteerCardTest {

    private static final UUID ALICE = UUID.fromString("00000000-0000-0000-0000-00000000a11c");
    private static final UUID BOB = UUID.fromString("00000000-0000-0000-0000-000000000b0b");
    private static final UUID CHARLIE = UUID.fromString("00000000-0000-0000-0000-00000000c4a7");

    private static NormalRole makeRole(String path) {
        return new NormalRole(
                ResourceLocation.fromNamespaceAndPath("test", path),
                0xFFFFFF,
                true,
                false,
                SRERole.MoodType.REAL,
                200,
                false);
    }

    @Test
    void blindRotationPacketHidesOtherPickedRolesAndCandidatesButKeepsTurnKeys() {
        NormalRole roleA = makeRole("role_a");
        NormalRole roleB = makeRole("role_b");
        NormalRole roleC = makeRole("role_c");

        LightningDraftState state = new LightningDraftState(List.of());
        state.isSelecting = true;
        state.currentRoundIndex = 2;
        state.perPlayerTimeLimit = 200;
        state.roundStartTime = 100L;
        state.playerOrder.addAll(List.of(ALICE, BOB, CHARLIE));
        state.selectedRoles.put(ALICE, roleA);
        state.selectedRoles.put(BOB, roleB);
        state.randomChoosers.add(ALICE);
        state.randomChoosers.add(BOB);
        state.roundCandidates.put(BOB, List.of(new RoleInstance(UUID.randomUUID(), roleB)));
        state.roundCandidates.put(CHARLIE, List.of(
                new RoleInstance(UUID.randomUUID(), roleC),
                new RoleInstance(UUID.randomUUID(), roleA)));

        RoleRotationSyncS2CPacket pktForCharlie = SRERoleRotationGameMode.buildSyncPacketForReceiver(
                state, CHARLIE, true);
        assertTrue(pktForCharlie.hideSelectedRoles());
        assertEquals("", pktForCharlie.selectedRoles().get(ALICE));
        assertEquals("", pktForCharlie.selectedRoles().get(BOB));
        assertTrue(pktForCharlie.randomChoosers().isEmpty());
        assertEquals(Set.of(BOB, CHARLIE), pktForCharlie.roundCandidates().keySet());
        assertTrue(pktForCharlie.roundCandidates().get(BOB).isEmpty());
        assertEquals(List.of("test:role_c", "test:role_a"), pktForCharlie.roundCandidates().get(CHARLIE));

        RoleRotationSyncS2CPacket pktForAlice = SRERoleRotationGameMode.buildSyncPacketForReceiver(
                state, ALICE, true);
        assertEquals("test:role_a", pktForAlice.selectedRoles().get(ALICE));
        assertEquals("", pktForAlice.selectedRoles().get(BOB));
        assertEquals(Set.of(ALICE), pktForAlice.randomChoosers());
    }

    @Test
    void roleRotationSyncPacketCodecRoundTripsHideSelectedRolesFlag() {
        RoleRotationSyncS2CPacket blind = new RoleRotationSyncS2CPacket(
                true, 1, 3, -1, 200, 50L,
                List.of(ALICE, BOB),
                Map.of(ALICE, "test:role_a", BOB, ""),
                Set.of(ALICE),
                Map.of(BOB, List.of("test:role_b")),
                true,
                Set.of(ALICE),
                true);

        ByteBuf buf = Unpooled.buffer();
        RoleRotationSyncS2CPacket.CODEC.encode(buf, blind);
        RoleRotationSyncS2CPacket decoded = RoleRotationSyncS2CPacket.CODEC.decode(buf);
        assertEquals(blind, decoded);
        assertTrue(decoded.hideSelectedRoles());

        RoleRotationSyncS2CPacket normal = new RoleRotationSyncS2CPacket(
                true, 1, 2, -1, 200, 50L,
                List.of(ALICE, BOB),
                Map.of(ALICE, "test:role_a"),
                Set.of(),
                Map.of(BOB, List.of("test:role_b")),
                false,
                Set.of());
        assertFalse(normal.hideSelectedRoles());

        ByteBuf buf2 = Unpooled.buffer();
        RoleRotationSyncS2CPacket.CODEC.encode(buf2, normal);
        RoleRotationSyncS2CPacket decoded2 = RoleRotationSyncS2CPacket.CODEC.decode(buf2);
        assertEquals(normal, decoded2);
        assertFalse(decoded2.hideSelectedRoles());
    }

    @Test
    void volunteerDraftReservedCustomCardCannotBeTakenByManualApplicant() {
        NormalRole targetRole = makeRole("reserved_role");
        NormalRole otherRole = makeRole("other_role");

        VolunteerDraftState state = VolunteerDraftState.createForTest(
                List.of(ALICE, BOB),
                List.of(targetRole, otherRole),
                Map.of(ALICE, targetRole),
                2);

        // BOB 手动第一志愿抢选同一职业，而 ALICE 甚至未提交偏好
        assertFalse(state.submitPreference(BOB, List.of(0, 1)));
        state.runAssignment();

        assertEquals(targetRole, state.getFinalAssignment().get(ALICE));
        assertEquals(otherRole, state.getFinalAssignment().get(BOB));
    }
}
