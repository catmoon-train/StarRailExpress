package net.exmo.sre.npc;

import net.exmo.sre.npc.data.NpcConfigData;
import net.exmo.sre.npc.patch.NpcModule;
import net.exmo.sre.npc.patch.NpcModuleRegistry;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class NpcModuleRegistryTest {

    @Test
    void moduleHubCanBeDisabledAfterSavingAndKeepsItsServices() {
        NpcConfigData cfg = new NpcConfigData();
        cfg.medic.enabled = true;
        cfg.chatter.enabled = true;
        // 旧地图未设置对话 ID 也可能隐式打开终端。
        assertTrue(NpcModuleRegistry.usesServiceHub(cfg));
        NpcModuleRegistry.toggleServiceHub(cfg);
        cfg = cfg.copy();
        assertEquals("NONE", cfg.interactMode);
        assertFalse(NpcModuleRegistry.usesServiceHub(cfg));
        assertTrue(cfg.medic.enabled);
        assertTrue(cfg.chatter.enabled);

        cfg.dialogueId = "guide";
        for (String mode : List.of("NONE", "DIALOGUE", "TRADE", "DIALOGUE_AND_TRADE", "WITNESS")) {
            NpcModuleRegistry.setInteractionMode(cfg, mode);
            NpcModuleRegistry.toggleServiceHub(cfg);
            cfg = cfg.copy();
            assertEquals("MODULE_SERVICE", cfg.interactMode);
            NpcModuleRegistry.toggleServiceHub(cfg);
            assertEquals(mode, cfg.interactMode);
            assertFalse(NpcModuleRegistry.usesServiceHub(cfg));
        }
    }

    @Test
    void oldExplicitHubWithNoReturnModeNeverFallsBackToItself() {
        NpcConfigData cfg = NpcConfigData.fromJson("{\"interactMode\":\"MODULE_SERVICE\",\"medic\":{\"enabled\":true}}");
        NpcModuleRegistry.toggleServiceHub(cfg);
        assertEquals("NONE", cfg.interactMode);
        assertFalse(NpcModuleRegistry.usesServiceHub(cfg.copy()));
    }

    @Test
    void allFourteenModulesRegisteredAndFilteredProperly() {
        Map<String, NpcModule> all = NpcModuleRegistry.getAll();
        assertEquals(14, all.size());
        for (String expectedId : List.of(
                "witness", "flee", "guard", "chatter",
                "medic", "informant", "escort", "technician", "gambler",
                "coroner", "conductor", "bartender", "bounty", "surveillance"
        )) {
            assertTrue(all.containsKey(expectedId), "Missing module: " + expectedId);
            assertNotNull(all.get(expectedId).displayName());
        }

        NpcConfigData cfg = new NpcConfigData();
        cfg.medic.enabled = true;
        cfg.technician.enabled = true;
        cfg.coroner.enabled = true;
        cfg.surveillance.enabled = true;
        List<String> enabled = NpcModuleRegistry.getEnabledIds(cfg);
        assertEquals(List.of("medic", "technician", "coroner", "surveillance"), enabled);
    }
}
