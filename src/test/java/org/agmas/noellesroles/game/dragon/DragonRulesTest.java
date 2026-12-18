package org.agmas.noellesroles.game.dragon;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import io.wifi.starrailexpress.api.AreasSettingUtils.MapSpecialFeatures;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DragonRulesTest {
    @Test void summonProtectsExactlyTwentyTicksOnEitherSideOfHit() {
        assertTrue(DragonRules.covers(80, 100));
        assertTrue(DragonRules.covers(100, 100));
        assertTrue(DragonRules.covers(120, 100));
        assertFalse(DragonRules.covers(79, 100));
        assertFalse(DragonRules.covers(121, 100));
    }

    @Test void bothPartnersCanBlockOnlyOneHitPerFlight() {
        var rider = new DragonRules.Shield();
        var dragon = rider;
        assertTrue(dragon.absorb());
        assertFalse(rider.absorb());
        assertFalse(dragon.intact());
        assertTrue(new DragonRules.Shield().intact());
    }

    @Test void bondedKillsPaySixtyPercentButOtherIncomeIsNotReduced() {
        assertEquals(60, DragonRules.riderIncome(100, true));
        assertEquals(12, DragonRules.riderIncome(20, true));
        assertEquals(20, DragonRules.riderIncome(20, false));
        assertEquals(1, DragonRules.riderIncome(1, false));
        assertEquals(4, DragonRules.riderIncome(7, true));
        assertEquals(0, DragonRules.riderIncome(1, true));
    }

    @Test void flightSteeringBrakesReversesAndLimitsDiagonalSpeed() {
        Vec3 forward = DragonFlight.steer(Vec3.ZERO, 0, 1, 0, 0, false, 5);
        Vec3 diagonal = DragonFlight.steer(Vec3.ZERO, 0, 1, 1, 0, false, 5);
        assertEquals(forward.length(), diagonal.length(), 1e-6);
        assertTrue(DragonFlight.steer(Vec3.ZERO, 90, 1, 0, 0, false, 5).x < 0);
        assertTrue(DragonFlight.steer(forward, 0, -1, 0, 0, false, 5).z < 0);
        assertTrue(DragonFlight.steer(forward, 0, 0, 0, 0, false, 5).length() < forward.length() / 4);
        assertTrue(DragonFlight.steer(Vec3.ZERO, 0, 1, 0, 0, true, 5).z > forward.z);
        assertEquals(0, DragonFlight.steer(Vec3.ZERO, 0, 0, 0, 1, false, 15).y);
        assertTrue(DragonFlight.steer(Vec3.ZERO, 0, 0, 0, -1, false, 15).y < 0);
    }

    @Test void altitudeLimitStopsClimbingButAllowsDescent() {
        assertEquals(.5, DragonRules.verticalSpeed(8, .5));
        assertEquals(.25, DragonRules.verticalSpeed(14.75, .5));
        assertEquals(0, DragonRules.verticalSpeed(15, .5));
        assertEquals(-.4, DragonRules.verticalSpeed(15, -.4));
        assertEquals(-.25, DragonRules.verticalSpeed(15.25, 0));
        assertEquals(-.65, DragonRules.verticalSpeed(30, .5));
    }

    @Test void bothRolesRequireMoreThanEighteenPlayers() {
        for (boolean boy : new boolean[] {true, false}) {
            var role = new DragonRole(ResourceLocation.fromNamespaceAndPath("noellesroles",
                    boy ? "dragon_boy" : "evil_dragon"), boy);
            assertEquals(19, role.spawnInfo.minEnabledPlayer);
            assertEquals(MapSpecialFeatures.CAN_JUMP, role.getSpecialMapRole());
        }
    }
}
