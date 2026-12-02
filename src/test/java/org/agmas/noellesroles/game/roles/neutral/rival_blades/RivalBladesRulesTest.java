package org.agmas.noellesroles.game.roles.neutral.rival_blades;

import io.wifi.starrailexpress.game.GameUtils;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RivalBladesRulesTest {

    @Test
    void resolveOverflowDamage_nonLethalLeavesShieldsIntact() {
        var r = RivalBladesRules.resolveOverflowDamage(20, 20, 5, 7);
        assertFalse(r.died());
        assertEquals(13, r.newHp());
        assertEquals(0, r.shieldsBroken());
        assertEquals(5, r.remainingShields());
    }

    @Test
    void resolveOverflowDamage_exactDepletionBreaksOneShieldAndRestoresFullHealth() {
        var r = RivalBladesRules.resolveOverflowDamage(8, 20, 3, 8);
        assertFalse(r.died());
        assertEquals(20, r.newHp());
        assertEquals(1, r.shieldsBroken());
        assertEquals(2, r.remainingShields());
    }

    @Test
    void resolveOverflowDamage_40DamageOnFullHealthBreaksTwoShields() {
        var r = RivalBladesRules.resolveOverflowDamage(20, 20, 5, 40);
        assertFalse(r.died());
        assertEquals(20, r.newHp());
        assertEquals(2, r.shieldsBroken());
        assertEquals(3, r.remainingShields());
    }

    @Test
    void resolveOverflowDamage_overflowCarriesIntoRestoredHealthAndSubsequentShields() {
        // 5/20 HP, 25 dmg -> 5 clears HP (1st shield broken -> 20 HP), remaining 20 clears 2nd shield -> 20 HP
        var r1 = RivalBladesRules.resolveOverflowDamage(5, 20, 5, 25);
        assertFalse(r1.died());
        assertEquals(20, r1.newHp());
        assertEquals(2, r1.shieldsBroken());
        assertEquals(3, r1.remainingShields());

        // 5/20 HP, 30 dmg -> breaks 2 shields and leaves 15/20 HP
        var r2 = RivalBladesRules.resolveOverflowDamage(5, 20, 5, 30);
        assertFalse(r2.died());
        assertEquals(15, r2.newHp());
        assertEquals(2, r2.shieldsBroken());
        assertEquals(3, r2.remainingShields());
    }

    @Test
    void resolveOverflowDamage_diesWhenShieldsExhausted() {
        var r = RivalBladesRules.resolveOverflowDamage(10, 20, 1, 35);
        assertTrue(r.died());
        assertEquals(0, r.newHp());
        assertEquals(1, r.shieldsBroken());
        assertEquals(0, r.remainingShields());

        var rNoShield = RivalBladesRules.resolveOverflowDamage(6, 20, 0, 6);
        assertTrue(rNoShield.died());
        assertEquals(0, rNoShield.newHp());
        assertEquals(0, rNoShield.shieldsBroken());
    }

    @Test
    void outOfCombatDecayRespectsTwoMinuteGraceAndIntervals() {
        // 开局前两分钟内不扣血
        assertFalse(RivalBladesRules.shouldApplyDecay(0L, 600));
        assertFalse(RivalBladesRules.shouldApplyDecay(2399L, 800));

        // 2 分钟后：脱战未满 30 秒不触发
        assertFalse(RivalBladesRules.shouldApplyDecay(2400L, 599));
        // 满 30s 及随后每 10s 触发
        assertTrue(RivalBladesRules.shouldApplyDecay(2400L, 600));
        assertFalse(RivalBladesRules.shouldApplyDecay(2500L, 700));
        assertTrue(RivalBladesRules.shouldApplyDecay(2600L, 800));
        assertTrue(RivalBladesRules.shouldApplyDecay(2800L, 1000));
    }

    @Test
    void unlockTiersAndScalingMatchProgression() {
        assertEquals(0, RivalBladesRules.unlockTierForTicks(0L));
        assertEquals(1, RivalBladesRules.unlockTierForTicks(RivalBladesRules.TIER_DODGE_TICKS));
        assertEquals(2, RivalBladesRules.unlockTierForTicks(RivalBladesRules.TIER_ATTACK_SPEED_TICKS));
        assertEquals(3, RivalBladesRules.unlockTierForTicks(RivalBladesRules.TIER_SHORT_STAGGER_TICKS));
        assertEquals(4, RivalBladesRules.unlockTierForTicks(RivalBladesRules.TIER_HEAVY_STRIKE_TICKS));
        assertEquals(5, RivalBladesRules.unlockTierForTicks(RivalBladesRules.TIER_OVERDRIVE_TICKS));

        assertEquals(24, RivalBladesRules.scaledStaggerTicks(24, 1));
        assertEquals(12, RivalBladesRules.scaledStaggerTicks(24, 3));
        assertTrue(RivalBladesRules.scaledStaggerTicks(24, 5) < 12);
        assertTrue(RivalBladesRules.attackSpeedBonusForTier(2) > 0.0D);
        assertTrue(RivalBladesRules.attackSpeedBonusForTier(5) > RivalBladesRules.attackSpeedBonusForTier(2));
    }

    @Test
    void independentNeutralVictoryMatchesExpectedStatuses() {
        assertTrue(RivalBladesRules.isIndependentNeutralVictory(GameUtils.WinStatus.NIAN_SHOU, null));
        assertTrue(RivalBladesRules.isIndependentNeutralVictory(GameUtils.WinStatus.CUSTOM, "pelican"));
        assertTrue(RivalBladesRules.isIndependentNeutralVictory(GameUtils.WinStatus.KILLERS, "infected"));
        assertFalse(RivalBladesRules.isIndependentNeutralVictory(GameUtils.WinStatus.KILLERS, null));
        assertFalse(RivalBladesRules.isIndependentNeutralVictory(GameUtils.WinStatus.PASSENGERS, null));
        assertFalse(RivalBladesRules.isIndependentNeutralVictory(GameUtils.WinStatus.NONE, null));
    }

    @Test
    void refugeeStateSuspendsAndResumesAdventureMode() {
        var state = new RivalBladesRefugeeState();
        assertEquals(RivalBladesRefugeeState.Action.SUSPEND,
                state.update(true, true, true, false, 2));
        assertTrue(state.pending());
        assertEquals(2, state.returnGameType());

        // 亡命徒仍在期间即使外部切回存活也继续压制
        assertEquals(RivalBladesRefugeeState.Action.SUSPEND,
                state.update(true, true, true, false, 0));
        assertEquals(2, state.returnGameType());

        // 亡命徒失败后若仍为旁观则恢复原模式
        assertEquals(RivalBladesRefugeeState.Action.RESUME,
                state.update(true, false, false, true, 3));
        assertFalse(state.pending());
    }

    @Test
    void initialShieldsCurveExceeds150PercentAndScalesDownWithPlayerCount() {
        for (int n : new int[]{4, 8, 12, 18, 24, 30}) {
            int shields = RivalBladesRules.initialShields(n);
            assertTrue((double) shields / n > 1.5D, "n=" + n + " shields=" + shields);
        }
        double lowRatio = (double) RivalBladesRules.initialShields(6) / 6.0D;
        double highRatio = (double) RivalBladesRules.initialShields(24) / 24.0D;
        assertTrue(lowRatio > highRatio);
    }
}
