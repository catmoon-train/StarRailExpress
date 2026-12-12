package org.agmas.noellesroles.role.vigilante;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class OdmScoutRulesTest {
    private static final Path JAVA = Path.of("src/main/java");
    private static final Path RESOURCES = Path.of("src/main/resources");

    @Test
    void transformScaleInterpolatesSmoothlyBetweenNormalAndMini() {
        assertEquals(OdmScoutPhysics.NORMAL_SCALE, OdmScoutPhysics.transformScale(0.0F, true), 1.0E-6D);
        assertEquals(OdmScoutPhysics.PLAYER_SCALE, OdmScoutPhysics.transformScale(1.0F, true), 1.0E-6D);
        double midToMini = OdmScoutPhysics.transformScale(0.5F, true);
        assertEquals(0.65D, midToMini, 1.0E-6D);

        assertEquals(OdmScoutPhysics.PLAYER_SCALE, OdmScoutPhysics.transformScale(0.0F, false), 1.0E-6D);
        assertEquals(OdmScoutPhysics.NORMAL_SCALE, OdmScoutPhysics.transformScale(1.0F, false), 1.0E-6D);
    }

    @Test
    void expandedHurtboxEnlargesTinyBoxAndKeepsCenter() {
        AABB tiny = AABB.ofSize(new Vec3(10.0D, 65.0D, -4.0D), 0.18D, 0.54D, 0.18D);
        AABB hurtbox = OdmScoutPhysics.expandedHurtbox(tiny);
        assertEquals(OdmScoutPhysics.HURTBOX_SIZE, hurtbox.getXsize(), 1.0E-6D);
        assertEquals(OdmScoutPhysics.HURTBOX_SIZE, hurtbox.getYsize(), 1.0E-6D);
        assertEquals(OdmScoutPhysics.HURTBOX_SIZE, hurtbox.getZsize(), 1.0E-6D);
        assertEquals(tiny.getCenter().x, hurtbox.getCenter().x, 1.0E-6D);
        assertEquals(tiny.getCenter().y, hurtbox.getCenter().y, 1.0E-6D);
        assertEquals(tiny.getCenter().z, hurtbox.getCenter().z, 1.0E-6D);
    }

    @Test
    void stepGasHandlesGrappleBoostHoldInfiniteAndClamping() {
        float normalGrapple = OdmScoutPhysics.stepGas(50.0F, true, false, false, false);
        float boostGrapple = OdmScoutPhysics.stepGas(50.0F, true, true, false, false);
        assertTrue(boostGrapple < normalGrapple);

        float afterInfinite = OdmScoutPhysics.stepGas(50.0F, true, true, false, true);
        assertEquals(50.0F, afterInfinite, 1.0E-5F);

        float clampedLow = OdmScoutPhysics.stepGas(0.1F, true, true, false, false);
        assertEquals(0.0F, clampedLow, 1.0E-5F);

        float groundRegen = OdmScoutPhysics.stepGas(20.0F, false, false, true, false);
        float airRegen = OdmScoutPhysics.stepGas(20.0F, false, false, false, false);
        assertTrue(groundRegen > airRegen);

        float clampedHigh = OdmScoutPhysics.stepGas(OdmScoutPhysics.MAX_GAS - 0.1F, false, false, true, false);
        assertEquals(OdmScoutPhysics.MAX_GAS, clampedHigh, 1.0E-5F);
    }

    @Test
    void agileSwingAndAirControlProvideSteerAndSpeedCaps() {
        Vec3 player = new Vec3(0.0D, 64.0D, 0.0D);
        Vec3 anchor = new Vec3(0.0D, 74.0D, 12.0D);
        Vec3 look = new Vec3(0.0D, 0.2D, 1.0D).normalize();

        Vec3 steerRight = OdmScoutPhysics.computeAgileSwingVelocity(
                Vec3.ZERO, player, anchor, look, 1.0F, 0.0F, false);
        assertTrue(steerRight.x < 0.0D);
        assertTrue(steerRight.y > 0.0D);

        Vec3 normalCapped = OdmScoutPhysics.computeAgileSwingVelocity(
                new Vec3(10.0D, 10.0D, 10.0D), player, anchor, look, 1.0F, 1.0F, false);
        assertTrue(normalCapped.length() <= OdmScoutPhysics.MAX_SWING_SPEED + 1.0E-6D);

        Vec3 boostCapped = OdmScoutPhysics.computeAgileSwingVelocity(
                new Vec3(10.0D, 10.0D, 10.0D), player, anchor, look, 0.0F, 1.0F, true);
        assertTrue(boostCapped.length() > OdmScoutPhysics.MAX_SWING_SPEED);
        assertTrue(boostCapped.length() <= OdmScoutPhysics.MAX_BOOST_SWING_SPEED + 1.0E-6D);

        Vec3 airSteered = OdmScoutPhysics.computeAirControlVelocity(
                new Vec3(0.0D, -0.8D, 0.0D), look, 1.0F, 1.0F);
        assertTrue(airSteered.x < 0.0D);
        assertTrue(airSteered.z > 0.0D);
        assertTrue(airSteered.y > -0.8D);
    }

    @Test
    void resolveBladeDamageScalesByAirSurgeAndSharpness() {
        assertEquals(5, OdmScoutPhysics.resolveBladeDamage(false, false, false));
        assertEquals(7, OdmScoutPhysics.resolveBladeDamage(true, false, false));
        assertEquals(10, OdmScoutPhysics.resolveBladeDamage(false, true, false));
        assertEquals(12, OdmScoutPhysics.resolveBladeDamage(true, true, true));
    }

    @Test
    void allFourMixinsAreRegisteredWithMethodLevelRemapOnly() throws Exception {
        String mixinJson = Files.readString(RESOURCES.resolve("noellesroles.mixins.json"));
        assertTrue(mixinJson.contains("\"roles.odm_scout.OdmScoutHitboxMixin\""));
        assertTrue(mixinJson.contains("\"roles.odm_scout.OdmScoutKnifeReachMixin\""));
        assertTrue(mixinJson.contains("\"client.roles.odm_scout.OdmScoutTravelMixin\""));
        assertTrue(mixinJson.contains("\"client.roles.odm_scout.OdmSwitchHandMixin\""));

        String hitboxMixin = Files.readString(
                JAVA.resolve("org/agmas/noellesroles/mixin/roles/odm_scout/OdmScoutHitboxMixin.java"));
        assertFalse(hitboxMixin.contains("remap = false"));

        String reachMixin = Files.readString(
                JAVA.resolve("org/agmas/noellesroles/mixin/roles/odm_scout/OdmScoutKnifeReachMixin.java"));
        assertTrue(reachMixin.contains("remap = true"));
        assertTrue(reachMixin.contains("remap = false"));
    }
}
