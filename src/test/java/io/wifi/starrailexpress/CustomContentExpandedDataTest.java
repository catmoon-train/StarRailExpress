package io.wifi.starrailexpress;

import com.google.gson.Gson;
import io.wifi.starrailexpress.customcontent.CustomContentValidator;
import io.wifi.starrailexpress.customitem.CustomItemData;
import io.wifi.starrailexpress.customrole.CustomRoleData;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CustomContentExpandedDataTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static final Gson GSON = new Gson();

    @Test
    void legacyItemJsonDefaultsAndSanitizeClamping() {
        String legacyJson = "{\"id\":\"My_Knife\",\"displayName\":\"Knife\",\"kind\":\"VANILLA_WEAPON\"}";
        CustomItemData item = GSON.fromJson(legacyJson, CustomItemData.class);
        assertNotNull(item);
        item.sanitize();

        assertEquals("my_knife", item.id);
        assertEquals(1, item.maxStackSize);
        assertEquals(1, item.maxPierceTargets);
        assertFalse(item.enchantmentGlint);
        assertFalse(item.glowOnDrop);

        item.maxStackSize = 999;
        item.moodDelta = -5.0F;
        item.useParticleCount = 500;
        item.maxPierceTargets = 99;
        item.sanitize();

        assertEquals(64, item.maxStackSize);
        assertEquals(-1.0F, item.moodDelta);
        assertEquals(100, item.useParticleCount);
        assertEquals(16, item.maxPierceTargets);
    }

    @Test
    void customRoleEffectiveSkillsPropagateEconomyAndAudioFields() {
        CustomRoleData role = new CustomRoleData();
        role.englishId = "chrono_blade";
        role.enableAbility = true;
        role.abilityName = "Slash";
        role.abilitySkillCommands = List.of("say slash");
        role.abilityCostCoins = 75;
        role.abilityCostMood = 0.25F;
        role.abilityMaxUsesPerRound = 3;
        role.abilityCastSound = "minecraft:entity.player.attack.crit";

        List<CustomRoleData.SkillData> skills = role.getEffectiveSkills();
        assertEquals(1, skills.size());
        CustomRoleData.SkillData sd = skills.get(0);
        assertEquals(75, sd.costCoins);
        assertEquals(0.25F, sd.costMood, 0.0001F);
        assertEquals(3, sd.maxUsesPerRound);
        assertEquals("minecraft:entity.player.attack.crit", sd.castSound);
    }

    @Test
    void customRoleFunctionOnlySkillsPassivesTotemSanitizeAndValidator() {
        CustomRoleData role = new CustomRoleData();
        role.englishId = " Phantom_Seer ";
        role.displayName = "Phantom Seer";
        role.enableAbility = true;
        role.abilityFunctionId = "custom:roles/phantom_seer/skill";
        role.abilityRequireTarget = true;
        role.abilityMaxTargetRange = 18.0D;
        role.abilityRequireSneak = true;
        role.abilityToggleable = true;
        role.abilityGrantTimedArmorLayers = 2;
        role.abilityGrantTimedArmorSeconds = 10;
        role.preventDeathCharges = 120;
        role.roundEventChance = 25000;

        CustomRoleData.PassiveModuleData pm = new CustomRoleData.PassiveModuleData();
        pm.name = "aura";
        pm.intervalTicks = 0;
        pm.functionId = "custom:roles/phantom_seer/aura";
        role.passiveModules.add(pm);

        role.sanitize();
        assertEquals("phantom_seer", role.englishId);
        assertEquals(99, role.preventDeathCharges);
        assertEquals(10000, role.roundEventChance);
        assertEquals(1, role.passiveModules.get(0).intervalTicks);

        List<CustomRoleData.SkillData> effective = role.getEffectiveSkills();
        assertEquals(1, effective.size());
        assertEquals("custom:roles/phantom_seer/skill", effective.get(0).functionId);
        assertTrue(effective.get(0).requireTarget);
        assertEquals(18.0D, effective.get(0).maxTargetRange);
        assertTrue(effective.get(0).requireSneak);
        assertTrue(effective.get(0).toggleable);
        assertEquals(2, effective.get(0).grantTimedArmorLayers);

        CustomRoleData cloned = role.copy();
        cloned.englishId = "cloned_seer";
        assertEquals("phantom_seer", role.englishId);
        assertTrue(CustomContentValidator.validateRole(cloned).valid());

        cloned.onStartFunction = "invalid_fn_without_namespace";
        var bad = CustomContentValidator.validateRole(cloned);
        assertFalse(bad.valid());
        assertFalse(bad.errors().isEmpty());
    }

    @Test
    void customRoleInitialCoinCountDefaultsSanitizesAndRoundTrips() {
        CustomRoleData role = new CustomRoleData();
        assertEquals(-1, role.initialCoinCount);

        role.initialCoinCount = -42;
        role.sanitize();
        assertEquals(-1, role.initialCoinCount);

        role.initialCoinCount = 0;
        role.sanitize();
        assertEquals(0, role.initialCoinCount);

        role.initialCoinCount = 5_000_000;
        role.neutralKillCoin = -3;
        role.sanitize();
        assertEquals(1_000_000, role.initialCoinCount);
        assertEquals(0, role.neutralKillCoin);

        role.initialCoinCount = 250;
        CustomRoleData decoded = GSON.fromJson(GSON.toJson(role), CustomRoleData.class);
        assertEquals(250, decoded.initialCoinCount);
    }
}
