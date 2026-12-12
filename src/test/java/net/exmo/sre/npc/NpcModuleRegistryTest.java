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
