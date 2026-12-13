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
        assertEquals(0.18D, OdmScoutPhysics.PLAYER_SCALE, 1.0E-6D);
        assertEquals(OdmScoutPhysics.NORMAL_SCALE, OdmScoutPhysics.transformScale(0.0F, true), 1.0E-6D);
        assertEquals(OdmScoutPhysics.PLAYER_SCALE, OdmScoutPhysics.transformScale(1.0F, true), 1.0E-6D);
        assertEquals(0.59D, OdmScoutPhysics.transformScale(0.5F, true), 1.0E-6D);

        assertEquals(OdmScoutPhysics.PLAYER_SCALE, OdmScoutPhysics.transformScale(0.0F, false), 1.0E-6D);
        assertEquals(OdmScoutPhysics.NORMAL_SCALE, OdmScoutPhysics.transformScale(1.0F, false), 1.0E-6D);
    }

    @Test
    void expandedHurtboxEnlargesTinyBoxAndKeepsCenter() {
        AABB tiny = AABB.ofSize(new Vec3(10.0D, 65.0D, -4.0D), 0.11D, 0.32D, 0.11D);
        AABB hurtbox = OdmScoutPhysics.expandedHurtbox(tiny);
        assertEquals(OdmScoutPhysics.HURTBOX_SIZE, hurtbox.getXsize(), 1.0E-6D);
        assertEquals(OdmScoutPhysics.HURTBOX_SIZE, hurtbox.getYsize(), 1.0E-6D);
        assertEquals(OdmScoutPhysics.HURTBOX_SIZE, hurtbox.getZsize(), 1.0E-6D);
        assertEquals(tiny.getCenter().x, hurtbox.getCenter().x, 1.0E-6D);
        assertEquals(tiny.getCenter().y, hurtbox.getCenter().y, 1.0E-6D);
        assertEquals(tiny.getCenter().z, hurtbox.getCenter().z, 1.0E-6D);
    }

    @Test
    void stepGasAppliesIncreased25PercentDrainAndClamping() {
        assertEquals(10.0F, OdmScoutPhysics.LAUNCH_GAS_COST, 1.0E-5F);
        assertEquals(25.0F, OdmScoutPhysics.SURGE_GAS_COST, 1.0E-5F);
        assertEquals(31.25F, OdmScoutPhysics.BLADE_DANCE_GAS_COST, 1.0E-5F);

        float normalGrapple = OdmScoutPhysics.stepGas(50.0F, true, false, false, false);
        assertEquals(50.0F - 0.4375F, normalGrapple, 1.0E-5F);

        float boostGrapple = OdmScoutPhysics.stepGas(50.0F, true, true, false, false);
        assertEquals(50.0F - 0.4375F - 0.9375F, boostGrapple, 1.0E-5F);

        float afterInfinite = OdmScoutPhysics.stepGas(50.0F, true, true, false, true);
        assertEquals(50.0F, afterInfinite, 1.0E-5F);
    }

    @Test
    void gunHurtboxGrowsThirtyPercentWithoutChangingMelee() {
        AABB tiny = new AABB(1, 2, 3, 1.1, 2.3, 3.1);
        AABB melee = OdmScoutPhysics.expandedHurtbox(tiny);
        AABB gun = OdmScoutPhysics.gunHurtbox(tiny);
        assertEquals(2.6D, melee.getXsize(), 1.0E-6D);
        assertEquals(3.77D, gun.getXsize(), 1.0E-6D);
        assertEquals(3.77D, gun.getZsize(), 1.0E-6D);
        assertEquals(3.38D, gun.getYsize(), 1.0E-6D);
        assertEquals(0.0D, melee.getCenter().distanceTo(gun.getCenter()), 1.0E-6D);
    }

    @Test
    void normalKillCooldownIsTenSeconds() {
        assertEquals(200, OdmScoutPhysics.KILL_COOLDOWN_TICKS);
    }

    @Test
    void damageReducedByFortyPercentAfterBonuses() {
        assertEquals(2, OdmScoutPhysics.resolveBladeDamage(false, false, false, false));
        assertEquals(3, OdmScoutPhysics.resolveBladeDamage(true, false, false, false));
        assertEquals(4, OdmScoutPhysics.resolveBladeDamage(false, true, false, false));
        assertEquals(5, OdmScoutPhysics.resolveBladeDamage(false, true, true, false));

        assertEquals(3, OdmScoutPhysics.resolvePsychoComboDamage(0, false, false));
        assertEquals(4, OdmScoutPhysics.resolvePsychoComboDamage(1, false, false));
        assertEquals(5, OdmScoutPhysics.resolvePsychoComboDamage(2, false, false));
        assertEquals(12,
                OdmScoutPhysics.resolvePsychoComboDamage(0, false, false)
                        + OdmScoutPhysics.resolvePsychoComboDamage(1, false, false)
                        + OdmScoutPhysics.resolvePsychoComboDamage(2, false, false));

        assertEquals(2, OdmScoutPhysics.resolveBladeDanceDamage(true, false, false));
        assertEquals(2, OdmScoutPhysics.resolveBladeDanceDamage(false, false, false));
        assertEquals(4, OdmScoutPhysics.resolveBladeDanceDamage(true, false, true));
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
