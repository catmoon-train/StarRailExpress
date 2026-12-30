package io.wifi.starrailexpress.game.modes.funny.nianshou;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

import static io.wifi.starrailexpress.game.modes.funny.nianshou.NianShouRules.*;
import static org.junit.jupiter.api.Assertions.*;

class NianInterruptTest {
    private static final UUID FIRST = new UUID(0, 1), SECOND = new UUID(0, 2), HUNTER = new UUID(0, 3);

    private static NianShouRules round() {
        return new NianShouRules(IntStream.rangeClosed(1, 12).mapToObj(i -> new UUID(0, i)).toList());
    }

    @Test void clawsAndRoarsResolveOnceAtContactNotOnInput() {
        for (Skill attack : List.of(Skill.CLAW, Skill.ROAR)) {
            var rules = round();
            int impact = attack == Skill.CLAW ? 5 : 8;
            assertEquals(0, rules.use(FIRST, attack, 0, attack.cooldown));
            for (int tick = 0; tick < impact; tick++) assertNull(rules.takeStrike(FIRST, tick));
            assertEquals(-1, rules.use(FIRST, Skill.CHARGE, impact - 1, Skill.CHARGE.cooldown));
            assertEquals(attack, rules.takeStrike(FIRST, impact));
            assertNull(rules.takeStrike(FIRST, impact));
            assertFalse(rules.interrupt(FIRST, Skill.SHOT, impact));
            assertNull(rules.takeStrike(FIRST, impact + 1));
        }
    }

    @Test void shotOnlyCancelsItsTargetAndDoesNotRefundCooldownOrStun() {
        for (Skill attack : List.of(Skill.CLAW, Skill.ROAR)) {
            var rules = round();
            int impact = attack == Skill.CLAW ? 5 : 8;
            for (var beast : rules.beasts) assertEquals(0, rules.use(beast, attack, 0, attack.cooldown));
            assertTrue(rules.interrupt(FIRST, Skill.SHOT, impact - 1));
            assertFalse(rules.interrupt(FIRST, Skill.SHOT, impact - 1));
            assertNull(rules.takeStrike(FIRST, impact));
            assertEquals(attack, rules.takeStrike(SECOND, impact));
            assertEquals(Phase.IDLE, rules.phase(FIRST, impact));
            assertEquals(attack.cooldown - impact, rules.use(FIRST, attack, impact, attack.cooldown));
            assertEquals(0, rules.use(FIRST, attack, attack.cooldown, attack.cooldown));
            assertEquals(attack, rules.takeStrike(FIRST, attack.cooldown + impact));
        }
    }

    @Test void dashInterruptionStopsFutureHitsButDoesNotErasePreviousOnes() {
        for (int tick : new int[]{0, 19, 20, 23, 27}) {
            var rules = round();
            for (var beast : rules.beasts) assertEquals(0, rules.use(beast, Skill.CHARGE, 0, 160));
            if (tick > 20) assertTrue(rules.allowHit(FIRST, HUNTER, Skill.CHARGE, 20));
            assertTrue(rules.interrupt(FIRST, Skill.SHOT, tick));
            assertEquals(Phase.IDLE, rules.phase(FIRST, tick));
            assertFalse(rules.allowHit(FIRST, new UUID(0, 4), Skill.CHARGE, Math.max(20, tick)));
            assertTrue(rules.allowHit(SECOND, HUNTER, Skill.CHARGE, Math.max(20, tick)));
            assertFalse(rules.interrupt(SECOND, Skill.SHOT, 28));
            assertEquals(132, rules.use(FIRST, Skill.CHARGE, 28, 160));
        }
    }

    @Test void stockCannotInterruptAnyAttackOrInheritUpgradedGunStats() {
        assertEquals(2, Skill.BASH.damage);
        assertEquals(24, Skill.BASH.cooldown);
        assertEquals(2.5, BASH_RANGE);
        for (var attack : List.of(Skill.CLAW, Skill.ROAR, Skill.CHARGE)) {
            var rules = round();
            assertEquals(0, rules.use(FIRST, attack, 0, attack.cooldown));
            assertTrue(rules.allowHit(HUNTER, FIRST, Skill.BASH, 2));
            assertFalse(rules.allowHit(HUNTER, new UUID(0, 4), Skill.BASH, 2));
            assertFalse(rules.allowHit(SECOND, FIRST, Skill.BASH, 2));
            assertFalse(rules.interrupt(FIRST, Skill.BASH, 2));
            if (attack == Skill.CHARGE) {
                assertFalse(rules.interrupt(FIRST, Skill.BASH, 21));
                assertTrue(rules.allowHit(FIRST, HUNTER, Skill.CHARGE, 22));
            } else assertEquals(attack, rules.takeStrike(FIRST, 8));
        }
        var eye = new Vec3(0, 1.6, 0);
        assertTrue(shotHit(eye, eye.add(0, 0, BASH_RANGE), new Vec3(0, 0, 3)).isPresent());
        assertTrue(shotHit(eye, eye.add(0, 0, 2), new Vec3(0, 0, 3)).isEmpty());
        assertTrue(shotHit(eye, eye.add(0, 0, BASH_RANGE), new Vec3(0, 0, 3.2)).isEmpty());
    }

    @Test void lastBulletAndPickupCannotBypassTheSameWeaponCooldown() {
        var rules = round();
        var gun = new NianGun();
        assertEquals(0, gun.ammo());
        assertTrue(gun.collect());
        for (int t = 0; t < 80; t += 20) {
            assertEquals(0, rules.use(HUNTER, Skill.SHOT, t, gun.cooldown()));
            assertTrue(gun.fire());
        }
        assertFalse(gun.fire());
        assertEquals(16, rules.use(HUNTER, Skill.BASH, 64, 24));
        assertEquals(0, rules.use(HUNTER, Skill.BASH, 80, 24));
        assertEquals(-1, rules.use(HUNTER, Skill.BASH, 80, 24));
        assertTrue(gun.collect());
        assertEquals(20, rules.use(HUNTER, Skill.SHOT, 84, gun.cooldown()));
        assertEquals(4, gun.ammo());
        assertEquals(0, rules.use(HUNTER, Skill.SHOT, 104, gun.cooldown()));
    }

    @Test void deathDisconnectAndFirecrackersDiscardQueuedDamage() {
        var rules = round();
        assertEquals(0, rules.use(FIRST, Skill.CLAW, 0, 24));
        assertEquals(0, rules.use(SECOND, Skill.ROAR, 0, 240));
        rules.onZero(FIRST).run();
        rules.retire(SECOND);
        assertNull(rules.takeStrike(FIRST, 5));
        assertNull(rules.takeStrike(SECOND, 8));
        var next = round();
        assertEquals(0, next.use(FIRST, Skill.ROAR, 0, 240));
        assertTrue(next.startle(FIRST, 1));
        assertFalse(next.interrupt(FIRST, Skill.SHOT, 2));
        assertEquals(Phase.STUN, next.phase(FIRST, 3));
        assertNull(next.takeStrike(FIRST, 8));
        assertNull(next.takeStrike(FIRST, 45));
    }
}
