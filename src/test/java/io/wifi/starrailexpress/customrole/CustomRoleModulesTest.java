package io.wifi.starrailexpress.customrole;

import com.google.gson.Gson;
import io.wifi.starrailexpress.customrole.CustomNormalRoleState.Progress;
import io.wifi.starrailexpress.customrole.CustomRoleData.EventModuleData;
import org.junit.jupiter.api.Test;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class CustomRoleModulesTest {
    private static CustomRoleData read(String json) {
        CustomRoleData data = new Gson().fromJson(json, CustomRoleData.class);
        data.sanitize();
        return data;
    }

    @Test
    void killerDoesNotFallBetweenCivilianAndKillerPools() {
        var killer = read("{\"englishId\":\"demo\",\"canUseKiller\":true}");
        assertTrue(killer.canUseKiller && !killer.isInnocent);
        assertTrue(read("{}").isInnocent);
        assertTrue(read("{\"setVigilanteTeam\":true,\"canUseKiller\":true}").isInnocent);
    }

    @Test
    void legacyAndGuiOnlySkills() {
        var legacy = read("""
                {"enableAbility":true,"abilitySkillCommands":["say ok"]}
                """);
        assertTrue(legacy.eventModules.isEmpty());
        assertEquals("say ok", legacy.getEffectiveSkills().getFirst().commands.getFirst());
        assertNull(CustomRoleModules.validate(legacy));
        var data = read("""
                {"enableAbility":true,"abilityOpenGui":" demo:ticket ","abilityCostTokens":3,
                 "abilityCostItem":"minecraft:paper","abilityCostItemCount":2,"abilityConditions":{"maxNearby":0}}
                """);
        var skill = data.copy().getEffectiveSkills().getFirst();
        assertEquals("demo:ticket", skill.openGui);
        assertEquals(3, skill.costTokens);
        assertEquals("minecraft:paper", skill.costItem);
        assertEquals(2, skill.costItemCount);
        assertEquals(0, skill.conditions.maxNearby);
        assertNull(CustomRoleModules.validate(data));
    }

    @Test
    void switchingSkipsEmptyAndCostOnlyModules() {
        var data = read("""
                {"enableAbility":true,"enableSkillSwitch":true,"skillModules":[null,{},
                 {"costTokens":4,"commands":[" "]},{"openGui":"demo:menu"},
                 {"rewards":{"extinguish":true,"toTarget":true}}]}
                """);
        var skills = data.getEffectiveSkills();
        assertEquals(2, skills.size());
        assertEquals("demo:menu", skills.getFirst().openGui);
        assertNotNull(CustomRoleModules.validate(data));
        skills.getLast().requireTarget = true;
        assertNull(CustomRoleModules.validate(data));
        skills.getFirst().openGui = "no_namespace";
        assertNotNull(CustomRoleModules.validate(data));
    }

    @Test
    void eventCopySanitizesWithoutSharingNestedState() {
        var data = read("""
                {"eventModules":[null,{"event":" tick ","intervalTicks":0,"chance":10001,
                "commands":[null,""],"conditions":null,"rewards":{"tokens":5,"amplifier":300}}]}
                """);
        assertTrue(CustomRoleModules.listens(data, CustomRoleData.Trigger.TICK));
        var copy = data.copy();
        var m = copy.eventModules.getFirst();
        assertEquals(1, m.intervalTicks);
        assertEquals(10000, m.chance);
        assertTrue(m.commands.isEmpty());
        assertEquals(255, m.rewards.amplifier);
        m.conditions.minNearby = 2;
        m.conditions.maxNearby = 1;
        assertNotNull(CustomRoleModules.validate(copy));
        assertNull(CustomRoleModules.validate(data));
        m.conditions.maxNearby = -1;
        m.event = "NOT_AN_EVENT";
        assertNotNull(CustomRoleModules.validate(copy));
    }

    @Test
    void itemUseMatchesExactIdAndActorTags() {
        var data = read("""
                {"eventModules":[{"event":" item_use ",
                  "conditions":{"usedItemId":" ticket ","requireTag":" Ready ","forbidTag":" used "},
                  "rewards":{"removeTag":" Ready ","addTag":" used "}}]}
                """).copy();
        assertNull(CustomRoleModules.validate(data));
        assertTrue(CustomRoleModules.listens(data, CustomRoleData.Trigger.ITEM_USE));
        var module = data.eventModules.getFirst();
        var c = module.conditions;
        assertTrue(CustomRoleModules.matchesContext(c, "", "", "ticket", Set.of("Ready")));
        assertFalse(CustomRoleModules.matchesContext(c, "", "", "Ticket", Set.of("Ready")));
        assertFalse(CustomRoleModules.matchesContext(c, "", "", "demo:ticket", Set.of("Ready")));
        assertFalse(CustomRoleModules.matchesContext(c, "", "ticket", "", Set.of("Ready")));
        assertFalse(CustomRoleModules.matchesContext(c, "", "", "ticket", Set.of("ready")));
        assertFalse(CustomRoleModules.matchesContext(c, "", "", "ticket", Set.of("Ready", "used")));
        assertEquals("Ready", module.rewards.removeTag);
        assertEquals("used", module.rewards.addTag);
        c.usedItemId = "demo:ticket";
        assertNotNull(CustomRoleModules.validate(data));
    }

    @Test
    void tagOnlySkillsAndTagValidation() {
        var data = read("""
                {"enableAbility":true,"abilityConditions":{"usedItemId":null,"requireTag":" stage.1+ ","forbidTag":null},
                 "abilityRewards":{"removeTag":" stage.1+ ","addTag":null},
                 "skillModules":[{"rewards":{"addTag":"stage_2"}}]}
                """);
        var single = data.getEffectiveSkills().getFirst();
        assertEquals("", single.conditions.usedItemId);
        assertEquals("", single.conditions.forbidTag);
        assertEquals("", single.rewards.addTag);
        assertEquals("stage.1+", single.rewards.removeTag);
        data.enableSkillSwitch = true;
        var skill = data.getEffectiveSkills().getFirst();
        assertEquals("stage_2", skill.rewards.addTag);
        assertNull(CustomRoleModules.validate(data));
        skill.rewards.addTag = "a".repeat(65);
        assertNotNull(CustomRoleModules.validate(data));
        skill.rewards.addTag = "a".repeat(64);
        assertNull(CustomRoleModules.validate(data));
        data.abilityConditions.forbidTag = "stage.1+";
        assertNotNull(CustomRoleModules.validate(data));
        data.abilityConditions.forbidTag = "";
        data.abilityRewards.removeTag = "bad tag";
        assertNotNull(CustomRoleModules.validate(data));
    }

    @Test
    void progressResetsOnMissAndLimitsOnlySuccesses() {
        var m = new EventModuleData();
        m.every = 2;
        m.cooldownTicks = 10;
        m.maxTriggers = 2;
        var partial = Progress.EMPTY.advance(m, 0, false);
        assertEquals(1, partial.count());
        assertEquals(Progress.EMPTY, partial.advance(m, 1, false));
        var first = partial.advance(m, 1, true);
        assertFalse(first.available(m, 10));
        assertTrue(first.available(m, 11));
        var last = first.advance(m, 11, false).advance(m, 12, true);
        assertFalse(last.available(m, 100));
        assertTrue(Progress.EMPTY.available(m, 0));
    }
}
