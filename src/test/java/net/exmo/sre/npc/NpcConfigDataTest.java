package net.exmo.sre.npc;

import io.wifi.starrailexpress.mapsystem.MapPackageManifest;
import net.exmo.sre.client.chat.ChatDialogueData;
import net.exmo.sre.npc.data.NpcConfigData;
import net.exmo.sre.npc.data.NpcItemSpec;
import net.exmo.sre.npc.data.NpcTradeOffer;
import net.exmo.sre.npc.data.NpcWaypoint;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class NpcConfigDataTest {
    @Test
    void overheadNamesDefaultOnAndRoundTripIndependently() {
        NpcConfigData cfg = NpcConfigData.fromJson("{}");
        assertTrue(cfg.showName);
        assertTrue(cfg.showSubtitle);
        assertFalse(NpcConfigData.fromJson("{\"showName\":false}").showSubtitle);
        cfg.name = "列车长";
        cfg.subtitle = "一号车厢";
        for (int flags = 0; flags < 4; flags++) {
            cfg.showName = (flags & 1) != 0;
            cfg.showSubtitle = (flags & 2) != 0;
            NpcConfigData copy = cfg.copy();
            assertEquals(cfg.showName, copy.showName);
            assertEquals(cfg.showSubtitle, copy.showSubtitle);
            assertEquals(cfg.name, copy.name);
            assertEquals(cfg.subtitle, copy.subtitle);
        }
    }


    @Test
    void chatterEditorAndDialogueStyleRoundTrip() {
        NpcConfigData cfg = NpcConfigData.fromJson("{}");
        assertNull(cfg.dialogueStyle);
        assertFalse(cfg.chatter.enabled);
        cfg.dialogueStyle = ChatDialogueData.DialogueStyle.SUBTITLE;
        cfg.chatter.enabled = true;
        cfg.chatter.intervalTicks = 1;
        cfg.chatter.bubbleDurationTicks = 999;
        cfg.chatter.lines = NpcConfigData.ChatterPatchConfig.parseEditorLines(" 欢迎； ; 下一站 ; 终点\n再见");
        cfg.chatter.witnessPanicLines = NpcConfigData.ChatterPatchConfig.parseEditorLines("救命！；");
        NpcConfigData restored = cfg.copy();
        assertEquals(cfg.dialogueStyle, restored.dialogueStyle);
        assertTrue(restored.chatter.enabled);
        assertEquals(20, restored.chatter.intervalTicks);
        assertEquals(200, restored.chatter.bubbleDurationTicks);
        assertEquals(List.of("欢迎", "下一站", "终点", "再见"), restored.chatter.lines);
        assertEquals(List.of("救命！"), restored.chatter.witnessPanicLines);
        restored.chatter.enabled = false;
        assertFalse(restored.copy().chatter.enabled);
    }

    @Test
    void roundTripSerializationAndNormalization() {
        NpcConfigData cfg = new NpcConfigData();
        cfg.id = " lobby_guide ";
        cfg.name = " 帕姆列车长 ";
        cfg.nameColor = "ffd700";
        cfg.modelType = "minecraft:player";
        cfg.armStyle = "slim";
        cfg.scale = 99.0f; // 应被钳制到 4.0f
        cfg.killable = true;
        cfg.equipment.put("mainhand", new NpcItemSpec("minecraft:emerald", 3));
        cfg.waypoints.add(new NpcWaypoint(10.0, 64.0, 20.0, 90.0f, 30, 1.5, "SAY:你好"));

        NpcTradeOffer offer = new NpcTradeOffer();
        offer.costCoins = 15;
        offer.rewardItems.add(NpcItemSpec.custom("special_ticket", 1));
        cfg.trades.add(offer);

        String json = cfg.toJson();
        NpcConfigData restored = NpcConfigData.fromJson(json);

        assertEquals("lobby_guide", restored.id);
        assertEquals("帕姆列车长", restored.name);
        assertEquals("#FFD700", restored.nameColor);
        assertEquals("SLIM", restored.armStyle);
        assertEquals(4.0f, restored.scale, 1e-4f);
        assertTrue(restored.killable);
        assertEquals(3, restored.equipment.get("mainhand").count);
        assertEquals(1, restored.waypoints.size());
        assertEquals("SAY:你好", restored.waypoints.get(0).action);
        assertEquals(1, restored.trades.size());
        assertEquals("special_ticket", restored.trades.get(0).rewardItems.get(0).customItemId);
    }

    @Test
    void manifestNpcSpawnOffsetTranslatesCoordinatesAndWaypoints() {
        NpcConfigData cfg = new NpcConfigData();
        cfg.name = "Guard";
        cfg.waypoints.add(new NpcWaypoint(5.5, 10.0, 7.5, 45f, 20, 1.0, ""));

        MapPackageManifest.NpcSpawnEntry entry =
                new MapPackageManifest.NpcSpawnEntry(2.5, 10.0, 3.5, 180f, cfg);
        MapPackageManifest.NpcSpawnEntry shifted = entry.offset(100.0, -5.0, 200.0);

        assertEquals(102.5, shifted.x, 1e-6);
        assertEquals(5.0, shifted.y, 1e-6);
        assertEquals(203.5, shifted.z, 1e-6);
        assertEquals(105.5, shifted.config.waypoints.get(0).x, 1e-6);
        assertEquals(5.0, shifted.config.waypoints.get(0).y, 1e-6);
        assertEquals(207.5, shifted.config.waypoints.get(0).z, 1e-6);
        // 原对象不受污染
        assertEquals(5.5, entry.config.waypoints.get(0).x, 1e-6);
    }

    @Test
    void guardPatchAndOverlayMetaRoundTrip() {
        NpcConfigData cfg = new NpcConfigData();
        cfg.movementMode = "PATROL_LOOP";
        cfg.waypoints.add(new NpcWaypoint(1.0, 2.0, 3.0, 0f, 10, 1.0, "SAY:巡检;SWING"));
        cfg.witness.enabled = true;
        cfg.witness.detectRadius = 15.0;
        cfg.witness.discoverCorpses = false;
        cfg.guard.enabled = true;
        cfg.guard.reactMode = "invalid_mode"; // 应回退默认值 WARN_AND_EXPOSE
        cfg.guard.guardRadius = 18.0;
        cfg.guard.strikeDamage = 200.0; // 应钳制到 100.0
        cfg.normalize();

        assertEquals("WARN_AND_EXPOSE", cfg.guard.reactMode);
        assertEquals(18.0, cfg.guard.guardRadius, 1e-6);
        assertEquals(100.0, cfg.guard.strikeDamage, 1e-6);
        assertFalse(cfg.witness.discoverCorpses);
        assertTrue(cfg.witness.alertNearbyGuards);

        String metaJson = cfg.toOverlayMetaJson();
        NpcConfigData.OverlayMeta meta = NpcConfigData.parseOverlayMeta(metaJson);
        assertEquals("PATROL_LOOP", meta.movementMode);
        assertEquals(1, meta.waypoints.size());
        assertTrue(meta.witnessEnabled);
        assertEquals(15.0, meta.witnessRadius, 1e-6);
        assertTrue(meta.guardEnabled);
        assertEquals(18.0, meta.guardRadius, 1e-6);
    }

    @Test
    void newModulesNormalizeAndOverlayMedicAura() {
        NpcConfigData cfg = new NpcConfigData();
        cfg.interactMode = "module_service";
        cfg.medic.enabled = true;
        cfg.medic.passiveAura = true;
        cfg.medic.auraRadius = 999.0; // 应钳制到 32.0
        cfg.medic.treatCostCoins = -10; // 应归零

        cfg.informant.enabled = true;
        cfg.informant.accuracy = 2.5; // 应钳制到 1.0
        cfg.informant.scanRadius = 1.0; // 应钳制到 8.0

        cfg.escort.enabled = true;
        cfg.escort.durationSeconds = 2; // 应钳制到 10

        cfg.technician.enabled = true;
        cfg.technician.autoRepairSeconds = 1; // 应钳制到 3

        cfg.gambler.enabled = true;
        cfg.gambler.maxPlaysPerPlayer = 0; // 应归为 1
        cfg.gambler.jackpotChance = 0.6;
        cfg.gambler.itemRewardChance = 0.6;
        cfg.gambler.buffRewardChance = 0.6; // 三项之和 1.8 应等比缩放到 1.0
        cfg.gambler.prizePool.add(new NpcItemSpec("minecraft:emerald", 2));

        String json = cfg.toJson();
        NpcConfigData restored = NpcConfigData.fromJson(json);

        assertEquals("MODULE_SERVICE", restored.interactMode);
        assertEquals(32.0, restored.medic.auraRadius, 1e-6);
        assertEquals(0, restored.medic.treatCostCoins);
        assertEquals(1.0, restored.informant.accuracy, 1e-6);
        assertEquals(8.0, restored.informant.scanRadius, 1e-6);
        assertEquals(10, restored.escort.durationSeconds);
        assertEquals(3, restored.technician.autoRepairSeconds);
        assertEquals(1, restored.gambler.maxPlaysPerPlayer);
        double probSum = restored.gambler.jackpotChance + restored.gambler.itemRewardChance + restored.gambler.buffRewardChance;
        assertEquals(1.0, probSum, 1e-6);
        assertEquals(1, restored.gambler.prizePool.size());

        NpcConfigData.OverlayMeta meta = NpcConfigData.parseOverlayMeta(restored.toOverlayMetaJson());
        assertTrue(meta.medicAuraEnabled);
        assertEquals(32.0, meta.medicAuraRadius, 1e-6);
    }

    @Test
    void extendedBalancedModulesClampAndOverlayRoundTrip() {
        NpcConfigData cfg = new NpcConfigData();
        cfg.medic.auraMaxMoodCap = 0.05f; // 应钳制到 0.2f
        cfg.medic.maxShieldsPerPlayer = 50; // 应钳制到 10
        cfg.coroner.enabled = true;
        cfg.coroner.autopsyRadius = 100.0; // 应钳制到 48.0
        cfg.conductor.enabled = true;
        cfg.conductor.lockdownSeconds = 2; // 应钳制到 5
        cfg.bartender.enabled = true;
        cfg.bartender.maxDrinksPerPlayer = 99; // 应钳制到 10
        cfg.bounty.enabled = true;
        cfg.bounty.rewardCoins = 9999; // 应钳制到 500
        cfg.surveillance.enabled = true;
        cfg.surveillance.scanRadius = 0.5; // 应钳制到 2.0
        cfg.surveillance.maxLogEntries = 99; // 应钳制到 12

        NpcConfigData restored = NpcConfigData.fromJson(cfg.toJson());
        assertEquals(0.2f, restored.medic.auraMaxMoodCap, 1e-5f);
        assertEquals(10, restored.medic.maxShieldsPerPlayer);
        assertEquals(48.0, restored.coroner.autopsyRadius, 1e-6);
        assertEquals(5, restored.conductor.lockdownSeconds);
        assertEquals(10, restored.bartender.maxDrinksPerPlayer);
        assertEquals(500, restored.bounty.rewardCoins);
        assertEquals(2.0, restored.surveillance.scanRadius, 1e-6);
        assertEquals(12, restored.surveillance.maxLogEntries);

        NpcConfigData.OverlayMeta meta = NpcConfigData.parseOverlayMeta(restored.toOverlayMetaJson());
        assertTrue(meta.coronerEnabled);
        assertEquals(48.0, meta.coronerRadius, 1e-6);
        assertTrue(meta.surveillanceEnabled);
        assertEquals(2.0, meta.surveillanceRadius, 1e-6);
    }
}
