package org.agmas.noellesroles.game.dragon;

import io.wifi.starrailexpress.api.data.RoleDataContext;
import net.minecraft.nbt.CompoundTag;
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

    @Test void riderKillsPayNinetyPercentButOtherIncomeIsNotReduced() {
        assertEquals(90, DragonRules.riderIncome(100, true));
        assertEquals(18, DragonRules.riderIncome(20, true));
        assertEquals(20, DragonRules.riderIncome(20, false));
        assertEquals(1, DragonRules.riderIncome(1, false));
        assertEquals(6, DragonRules.riderIncome(7, true));
        assertEquals(0, DragonRules.riderIncome(1, true));
    }

    @Test void soloDragonGetsOneFreshShieldAndLongerClawCooldown() {
        var dragon = new DragonData(new RoleDataContext(null, null, null, null));
        dragon.smokeUntil = dragon.jawUntil = 100;
        DragonFlight.beginFlight(null, dragon);
        assertTrue(dragon.flying);
        assertEquals(0, dragon.smokeUntil);
        assertEquals(0, dragon.jawUntil);
        assertTrue(dragon.shield.absorb());
        assertFalse(dragon.shield.absorb());
        assertEquals(30 * 20, DragonRules.clawCooldown(false));
        assertEquals(50 * 20, DragonRules.clawCooldown(true));
        assertEquals(400, DragonRules.SOLO_PSYCHO_COST);
    }

    @Test void onlyDistantDragonNeedsOneSecondWindup() {
        assertFalse(DragonRules.needsSummon(36));
        assertTrue(DragonRules.needsSummon(36.001));
        assertTrue(DragonRules.needsSummon(40000));
        assertEquals(20, DragonRules.PSYCHO_DELAY);
    }

    @Test void revivalAidStopsWhenAffordableOrAlreadyReviving() {
        assertEquals(150, DragonRules.REVIVE_COST);
        assertEquals(100, DragonRules.AID_INTERVAL);
        assertEquals(5, DragonRules.AID_AMOUNT);
        assertTrue(DragonRules.needsAid(149, true, false));
        assertFalse(DragonRules.needsAid(150, true, false));
        assertFalse(DragonRules.needsAid(0, false, false));
        assertFalse(DragonRules.needsAid(0, true, true));
    }

    @Test void syncClearsWindupAndRevivalWithoutCreatingABond() {
        var data = new DragonData(new RoleDataContext(null, null, null, null));
        var tag = new CompoundTag();
        tag.putLong("PsychoAt", 120);
        tag.putLong("Revive", 600);
        tag.putBoolean("MateDead", true);
        data.readFromSyncNbt(tag, null);
        assertTrue(data.preparing());
        assertNull(data.mate);
        var copy = new CompoundTag();
        data.writeToSyncNbt(copy, null);
        assertTrue(copy.getBoolean("MateDead"));
        data.readFromSyncNbt(new CompoundTag(), null);
        assertFalse(data.preparing());
        assertEquals(0, data.reviveAt);
        copy = new CompoundTag();
        data.writeToSyncNbt(copy, null);
        assertFalse(copy.getBoolean("MateDead"));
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
        assertEquals(0, DragonFlight.steer(Vec3.ZERO, 0, 0, 0, 1, false, 30).y);
        assertEquals(0, DragonFlight.steer(Vec3.ZERO, 0, 0, 0, 0, false, 40).y);
        assertTrue(DragonFlight.steer(Vec3.ZERO, 0, 0, 0, -1, false, 30).y < 0);
        assertEquals(0, DragonFlight.steer(Vec3.ZERO, 0, 0, 0, 1, false, 10, 120, 120).y);
        assertTrue(DragonFlight.steer(Vec3.ZERO, 0, 0, 0, -1, false, 10, 120, 120).y < 0);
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

    @Test void altitudeLimitStopsClimbingWithoutForcingDescent() {
        assertEquals(30.0, DragonRules.MAX_FLIGHT_HEIGHT);
        assertEquals(.5, DragonRules.verticalSpeed(8, .5));
        assertEquals(.25, DragonRules.verticalSpeed(29.75, .5));
        assertEquals(0, DragonRules.verticalSpeed(30, .5));
        assertEquals(-.4, DragonRules.verticalSpeed(30, -.4));
        assertEquals(0, DragonRules.verticalSpeed(30.25, 0));
        assertEquals(0, DragonRules.verticalSpeed(40, .5));
        assertEquals(0, DragonRules.verticalSpeed(40, 0));
        assertEquals(-.4, DragonRules.verticalSpeed(40, -.4));

        double soloMax = DragonRules.maxFeetY(130, 320, 1.8, false, 0, 0);
        assertEquals(129.75, soloMax, 1e-6);
        double riderMax = DragonRules.maxFeetY(130, 320, 1.8, true, 1.2, 1.8);
        assertEquals(128.5, riderMax, 1e-6);
        assertEquals(128.5 + 1.2, riderMax + 1.2, 1e-6);
        assertTrue(riderMax + 1.2 < 130);
        assertEquals(316.9, DragonRules.maxFeetY(400, 320, 1.8, true, 1.2, 1.8), 1e-6);
        assertEquals(318.15, DragonRules.maxFeetY(Double.POSITIVE_INFINITY, 320, 1.8, false, 0, 0), 1e-6);

        assertEquals(.25, DragonRules.verticalSpeed(10, 128.25, riderMax, .5), 1e-6);
        assertEquals(0, DragonRules.verticalSpeed(10, 128.5, riderMax, .5));
        assertEquals(0, DragonRules.verticalSpeed(10, 130, riderMax, 0));
        assertEquals(0, DragonRules.verticalSpeed(10, 130, riderMax, .5));
        assertEquals(-.4, DragonRules.verticalSpeed(10, 130, riderMax, -.4));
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
