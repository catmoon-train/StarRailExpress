package io.wifi.starrailexpress.game.modes.doors.map;

import io.wifi.starrailexpress.api.AreasSettings;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.game.MapManager;
import io.wifi.starrailexpress.game.data.MapStatusBarType;
import io.wifi.starrailexpress.game.modes.doors.SREDoorGameMode;
import io.wifi.starrailexpress.mapsystem.MapPackageLoader;
import io.wifi.starrailexpress.mapsystem.MapPackageRepository;
import io.wifi.starrailexpress.scenery.network.SceneAssetNetwork;
import io.wifi.starrailexpress.scenery.server.SceneAssetServer;
import io.wifi.starrailexpress.scenery.server.SceneLibrary;
import io.wifi.starrailexpress.skybox.SkyboxType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Door 模式专属 tmm:switchmap 内置地图预设与旧图效果隔离器。
 */
public final class DoorMapConfig {
    public static final String MAP_ID = "door_hotel";
    public static final String DISPLAY_NAME_KEY = "map.sre.door_hotel.name";
    public static final String DESCRIPTION_KEY = "map.sre.door_hotel.desc";

    private DoorMapConfig() {
    }

    public static boolean isBuiltInId(String mapName) {
        if (mapName == null) {
            return false;
        }
        String normalized = mapName.trim().replace('\\', '/').toLowerCase(Locale.ROOT);
        if (normalized.endsWith(".json")) {
            normalized = normalized.substring(0, normalized.length() - 5);
        } else if (normalized.endsWith(".sremap")) {
            normalized = normalized.substring(0, normalized.length() - 7);
        }
        return MAP_ID.equals(normalized);
    }

    public static boolean hasCustomOverrideOnDisk(MinecraftServer server) {
        if (server == null) {
            return false;
        }
        if (MapPackageRepository.hasPackage(server, MAP_ID)) {
            return true;
        }
        try {
            return Files.isRegularFile(MapPackageRepository.resolveLegacyJsonPath(server, MAP_ID));
        } catch (Exception ignored) {
            return false;
        }
    }

    /**
     * 构造干净的诡门酒店默认地图设置，彻底屏蔽上一张地图残留效果。
     */
    public static AreasSettings createDefaultSettings() {
        AreasSettings s = new AreasSettings();
        s.noReset = true;
        s.mustCopy = false;
        s.customMapFeatures = new ArrayList<>();

        s.canJump = true;
        s.canInLava = true;
        s.canSwim = true;
        s.canSimpleSwim = true;
        s.canUnderWater = true;
        s.allowInDeepWater = true;
        s.enableOxygenDrowning = false;
        s.killerNoDrowing = true;
        s.deadInDarknessTime = 0;
        s.bannedBlock = new ArrayList<>();
        s.mobEffects = new ArrayList<>();
        s.initialItems = new ArrayList<>();

        s.minigameQuestEnabled = false;
        s.minigameInMoodTasks = false;
        s.minigameOnlyTasks = false;
        s.minigameTaskTokenReward = -1;
        s.minigameMoodExtraCoins = -1;

        s.gravityModifier = 0.0;
        s.fallToDeathHeight = 0;
        s.mapStatusBar = MapStatusBarType.NONE;

        s.snowEnabled = false;
        s.sandEnabled = false;

        s.fogEnabled = true;
        s.fogEnd = 42.0f;
        s.fogShape = AreasSettings.FogShape.SPHERE;
        s.fogColor = "#0B0810";
        s.weather = AreasSettings.MinecraftWeather.clear;
        s.time = 18000L;
        s.daylightCycle = false;
        s.weatherCycle = false;
        s.worldShaderPreset = AreasSettings.WorldShaderPreset.NONE;
        s.worldShaderStrength = 0.92f;
        s.landscapeHorizonPreset = AreasSettings.LandscapeHorizonPreset.NONE;

        s.skyboxEnabled = false;
        s.skyboxType = SkyboxType.PIXEL_NIGHT;

        s.haveOutsideSound = false;
        s.sceneInsideSound = AreasSettings.BackgroundAmbienceSound.none;
        s.customInsideSoundId = "";
        s.indoorSoundVolume = 0.0f;
        s.sceneOutsideSound = AreasSettings.BackgroundAmbienceSound.none;
        s.customOutsideSoundId = "";
        s.outdoorSoundVolume = 0.0f;

        s.meetingEnabled = false;
        s.bodyMeetingEnabled = false;
        s.bellMeetingEnabled = false;
        s.halloweenEventEnabled = false;
        s.christmasEventEnabled = false;
        s.planeCrashEventEnabled = false;

        s.disabledTasks = new HashSet<>();
        s.disabledTasks.add("OUTSIDE");
        s.disabledRoles = new HashSet<>();
        s.disabledModifiers = new HashSet<>();
        s.enabledRoles = new HashSet<>();
        s.enabledModifiers = new HashSet<>();
        s.forcedRoles = new HashSet<>();
        s.forcedModifiers = new HashSet<>();
        s.enableSceneTask = new HashSet<>();
        return s;
    }

    public static boolean applyBuiltInMap(ServerLevel level) {
        if (level == null) {
            return false;
        }
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(level);
        areas.mapName = MAP_ID;
        areas.mapDisplayName = DISPLAY_NAME_KEY;
        areas.mapDescription = DESCRIPTION_KEY;
        areas.areasSettings = createDefaultSettings();

        SceneLibrary.clearScene(areas);
        areas.availableMinigameIds.clear();
        areas.sabotageMinigameIds.clear();
        areas.gameModes.clear();
        areas.gameModes.add("canyuesama:door_mode");

        BlockPos origin = SREDoorGameMode.PROCEDURAL_ORIGIN;
        areas.setPlayArea(new AABB(
                origin.getX() - 32, origin.getY() - 8, origin.getZ() - 8,
                origin.getX() + 32, origin.getY() + 24, origin.getZ() + 96));
        areas.setSpectatorSpawnPos(new AreasWorldComponent.PosWithOrientation(
                origin.getX() + 0.5, origin.getY() + 3.0, origin.getZ() + 4.5, 0.0f, 15.0f));
        areas.setResetTemplateArea(new AABB(0, 0, 0, 0, 0, 0));
        areas.setResetPasteArea(new AABB(0, 0, 0, 0, 0, 0));
        // 房间锚点统一落到 Door 酒店出生点，清掉上一张地图残留的房间坐标
        applyDoorSpawnAnchor(areas, null);

        MapPackageLoader.clearDimension(level);
        MapManager.last_start_map = MAP_ID;
        areas.sync();
        SceneAssetServer.activate(level);
        SceneAssetNetwork.sendManifestToAll(level);
        return true;
    }

    /** Door 酒店 0 号接待大厅建成前的兜底站位，与开局兜底传送保持一致。 */
    public static BlockPos defaultSpawnPos() {
        return SREDoorGameMode.PROCEDURAL_ORIGIN.offset(0, 1, 3);
    }

    /** 酒店出生点的方块坐标 → 通用房间锚点坐标（保留传送代码里 +1 格的站位习惯）。 */
    public static Vec3 doorSpawnAnchorVec(BlockPos doorsSpawn) {
        BlockPos spawn = doorsSpawn != null ? doorsSpawn : defaultSpawnPos();
        return new Vec3(spawn.getX() + 0.5D, spawn.getY(), spawn.getZ() + 0.5D);
    }

    /**
     * 把所有房间出生点登记为 Door 程序化酒店的出生点。
     *
     * <p>赌徒回房间、返魂义警选择房间复生、随机房间传送等通用逻辑都按
     * {@code AreasWorldComponent} 的房间锚点解析，Door 模式没有「各自房间」的概念，
     * 因此统一指向酒店入口，避免沿用上一张地图残留的房间坐标或直接找不到锚点。
     */
    public static void applyDoorSpawnAnchor(AreasWorldComponent areas, BlockPos doorsSpawn) {
        if (areas == null) {
            return;
        }
        areas.setRoomCount(1);
        Map<Integer, Vec3> positions = areas.getRoomPositions();
        positions.clear();
        positions.put(1, doorSpawnAnchorVec(doorsSpawn));
        areas.sync();
    }

    public static final class AreasBackup {
        private final String mapName;
        private final String mapDisplayName;
        private final String mapDescription;
        private final String settingsJson;
        private final AABB playArea;
        private final AreasWorldComponent.PosWithOrientation spectatorSpawnPos;
        private final AABB resetTemplateArea;
        private final AABB resetPasteArea;
        private final int roomCount;
        private final Map<Integer, Vec3> roomPositions;
        private final String sceneId;
        private final boolean sceneAreaConfigured;
        private final AABB sceneArea;
        private final AreasWorldComponent.ScrollAxis sceneScroll;
        private final Vec3 sceneDisplayOffset;
        private final String sceneAssetHash;
        private final String sceneAssetRemoteUrl;
        private final boolean sceneAssetTrusted;
        private final HashSet<String> availableMinigameIds;
        private final HashSet<String> sabotageMinigameIds;
        private final List<String> gameModes;
        private final String lastStartMap;

        private AreasBackup(AreasWorldComponent areas) {
            this.mapName = areas.mapName;
            this.mapDisplayName = areas.mapDisplayName;
            this.mapDescription = areas.mapDescription;
            this.settingsJson = AreasWorldComponent.GSON.toJson(
                    areas.areasSettings != null ? areas.areasSettings : new AreasSettings());
            this.playArea = areas.getPlayArea();
            this.spectatorSpawnPos = areas.getSpectatorSpawnPos();
            this.resetTemplateArea = areas.getResetTemplateArea();
            this.resetPasteArea = areas.getResetPasteArea();
            this.roomCount = areas.getRoomCount();
            this.roomPositions = new HashMap<>(areas.getRoomPositions());
            this.sceneId = areas.getSceneId();
            this.sceneAreaConfigured = areas.isSceneAreaConfigured();
            this.sceneArea = areas.getSceneArea();
            this.sceneScroll = areas.getSceneScroll();
            this.sceneDisplayOffset = areas.getSceneDisplayOffset();
            this.sceneAssetHash = areas.getSceneAssetHash();
            this.sceneAssetRemoteUrl = areas.getSceneAssetRemoteUrl();
            this.sceneAssetTrusted = areas.isSceneAssetTrusted();
            this.availableMinigameIds = new HashSet<>(areas.availableMinigameIds);
            this.sabotageMinigameIds = new HashSet<>(areas.sabotageMinigameIds);
            this.gameModes = new ArrayList<>(areas.gameModes);
            this.lastStartMap = MapManager.last_start_map;
        }

        public static AreasBackup capture(AreasWorldComponent areas) {
            return areas != null ? new AreasBackup(areas) : null;
        }

        public String originalMapName() {
            return mapName;
        }

        public void restorePlayAreaOnly(AreasWorldComponent areas) {
            if (areas == null) {
                return;
            }
            if (playArea != null) {
                areas.setPlayArea(playArea);
            }
            restoreRoomPositions(areas);
            areas.sync();
        }

        /** 房间锚点是 Door 模式运行期写入的，结束必须还原，避免污染服主自己的地图配置。 */
        private void restoreRoomPositions(AreasWorldComponent areas) {
            Map<Integer, Vec3> current = areas.getRoomPositions();
            current.clear();
            if (roomPositions != null) {
                current.putAll(roomPositions);
            }
        }

        public void restore(ServerLevel level, AreasWorldComponent areas) {
            if (areas == null) {
                return;
            }
            areas.mapName = mapName;
            areas.mapDisplayName = mapDisplayName;
            areas.mapDescription = mapDescription;
            try {
                AreasSettings parsed = AreasWorldComponent.GSON.fromJson(settingsJson, AreasSettings.class);
                areas.areasSettings = parsed != null ? parsed : new AreasSettings();
            } catch (Exception ignored) {
                areas.areasSettings = new AreasSettings();
            }
            if (playArea != null) areas.setPlayArea(playArea);
            if (spectatorSpawnPos != null) areas.setSpectatorSpawnPos(spectatorSpawnPos);
            if (resetTemplateArea != null) areas.setResetTemplateArea(resetTemplateArea);
            if (resetPasteArea != null) areas.setResetPasteArea(resetPasteArea);
            areas.setRoomCount(roomCount);
            restoreRoomPositions(areas);

            areas.setSceneId(sceneId);
            areas.setSceneAreaConfigured(sceneAreaConfigured);
            if (sceneArea != null) areas.setSceneArea(sceneArea);
            areas.setSceneScroll(sceneScroll);
            areas.setSceneDisplayOffset(sceneDisplayOffset);
            areas.setSceneAssetHash(sceneAssetHash);
            areas.setSceneAssetRemoteUrl(sceneAssetRemoteUrl);
            areas.setSceneAssetTrusted(sceneAssetTrusted);

            areas.availableMinigameIds.clear();
            areas.availableMinigameIds.addAll(availableMinigameIds);
            areas.sabotageMinigameIds.clear();
            areas.sabotageMinigameIds.addAll(sabotageMinigameIds);
            areas.gameModes.clear();
            areas.gameModes.addAll(gameModes);

            MapManager.last_start_map = lastStartMap != null ? lastStartMap : "";
            areas.sync();
            if (level != null) {
                SceneAssetServer.activate(level);
                SceneAssetNetwork.sendManifestToAll(level);
            }
        }
    }
}
