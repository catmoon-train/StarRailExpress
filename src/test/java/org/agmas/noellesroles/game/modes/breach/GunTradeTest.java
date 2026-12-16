package org.agmas.noellesroles.game.modes.breach;

import org.junit.jupiter.api.Test;

import static org.agmas.noellesroles.game.modes.breach.Arsenal.*;
import static org.junit.jupiter.api.Assertions.*;

class GunTradeTest {
    @Test void eachPaidGunRefundsExactlyOnce() {
        for (var gun : values()) {
            var old = gun.slot() == 0 ? new GunTrade.Gear(null, 0, 0) : new GunTrade.Gear(SPARK, 5, 9);
            var start = new GunTrade(old, null, gun.price);
            if (gun == SPARK) {
                assertSame(start, start.exchange(gun, true));
                continue;
            }
            var bought = start.exchange(gun, false);
            assertEquals(0, bought.cash());
            assertEquals(gun.price, bought.paid());
            assertSame(bought, bought.exchange(gun, false));
            var returned = bought.exchange(gun, true);
            assertEquals(start, returned);
            assertSame(returned, returned.exchange(gun, true));
        }
    }

    @Test void tradesKeepFirstSnapshotAndRequireTheExactGun() {
        var start = new GunTrade(new GunTrade.Gear(HOUND, 4, 31), null, 2900);
        assertSame(start, start.exchange(HOUND, true));
        var cheap = start.exchange(ZIP, false);
        assertEquals(1900, cheap.cash());
        assertSame(cheap, cheap.exchange(ECLIPSE, false));
        assertSame(cheap, cheap.exchange(CROWN, false));
        var rifle = cheap.exchange(RIFT, false);
        assertEquals(0, rifle.cash());
        assertSame(rifle, rifle.exchange(MIST, true));
        assertEquals(cheap, rifle.exchange(MIST, false).exchange(ZIP, false));
        assertEquals(start, rifle.exchange(RIFT, true));
        var pickup = new GunTrade(rifle.current(), null, rifle.cash());
        assertSame(pickup, pickup.exchange(RIFT, true));
        assertSame(pickup, pickup.exchange(ZIP, false));
    }
}
