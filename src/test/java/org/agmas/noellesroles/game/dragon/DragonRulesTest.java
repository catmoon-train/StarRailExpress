package org.agmas.noellesroles.game.dragon;

import io.wifi.starrailexpress.api.data.RoleDataContext;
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

    @Test void newFlightClearsPreviousSmokeAndRenewsOneSharedShield() {
        var rider = new DragonData(new RoleDataContext(null, null, null, null));
        var dragon = new DragonData(new RoleDataContext(null, null, null, null));
        DragonFlight.beginFlight(rider, dragon);
        assertTrue(dragon.shield.absorb());
        assertFalse(rider.shield.absorb());

        // 第一次飞行中化烟，落地黑烟尚未结束便再次开启疯魔。
        rider.smokeUntil = dragon.smokeUntil = 100;
        rider.flying = dragon.flying = false;
        DragonFlight.beginFlight(rider, dragon);
        assertTrue(rider.flying && dragon.flying);
        assertEquals(0, rider.smokeUntil);
        assertEquals(0, dragon.smokeUntil);
        assertTrue(rider.shield.absorb());
        assertFalse(dragon.shield.absorb());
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
        Vec3 drift = new Vec3(.8, 0, -.8);
        for (int tick = 0; tick < 4; tick++) drift = DragonFlight.steer(drift, 0, 0, 0, 0, false, 5);
        assertEquals(Vec3.ZERO, drift);
        assertTrue(DragonFlight.steer(Vec3.ZERO, 0, 1, 0, 0, true, 5).z > forward.z);
        assertEquals(0, DragonFlight.steer(Vec3.ZERO, 0, 0, 0, 1, false, 15).y);
        assertTrue(DragonFlight.steer(Vec3.ZERO, 0, 0, 0, -1, false, 15).y < 0);
    }

    @Test void flightLiftsOffAndHoversWithoutHoldingJump() {
        Vec3 falling = new Vec3(0, -.9, 0);
        assertEquals(Vec3.ZERO, DragonFlight.steer(falling, 0, 0, 0, 0, false, 8));
        assertTrue(DragonFlight.steer(falling, 0, 0, 0, 0, false, 0).y > 0);
        assertTrue(DragonFlight.steer(Vec3.ZERO, 0, 0, 0, -1, false, .6).y < 0);
        double height = 0;
        Vec3 velocity = Vec3.ZERO;
        for (int i = 0; i < 60; i++) {
            velocity = DragonFlight.steer(velocity, 0, 0, 0, 0, false, height);
            height += velocity.y;
        }
        assertTrue(height >= 1 && height <= 1.5);
        assertEquals(Vec3.ZERO, velocity);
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
            // 只用单一组合条件（BIGMAP + CAN_JUMP），不额外占用 specialMapRole
            assertEquals(MapSpecialFeatures.ALL, role.getSpecialMapRole());
            assertTrue(role.hasMapSpawnRestriction());
        }
    }

    @Test void dragonOnlySpawnsOnBigJumpableMaps() {
        assertTrue(DragonRole.isSupportedMap(java.util.Set.of(MapSpecialFeatures.BIGMAP, MapSpecialFeatures.CAN_JUMP)));
        assertFalse(DragonRole.isSupportedMap(java.util.Set.of(MapSpecialFeatures.CAN_JUMP)));
        assertFalse(DragonRole.isSupportedMap(java.util.Set.of(MapSpecialFeatures.BIGMAP)));
        assertFalse(DragonRole.isSupportedMap(java.util.Set.of(MapSpecialFeatures.UNDERWATER, MapSpecialFeatures.CAN_JUMP)));
        assertFalse(DragonRole.isSupportedMap(null));
    }
}
