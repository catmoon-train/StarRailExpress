/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package io.wifi.starrailexpress.game;
import io.wifi.utils.SreI18n;

import com.google.gson.*;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.AreasSettings;
import io.wifi.starrailexpress.network.MapIntroData;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.game.data.MapConfig;
import io.wifi.starrailexpress.game.data.ServerMapConfig;
import io.wifi.starrailexpress.game.data.MapConfig.MapEntry;
import io.wifi.starrailexpress.game.modes.funny.nianshou.NianMaps;
import io.wifi.starrailexpress.scenery.SceneAsset;
import io.wifi.starrailexpress.scenery.server.SceneLibrary;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicBoolean;

public class MapManager {
    private static final long MAX_IMPORTED_MAP_BYTES = 8L * 1024L * 1024L;
    private static final Gson gson = new Gson();
    private static final Gson prettyGson = new GsonBuilder()
            .setPrettyPrinting() // 关键步骤：启用格式化
            .create();
    private static final Random random = new Random();

    public static void updateSceneAssetMetadata(ServerLevel serverWorld, String mapName, String hash,
            AreasWorldComponent.ScrollAxis axis) throws IOException {
        Path mapsDir = serverWorld.getServer().getWorldPath(LevelResource.ROOT)
                .resolve("train_maps")
                .toAbsolutePath()
                .normalize();
        Path mapConfigPath = mapsDir.resolve(mapName + ".json").normalize();
        if (!mapConfigPath.startsWith(mapsDir) || !Files.isRegularFile(mapConfigPath)) {
            throw new IOException("Invalid map name or missing map config: " + mapName);
        }
        JsonObject root;
        try (FileReader reader = new FileReader(mapConfigPath.toFile(), StandardCharsets.UTF_8)) {
            root = JsonParser.parseReader(reader).getAsJsonObject();
        }
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(serverWorld);
        if (!areas.getSceneId().isBlank()) {
            SceneLibrary.Result result = SceneLibrary.updateCurrent(serverWorld);
            if (!result.success()) {
                throw new IOException(result.message());
            }
            setSceneReference(root, areas.getSceneId());
        } else {
            root.addProperty("sceneScroll", axis.name());
            root.add("sceneDisplayOffset", vec3Json(areas.getSceneDisplayOffset()));
            root.add("sceneAsset", sceneAssetJson(areas, hash));
        }

        Path temp = mapConfigPath.resolveSibling(mapConfigPath.getFileName() + ".tmp");
        Files.writeString(temp, prettyGson.toJson(root), StandardCharsets.UTF_8);
        try {
            Files.move(temp, mapConfigPath, java.nio.file.StandardCopyOption.ATOMIC_MOVE,
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (java.nio.file.AtomicMoveNotSupportedException ignored) {
            Files.move(temp, mapConfigPath, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
    }

    public static void updateMapSceneReference(ServerLevel serverWorld, String mapName, String sceneId)
            throws IOException {
        Path mapConfigPath = resolveMapConfigPath(serverWorld, mapName);
        if (!Files.isRegularFile(mapConfigPath)) {
            throw new IOException(SreI18n.tr("sre.auto.8d1238bf0637") + mapName);
        }
        JsonObject root;
        try (FileReader reader = new FileReader(mapConfigPath.toFile(), StandardCharsets.UTF_8)) {
            root = JsonParser.parseReader(reader).getAsJsonObject();
        }
        setSceneReference(root, sceneId);
        Path temp = mapConfigPath.resolveSibling(mapConfigPath.getFileName() + ".scene.tmp");
        Files.writeString(temp, prettyGson.toJson(root), StandardCharsets.UTF_8);
        atomicMove(temp, mapConfigPath);
    }

    /**
     * 删除指定地图文件
     * 
     * @param serverWorld 服务器世界
     * @param mapName     地图名称
     * @return 是否成功删除
     */
    public static boolean removeMapWithoutTry(ServerLevel serverWorld, String mapName)
            throws Exception {
        Path mapConfigPath = resolveMapConfigPath(serverWorld, mapName);
        if (!Files.isRegularFile(mapConfigPath)) {
            return false;
        }
        return Files.deleteIfExists(mapConfigPath);
    }

    /**
     * 保存当前地图配置到指定的地图文件
     * 
     * @param serverWorld   服务器世界
     * @param mapName       地图名称
     * @param overwriteFile 是否覆盖文件
     * @return 是否成功保存
     */
    public static boolean saveCurrentMapWithoutTry(ServerLevel serverWorld, String mapName, boolean overwriteFile)
            throws Exception {
        // 获取AreasWorldComponent中的当前配置
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(serverWorld);

        Path mapConfigPath = resolveMapConfigPath(serverWorld, mapName);
        File mapConfigFile = mapConfigPath.toFile();
        if (mapConfigFile.exists() && !overwriteFile) {
            return false;
        }
        if (!mapConfigFile.getParentFile().exists()) {
            mapConfigFile.getParentFile().mkdirs();
        }
        // 创建JSON对象并填充当前地图配置，使用新的嵌套结构
        JsonObject jsonObject = new JsonObject();
        if (areas.areasSettings == null)
            areas.areasSettings = new AreasSettings();
        jsonObject.add("settings", gson.toJsonTree(areas.areasSettings));

        // 保存出生点位置 - 使用嵌套对象
        JsonObject spawnPosObj = new JsonObject();
        spawnPosObj.addProperty("x", areas.getSpawnPos().pos.x());
        spawnPosObj.addProperty("y", areas.getSpawnPos().pos.y());
        spawnPosObj.addProperty("z", areas.getSpawnPos().pos.z());
        spawnPosObj.addProperty("yaw", areas.getSpawnPos().yaw);
        spawnPosObj.addProperty("pitch", areas.getSpawnPos().pitch);
        jsonObject.add("spawnPos", spawnPosObj);

        // 保存观战者出生点位置 - 使用嵌套对象
        JsonObject spectatorSpawnPosObj = new JsonObject();
        spectatorSpawnPosObj.addProperty("x", areas.getSpectatorSpawnPos().pos.x());
        spectatorSpawnPosObj.addProperty("y", areas.getSpectatorSpawnPos().pos.y());
        spectatorSpawnPosObj.addProperty("z", areas.getSpectatorSpawnPos().pos.z());
        spectatorSpawnPosObj.addProperty("yaw", areas.getSpectatorSpawnPos().yaw);
        spectatorSpawnPosObj.addProperty("pitch", areas.getSpectatorSpawnPos().pitch);
        jsonObject.add("spectatorSpawnPos", spectatorSpawnPosObj);

        // // 保存准备区域 - 使用嵌套对象
        // 准备区域使用文件里的
        // JsonObject readyAreaObj = new JsonObject();
        // readyAreaObj.addProperty("minX", areas.getReadyArea().minX);
        // readyAreaObj.addProperty("minY", areas.getReadyArea().minY);
        // readyAreaObj.addProperty("minZ", areas.getReadyArea().minZ);
        // readyAreaObj.addProperty("maxX", areas.getReadyArea().maxX);
        // readyAreaObj.addProperty("maxY", areas.getReadyArea().maxY);
        // readyAreaObj.addProperty("maxZ", areas.getReadyArea().maxZ);
        // jsonObject.add("readyArea", readyAreaObj);

        // 保存游戏区域偏移 - 使用嵌套对象
        JsonObject playAreaOffsetObj = new JsonObject();
        playAreaOffsetObj.addProperty("x", areas.getPlayAreaOffset().x());
        playAreaOffsetObj.addProperty("y", areas.getPlayAreaOffset().y());
        playAreaOffsetObj.addProperty("z", areas.getPlayAreaOffset().z());
        jsonObject.add("playAreaOffset", playAreaOffsetObj);

        // 保存游戏区域 - 使用嵌套对象
        JsonObject playAreaObj = new JsonObject();
        playAreaObj.addProperty("minX", areas.getPlayArea().minX);
        playAreaObj.addProperty("minY", areas.getPlayArea().minY);
        playAreaObj.addProperty("minZ", areas.getPlayArea().minZ);
        playAreaObj.addProperty("maxX", areas.getPlayArea().maxX);
        playAreaObj.addProperty("maxY", areas.getPlayArea().maxY);
        playAreaObj.addProperty("maxZ", areas.getPlayArea().maxZ);
        jsonObject.add("playArea", playAreaObj);

        if (!areas.getSceneId().isBlank()) {
            jsonObject.addProperty("scene", areas.getSceneId());
        } else if (areas.isSceneAreaConfigured()) {
            JsonObject sceneAreaObj = new JsonObject();
            sceneAreaObj.addProperty("minX", areas.getSceneArea().minX);
            sceneAreaObj.addProperty("minY", areas.getSceneArea().minY);
            sceneAreaObj.addProperty("minZ", areas.getSceneArea().minZ);
            sceneAreaObj.addProperty("maxX", areas.getSceneArea().maxX);
            sceneAreaObj.addProperty("maxY", areas.getSceneArea().maxY);
            sceneAreaObj.addProperty("maxZ", areas.getSceneArea().maxZ);
            jsonObject.add("sceneArea", sceneAreaObj);
            jsonObject.addProperty("sceneScroll", areas.getSceneScroll().name());
            jsonObject.add("sceneDisplayOffset", vec3Json(areas.getSceneDisplayOffset()));
            if (!areas.getSceneAssetHash().isBlank()
                    || !areas.getSceneAssetRemoteUrl().isBlank()
                    || areas.isSceneAssetTrusted()) {
                JsonObject sceneAssetObj = new JsonObject();
                sceneAssetObj.addProperty("schema", SceneAsset.CURRENT_SCHEMA);
                if (!areas.getSceneAssetHash().isBlank()) {
                    sceneAssetObj.addProperty("sha256", areas.getSceneAssetHash());
                }
                if (!areas.getSceneAssetRemoteUrl().isBlank()) {
                    sceneAssetObj.addProperty("url", areas.getSceneAssetRemoteUrl());
                }
                sceneAssetObj.addProperty("trusted", areas.isSceneAssetTrusted());
                jsonObject.add("sceneAsset", sceneAssetObj);
            }
        }

        // 保存重置粘贴区域 - 使用嵌套对象
        JsonObject resetPasteAreaObj = new JsonObject();
        resetPasteAreaObj.addProperty("minX", areas.getResetPasteArea().minX);
        resetPasteAreaObj.addProperty("minY", areas.getResetPasteArea().minY);
        resetPasteAreaObj.addProperty("minZ", areas.getResetPasteArea().minZ);
        resetPasteAreaObj.addProperty("maxX", areas.getResetPasteArea().maxX);
        resetPasteAreaObj.addProperty("maxY", areas.getResetPasteArea().maxY);
        resetPasteAreaObj.addProperty("maxZ", areas.getResetPasteArea().maxZ);
        jsonObject.add("resetPasteArea", resetPasteAreaObj);

        // 保存重置模板区域 - 使用嵌套对象
        JsonObject resetTemplateAreaObj = new JsonObject();
        resetTemplateAreaObj.addProperty("minX", areas.getResetTemplateArea().minX);
        resetTemplateAreaObj.addProperty("minY", areas.getResetTemplateArea().minY);
        resetTemplateAreaObj.addProperty("minZ", areas.getResetTemplateArea().minZ);
        resetTemplateAreaObj.addProperty("maxX", areas.getResetTemplateArea().maxX);
        resetTemplateAreaObj.addProperty("maxY", areas.getResetTemplateArea().maxY);
        resetTemplateAreaObj.addProperty("maxZ", areas.getResetTemplateArea().maxZ);
        jsonObject.add("resetTemplateArea", resetTemplateAreaObj);

        // 保存房间数量
        jsonObject.addProperty("roomCount", areas.getRoomCount());

        // 保存房间位置 - 使用嵌套对象
        JsonObject roomPositionsObj = new JsonObject();
        for (int i = 1; i <= areas.getRoomCount(); i++) {
            Vec3 roomPos = areas.getRoomPosition(i);
            if (roomPos != null) {
                JsonObject posObj = new JsonObject();
                posObj.addProperty("x", roomPos.x());
                posObj.addProperty("y", roomPos.y());
                posObj.addProperty("z", roomPos.z());
                roomPositionsObj.add(String.valueOf(i), posObj);
            }
        }
        jsonObject.add("roomPositions", roomPositionsObj);
        // disabledTasks / disabledRoles / disabledModifiers 已迁移到 areasSettings（见 AreasSettings）
        // 保存到地图 JSON 根级 enableSceneTask 键（格式不变，实际数据已迁移到 areasSettings）
        jsonObject.add("enableSceneTask", gson.toJsonTree(areas.areasSettings.enableSceneTask));
        // 保存支持的游戏模式列表
        jsonObject.add("gameModes", gson.toJsonTree(areas.gameModes));

        // 写入文件
        Path temp = mapConfigPath.resolveSibling(mapConfigPath.getFileName() + ".save.tmp");
        Files.writeString(temp, prettyGson.toJson(jsonObject), StandardCharsets.UTF_8);
        atomicMove(temp, mapConfigPath);

        areas.mapName = normalizedMapName(mapName);
        areas.sync();
        SRE.LOGGER.info("Successfully saved map: " + mapName);
        return true;
    }

    public static boolean saveCurrentMap(ServerLevel serverWorld, String mapName, boolean overwriteFile) {
        try {
            return saveCurrentMapWithoutTry(serverWorld, mapName, overwriteFile);
        } catch (Exception e) {
            SRE.LOGGER.error("Failed to save map: " + mapName, e);
            return false;
        }
    }

    public static String last_start_map = "";

    public static MapEntry getVoteMapInfo(ServerLevel serverWorld, String mapId) {
        HashMap<String, MapConfig.MapEntry> mapConfigHashMap = new HashMap<>();
        for (MapEntry map : ServerMapConfig.getInstance(serverWorld).getMaps()) {
            mapConfigHashMap.put(map.id, map);
        }
        var mapConfig = mapConfigHashMap.getOrDefault(mapId, null);
        if (mapConfig == null)
            return null;
        return mapConfig;
    }

    /**
     * 解析地图 JSON 的属性配置：把 {@code settings} 反序列化成 {@link AreasSettings}，
     * 再套用旧版扁平键兼容（{@code canSwim}→{@code canSimpleSwim}、{@code effect}→{@code mobEffects}、
     * {@code gravity}→{@code gravityModifier} 等），最后做空值兜底。
     *
     * <p>
     * 「实际加载地图」（{@link #loadMap}）与「浏览地图属性」（地图介绍 / 轮抽界面用的
     * {@code MapIntroData}）都走这里，保证两边判断完全一致；
     * 单个旧键畸形只记日志，不影响整张地图的解析。
     */
    public static AreasSettings parseAreasSettings(JsonObject jsonObject) {
        AreasSettings settings;
        if (jsonObject != null && jsonObject.has("settings")) {
            try {
                settings = gson.fromJson(jsonObject.get("settings"), AreasSettings.class);
            } catch (Exception e) {
                settings = new AreasSettings();
                SRE.LOGGER.error("Error while loading map config 'settings'", e);
            }
        } else {
            settings = new AreasSettings();
        }
        if (settings == null) {
            settings = new AreasSettings();
        }
        if (jsonObject == null) {
            return withDefaults(settings);
        }
        JsonObject settingsJson = jsonObject.has("settings") && jsonObject.get("settings").isJsonObject()
                ? jsonObject.getAsJsonObject("settings")
                : null;
        // disabled* 曾经写在地图 JSON 的根级键上，迁移到 settings 后仍需兼容读取
        settings.disabledTasks = mergeLegacyStringSet(jsonObject, settingsJson, "disabledTasks",
                settings.disabledTasks);
        settings.disabledRoles = mergeLegacyStringSet(jsonObject, settingsJson, "disabledRoles",
                settings.disabledRoles);
        settings.disabledModifiers = mergeLegacyStringSet(jsonObject, settingsJson, "disabledModifiers",
                settings.disabledModifiers);
        try {
            if (jsonObject.has("noReset")) {
                settings.noReset = jsonObject.get("noReset").getAsBoolean();
            }
            if (jsonObject.has("mustCopy")) {
                settings.mustCopy = jsonObject.get("mustCopy").getAsBoolean();
            }
            if (jsonObject.has("haveOutsideSound")) {
                settings.haveOutsideSound = jsonObject.get("haveOutsideSound").getAsBoolean();
            }
            if (jsonObject.has("sceneOutsideSound")) {
                settings.sceneOutsideSound = AreasSettings.BackgroundAmbienceSound
                        .valueOf(jsonObject.get("sceneOutsideSound").getAsString());
                if (settings.sceneOutsideSound == null) {
                    settings.sceneOutsideSound = AreasSettings.BackgroundAmbienceSound.train;
                }
            }

            // 以下均为旧版格式兼容
            if (jsonObject.has("fallToDeathHeight")) {
                settings.fallToDeathHeight = jsonObject.get("fallToDeathHeight").getAsInt();
            }
            if (jsonObject.has("canJump")) {
                settings.canJump = jsonObject.get("canJump").getAsBoolean();
            }
            if (jsonObject.has("canSwim")) {
                settings.canSimpleSwim = jsonObject.get("canSwim").getAsBoolean();
            }
            if (jsonObject.has("enableOxygenDrowning")) {
                settings.enableOxygenDrowning = jsonObject.get("enableOxygenDrowning").getAsBoolean();
            }
            if (jsonObject.has("mapStatusBar")) {
                settings.mapStatusBar = io.wifi.starrailexpress.game.data.MapStatusBarType
                        .byName(jsonObject.get("mapStatusBar").getAsString());
            }
            if (jsonObject.has("snowEnabled")) {
                settings.snowEnabled = jsonObject.get("snowEnabled").getAsBoolean();
            }
            if (jsonObject.has("sandEnabled")) {
                settings.sandEnabled = jsonObject.get("sandEnabled").getAsBoolean();
            }
            if (jsonObject.has("fogEnabled")) {
                settings.fogEnabled = jsonObject.get("fogEnabled").getAsBoolean();
            }
            if (jsonObject.has("fogEnd")) {
                settings.fogEnd = jsonObject.get("fogEnd").getAsFloat();
            }
            if (jsonObject.has("fogShape")) {
                settings.fogShape = AreasSettings.FogShape
                        .valueOf(jsonObject.get("fogShape").getAsString().toUpperCase());
            }
            if (jsonObject.has("fogColor") && jsonObject.get("fogColor").isJsonPrimitive()) {
                settings.fogColor = jsonObject.get("fogColor").getAsString();
            }
            if (jsonObject.has("weather")) {
                settings.weather = AreasSettings.MinecraftWeather
                        .valueOf(jsonObject.get("weather").getAsString());
            }
            if (jsonObject.has("gravity")) {
                settings.gravityModifier = jsonObject.get("gravity").getAsDouble() - 0.08;
                SRE.LOGGER.info("Loaded old gravity modifier config: " + settings.gravityModifier);
            }
            if (jsonObject.has("effect")) {
                settings.mobEffects = new java.util.ArrayList<>();
                var effectElement = jsonObject.get("effect");
                if (effectElement.isJsonArray()) {
                    for (var e : effectElement.getAsJsonArray()) {
                        settings.mobEffects.add(e.getAsString());
                    }
                } else if (effectElement.isJsonPrimitive()) {
                    // 兼容旧格式：单个字符串 "namespace:id,level"
                    String oldFormat = effectElement.getAsString();
                    if (!oldFormat.isEmpty()) {
                        settings.mobEffects.add(oldFormat);
                    }
                }
                SRE.LOGGER.info("Loaded Old Effect Settings: {}", settings.mobEffects);
            }
            if (jsonObject.has("time")) {
                settings.time = jsonObject.get("time").getAsLong();
            }
            if (jsonObject.has("daylightCycle")) {
                settings.daylightCycle = jsonObject.get("daylightCycle").getAsBoolean();
            }
            if (jsonObject.has("weatherCycle")) {
                settings.weatherCycle = jsonObject.get("weatherCycle").getAsBoolean();
            }
            if (jsonObject.has("minigameQuestEnabled")) {
                settings.minigameQuestEnabled = jsonObject.get("minigameQuestEnabled").getAsBoolean();
            }
            if (jsonObject.has("minigameInMoodTasks")) {
                settings.minigameInMoodTasks = jsonObject.get("minigameInMoodTasks").getAsBoolean();
            }
            if (jsonObject.has("minigameOnlyTasks")) {
                settings.minigameOnlyTasks = jsonObject.get("minigameOnlyTasks").getAsBoolean();
            }
            if (jsonObject.has("minigameTaskTokenReward")) {
                settings.minigameTaskTokenReward = jsonObject.get("minigameTaskTokenReward").getAsInt();
            }
            if (jsonObject.has("minigameMoodExtraCoins")) {
                settings.minigameMoodExtraCoins = jsonObject.get("minigameMoodExtraCoins").getAsInt();
            }
            if (jsonObject.has("planeCrashEventEnabled")) {
                settings.planeCrashEventEnabled = jsonObject.get("planeCrashEventEnabled").getAsBoolean();
            }
            if (jsonObject.has("planeCrashTiltYaw")) {
                settings.planeCrashTiltYaw = jsonObject.get("planeCrashTiltYaw").getAsFloat();
            }
            if (jsonObject.has("planeCrashSpawnDistance")) {
                settings.planeCrashSpawnDistance = jsonObject.get("planeCrashSpawnDistance").getAsFloat();
            }
            if (jsonObject.has("planeCrashSpawnHeight")) {
                settings.planeCrashSpawnHeight = jsonObject.get("planeCrashSpawnHeight").getAsFloat();
            }
            if (jsonObject.has("initialItems")) {
                settings.initialItems = new java.util.ArrayList<>();
                var iiElement = jsonObject.get("initialItems");
                if (iiElement.isJsonArray()) {
                    for (var e : iiElement.getAsJsonArray()) {
                        settings.initialItems.add(e.getAsString());
                    }
                }
            }
        } catch (Exception e) {
            SRE.LOGGER.warn("Invalid legacy key in map config, keeping parsed settings as-is", e);
        }
        return withDefaults(settings);
    }

    /**
     * 合并旧版根级字符串集合键到 settings 字段。
     *
     * <p>
     * {@code disabledTasks} / {@code disabledRoles} / {@code disabledModifiers} 旧版写在地图 JSON 根级；
     * 若新旧位置同时存在，以 {@code settings} 内的值为准（新保存的地图只写 settings）。
     * 返回的集合一定非 null。
     */
    private static HashSet<String> mergeLegacyStringSet(JsonObject root, JsonObject settingsJson, String key,
            HashSet<String> parsed) {
        HashSet<String> result = parsed != null ? parsed : new HashSet<>();
        if ((settingsJson != null && settingsJson.has(key)) || root == null || !root.has(key)) {
            return result;
        }
        JsonElement element = root.get(key);
        if (element == null || !element.isJsonArray()) {
            return result;
        }
        result.clear();
        for (JsonElement data : element.getAsJsonArray()) {
            if (data != null && data.isJsonPrimitive()) {
                result.add(data.getAsString());
            }
        }
        return result;
    }

    /** 空值兜底：Gson 反序列化缺字段时可能留下 null，浏览界面需要能安全读取。 */
    private static AreasSettings withDefaults(AreasSettings settings) {
        if (settings.mapStatusBar == null) {
            settings.mapStatusBar = io.wifi.starrailexpress.game.data.MapStatusBarType.NONE;
        }
        if (settings.weather == null) {
            settings.weather = AreasSettings.MinecraftWeather.clear;
        }
        if (settings.fogShape == null) {
            settings.fogShape = AreasSettings.FogShape.SPHERE;
        }
        if (settings.fogColor == null) {
            settings.fogColor = "";
        }
        if (settings.skyboxType == null) {
            settings.skyboxType = io.wifi.starrailexpress.skybox.SkyboxType.PIXEL_NIGHT;
        }
        if (settings.worldShaderPreset == null) {
            settings.worldShaderPreset = AreasSettings.WorldShaderPreset.NONE;
        }
        if (!Float.isFinite(settings.worldShaderStrength) || settings.worldShaderStrength <= 0f) {
            settings.worldShaderStrength = 0.92f;
        }
        if (settings.landscapeHorizonPreset == null) {
            settings.landscapeHorizonPreset = AreasSettings.LandscapeHorizonPreset.NONE;
        }
        if (settings.sceneOutsideSound == null) {
            settings.sceneOutsideSound = AreasSettings.BackgroundAmbienceSound.train;
        }
        if (settings.mobEffects == null) {
            settings.mobEffects = new java.util.ArrayList<>();
        }
        if (settings.initialItems == null) {
            settings.initialItems = new java.util.ArrayList<>();
        }
        if (settings.disabledTasks == null) {
            settings.disabledTasks = new HashSet<>();
        }
        if (settings.disabledRoles == null) {
            settings.disabledRoles = new HashSet<>();
        }
        if (settings.disabledModifiers == null) {
            settings.disabledModifiers = new HashSet<>();
        }
        if (settings.enabledRoles == null) {
            settings.enabledRoles = new HashSet<>();
        }
        if (settings.enabledModifiers == null) {
            settings.enabledModifiers = new HashSet<>();
        }
        if (settings.forcedRoles == null) {
            settings.forcedRoles = new HashSet<>();
        }
        if (settings.forcedModifiers == null) {
            settings.forcedModifiers = new HashSet<>();
        }
        // 旧地图 JSON 没有这个字段；Gson 也可能给出显式 null。
        if (settings.halloweenNpcSpawnPos == null) {
            settings.halloweenNpcSpawnPos = new io.wifi.starrailexpress.api.AreasSettingUtils.StoreableBlockPos(0, 0, 0);
        }
        return settings;
    }

    /**
     * 加载指定的地图配置
     * 
     * @param serverWorld 服务器世界
     * @param mapName     地图名称
     * @return 是否成功加载
     */
    public static boolean loadMap(ServerLevel serverWorld, String mapName) {
        // 优先加载统一压缩地图包 (.sremap)，失败或不存在时回退旧版 train_maps/*.json
        if (io.wifi.starrailexpress.mapsystem.MapPackageRepository.hasPackage(serverWorld.getServer(), mapName)) {
            if (io.wifi.starrailexpress.mapsystem.MapPackageLoader.tryLoadPackageConfigSync(serverWorld, mapName, null)) {
                // 地图包被应用后如果一个可用的重置区域都没有，说明这是一次「空打包」或损坏的导出
                //（模板区与粘贴区同时为 0,0,0,0,0,0）。此时若旧版 JSON 配置可用，优先回退到 JSON，
                // 否则玩家会被送到默认游玩区（世界原点）而不是真正的地图。
                if (!AreasWorldComponent.KEY.get(serverWorld).hasUsableResetRegion()
                        && legacyConfigHasUsableResetArea(serverWorld, mapName)) {
                    SRE.LOGGER.warn(
                            "Map package '{}' carries no usable reset area (empty/broken export); "
                                    + "falling back to legacy JSON config in train_maps.",
                            mapName);
                    io.wifi.starrailexpress.mapsystem.MapPackageLoader.clearDimension(serverWorld);
                    return loadLegacyJsonMap(serverWorld, mapName);
                }
                return true;
            }
            SRE.LOGGER.warn("Failed to load .sremap package '{}' via MapManager.loadMap, falling back to legacy JSON", mapName);
        }
        if (!loadLegacyJsonMap(serverWorld, mapName)) {
            if (io.wifi.starrailexpress.game.modes.doors.map.DoorMapConfig.isBuiltInId(mapName)) {
                return io.wifi.starrailexpress.game.modes.doors.map.DoorMapConfig.applyBuiltInMap(serverWorld);
            }
            return false;
        }
        io.wifi.starrailexpress.mapsystem.MapPackageLoader.clearDimension(serverWorld);
        return true;
    }

    /**
     * 检查旧版 {@code train_maps/<name>.json} 是否存在可用的重置区域。
     *
     * <p>用于判定「地图包是空导出、旧版 JSON 才是真正的配置」这一情形，避免空地图包遮蔽正确的 JSON。
     */
    public static boolean legacyConfigHasUsableResetArea(ServerLevel serverWorld, String mapName) {
        try {
            Path path = resolveMapConfigPath(serverWorld, mapName);
            if (!Files.isRegularFile(path)) return false;
            JsonObject root = JsonParser
                    .parseString(Files.readString(path, StandardCharsets.UTF_8))
                    .getAsJsonObject();
            return !isDegenerateJsonBox(root, "resetPasteArea")
                    || !isDegenerateJsonBox(root, "resetTemplateArea");
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean isDegenerateJsonBox(JsonObject root, String key) {
        if (!root.has(key) || !root.get(key).isJsonObject()) return true;
        JsonObject box = root.getAsJsonObject(key);
        double minX = box.has("minX") ? box.get("minX").getAsDouble() : 0.0D;
        double minY = box.has("minY") ? box.get("minY").getAsDouble() : 0.0D;
        double minZ = box.has("minZ") ? box.get("minZ").getAsDouble() : 0.0D;
        double maxX = box.has("maxX") ? box.get("maxX").getAsDouble() : 0.0D;
        double maxY = box.has("maxY") ? box.get("maxY").getAsDouble() : 0.0D;
        double maxZ = box.has("maxZ") ? box.get("maxZ").getAsDouble() : 0.0D;
        return (maxX - minX) <= 0.001 && (maxY - minY) <= 0.001 && (maxZ - minZ) <= 0.001;
    }

    /**
     * 描述当前地图配置的实际来源，便于排查「改了 JSON 却没生效」的问题。
     *
     * <p>优先级：{@code <world>/sre_maps/<id>.sremap} &gt; {@code <gameDir>/sre_maps/<id>.sremap} &gt;
     * {@code <world>/train_maps/<id>.json}。地图包存在时会遮蔽同名的旧版 JSON。
     */
    public static String describeConfigSource(ServerLevel serverWorld, String mapName) {
        if (mapName == null || mapName.isBlank()) return "(no map loaded)";
        StringBuilder sb = new StringBuilder();
        try {
            var pkgPath = io.wifi.starrailexpress.mapsystem.MapPackageRepository.findPackageFile(
                    serverWorld.getServer(), mapName);
            Path legacyPath = resolveMapConfigPath(serverWorld, mapName);
            boolean legacyExists = Files.isRegularFile(legacyPath);
            boolean packageActive = io.wifi.starrailexpress.mapsystem.MapPackageLoader.activeState(serverWorld)
                    .map(state -> state.mapId().equals(mapName))
                    .orElse(false);
            if (pkgPath.isPresent()) {
                sb.append("sremap package: ").append(pkgPath.get());
                sb.append(packageActive ? " [ACTIVE]" : " [will shadow legacy JSON on next load]");
            } else if (legacyExists) {
                sb.append("legacy JSON: ").append(legacyPath);
            } else {
                sb.append("(no config file found for '").append(mapName).append("')");
                return sb.toString();
            }
            if (pkgPath.isPresent() && legacyExists) {
                sb.append(" | legacy JSON (shadowed): ").append(legacyPath);
            }
        } catch (Exception e) {
            sb.append("(failed to resolve config source: ").append(e.getMessage()).append(")");
        }
        return sb.toString();
    }

    /** 兼容旧版 train_maps/*.json 的加载实现。 */
    public static boolean loadLegacyJsonMap(ServerLevel serverWorld, String mapName) {
        try {
            Path mapConfigPath = resolveMapConfigPath(serverWorld, mapName);
            File mapConfigFile = mapConfigPath.toFile();

            // 检查地图配置文件是否存在
            if (!mapConfigFile.exists()) {
                SRE.LOGGER.warn("Map configuration file does not exist: " + mapConfigFile.getAbsolutePath());
                return false;
            }

            // 获取AreasWorldComponent
            AreasWorldComponent areas = AreasWorldComponent.KEY.get(serverWorld);
            areas.loadReadyAreaFromFile();
            // 读取JSON文件
            FileReader reader = new FileReader(mapConfigFile);
            JsonObject jsonObject = JsonParser.parseReader(reader).getAsJsonObject();
            reader.close();
            areas.mapName = normalizedMapName(mapName);
            var mapConfigInfo = getVoteMapInfo(serverWorld, mapName);
            if (mapConfigInfo != null) {
                areas.mapDisplayName = mapConfigInfo.displayName;
                areas.mapDescription = mapConfigInfo.description;
            } else {
                areas.mapDisplayName = mapName;
                areas.mapDescription = null;
            }
            // 先读取，避免后面被覆盖了（解析 + 旧键兼容都在 parseAreasSettings 里，与浏览界面共用同一套语义）
            areas.areasSettings = parseAreasSettings(jsonObject);

            // 应用配置到AreasWorldComponent，使用新的嵌套结构
            if (jsonObject.has("spawnPos")) {
                // JsonObject spawnPosObj = jsonObject.getAsJsonObject("spawnPos");
                // float spawnYaw = spawnPosObj.has("yaw") ? spawnPosObj.get("yaw").getAsFloat()
                // : 0f;
                // float spawnPitch = spawnPosObj.has("pitch") ?
                // spawnPosObj.get("pitch").getAsFloat() : 0f;
                // areas.setSpawnPos(new AreasWorldComponent.PosWithOrientation(
                // spawnPosObj.get("x").getAsDouble(),
                // spawnPosObj.get("y").getAsDouble(),
                // spawnPosObj.get("z").getAsDouble(),
                // spawnYaw,
                // spawnPitch));
                SRE.LOGGER.info("Spawn position is not support anymore! Use /setworldspawn instead!");
            } else {
            }

            if (jsonObject.has("spectatorSpawnPos")) {
                JsonObject spectatorSpawnPosObj = jsonObject.getAsJsonObject("spectatorSpawnPos");
                float spectatorSpawnYaw = spectatorSpawnPosObj.has("yaw") ? spectatorSpawnPosObj.get("yaw").getAsFloat()
                        : 0f;
                float spectatorSpawnPitch = spectatorSpawnPosObj.has("pitch")
                        ? spectatorSpawnPosObj.get("pitch").getAsFloat()
                        : 0f;
                areas.setSpectatorSpawnPos(new AreasWorldComponent.PosWithOrientation(
                        spectatorSpawnPosObj.get("x").getAsDouble(),
                        spectatorSpawnPosObj.get("y").getAsDouble(),
                        spectatorSpawnPosObj.get("z").getAsDouble(),
                        spectatorSpawnYaw,
                        spectatorSpawnPitch));
                SRE.LOGGER
                        .info("Loaded spectator spawn position: " + spectatorSpawnPosObj.get("x").getAsDouble() + ", " +
                                spectatorSpawnPosObj.get("y").getAsDouble() + ", "
                                + spectatorSpawnPosObj.get("z").getAsDouble());
            } else {
                SRE.LOGGER.warn("Missing spectator spawn position data in map config: " + mapName);
            }

            if (jsonObject.has("readyArea")) {
                SRE.LOGGER.warn("Ready area config in map config is not support any more: " + mapName);
            } else {
            }

            if (jsonObject.has("playAreaOffset")) {
                JsonObject playAreaOffsetObj = jsonObject.getAsJsonObject("playAreaOffset");
                areas.setPlayAreaOffset(new Vec3(
                        playAreaOffsetObj.get("x").getAsDouble(),
                        playAreaOffsetObj.get("y").getAsDouble(),
                        playAreaOffsetObj.get("z").getAsDouble()));
                SRE.LOGGER.info("Loaded play area offset: " + playAreaOffsetObj.get("x").getAsDouble() + ", " +
                        playAreaOffsetObj.get("y").getAsDouble() + ", " + playAreaOffsetObj.get("z").getAsDouble());
            } else {
                SRE.LOGGER.warn("Missing play area offset data in map config: " + mapName);
            }
            if (jsonObject.has("playArea")) {

                JsonObject playAreaObj = jsonObject.getAsJsonObject("playArea");
                areas.setPlayArea(new AABB(
                        playAreaObj.get("minX").getAsDouble(),
                        playAreaObj.get("minY").getAsDouble(),
                        playAreaObj.get("minZ").getAsDouble(),
                        playAreaObj.get("maxX").getAsDouble(),
                        playAreaObj.get("maxY").getAsDouble(),
                        playAreaObj.get("maxZ").getAsDouble()));
                SRE.LOGGER.info("Loaded play area: " + playAreaObj.get("minX").getAsDouble() + "," +
                        playAreaObj.get("minY").getAsDouble() + "," + playAreaObj.get("minZ").getAsDouble() + " to " +
                        playAreaObj.get("maxX").getAsDouble() + "," + playAreaObj.get("maxY").getAsDouble() + "," +
                        playAreaObj.get("maxZ").getAsDouble());
            } else {
                SRE.LOGGER.warn("Missing play area data in map config: " + mapName);
            }

            if (jsonObject.has("scene") && jsonObject.get("scene").isJsonPrimitive()) {
                String sceneId = jsonObject.get("scene").getAsString().trim();
                SceneLibrary.Result result = SceneLibrary.loadInto(serverWorld, sceneId);
                if (!result.success()) {
                    SceneLibrary.clearScene(areas);
                    areas.setSceneId(sceneId);
                    SRE.LOGGER.warn("Map {} references unavailable scene {}: {}",
                            mapName, sceneId, result.message());
                }
            } else if (jsonObject.has("sceneArea")) {
                JsonObject sceneAreaObj = jsonObject.getAsJsonObject("sceneArea");
                areas.setSceneId("");
                areas.setSceneArea(new AABB(
                        sceneAreaObj.get("minX").getAsDouble(),
                        sceneAreaObj.get("minY").getAsDouble(),
                        sceneAreaObj.get("minZ").getAsDouble(),
                        sceneAreaObj.get("maxX").getAsDouble(),
                        sceneAreaObj.get("maxY").getAsDouble(),
                        sceneAreaObj.get("maxZ").getAsDouble()));
                if (!io.wifi.starrailexpress.scenery.SceneGeometry.isSectionAligned(areas.getSceneArea())) {
                    SRE.LOGGER.warn("sceneArea in map {} is not section-aligned; scene assets use expanded bounds {}",
                            mapName,
                            io.wifi.starrailexpress.scenery.SceneGeometry.expandedArea(areas.getSceneArea()));
                }
                areas.setSceneAreaConfigured(true);
                AreasWorldComponent.ScrollAxis fallbackAxis = AreasWorldComponent.ScrollAxis.X;
                if (jsonObject.has("sceneScroll")) {
                    String configuredAxis = jsonObject.get("sceneScroll").getAsString();
                    AreasWorldComponent.ScrollAxis axis = AreasWorldComponent.parseScrollAxis(configuredAxis, null);
                    if (axis == null) {
                        SRE.LOGGER.warn("Invalid sceneScroll '{}' in map {}, using X", configuredAxis, mapName);
                        axis = fallbackAxis;
                    }
                    areas.setSceneScroll(axis);
                } else {
                    areas.setSceneScroll(fallbackAxis);
                }
                areas.setSceneDisplayOffset(jsonObject.has("sceneDisplayOffset")
                        && jsonObject.get("sceneDisplayOffset").isJsonObject()
                                ? readVec3(jsonObject.getAsJsonObject("sceneDisplayOffset"))
                                : Vec3.ZERO);
                String assetHash = "";
                String remoteUrl = "";
                boolean trusted = true; // 可信快速模式默认开启
                if (jsonObject.has("sceneAsset") && jsonObject.get("sceneAsset").isJsonObject()) {
                    JsonObject sceneAsset = jsonObject.getAsJsonObject("sceneAsset");
                    if (sceneAsset.has("sha256")) {
                        assetHash = sceneAsset.get("sha256").getAsString().trim().toLowerCase(java.util.Locale.ROOT);
                        if (!io.wifi.starrailexpress.scenery.SceneAssetCodec.isValidHash(assetHash)) {
                            SRE.LOGGER.warn("Invalid scene asset hash in map {}", mapName);
                            assetHash = "";
                        }
                    }
                    if (sceneAsset.has("url")) {
                        remoteUrl = sceneAsset.get("url").getAsString().trim();
                    }
                    trusted = !sceneAsset.has("trusted") || sceneAsset.get("trusted").getAsBoolean();
                }
                areas.setSceneAssetHash(assetHash);
                areas.setSceneAssetRemoteUrl(remoteUrl);
                areas.setSceneAssetTrusted(trusted);
                SRE.LOGGER.info("Loaded 'sceneArea': " + sceneAreaObj.get("minX").getAsDouble() + "," +
                        sceneAreaObj.get("minY").getAsDouble() + "," + sceneAreaObj.get("minZ").getAsDouble() + " to " +
                        sceneAreaObj.get("maxX").getAsDouble() + "," + sceneAreaObj.get("maxY").getAsDouble() + "," +
                        sceneAreaObj.get("maxZ").getAsDouble());
            } else {
                SceneLibrary.clearScene(areas);
            }
            if (jsonObject.has("resetTemplateArea")) {
                JsonObject resetTemplateAreaObj = jsonObject.getAsJsonObject("resetTemplateArea");
                areas.setResetTemplateArea(new AABB(
                        resetTemplateAreaObj.get("minX").getAsDouble(),
                        resetTemplateAreaObj.get("minY").getAsDouble(),
                        resetTemplateAreaObj.get("minZ").getAsDouble(),
                        resetTemplateAreaObj.get("maxX").getAsDouble(),
                        resetTemplateAreaObj.get("maxY").getAsDouble(),
                        resetTemplateAreaObj.get("maxZ").getAsDouble()));
                SRE.LOGGER.info("Loaded reset template area: " + resetTemplateAreaObj.get("minX").getAsDouble() + "," +
                        resetTemplateAreaObj.get("minY").getAsDouble() + ","
                        + resetTemplateAreaObj.get("minZ").getAsDouble() + " to " +
                        resetTemplateAreaObj.get("maxX").getAsDouble() + ","
                        + resetTemplateAreaObj.get("maxY").getAsDouble() + "," +
                        resetTemplateAreaObj.get("maxZ").getAsDouble());
            } else {
                SRE.LOGGER.warn("Missing reset template area data in map config: " + mapName);
            }

            if (jsonObject.has("resetPasteArea")) {
                JsonObject resetPasteAreaObj = jsonObject.getAsJsonObject("resetPasteArea");
                areas.setResetPasteArea(new AABB(
                        resetPasteAreaObj.get("minX").getAsDouble(),
                        resetPasteAreaObj.get("minY").getAsDouble(),
                        resetPasteAreaObj.get("minZ").getAsDouble(),
                        resetPasteAreaObj.get("maxX").getAsDouble(),
                        resetPasteAreaObj.get("maxY").getAsDouble(),
                        resetPasteAreaObj.get("maxZ").getAsDouble()));
                SRE.LOGGER.info("Loaded reset paste area: " + resetPasteAreaObj.get("minX").getAsDouble() + "," +
                        resetPasteAreaObj.get("minY").getAsDouble() + "," + resetPasteAreaObj.get("minZ").getAsDouble()
                        + " to " +
                        resetPasteAreaObj.get("maxX").getAsDouble() + "," + resetPasteAreaObj.get("maxY").getAsDouble()
                        + "," +
                        resetPasteAreaObj.get("maxZ").getAsDouble());
            } else {
                SRE.LOGGER.warn("Missing reset paste area data in map config: " + mapName);
            }
            if (areas.areasSettings == null)
                areas.areasSettings = new AreasSettings();
            areas.areasSettings.enableSceneTask.clear();
            if (jsonObject.has("enableSceneTask")) {
                var jsonArr = jsonObject.get("enableSceneTask").getAsJsonArray();
                for (JsonElement data : jsonArr.asList()) {
                    areas.areasSettings.enableSceneTask.add(data.getAsString());
                }
            }

            // 加载支持的游戏模式列表
            areas.gameModes.clear();
            if (jsonObject.has("gameModes")) {
                var jsonArr = jsonObject.get("gameModes").getAsJsonArray();
                for (JsonElement data : jsonArr.asList()) {
                    areas.gameModes.add(data.getAsString());
                }
                SRE.LOGGER.info("Loaded game modes for map " + mapName + ": " + areas.gameModes);
            }
            if (jsonObject.has("roomCount")) {
                int roomCount = jsonObject.get("roomCount").getAsInt();
                areas.setRoomCount(roomCount);
                SRE.LOGGER.info("Loaded room count: " + roomCount);
            } else {
                SRE.LOGGER.warn("Missing room count data in map config: " + mapName);
            }

            if (jsonObject.has("roomPositions")) {
                JsonObject roomPositionsObj = jsonObject.getAsJsonObject("roomPositions");
                areas.getRoomPositions().clear();
                for (String key : roomPositionsObj.keySet()) {
                    try {
                        int roomNumber = Integer.parseInt(key);
                        JsonObject posObj = roomPositionsObj.getAsJsonObject(key);
                        if (posObj.has("x") && posObj.has("y") && posObj.has("z")) {
                            Vec3 position = new Vec3(
                                    posObj.get("x").getAsDouble(),
                                    posObj.get("y").getAsDouble(),
                                    posObj.get("z").getAsDouble());
                            areas.getRoomPositions().put(roomNumber, position);
                            SRE.LOGGER.debug("Loaded room " + roomNumber + " position: " + position.x() + ", "
                                    + position.y() + ", " + position.z());
                        } else {
                            SRE.LOGGER.warn("Invalid position data for room " + key + " in map config: " + mapName);
                        }
                    } catch (NumberFormatException e) {
                        SRE.LOGGER.warn("Invalid room number in map config: " + key);
                    }
                }
            } else {
                SRE.LOGGER.warn("Missing room positions data in map config: " + mapName);
            }

            // 同步到客户端
            areas.sync();
            io.wifi.starrailexpress.scenery.server.SceneAssetServer.activate(serverWorld);
            io.wifi.starrailexpress.scenery.network.SceneAssetNetwork.sendManifestToAll(serverWorld);
            last_start_map = mapName;

            // 地图介绍/轮抽界面用的展示数据缓存 —— 异步重建避免阻塞主线程
            MapIntroData.rebuildAsync(serverWorld.getServer(), mapName);

            SRE.LOGGER.info("Successfully loaded map: " + mapName);
            return true;
        } catch (Exception e) {
            SRE.LOGGER.error("Failed to load map: " + mapName, e);
            return false;
        }
    }

    private static JsonObject sceneAssetJson(AreasWorldComponent areas, String hash) {
        JsonObject sceneAsset = new JsonObject();
        sceneAsset.addProperty("schema", SceneAsset.CURRENT_SCHEMA);
        if (hash != null && !hash.isBlank()) {
            sceneAsset.addProperty("sha256", hash);
        }
        if (!areas.getSceneAssetRemoteUrl().isBlank()) {
            sceneAsset.addProperty("url", areas.getSceneAssetRemoteUrl());
        }
        sceneAsset.addProperty("trusted", areas.isSceneAssetTrusted());
        return sceneAsset;
    }

    private static void setSceneReference(JsonObject root, String sceneId) {
        root.remove("sceneArea");
        root.remove("sceneScroll");
        root.remove("sceneDisplayOffset");
        root.remove("sceneAsset");
        if (sceneId == null || sceneId.isBlank()) {
            root.remove("scene");
        } else {
            root.addProperty("scene", sceneId.trim());
        }
    }

    private static JsonObject vec3Json(Vec3 value) {
        JsonObject result = new JsonObject();
        result.addProperty("x", value.x);
        result.addProperty("y", value.y);
        result.addProperty("z", value.z);
        return result;
    }

    private static Vec3 readVec3(JsonObject value) {
        return new Vec3(
                value.has("x") ? value.get("x").getAsDouble() : 0.0D,
                value.has("y") ? value.get("y").getAsDouble() : 0.0D,
                value.has("z") ? value.get("z").getAsDouble() : 0.0D);
    }

    public static ImportResult importMapConfig(ServerLevel serverWorld, String filename, String mapName,
            boolean overwrite) {
        try {
            String safeFilename = safeImportFilename(filename);
            Path importsDir = serverWorld.getServer().getWorldPath(LevelResource.ROOT)
                    .resolve("map_imports")
                    .toAbsolutePath()
                    .normalize();
            Files.createDirectories(importsDir);
            Path source = importsDir.resolve(safeFilename).normalize();
            if (!source.startsWith(importsDir) || !Files.isRegularFile(source)) {
                return ImportResult.failure(SreI18n.tr("sre.auto.88cb2a1fcf2f") + safeFilename);
            }
            long size = Files.size(source);
            if (size <= 0L || size > MAX_IMPORTED_MAP_BYTES) {
                return ImportResult.failure(SreI18n.tr("sre.auto.403208a36815"));
            }

            JsonElement parsed;
            try (FileReader reader = new FileReader(source.toFile(), StandardCharsets.UTF_8)) {
                parsed = JsonParser.parseReader(reader);
            }
            if (!parsed.isJsonObject()) {
                return ImportResult.failure(SreI18n.tr("sre.auto.b185485cf44f"));
            }
            String validationError = validateImportedMapObject(parsed.getAsJsonObject());
            if (validationError != null) {
                return ImportResult.failure(validationError);
            }

            Path target = resolveMapConfigPath(serverWorld, mapName);
            if (Files.exists(target) && !overwrite) {
                return ImportResult.failure(SreI18n.tr("sre.auto.924d3de0a299"));
            }
            Files.createDirectories(target.getParent());
            Path temp = target.resolveSibling(target.getFileName() + ".import.tmp");
            Files.writeString(temp, prettyGson.toJson(parsed), StandardCharsets.UTF_8);
            atomicMove(temp, target);

            String normalizedName = normalizedMapName(mapName);
            boolean loaded = loadMap(serverWorld, normalizedName);
            return new ImportResult(true, loaded, loaded
                    ? SreI18n.tr("sre.auto.c561ead19889") + normalizedName
                    : SreI18n.tr("sre.auto.be8a747e022a"));
        } catch (Exception e) {
            SRE.LOGGER.error("Failed to import map config {} as {}", filename, mapName, e);
            return ImportResult.failure(SreI18n.tr("sre.auto.45332d135f83") + e.getMessage());
        }
    }

    public static boolean isValidMapName(String mapName) {
        try {
            normalizedMapName(mapName);
            return true;
        } catch (IllegalArgumentException ignored) {
            return false;
        }
    }

    private static Path resolveMapConfigPath(ServerLevel serverWorld, String mapName) throws IOException {
        Path mapsDir = serverWorld.getServer().getWorldPath(LevelResource.ROOT)
                .resolve("train_maps")
                .toAbsolutePath()
                .normalize();
        Files.createDirectories(mapsDir);
        Path target = mapsDir.resolve(normalizedMapName(mapName) + ".json").normalize();
        if (!target.startsWith(mapsDir)) {
            throw new IOException(SreI18n.tr("sre.auto.3b9509218b08"));
        }
        return target;
    }

    private static String normalizedMapName(String mapName) {
        if (mapName == null) {
            throw new IllegalArgumentException(SreI18n.tr("sre.auto.4f2d7b588cd4"));
        }
        String value = mapName.trim().replace('\\', '/');
        if (value.endsWith(".json")) {
            value = value.substring(0, value.length() - 5);
        }
        if (value.isBlank() || value.length() > 128 || value.startsWith("/") || value.endsWith("/")) {
            throw new IllegalArgumentException(SreI18n.tr("sre.auto.50932bd549f3"));
        }
        for (String segment : value.split("/", -1)) {
            if (segment.isBlank() || ".".equals(segment) || "..".equals(segment) || segment.contains(":")) {
                throw new IllegalArgumentException(SreI18n.tr("sre.auto.f8df3b95ebd1"));
            }
        }
        Path relative;
        try {
            relative = Path.of(value).normalize();
        } catch (Exception e) {
            throw new IllegalArgumentException(SreI18n.tr("sre.auto.a8e73b6cbf52"), e);
        }
        if (relative.isAbsolute() || relative.getNameCount() == 0) {
            throw new IllegalArgumentException(SreI18n.tr("sre.auto.5c5b21f71c3b"));
        }
        for (Path part : relative) {
            String segment = part.toString();
            if (segment.isBlank() || ".".equals(segment) || "..".equals(segment) || segment.contains(":")) {
                throw new IllegalArgumentException(SreI18n.tr("sre.auto.f8df3b95ebd1"));
            }
        }
        return relative.toString().replace(File.separatorChar, '/');
    }

    private static String safeImportFilename(String filename) {
        if (filename == null || filename.isBlank()) {
            throw new IllegalArgumentException(SreI18n.tr("sre.auto.e848e42080e8"));
        }
        String value = filename.trim();
        if (!value.endsWith(".json")) {
            value += ".json";
        }
        Path name = Path.of(value).getFileName();
        if (!name.toString().equals(value) || value.contains("..")) {
            throw new IllegalArgumentException(SreI18n.tr("sre.auto.bf6ad8d3bb78"));
        }
        return value;
    }

    private static String validateImportedMapObject(JsonObject root) {
        String[] requiredObjects = {
                "spectatorSpawnPos", "readyArea", "playAreaOffset",
                "playArea", "resetTemplateArea", "resetPasteArea"
        };
        for (String key : requiredObjects) {
            if (!root.has(key) || !root.get(key).isJsonObject()) {
                return SreI18n.tr("sre.auto.1b01f0e64ce4") + key;
            }
        }
        return null;
    }

    private static void atomicMove(Path source, Path target) throws IOException {
        try {
            Files.move(source, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (java.nio.file.AtomicMoveNotSupportedException ignored) {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    public record ImportResult(boolean imported, boolean loaded, String message) {
        private static ImportResult failure(String message) {
            return new ImportResult(false, false, message);
        }
    }

    /**
     * 随机加载一个可用的地图配置。
     *
     * <p>除了 {@code canSelect} 与人数区间，还会按当前预设游戏模式过滤：
     * {@code train_vote_maps.json} 里 {@code gameModes} 不包含该模式的地图不会参与随机，
     * 这样投票结果选择「随机」时也不会落到只为别的模式准备的图上。
     *
     * @param serverWorld 服务器世界
     * @return 是否成功加载随机地图
     */
    public static boolean loadRandomMap(ServerLevel serverWorld) {
        return loadRandomMap(serverWorld, null);
    }

    static boolean loadRandomMap(ServerLevel serverWorld, String startingMode) {
        String preset = io.wifi.starrailexpress.cca.MapVotingComponent.KEY.get(serverWorld).getPresetGameMode();
        // 手动开局与上次投票的模式可能不同，围猎的特殊图池不能带到下一局普通模式。
        if (startingMode != null && (NianMaps.isMode(startingMode) || NianMaps.isMode(preset))) preset = startingMode;
        if (NianMaps.isMode(preset)) return NianMaps.loadRandom(serverWorld);
        boolean allowN = SREConfig.instance().allowRandomChooseMapNotInMapConfig;
        final String presetMode = preset == null || preset.isBlank() ? null : preset;
        List<String> availableMaps = getAvailableMaps(serverWorld);
        HashMap<String, MapConfig.MapEntry> mapConfigHashMap = new HashMap<>();
        for (MapEntry map : ServerMapConfig.getInstance(serverWorld).getMaps()) {
            mapConfigHashMap.put(map.id, map);
        }
        availableMaps.removeIf(
                e -> {
                    final var first = mapConfigHashMap.getOrDefault(e, null);
                    if (io.wifi.starrailexpress.game.modes.doors.map.DoorMapConfig.isBuiltInId(e) && first == null) {
                        return true;
                    }
                    if (first == null && !allowN) {
                        // 不在地图里的地图是否参与随机
                        return true;
                    }
                    AtomicBoolean isNotAvailable = new AtomicBoolean(false);
                    if (first != null) {
                        isNotAvailable.set(!first.canSelect
                                || !first.isSupportedGameMode(presetMode)
                                || (first.maxCount >= 0
                                        && serverWorld.players().size() > first.maxCount)
                                || (first.minCount >= 0
                                        && serverWorld.players().size() < first.minCount));

                    }

                    return isNotAvailable.get();
                });

        if (availableMaps.isEmpty()) {
            SRE.LOGGER.warn("No maps available to load randomly");
            return false;
        }

        // 随机选择一个地图
        String randomMap = availableMaps.get(random.nextInt(availableMaps.size()));
        SRE.LOGGER.info("Randomly selected map: " + randomMap);

        return loadMap(serverWorld, randomMap);
    }

    /**
     * 获取所有可用的地图列表（不含子文件夹）
     * 
     * @param serverWorld 服务器世界
     * @return 可用地图名称列表
     */
    public static List<String> getAvailableMaps(ServerLevel serverWorld) {
        return getAvailableMaps(serverWorld, true);
    }

    /**
     * 获取所有可用的地图列表
     * 
     * @param serverWorld 服务器世界
     * @param childFolder 是否枚举子文件夹（若为 true，则返回"子文件夹名/文件"格式）
     * @return 可用地图名称列表
     */
    public static List<String> getAvailableMaps(ServerLevel serverWorld, boolean childFolder) {
        try {
            List<String> list = new ArrayList<>(io.wifi.starrailexpress.mapsystem.MapPackageRepository.listAllMapIds(
                    serverWorld.getServer(), childFolder));
            String doorId = io.wifi.starrailexpress.game.modes.doors.map.DoorMapConfig.MAP_ID;
            if (!list.contains(doorId)) {
                list.add(doorId);
                java.util.Collections.sort(list);
            }
            return list;
        } catch (Exception e) {
            SRE.LOGGER.error("Failed to list available maps", e);
            return new ArrayList<>();
        }
    }

    /**
     * 递归遍历目录，收集所有 .json 文件的相对路径（不含扩展名）
     *
     * @param root 根目录（train_maps 的 Path）
     * @param dir  当前遍历的目录
     * @param maps 结果列表
     * @throws IOException 可能发生的 IO 异常（已在外部捕获）
     */
    private static void collectMapsRecursively(Path root, Path dir, List<String> maps) throws IOException {
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir)) {
            for (Path entry : stream) {
                if (Files.isDirectory(entry)) {
                    collectMapsRecursively(root, entry, maps);
                } else if (entry.toString().toLowerCase().endsWith(".json")) {
                    // 计算相对于 root 的路径，并移除 .json 后缀
                    Path relativePath = root.relativize(entry);
                    String pathStr = relativePath.toString();
                    // 移除最后的 .json
                    String mapName = pathStr.substring(0, pathStr.length() - 5);
                    // 统一使用正斜杠作为分隔符，保证跨平台一致性
                    maps.add(mapName.replace(File.separatorChar, '/'));
                }
            }
        }
    }
}
