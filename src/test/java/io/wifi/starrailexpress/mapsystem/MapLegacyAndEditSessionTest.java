package io.wifi.starrailexpress.mapsystem;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.wifi.starrailexpress.api.AreasSettingUtils;
import io.wifi.starrailexpress.game.data.MapConfig;
import io.wifi.starrailexpress.mapsystem.editor.MapEditSession;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class MapLegacyAndEditSessionTest {
    @TempDir
    Path tempDir;

    @Test
    void legacyFlatAndNestedJsonMigrateCleanlyToLocalManifestAndRelocate() {
        String legacyJson = """
                {
                  "spectatorSpawnPos": { "x": 523.0, "y": 80.0, "z": 224.0, "yaw": -90.0, "pitch": 15.0 },
                  "playAreaOffset": { "x": 0, "y": 0, "z": 0 },
                  "playArea": { "minX": 500, "minY": 30, "minZ": 200, "maxX": 540, "maxY": 110, "maxZ": 300 },
                  "resetTemplateArea": { "minX": 500, "minY": 30, "minZ": 0, "maxX": 540, "maxY": 110, "maxZ": 100 },
                  "resetPasteArea": { "minX": 500, "minY": 30, "minZ": 200, "maxX": 540, "maxY": 110, "maxZ": 300 },
                  "roomCount": 2,
                  "roomPositions": {
                    "1": { "x": 510.5, "y": 40.0, "z": 210.5 },
                    "2": { "x": 520.5, "y": 40.0, "z": 220.5 }
                  },
                  "canJump": true,
                  "canSwim": false,
                  "gravity": 0.04,
                  "effect": ["minecraft:speed,1"],
                  "disabledTasks": ["sleep"],
                  "enableSceneTask": ["dust"],
                  "settings": {
                    "meetingEnabled": true,
                    "meetingPosition": { "x": 515.0, "y": 42.0, "z": 250.0 }
                  }
                }
                """;
        JsonObject root = JsonParser.parseString(legacyJson).getAsJsonObject();
        MapConfig.MapEntry vote = new MapConfig.MapEntry("legacy_ship", "海盗船", "旧版测试图", "0xFFF72585", 16);
        vote.minCount = 4;

        MapPackageManifest local = MapPackageManifest.fromLegacyJson(
                "legacy_ship",
                root,
                vote,
                List.of(new BlockPos(505, 35, 205)),
                Map.of(new BlockPos(512, 36, 212), 4),
                List.of("mg_wire"),
                List.of(),
                List.of());

        assertEquals(MapPackageManifest.CoordinateSpace.LOCAL, local.coordinateSpace);
        assertEquals(new MapPackageManifest.IntPos(500, 30, 200), local.defaultOrigin);
        assertTrue(local.settings.canJump);
        assertFalse(local.settings.canSimpleSwim);
        assertEquals(-0.04, local.settings.gravityModifier, 1e-6);
        assertTrue(local.settings.mobEffects.contains("minecraft:speed,1"));
        assertTrue(local.settings.disabledTasks.contains("sleep"));
        assertTrue(local.settings.enableSceneTask.contains("dust"));
        assertEquals("海盗船", local.vote.displayName);
        assertEquals(4, local.vote.minCount);

        // 局部坐标应已相对 (500, 30, 200) 归一化
        assertEquals(10.5, local.roomPositions.get(1).x, 1e-6);
        assertEquals(15.0, local.settings.meetingPosition.x, 1e-6);
        assertEquals(5, local.resetPoints.getFirst().x);
        assertEquals(12, local.taskPoints.getFirst().x);

        // 迁移到新世界坐标 (-1000, 100, 3000)
        MapPackageManifest relocated = local.resolveToWorld(new BlockPos(-1000, 100, 3000));
        assertEquals(-989.5, relocated.roomPositions.get(1).x, 1e-6);
        assertEquals(110.0, relocated.roomPositions.get(1).y, 1e-6);
        assertEquals(3010.5, relocated.roomPositions.get(1).z, 1e-6);
        assertEquals(-985.0, relocated.settings.meetingPosition.x, 1e-6);
        assertEquals(-988, relocated.taskPoints.getFirst().x);
    }

    @Test
    void editSessionSupportsUndoRedoAndSurvivesRestartPersistence() throws Exception {
        MapPackageManifest worldDraft = new MapPackageManifest().ensureDefaults();
        worldDraft.id = "custom_station";
        worldDraft.coordinateSpace = MapPackageManifest.CoordinateSpace.WORLD;
        worldDraft.playArea = new MapPackageManifest.BoxData(10, 60, 10, 50, 80, 50);
        worldDraft.roomPositions.put(1, new MapPackageManifest.Vec3Data(15, 65, 15));

        MapEditSession session = new MapEditSession("custom_station", new BlockPos(10, 60, 10), worldDraft);

        // 模拟编辑点位与添加自定义任务
        session.pushManifestUndo("移动房间 #1");
        session.draft.roomPositions.put(1, new MapPackageManifest.Vec3Data(22, 66, 28));
        session.pushManifestUndo("添加任务点");
        session.draft.taskPoints.add(new MapPackageManifest.TaskPointEntry(25, 65, 30, 16, "厨房炉灶", true));
        session.draft.settings.meetingPosition = new AreasSettingUtils.StoreableVec3(30, 65, 30);
        session.selPos1 = new BlockPos(12, 61, 12);
        session.selPos2 = new BlockPos(20, 70, 20);
        session.markBlockDirty(18);

        assertEquals(2, session.undoCount());
        assertTrue(session.dirtyMeta);
        assertTrue(session.dirtyBlocks);
        assertEquals(18, session.dirtyBlockCount);

        // 模拟服务器重启前落盘 & 重启后恢复
        Path draftFile = tempDir.resolve("custom_station.draft.json");
        session.saveDraftTo(draftFile);

        MapEditSession restored = MapEditSession.loadDraftFrom(draftFile);
        assertNotNull(restored);
        assertEquals("custom_station", restored.mapId);
        assertEquals(new BlockPos(10, 60, 10), restored.origin);
        assertTrue(restored.dirtyMeta);
        assertTrue(restored.dirtyBlocks);
        assertEquals(18, restored.dirtyBlockCount);
        assertEquals(22.0, restored.draft.roomPositions.get(1).x, 1e-6);
        assertEquals(1, restored.draft.taskPoints.size());
        assertTrue(restored.draft.taskPoints.getFirst().custom);
        assertEquals("厨房炉灶", restored.draft.taskPoints.getFirst().label);
        assertEquals(new BlockPos(12, 61, 12), restored.selPos1);
        assertEquals(new BlockPos(20, 70, 20), restored.selPos2);

        // 导出为 LOCAL 坐标准备打包写入 .sremap
        MapPackageManifest localOut = restored.toLocalManifestForSave();
        assertEquals(MapPackageManifest.CoordinateSpace.LOCAL, localOut.coordinateSpace);
        assertEquals(12.0, localOut.roomPositions.get(1).x, 1e-6);
        assertEquals(15, localOut.taskPoints.getFirst().x);
    }
}
