package io.wifi.starrailexpress.game.modes.funny.nianshou;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static io.wifi.starrailexpress.game.modes.funny.nianshou.NianShouRules.*;
import static org.junit.jupiter.api.Assertions.*;

class NianCombatFxTest {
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
