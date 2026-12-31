package io.wifi.starrailexpress.game.modes.funny.nianshou;

import io.wifi.starrailexpress.game.modes.funny.nianshou.NianCombatFx.Impact;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static io.wifi.starrailexpress.game.modes.funny.nianshou.NianShouRules.*;
import static org.junit.jupiter.api.Assertions.*;

class NianCombatFxTest {
    @Test void onlyClawAndShotHaveDirectionalVictimFeedbackAndRolesCannotBeSwapped() {
        assertEquals(Impact.CLAW, Impact.decode(1));
        assertEquals(Impact.SHOT, Impact.decode(2));
        for (Skill skill : Skill.values()) {
            var impact = Impact.of(skill);
            assertSame(impact, Impact.decode(impact.code));
            assertTrue(impact.accepts(skill.beast, false));
            assertFalse(impact.accepts(skill.beast, true));
            if (skill == Skill.CLAW || skill == Skill.SHOT) {
                assertTrue(impact.accepts(!skill.beast, true));
                assertFalse(impact.accepts(!skill.beast, false));
            } else {
                assertEquals(Impact.GENERIC, impact);
                assertFalse(impact.accepts(!skill.beast, true));
            }
        }
        for (float code : new float[]{-1, .5f, 3, Float.NaN, Float.POSITIVE_INFINITY}) assertNull(Impact.decode(code));
    }

    @Test void victimReceivesOnlyAUnitBearingEvenAtDifferentElevationsOrPointBlank() {
        var victim = new Vec3(30, 80, -10);
        var near = NianCombatFx.incoming(victim.add(-3, 5, 4), victim, 0);
        var far = NianCombatFx.incoming(victim.add(-30, -5, 40), victim, 90);
        assertEquals(-.6, near.x, 1e-6);
        assertEquals(.8, near.z, 1e-6);
        assertEquals(0, near.y, 1e-6);
        assertEquals(0, near.distanceTo(far), 1e-6);
        var overlap = NianCombatFx.incoming(victim, victim, 90);
        assertEquals(1, overlap.x, 1e-4);
        assertEquals(1, overlap.length(), 1e-4);
    }

    @Test
    void alternatingClawsArePerRoundAndDoNotRequireContact() {
        var fx = new NianCombatFx();
        assertEquals("claw", fx.nextClaw());
        assertFalse(fx.claimFeedback(Skill.CLAW, false));
        assertEquals("claw_left", fx.nextClaw());
        assertTrue(fx.claimFeedback(Skill.CLAW, true));
        assertFalse(fx.claimFeedback(Skill.ROAR, false));
        assertEquals("claw", fx.nextClaw());
        assertEquals("claw", new NianCombatFx().nextClaw());
    }

    @Test
    void onlyFirstActualDashHitConfirmsEvenWithDifferentTargetsAcrossTicks() {
        UUID beast = new UUID(0, 1), a = new UUID(0, 2), b = new UUID(0, 3);
        var rules = new NianShouRules(List.of(beast, a, b));
        var fx = new NianCombatFx();
        for (long start : new long[]{0, Skill.CHARGE.cooldown}) {
            assertEquals(0, rules.use(beast, Skill.CHARGE, start, Skill.CHARGE.cooldown));
            fx.beginCharge(start);
            long dash = start + WINDUP;
            assertFalse(fx.claimFeedback(Skill.CHARGE, rules.allowHit(beast, a, Skill.CHARGE, dash - 1)));
            assertTrue(fx.claimFeedback(Skill.CHARGE, rules.allowHit(beast, a, Skill.CHARGE, dash)));
            assertFalse(fx.claimFeedback(Skill.CHARGE, rules.allowHit(beast, a, Skill.CHARGE, dash + 1)));
            boolean second = rules.allowHit(beast, b, Skill.CHARGE, dash + DASH - 1);
            assertTrue(second);
            assertFalse(fx.claimFeedback(Skill.CHARGE, second));
        }
        assertTrue(new NianCombatFx().claimFeedback(Skill.CHARGE, true));
    }
}
