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
    void transformScaleInterpolatesBetweenNormalAndShrunkMiniScale() {
        assertTrue(OdmScoutPhysics.PLAYER_SCALE > 0 && OdmScoutPhysics.PLAYER_SCALE < OdmScoutPhysics.NORMAL_SCALE);
        assertEquals(OdmScoutPhysics.NORMAL_SCALE, OdmScoutPhysics.transformScale(0.0F, true), 1.0E-6D);
        assertEquals(OdmScoutPhysics.PLAYER_SCALE, OdmScoutPhysics.transformScale(1.0F, true), 1.0E-6D);
        double midpoint = (OdmScoutPhysics.NORMAL_SCALE + OdmScoutPhysics.PLAYER_SCALE) / 2;
        assertEquals(midpoint, OdmScoutPhysics.transformScale(0.5F, true), 1.0E-6D);
        assertEquals(midpoint, OdmScoutPhysics.transformScale(0.5F, false), 1.0E-6D);

        assertEquals(OdmScoutPhysics.PLAYER_SCALE, OdmScoutPhysics.transformScale(0.0F, false), 1.0E-6D);
        assertEquals(OdmScoutPhysics.NORMAL_SCALE, OdmScoutPhysics.transformScale(1.0F, false), 1.0E-6D);
    }

    @Test
    void expandedHurtboxEnlargesTinyBoxAndKeepsCenter() {
        double size = OdmScoutPhysics.HURTBOX_SIZE / 2;
        AABB tiny = AABB.ofSize(new Vec3(10, 65, -4), size, size, size);
        AABB hurtbox = OdmScoutPhysics.expandedHurtbox(tiny);
        assertEquals(OdmScoutPhysics.HURTBOX_SIZE, hurtbox.getXsize(), 1.0E-6D);
        assertEquals(OdmScoutPhysics.HURTBOX_SIZE, hurtbox.getYsize(), 1.0E-6D);
        assertEquals(OdmScoutPhysics.HURTBOX_SIZE, hurtbox.getZsize(), 1.0E-6D);
        assertEquals(tiny.getCenter().x, hurtbox.getCenter().x, 1.0E-6D);
        assertEquals(tiny.getCenter().y, hurtbox.getCenter().y, 1.0E-6D);
        assertEquals(tiny.getCenter().z, hurtbox.getCenter().z, 1.0E-6D);
    }

    @Test
    void gasCostsAreAffordableAndGrappleDrainRespectsLimits() {
        float capacity = OdmScoutPhysics.MAX_GAS;
        for (float cost : new float[] {OdmScoutPhysics.LAUNCH_GAS_COST, OdmScoutPhysics.SURGE_GAS_COST,
                OdmScoutPhysics.BLADE_DANCE_GAS_COST}) {
            assertTrue(cost >= 0 && cost <= capacity, "满瓦斯应能支付单次技能消耗");
        }
        float gas = capacity / 2;
        float drain = OdmScoutPhysics.GRAPPLE_GAS_DRAIN_PER_TICK;
        float boosted = drain + OdmScoutPhysics.BOOST_HOLD_EXTRA_DRAIN;
        assertTrue(drain > 0 && boosted >= drain);
        assertEquals(Math.max(0, gas - drain), OdmScoutPhysics.stepGas(gas, true, false, false, false), 1e-5F);
        assertEquals(Math.max(0, gas - boosted), OdmScoutPhysics.stepGas(gas, true, true, false, false), 1e-5F);
        assertEquals(gas, OdmScoutPhysics.stepGas(gas, true, true, false, true));
        assertEquals(0F, OdmScoutPhysics.stepGas(0F, true, true, false, false));
        assertEquals(capacity, OdmScoutPhysics.stepGas(capacity, false, false, true, false));
    }

    @Test
    void gunHurtboxUsesItsOwnDimensionsWithoutChangingMelee() {
        double size = OdmScoutPhysics.HURTBOX_SIZE / 2;
        AABB tiny = AABB.ofSize(new Vec3(1, 2, 3), size, size, size);
        AABB melee = OdmScoutPhysics.expandedHurtbox(tiny);
        AABB gun = OdmScoutPhysics.gunHurtbox(tiny);
        assertEquals(OdmScoutPhysics.HURTBOX_SIZE, melee.getXsize(), 1e-6);
        assertEquals(OdmScoutPhysics.GUN_HURTBOX_WIDTH, gun.getXsize(), 1e-6);
        assertEquals(OdmScoutPhysics.GUN_HURTBOX_WIDTH, gun.getZsize(), 1e-6);
        assertEquals(OdmScoutPhysics.GUN_HURTBOX_HEIGHT, gun.getYsize(), 1e-6);
        assertTrue(gun.getXsize() >= melee.getXsize() && gun.getYsize() >= melee.getYsize());
        assertEquals(0.0D, melee.getCenter().distanceTo(gun.getCenter()), 1.0E-6D);
    }

    @Test
    void normalKillUsesBladeKillCooldown() throws Exception {
        assertTrue(OdmScoutPhysics.KILL_COOLDOWN_TICKS > 0);
        String role = Files.readString(JAVA.resolve("org/agmas/noellesroles/role/vigilante/OdmScoutRole.java"));
        assertTrue(role.contains("setBladeCooldown(sk, OdmScoutPhysics.KILL_COOLDOWN_TICKS)"));
    }

    @Test
    void damageAppliesFinalMultiplierAfterBonusesAndRounding() {
        float multiplier = OdmScoutPhysics.FINAL_DAMAGE_MULTIPLIER;
        assertTrue(multiplier > 0 && Float.isFinite(multiplier));
        assertEquals(Math.round(OdmScoutPhysics.BLADE_BASE_DAMAGE * multiplier),
                OdmScoutPhysics.resolveBladeDamage(false, false, false, false));
        assertEquals(Math.round(OdmScoutPhysics.BLADE_AERIAL_DAMAGE * multiplier),
                OdmScoutPhysics.resolveBladeDamage(true, false, false, false));
        assertEquals(Math.round(OdmScoutPhysics.BLADE_SURGE_DAMAGE * multiplier),
                OdmScoutPhysics.resolveBladeDamage(false, true, false, false));
        int sharpened = OdmScoutPhysics.BLADE_SURGE_DAMAGE + OdmScoutPhysics.SHARP_BLADE_BONUS;
        assertEquals(Math.round(sharpened * multiplier), OdmScoutPhysics.resolveBladeDamage(true, true, true, false));

        int[] combo = {OdmScoutPhysics.PSYCHO_COMBO_FIRST_DAMAGE, OdmScoutPhysics.PSYCHO_COMBO_SECOND_DAMAGE,
                OdmScoutPhysics.PSYCHO_COMBO_FINISHER_DAMAGE};
        for (int step = 0; step < combo.length; step++) {
            int expected = Math.round(combo[step] * multiplier);
            assertEquals(expected, OdmScoutPhysics.resolvePsychoComboDamage(step, false, false));
            assertEquals(expected, OdmScoutPhysics.resolvePsychoComboDamage(step + combo.length, false, false));
        }

        int first = OdmScoutPhysics.BLADE_DANCE_FIRST_DAMAGE;
        assertEquals(Math.round(first * multiplier), OdmScoutPhysics.resolveBladeDanceDamage(true, false, false));
        assertEquals(Math.round(OdmScoutPhysics.BLADE_DANCE_SECOND_DAMAGE * multiplier),
                OdmScoutPhysics.resolveBladeDanceDamage(false, false, false));
        int enhanced = Math.round(first * OdmScoutPhysics.PSYCHO_DAMAGE_MULTIPLIER);
        assertEquals(Math.round(enhanced * multiplier), OdmScoutPhysics.resolveBladeDanceDamage(true, false, true));
    }

    @Test
    void bumpSeparationPushesPlayersApartAndHandlesOverlap() {
        Vec3 sep = OdmScoutPhysics.computeBumpSeparation(
                new Vec3(10.0D, 64.0D, 5.0D),
                new Vec3(8.0D, 64.0D, 5.0D),
                new Vec3(0.0D, 0.0D, 1.0D));
        assertEquals(1.0D, sep.x, 1.0E-6D);
        assertEquals(0.0D, sep.y, 1.0E-6D);
        assertEquals(0.0D, sep.z, 1.0E-6D);

        Vec3 fallback = OdmScoutPhysics.computeBumpSeparation(
                new Vec3(5.0D, 64.0D, 5.0D),
                new Vec3(5.0D, 64.0D, 5.0D),
                new Vec3(0.0D, 0.0D, 1.0D));
        assertEquals(0.0D, fallback.x, 1.0E-6D);
        assertEquals(1.0D, fallback.z, 1.0E-6D);
    }

    @Test
    void allSevenMixinsAreRegisteredWithMethodLevelRemapOnly() throws Exception {
        String mixinJson = Files.readString(RESOURCES.resolve("noellesroles.mixins.json"));
        assertTrue(mixinJson.contains("\"roles.odm_scout.OdmScoutHitboxMixin\""));
        assertTrue(mixinJson.contains("\"roles.odm_scout.OdmScoutKnifeReachMixin\""));
        assertTrue(mixinJson.contains("\"roles.odm_scout.OdmBladesSwingMixin\""));
        assertTrue(mixinJson.contains("\"roles.odm_scout.OdmScoutCollisionMixin\""));
        assertTrue(mixinJson.contains("\"client.roles.odm_scout.OdmScoutTravelMixin\""));
        assertTrue(mixinJson.contains("\"client.roles.odm_scout.OdmSwitchHandMixin\""));
        assertTrue(mixinJson.contains("\"client.roles.odm_scout.OdmScoutBodyAnimMixin\""));

        String hitboxMixin = Files.readString(
                JAVA.resolve("org/agmas/noellesroles/mixin/roles/odm_scout/OdmScoutHitboxMixin.java"));
        assertFalse(hitboxMixin.contains("remap = false"));

        String bodyMixin = Files.readString(
                JAVA.resolve("org/agmas/noellesroles/mixin/client/roles/odm_scout/OdmScoutBodyAnimMixin.java"));
        assertFalse(bodyMixin.contains("remap = false"));

        String reachMixin = Files.readString(
                JAVA.resolve("org/agmas/noellesroles/mixin/roles/odm_scout/OdmScoutKnifeReachMixin.java"));
        assertTrue(reachMixin.contains("remap = true"));
        assertTrue(reachMixin.contains("remap = false"));
    }

    @Test
    void unifiedLeftClickSeparatesRightClickOdmGrappleCleanly() throws Exception {
        String roleSource = Files.readString(
                JAVA.resolve("org/agmas/noellesroles/role/vigilante/OdmScoutRole.java"));
        assertFalse(roleSource.contains("InteractionResultHolder.sidedSuccess(stack, level.isClientSide())")
                && roleSource.indexOf("useOdmGear") < roleSource.lastIndexOf("InteractionResultHolder.sidedSuccess(stack, level.isClientSide())"),
                "useOdmGear client branch must return consume(stack) so right-click never emits a swing packet");
        assertTrue(roleSource.contains("data.lastOdmUseGameTime = serverLevel.getGameTime()"));

        String swingMixin = Files.readString(
                JAVA.resolve("org/agmas/noellesroles/mixin/roles/odm_scout/OdmBladesSwingMixin.java"));
        assertTrue(swingMixin.contains("InteractionHand.MAIN_HAND"));
    }

    @Test
    void equipChestGearDoesNotClearNewlyEquippedArmorSlot() throws Exception {
        String roleSource = Files.readString(
                JAVA.resolve("org/agmas/noellesroles/role/vigilante/OdmScoutRole.java"));
        int start = roleSource.indexOf("private static void equipChestGear(");
        int end = roleSource.indexOf("private static void unequipChestGear(");
        assertTrue(start >= 0 && end > start);
        String body = roleSource.substring(start, end);
        assertFalse(body.contains("SREItemUtils.clearItem(sp, ModItems.ODM_GEAR)"));
        int clearIdx = body.indexOf("clearNonChestOdmGear(sp);");
        int equipIdx = body.indexOf("sp.setItemSlot(EquipmentSlot.CHEST, new ItemStack(ModItems.ODM_GEAR));");
        assertTrue(clearIdx >= 0 && equipIdx > clearIdx);
    }
}
