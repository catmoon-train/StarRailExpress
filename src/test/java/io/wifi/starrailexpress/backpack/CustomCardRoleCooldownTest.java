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

package io.wifi.starrailexpress.backpack;

import io.wifi.starrailexpress.progression.ProgressionState.FactionCardType;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class CustomCardRoleCooldownTest {
    private static final String ROLE_A = "starrailexpress:doctor";
    private static final String ROLE_B = "starrailexpress:detective";
    private static final long SIXTY_MINUTES = 60L * 60_000L;

    @Test
    void defaultCooldownIsSixtyMinutesAfterSuccess() {
        BackpackState state = BackpackState.createDefault().normalized();
        assertNull(state.customCardCooldownMinutes);
        assertEquals(60, FactionCardCooldown.effectiveCustomRoleCooldownMinutes(state, FactionCardCooldown.DEFAULT_CUSTOM_CARD_COOLDOWN_MINUTES));
        state.markCustomCardRoleUsed(ROLE_A, 1_000L);
        assertEquals(SIXTY_MINUTES,
                FactionCardCooldown.remainingCustomRoleMs(state, ROLE_A, 1_000L, FactionCardCooldown.DEFAULT_CUSTOM_CARD_COOLDOWN_MINUTES));
        assertEquals(1L,
                FactionCardCooldown.remainingCustomRoleMs(state, ROLE_A, 1_000L + SIXTY_MINUTES - 1L, FactionCardCooldown.DEFAULT_CUSTOM_CARD_COOLDOWN_MINUTES));
        assertEquals(0L,
                FactionCardCooldown.remainingCustomRoleMs(state, ROLE_A, 1_000L + SIXTY_MINUTES, FactionCardCooldown.DEFAULT_CUSTOM_CARD_COOLDOWN_MINUTES));
        // 没有成功兑现记录的职业不进入冷却
        assertEquals(0L,
                FactionCardCooldown.remainingCustomRoleMs(state, ROLE_B, 1_000L, FactionCardCooldown.DEFAULT_CUSTOM_CARD_COOLDOWN_MINUTES));
    }

    @Test
    void playerOverrideAndResetOnlyAffectThatPlayerState() {
        BackpackState state = BackpackState.createDefault().normalized();
        state.customCardCooldownMinutes = 12;
        state.markCustomCardRoleUsed(ROLE_A, 1_000L);
        assertEquals(12, FactionCardCooldown.effectiveCustomRoleCooldownMinutes(state, 35));
        assertEquals(12L * 60_000L,
                FactionCardCooldown.remainingCustomRoleMs(state, ROLE_A, 1_000L, 35));

        state.customCardCooldownMinutes = 0;
        assertEquals(0L, FactionCardCooldown.remainingCustomRoleMs(state, ROLE_A, 1_000L, 35));

        state.markUsed(FactionCardType.CUSTOM, 9_000L);
        assertEquals(1, state.clearCustomCardCooldowns());
        assertEquals(0L, state.customCardRoleLastUsedAt(ROLE_A));
        assertEquals(0L, state.lastUsedAt(FactionCardType.CUSTOM));
        assertEquals(0, state.customCardCooldownMinutes);
    }

    @Test
    void externalRefreshKeepsLocalCooldownChangesAndRemoteRecords() {
        BackpackState local = BackpackState.createDefault().normalized();
        local.customCardCooldownMinutes = 12;
        local.markCustomCardRoleUsed(ROLE_A, 500L);
        BackpackState loaded = BackpackState.createDefault().normalized();
        loaded.customCardCooldownMinutes = 99;
        loaded.markCustomCardRoleUsed(ROLE_A, 100L);
        loaded.markCustomCardRoleUsed(ROLE_B, 100L);

        BackpackManager.mergeExternalRefresh(local, loaded, Map.of(), 0, null, Map.of());

        assertEquals(12, loaded.customCardCooldownMinutes);
        assertEquals(500L, loaded.customCardRoleLastUsedAt(ROLE_A));
        assertEquals(100L, loaded.customCardRoleLastUsedAt(ROLE_B));
    }

    @Test
    void externalRefreshPreservesResetAndDefaultDurationChangesDuringRead() {
        BackpackState local = BackpackState.createDefault().normalized();
        BackpackState before = BackpackState.createDefault().normalized();
        before.customCardCooldownMinutes = 50;
        local.customCardCooldownMinutes = null;
        before.markCustomCardRoleUsed(ROLE_A, 200L);
        local.clearCustomCardCooldowns();
        BackpackState loaded = BackpackState.createDefault().normalized();
        loaded.customCardCooldownMinutes = 50;
        loaded.markCustomCardRoleUsed(ROLE_A, 150L);

        BackpackManager.mergeExternalRefresh(local, loaded, Map.of(), 0, 50, before.customCardRoleLastUsedAt);

        assertNull(loaded.customCardCooldownMinutes);
        assertEquals(0L, loaded.customCardRoleLastUsedAt(ROLE_A));
    }
}
