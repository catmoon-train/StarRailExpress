package org.agmas.noellesroles.game.modes.biohazard.session;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class BioTemporaryShieldsTest {
    @Test
    void expirationOnlyRemovesUnspentTemporaryHealth() {
        var shields = new BioTemporaryShields();
        shields.add(100, 1);
        var hit = shields.damage(31, 20, 1, 12);
        assertEquals(19, hit.newHp());
        assertEquals(0, hit.shieldsBroken());
        assertEquals(0, shields.reconcile(Map.of(100L, 1), hit.newHp(), 20));
        assertEquals(8, shields.reconcile(Map.of(), hit.newHp(), 20));
        assertTrue(shields.isEmpty());
    }

    @Test
    void earliestShieldBreaksFirstAndRemainingDamageReachesPermanentLayers() {
        var shields = new BioTemporaryShields();
        shields.add(200, 1);
        shields.add(100, 1);
        var hit = shields.damage(80, 20, 3, 28);
        assertEquals(52, hit.newHp());
        assertEquals(1, hit.shieldsBroken());
        assertEquals(0, shields.reconcile(Map.of(200L, 1), hit.newHp(), 40));
        var next = shields.damage(hit.newHp(), 20, 2, 35);
        assertEquals(17, next.newHp());
        assertEquals(2, next.shieldsBroken());
        assertEquals(0, next.shieldsAfter());
        assertTrue(shields.isEmpty());
    }
}
