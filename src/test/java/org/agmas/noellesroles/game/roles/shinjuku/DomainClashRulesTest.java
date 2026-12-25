package org.agmas.noellesroles.game.roles.shinjuku;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DomainClashRulesTest {
    @Test void splitUsesActualFloorAreaAndMirrors() {
        assertEquals(0, DomainClashRules.chord(.5), 1e-8);
        assertEquals(0.264932, DomainClashRules.chord(2.0 / 3), 1e-5);
        assertEquals(-0.491862, DomainClashRules.chord(.2), 1e-5);
        assertEquals(0.491862, DomainClashRules.chord(.8), 1e-5);
        assertEquals(-1, DomainClashRules.chord(0));
        assertEquals(1, DomainClashRules.chord(1));
    }

    @Test void counterCastIgnoresRangeAndFortiethTickBreaks() {
        var d = new DomainClashRules();
        assertFalse(d.open(2, 13, 300));
        assertFalse(d.open(1, 15, 199));
        assertTrue(d.open(1, 15, 200));
        assertFalse(d.open(1, 15, 200));
        for (int i = 0; i < 24; i++) d.tick(80, 20);
        assertTrue(d.open(2, 16, 200));
        for (int i = 0; i < 39; i++) d.tick(80, 20);
        assertEquals(39, d.pressure);
        assertEquals(DomainClashRules.CLASH, d.phase);
        assertTrue(d.home(1, 0));
        d.tick(80, 21);
        assertEquals(0, d.pressure);
        d.tick(80, 20);
        d.tick(70, 20);
        assertEquals(0, d.pressure);
        for (int i = 0; i < 40; i++) d.tick(20, 80);
        assertEquals(DomainClashRules.SURE, d.phase);
        assertEquals(2, d.owner);
        assertEquals(90, d.remaining);
        for (int i = 0; i < 89; i++) d.tick(20, 80);
        assertEquals(DomainClashRules.SURE, d.phase);
        d.tick(20, 80);
        assertEquals(DomainClashRules.BURN, d.phase);
        assertFalse(d.open(1, 5, 200));
        for (int i = 0; i < 100; i++) d.tick(20, 80);
        assertTrue(d.open(2, 12, 200));
    }

    @Test void unansweredAndTimeoutAreDifferent() {
        var d = new DomainClashRules();
        d.open(2, 12, 200);
        for (int i = 0; i < 25; i++) d.tick(80, 40);
        assertEquals(12, d.radius);
        assertEquals(DomainClashRules.SURE, d.phase);
        assertEquals(90, d.remaining);
        assertFalse(d.open(1, 8, 200));
        d = new DomainClashRules();
        d.open(2, 1, 200);
        d.open(1, 1, 200);
        assertEquals(15, d.radius);
        for (int i = 0; i < 269; i++) d.tick(80, 40);
        assertEquals(DomainClashRules.CLASH, d.phase);
        d.tick(80, 40);
        assertEquals(DomainClashRules.BURN, d.phase);
        assertEquals(0, d.owner);
    }

    @Test void sukunaCannotMoveOnlyDuringUnansweredUnlimitedVoid() {
        var d = new DomainClashRules();
        assertFalse(d.voidLocked(1));
        assertTrue(d.open(2, 12, 200));
        assertFalse(d.voidLocked(1));
        for (int i = 0; i < 25; i++) d.tick(80, 40);
        assertEquals(DomainClashRules.SURE, d.phase);
        assertEquals(2, d.owner);
        assertTrue(d.voidLocked(1));
        assertFalse(d.voidLocked(2));
        for (int i = 0; i < DomainClashRules.SURE_TICKS - 1; i++) d.tick(80, 40);
        assertEquals(1, d.remaining);
        assertTrue(d.voidLocked(1));
        assertFalse(d.voidLocked(2));
        d.tick(80, 40);
        assertEquals(DomainClashRules.BURN, d.phase);
        assertFalse(d.voidLocked(1));

        var clash = new DomainClashRules();
        assertTrue(clash.open(2, 12, 200));
        assertTrue(clash.open(1, 12, 200));
        assertEquals(DomainClashRules.CLASH, clash.phase);
        assertFalse(clash.voidLocked(1));

        assertFalse(DomainClashRules.voidLocked(1, DomainClashRules.SURE, 1));
        assertFalse(DomainClashRules.voidLocked(2, DomainClashRules.SURE, 1));
    }
}
