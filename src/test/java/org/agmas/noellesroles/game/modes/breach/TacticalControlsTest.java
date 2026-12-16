package org.agmas.noellesroles.game.modes.breach;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TacticalControlsTest {
    @Test void pingsRoundTripAcrossEachCornerAndType() {
        for (var type : TacticalPing.values()) {
            for (int x : new int[]{0,1,127,255}) for (int z : new int[]{0,130,255}) {
                int packed = type.pack(x,z);
                assertSame(type,TacticalPing.type(packed));
                assertEquals(x,TacticalPing.x(packed));
                assertEquals(z,TacticalPing.z(packed));
            }
        }
        assertNull(TacticalPing.type(6<<16));
        assertNull(TacticalPing.type(-4));
        assertNull(TacticalPing.type(TacticalPing.CLEAR));
        assertSame(TacticalPing.LOOK,TacticalPing.type(TacticalPing.QUICK));
        assertSame(TacticalPing.DANGER,TacticalPing.type(TacticalPing.QUICK_DANGER));
        assertThrows(IllegalArgumentException.class, () -> TacticalPing.GROUP.pack(256,0));
        assertThrows(IllegalArgumentException.class, () -> TacticalPing.GROUP.pack(0,-1));
    }

    @Test void equipDelayUsesSixTicksAndRestartsOnlyOnChange() {
        var draw = new EquipDelay();
        var first = new Object();
        var second = new Object();
        draw.reset(first);
        assertEquals(0,draw.remaining(5));
        assertTrue(draw.observe(second,6));
        assertEquals(6,draw.remaining(6));
        assertFalse(draw.observe(second,10));
        assertEquals(1,draw.remaining(11));
        assertEquals(0,draw.remaining(12));
        assertTrue(draw.observe(first,15));
        assertTrue(draw.observe(second,15));
        assertEquals(6,draw.remaining(15));
        draw.reset(first);
        assertEquals(0,draw.remaining(15));
    }

    @Test void movementFollowsEquippedModel() {
        for (var gun : Arsenal.values()) {
            assertEquals(gun.kind.movement,Arsenal.moveFactor(gun.model()));
            assertTrue(gun.kind.movement < .9f);
        }
        assertEquals(.8f,Arsenal.Kind.RIFLE.movement);
        assertTrue(Arsenal.Kind.HEAVY.movement < Arsenal.Kind.SIDE.movement);
    }
}
