package net.exmo.sre.npc;

import net.exmo.sre.npc.data.NpcConfigData;
import net.exmo.sre.npc.runtime.NpcPresetManager;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class NpcPresetTest {

    @Test
    void builtinPresetsAreValidAndNormalized() {
        Map<String, NpcConfigData> presets = NpcPresetManager.createBuiltinPresets();
        assertTrue(presets.containsKey("merchant"));
        assertTrue(presets.containsKey("timid_witness"));
        assertTrue(presets.containsKey("security_guard"));
        assertTrue(presets.containsKey("lobby_guide"));
        assertTrue(presets.containsKey("train_medic"));
        assertTrue(presets.containsKey("intel_broker"));
        assertTrue(presets.containsKey("hired_bodyguard"));
        assertTrue(presets.containsKey("power_technician"));
        assertTrue(presets.containsKey("lucky_gambler"));
        assertTrue(presets.containsKey("forensic_coroner"));
        assertTrue(presets.containsKey("train_conductor"));
        assertTrue(presets.containsKey("dining_bartender"));
        assertTrue(presets.containsKey("bounty_officer"));
        assertTrue(presets.containsKey("security_checkpoint"));
        assertEquals(14, presets.size());

        NpcConfigData merchant = presets.get("merchant");
        assertEquals("TRADE", merchant.interactMode);
        assertFalse(merchant.trades.isEmpty());

        NpcConfigData witness = presets.get("timid_witness");
        assertTrue(witness.witness.enabled);
        assertTrue(witness.flee.enabled);
        assertTrue(witness.witness.discoverCorpses);

        NpcConfigData guard = presets.get("security_guard");
        assertTrue(guard.guard.enabled);
        assertEquals("WARN_AND_EXPOSE", guard.guard.reactMode);
        assertTrue(guard.killable);

        NpcConfigData guide = presets.get("lobby_guide");
        assertTrue(guide.persistentLobby);

        NpcConfigData medic = presets.get("train_medic");
        assertEquals("MODULE_SERVICE", medic.interactMode);
        assertTrue(medic.medic.enabled);
        assertTrue(medic.medic.passiveAura);

        NpcConfigData broker = presets.get("intel_broker");
        assertEquals("MODULE_SERVICE", broker.interactMode);
        assertTrue(broker.informant.enabled);

        NpcConfigData bodyguard = presets.get("hired_bodyguard");
        assertEquals("MODULE_SERVICE", bodyguard.interactMode);
        assertTrue(bodyguard.escort.enabled);
        assertTrue(bodyguard.guard.enabled);
        assertFalse(bodyguard.escort.grantHireShield);
        assertTrue(bodyguard.escort.restCooldownSeconds > 0);

        NpcConfigData tech = presets.get("power_technician");
        assertEquals("MODULE_SERVICE", tech.interactMode);
        assertTrue(tech.technician.enabled);
        assertFalse(tech.technician.autoRepairBlackout);
        assertEquals(95, tech.technician.instantRepairCostCoins);

        NpcConfigData gambler = presets.get("lucky_gambler");
        assertEquals("MODULE_SERVICE", gambler.interactMode);
        assertTrue(gambler.gambler.enabled);
        assertEquals(3, gambler.gambler.maxPlaysPerPlayer);
        assertFalse(gambler.gambler.prizePool.isEmpty());

        NpcConfigData coroner = presets.get("forensic_coroner");
        assertEquals("MODULE_SERVICE", coroner.interactMode);
        assertTrue(coroner.coroner.enabled);

        NpcConfigData conductor = presets.get("train_conductor");
        assertEquals("MODULE_SERVICE", conductor.interactMode);
        assertTrue(conductor.conductor.enabled);

        NpcConfigData bartender = presets.get("dining_bartender");
        assertEquals("MODULE_SERVICE", bartender.interactMode);
        assertTrue(bartender.bartender.enabled);

        NpcConfigData bounty = presets.get("bounty_officer");
        assertEquals("MODULE_SERVICE", bounty.interactMode);
        assertTrue(bounty.bounty.enabled);

        NpcConfigData surv = presets.get("security_checkpoint");
        assertEquals("MODULE_SERVICE", surv.interactMode);
        assertTrue(surv.surveillance.enabled);
        assertTrue(surv.surveillance.metalDetector);

        for (NpcConfigData cfg : presets.values()) {
            NpcConfigData roundTrip = NpcConfigData.fromJson(cfg.toJson());
            assertEquals(cfg.name, roundTrip.name);
            assertEquals(cfg.modelType, roundTrip.modelType);
        }
    }
}
