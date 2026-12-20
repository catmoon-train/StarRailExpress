package net.exmo.sre.npc;

import net.exmo.sre.client.chat.ChatDialogueData;
import net.exmo.sre.client.chat.ChatDialogueManager;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DialogueDataAndSanitizeTest {

    @Test
    void legacyDialogueJsonDeserializesWithSafeDefaults() {
        String legacy = """
                {
                  "id": "welcome_npc",
                  "title": "问候",
                  "lines": [
                    {
                      "speaker": "帕姆",
                      "text": "欢迎乘车",
                      "color": "#FFD700",
                      "command": "server: say hi",
                      "choices": [
                        { "text": "继续", "nextDialogue": "intro", "nextLine": -1 }
                      ]
                    }
                  ]
                }
                """;
        ChatDialogueData data = ChatDialogueData.GSON.fromJson(legacy, ChatDialogueData.class);
        assertNotNull(data);
        data.normalize();
        assertEquals(ChatDialogueData.DialogueStyle.BRASS, data.style);
        assertEquals("server", data.lines.get(0).commandSide);
        assertEquals("say hi", data.lines.get(0).command);
        assertEquals("NONE", data.lines.get(0).actionType);
        assertEquals("NONE", data.lines.get(0).choices.get(0).actionType);

        data.clientStartLine = 2;
        data.lines.get(0).choices.get(0).clientLocked = true;
        data.lines.get(0).choices.get(0).clientLockReason = "缺少金币";
        data.stripClientRuntimeFields();
        assertNull(data.clientStartLine);
        assertNull(data.lines.get(0).choices.get(0).clientLocked);
        assertNull(data.lines.get(0).choices.get(0).clientLockReason);
    }

    @Test
    void stylesSurviveSaveAndInvalidStylesFallBack() {
        for (var style : ChatDialogueData.DialogueStyle.values()) {
            ChatDialogueData data = new ChatDialogueData();
            data.style = style;
            data.stripClientRuntimeFields();
            var restored = ChatDialogueData.GSON.fromJson(ChatDialogueData.GSON.toJson(data), ChatDialogueData.class);
            restored.normalize();
            assertEquals(style, restored.style);
        }
        for (String raw : new String[]{"null", "\"unknown\""}) {
            var data = ChatDialogueData.GSON.fromJson("{\"style\":" + raw + "}", ChatDialogueData.class);
            data.normalize();
            assertEquals(ChatDialogueData.DialogueStyle.BRASS, data.style);
        }
    }

    @Test
    void sanitizeIdPreventsPathTraversal() {
        assertEquals("welcome_npc", ChatDialogueManager.sanitizeId("../welcome/npc"));
        assertEquals("my-quest_01", ChatDialogueManager.sanitizeId("  My-Quest_01  "));
        assertEquals("evil_json", ChatDialogueManager.sanitizeId("../../evil.json"));
    }

    @Test
    void moduleActionTypesNormalizeProperly() {
        for (String expected : new String[]{
                "OPEN_MODULE_HUB", "MEDIC_TREAT", "MEDIC_SHIELD",
                "BUY_INTEL", "PLANT_FALSE_INTEL",
                "HIRE_ESCORT", "DISMISS_ESCORT",
                "REPAIR_BLACKOUT", "TECH_NIGHT_VISION", "SABOTAGE_TECHNICIAN",
                "GAMBLE_ROLL",
                "CORONER_AUTOPSY", "CORONER_TOX_SCREEN", "CORONER_TAMPER",
                "CONDUCTOR_UNLOCK_DOORS", "CONDUCTOR_REROLL_TASK", "CONDUCTOR_LOCKDOWN",
                "BARTENDER_DRINK", "BARTENDER_TOAST", "BARTENDER_SPIKE",
                "BOUNTY_ACCEPT", "BOUNTY_CLAIM",
                "SURVEILLANCE_QUERY", "SURVEILLANCE_HACK"
        }) {
            assertEquals(expected, ChatDialogueData.normalizeActionType(" " + expected.toLowerCase() + " "));
        }
        assertEquals("NONE", ChatDialogueData.normalizeActionType("unknown_action"));
    }
}
