package org.agmas.noellesroles.game.roles.neutral.rival_blades;

import io.wifi.starrailexpress.api.data.RoleDataContext;
import net.minecraft.nbt.CompoundTag;
import org.agmas.noellesroles.content.item.RivalDuelWeaponItem.Kind;
import org.agmas.noellesroles.content.item.RivalDuelWeaponItem.Move;
import org.agmas.noellesroles.role_data.neutral.RivalBladesRoleData;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RivalDuelWeaponTest {
    @Test
    void combosLoopAfterFinisherAndExpireOnDeadline() {
        assertEquals(Move.THRUST, Kind.LONGBLADE.next(2).move());
        assertEquals(3, Kind.SCYTHE.combo.size());
        assertEquals(2, Kind.HAMMER.combo.size());
        assertEquals(5, Kind.DAGGER.combo.size());
        for (Kind kind : Kind.values()) {
            int end = kind.combo.size();
            assertEquals(end, kind.progress(end, 60, 59));
            assertEquals(kind.next(0), kind.next(end));
            assertEquals(0, kind.progress(end - 1, 60, 60));
            assertEquals(0, kind.progress(-1, 60, 59));
        }
    }

    @Test
    void sustainedDamageStaysWithinTwelvePercentAcrossAttackSpeedTiers() {
        for (int tier : new int[]{0, 2, 5}) {
            double min = Double.MAX_VALUE;
            double max = 0;
            for (Kind kind : Kind.values()) {
                double speed = (4 + kind.speedModifier) * (1 + RivalBladesRules.attackSpeedBonusForTier(tier));
                double interval = Math.ceil(20 * 0.85 / speed - 0.5);
                double mean = kind.combo.stream().mapToInt(s -> kind.damage(s, tier)).average().orElseThrow();
                min = Math.min(min, mean / interval);
                max = Math.max(max, mean / interval);
            }
            assertTrue(max <= min * 1.12, "tier " + tier + ": " + min + " to " + max);
        }
    }

    @Test
    void timingSurvivesSyncAndResetsWithTheMatch() {
        var data = new RivalBladesRoleData(new RoleDataContext(null, null, null, null));
        data.lastSwingTick = 101;
        data.comboStep = 2;
        data.comboResetAt = 161;
        data.heavyReadyUntil = 105 + RivalBladesRules.HEAVY_READY_WINDOW_TICKS;
        var tag = new CompoundTag();
        data.writeToSyncNbt(tag, null);
        data.resetForMatch();
        assertEquals(0, data.heavyReadyUntil);
        assertEquals(-100, data.lastSwingTick);
        data.readFromSyncNbt(tag, null);
        assertEquals(101, data.lastSwingTick);
        assertEquals(2, data.comboStep);
        assertEquals(161, data.comboResetAt);
        assertEquals(165, data.heavyReadyUntil);
        data.readFromSyncNbt(new CompoundTag(), null);
        assertEquals(0, data.heavyReadyUntil);
        assertEquals(-100, data.lastSwingTick);
    }
}
