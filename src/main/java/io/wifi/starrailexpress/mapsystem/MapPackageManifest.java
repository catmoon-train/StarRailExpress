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

package io.wifi.starrailexpress.mapsystem;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import io.wifi.starrailexpress.api.AreasSettingUtils;
import io.wifi.starrailexpress.api.AreasSettings;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.game.MapManager;
import io.wifi.starrailexpress.game.data.MapConfig;
import io.wifi.starrailexpress.game.data.WaypointData;
import io.wifi.starrailexpress.scenery.SceneAsset;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/**
 * 统一整合的地图配置清单（既可嵌入 {@code .sremap} 压缩包，也可双向兼容旧版 {@code train_maps/*.json}）。
 *
 * <p>
 * 默认采用 {@link CoordinateSpace#LOCAL} 局部坐标系：所有区域、出生点、房间、会议点、任务点、重置点、路径点均相对于
 * {@link #defaultOrigin} 存储，因此同一张地图可以零修改地导入到任意世界，并在任意指定坐标 {@code (x, y, z)} 处加载和还原。
 * 同时完全兼容旧版 {@link CoordinateSpace#WORLD} 绝对坐标配置。
 */
public final class MapPackageManifest {
    public static final int CURRENT_SCHEMA = 1;
    public static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    public static final Gson PRETTY_GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    public enum CoordinateSpace {
        LOCAL,
        WORLD
    }

    public int schemaVersion = CURRENT_SCHEMA;
    public String id = "";
    public CoordinateSpace coordinateSpace = CoordinateSpace.LOCAL;
    public IntPos defaultOrigin = new IntPos(0, 64, 0);
    public IntPos blockSize = new IntPos(0, 0, 0);
    public long updatedAtEpochMs = 0L;
    public String author = "";

    /** 整合后的投票/展示元数据（与 train_vote_maps.json 双向兼容）。 */
    public VoteMeta vote = new VoteMeta();

    /** 空间区域与核心坐标点（位于 coordinateSpace 坐标系）。 */
    public OrientedPos spectatorSpawnPos = new OrientedPos(0, 2, 0, 0f, 0f);
    public Vec3Data playAreaOffset = new Vec3Data(0, 0, 0);
    public BoxData playArea = new BoxData(0, 0, 0, 32, 16, 32);
    public BoxData resetPasteArea = new BoxData(0, 0, 0, 32, 16, 32);
    public BoxData resetTemplateArea = new BoxData(0, 0, 0, 0, 0, 0);

    public int roomCount = 1;
    public Map<Integer, Vec3Data> roomPositions = new LinkedHashMap<>();
    public List<String> gameModes = new ArrayList<>();

    /** 场景系统配置。 */
    public String sceneId = "";
    public boolean sceneAreaConfigured = false;
    public BoxData sceneArea = new BoxData(0, 0, 0, 0, 0, 0);
    public String sceneScroll = AreasWorldComponent.ScrollAxis.NONE.name();
    public Vec3Data sceneDisplayOffset = new Vec3Data(0, 0, 0);
    public String sceneAssetHash = "";
    public String sceneAssetRemoteUrl = "";
    public boolean sceneAssetTrusted = true;

    /** 完整地图规则设置（AreasSettings；含 meetingPosition / halloweenNpcSpawnPos 等，按坐标系平移）。 */
    public AreasSettings settings = new AreasSettings();

    /** 预计算重置点（相对 defaultOrigin 或世界坐标，按 coordinateSpace）。 */
    public List<IntPos> resetPoints = new ArrayList<>();

    /** 统一任务点列表（包含自动扫描点位 + 编辑器手动添加/覆写的自定义任务点）。 */
    public List<TaskPointEntry> taskPoints = new ArrayList<>();
    public Set<String> availableMinigameIds = new LinkedHashSet<>();
    public Set<String> sabotageMinigameIds = new LinkedHashSet<>();

    /** 随地图一起打包/导入的地图级路径点。 */
    public List<WaypointEntry> waypoints = new ArrayList<>();
    /** 随地图一起打包/导入的地图 NPC 生成点配置。 */
    public List<NpcSpawnEntry> npcSpawns = new ArrayList<>();

    public static final class VoteMeta {
        public String displayName = "";
        public String description = "";
        public String color = "0xFFFFFFFF";
        public int minCount = -1;
        public int maxCount = -1;
        public boolean canSelect = true;
        public MapConfig.RepairConfig repair = null;

        public VoteMeta copy() {
            VoteMeta out = new VoteMeta();
            out.displayName = this.displayName;
            out.description = this.description;
            out.color = this.color;
            out.minCount = this.minCount;
            out.maxCount = this.maxCount;
            out.canSelect = this.canSelect;
            out.repair = this.repair == null ? null : GSON.fromJson(GSON.toJsonTree(this.repair), MapConfig.RepairConfig.class);
            return out;
        }
    }

    public static final class IntPos {
        public int x;
        public int y;
        public int z;

        public IntPos() {
        }

        public IntPos(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        public static IntPos from(BlockPos pos) {
            return new IntPos(pos.getX(), pos.getY(), pos.getZ());
        }

        public BlockPos toBlockPos() {
            return new BlockPos(x, y, z);
        }

        public IntPos offset(int dx, int dy, int dz) {
            return new IntPos(x + dx, y + dy, z + dz);
        }

        public IntPos copy() {
            return new IntPos(x, y, z);
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof IntPos other)) return false;
            return x == other.x && y == other.y && z == other.z;
        }

        @Override
        public int hashCode() {
            return Objects.hash(x, y, z);
        }
    }

    public static final class Vec3Data {
        public double x;
        public double y;
        public double z;

        public Vec3Data() {
        }

        public Vec3Data(double x, double y, double z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        public static Vec3Data from(Vec3 v) {
            return v == null ? new Vec3Data(0, 0, 0) : new Vec3Data(v.x, v.y, v.z);
        }

        public Vec3 toVec3() {
            return new Vec3(x, y, z);
        }

        public Vec3Data offset(double dx, double dy, double dz) {
            return new Vec3Data(x + dx, y + dy, z + dz);
        }

        public Vec3Data copy() {
            return new Vec3Data(x, y, z);
        }
    }

    public static final class OrientedPos {
        public double x;
        public double y;
        public double z;
        public float yaw;
        public float pitch;

        public OrientedPos() {
        }

        public OrientedPos(double x, double y, double z, float yaw, float pitch) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.yaw = yaw;
            this.pitch = pitch;
        }

        public static OrientedPos from(AreasWorldComponent.PosWithOrientation p) {
            if (p == null || p.pos == null) return new OrientedPos(0, 0, 0, 0f, 0f);
            return new OrientedPos(p.pos.x, p.pos.y, p.pos.z, p.yaw, p.pitch);
        }

        public AreasWorldComponent.PosWithOrientation toPosWithOrientation() {
            return new AreasWorldComponent.PosWithOrientation(x, y, z, yaw, pitch);
        }

        public OrientedPos offset(double dx, double dy, double dz) {
            return new OrientedPos(x + dx, y + dy, z + dz, yaw, pitch);
        }

        public OrientedPos copy() {
            return new OrientedPos(x, y, z, yaw, pitch);
        }
    }

    public static final class BoxData {
        public double minX;
        public double minY;
        public double minZ;
        public double maxX;
        public double maxY;
        public double maxZ;

        public BoxData() {
        }

        public BoxData(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
            this.minX = Math.min(minX, maxX);
            this.minY = Math.min(minY, maxY);
            this.minZ = Math.min(minZ, maxZ);
            this.maxX = Math.max(minX, maxX);
            this.maxY = Math.max(minY, maxY);
            this.maxZ = Math.max(minZ, maxZ);
        }

        public static BoxData from(AABB aabb) {
            if (aabb == null) return new BoxData(0, 0, 0, 0, 0, 0);
            return new BoxData(aabb.minX, aabb.minY, aabb.minZ, aabb.maxX, aabb.maxY, aabb.maxZ);
        }

        public AABB toAABB() {
            return new AABB(minX, minY, minZ, maxX, maxY, maxZ);
        }

        public BoxData offset(double dx, double dy, double dz) {
            return new BoxData(minX + dx, minY + dy, minZ + dz, maxX + dx, maxY + dy, maxZ + dz);
        }

        public boolean isEmpty() {
            return maxX <= minX && maxY <= minY && maxZ <= minZ;
        }

        public BoxData copy() {
            return new BoxData(minX, minY, minZ, maxX, maxY, maxZ);
        }
    }

    public static final class TaskPointEntry {
        public int x;
        public int y;
        public int z;
        public int taskType;
        public String label = "";
        public String minigameId = "";
        public boolean sabotage = false;
        /** true 表示在编辑器中手动添加/编辑的点位，重新扫描时保留；false 表示自动扫描得到。 */
        public boolean custom = false;

        public TaskPointEntry() {
        }

        public TaskPointEntry(int x, int y, int z, int taskType, String label, boolean custom) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.taskType = taskType;
            this.label = label == null ? "" : label;
            this.custom = custom;
        }

        public BlockPos toBlockPos() {
            return new BlockPos(x, y, z);
        }

        public TaskPointEntry offset(int dx, int dy, int dz) {
            TaskPointEntry copy = copy();
            copy.x += dx;
            copy.y += dy;
            copy.z += dz;
            return copy;
        }

        public TaskPointEntry copy() {
            TaskPointEntry e = new TaskPointEntry(x, y, z, taskType, label, custom);
            e.minigameId = this.minigameId == null ? "" : this.minigameId;
            e.sabotage = this.sabotage;
            return e;
        }
    }

    public static final class WaypointEntry {
        public String name = "";
        public int x;
        public int y;
        public int z;
        public int color = 0xFFD4AF37;

        public WaypointEntry() {
        }

        public WaypointEntry(String name, int x, int y, int z, int color) {
            this.name = name == null ? "" : name;
            this.x = x;
            this.y = y;
            this.z = z;
            this.color = color;
        }

        public WaypointEntry offset(int dx, int dy, int dz) {
            return new WaypointEntry(name, x + dx, y + dy, z + dz, color);
        }

        public WaypointEntry copy() {
            return new WaypointEntry(name, x, y, z, color);
        }
    }

    public static final class NpcSpawnEntry {
        public double x;
        public double y;
        public double z;
        public float yaw;
        public net.exmo.sre.npc.data.NpcConfigData config = new net.exmo.sre.npc.data.NpcConfigData();

        public NpcSpawnEntry() {
        }

        public NpcSpawnEntry(double x, double y, double z, float yaw, net.exmo.sre.npc.data.NpcConfigData config) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.yaw = yaw;
            this.config = config == null ? new net.exmo.sre.npc.data.NpcConfigData() : config.copy();
            this.config.persistentLobby = false;
            this.config.normalize();
        }

        public NpcSpawnEntry offset(double dx, double dy, double dz) {
            net.exmo.sre.npc.data.NpcConfigData shiftedCfg = config == null
                    ? new net.exmo.sre.npc.data.NpcConfigData()
                    : config.copy();
            if (shiftedCfg.waypoints != null && !shiftedCfg.waypoints.isEmpty()) {
                List<net.exmo.sre.npc.data.NpcWaypoint> wps = new ArrayList<>(shiftedCfg.waypoints.size());
                for (net.exmo.sre.npc.data.NpcWaypoint wp : shiftedCfg.waypoints) {
                    wps.add(wp.offset(dx, dy, dz));
                }
                shiftedCfg.waypoints = wps;
            }
            return new NpcSpawnEntry(x + dx, y + dy, z + dz, yaw, shiftedCfg);
        }

        public NpcSpawnEntry copy() {
            return new NpcSpawnEntry(x, y, z, yaw, config);
        }
    }

    public MapPackageManifest copy() {
        return GSON.fromJson(GSON.toJsonTree(this), MapPackageManifest.class).ensureDefaults();
    }

    /** 反序列化兜底，避免旧版或手改文件留下 null 字段。 */
    public MapPackageManifest ensureDefaults() {
        if (id == null) id = "";
        if (coordinateSpace == null) coordinateSpace = CoordinateSpace.LOCAL;
        if (defaultOrigin == null) defaultOrigin = new IntPos(0, 64, 0);
        if (blockSize == null) blockSize = new IntPos(0, 0, 0);
        if (author == null) author = "";
        if (vote == null) vote = new VoteMeta();
        if (vote.displayName == null) vote.displayName = "";
        if (vote.description == null) vote.description = "";
        if (vote.color == null || vote.color.isBlank()) vote.color = "0xFFFFFFFF";
        if (spectatorSpawnPos == null) spectatorSpawnPos = new OrientedPos(0, 2, 0, 0f, 0f);
        if (playAreaOffset == null) playAreaOffset = new Vec3Data(0, 0, 0);
        if (playArea == null) playArea = new BoxData(0, 0, 0, 32, 16, 32);
        if (resetPasteArea == null) resetPasteArea = new BoxData(0, 0, 0, 32, 16, 32);
        if (resetTemplateArea == null) resetTemplateArea = new BoxData(0, 0, 0, 0, 0, 0);
        if (roomCount < 1) roomCount = 1;
        if (roomPositions == null) roomPositions = new LinkedHashMap<>();
        if (gameModes == null) gameModes = new ArrayList<>();
        if (sceneId == null) sceneId = "";
        if (sceneArea == null) sceneArea = new BoxData(0, 0, 0, 0, 0, 0);
        if (sceneScroll == null || sceneScroll.isBlank()) sceneScroll = AreasWorldComponent.ScrollAxis.NONE.name();
        if (sceneDisplayOffset == null) sceneDisplayOffset = new Vec3Data(0, 0, 0);
        if (sceneAssetHash == null) sceneAssetHash = "";
        if (sceneAssetRemoteUrl == null) sceneAssetRemoteUrl = "";
        if (settings == null) settings = new AreasSettings();
        ensureSettingsDefaults(settings);
        if (resetPoints == null) resetPoints = new ArrayList<>();
        if (taskPoints == null) taskPoints = new ArrayList<>();
        if (availableMinigameIds == null) availableMinigameIds = new LinkedHashSet<>();
        if (sabotageMinigameIds == null) sabotageMinigameIds = new LinkedHashSet<>();
        if (waypoints == null) waypoints = new ArrayList<>();
        if (npcSpawns == null) npcSpawns = new ArrayList<>();
        return this;
    }

    private static void ensureSettingsDefaults(AreasSettings s) {
        if (s.customMapFeatures == null) s.customMapFeatures = new ArrayList<>();
        if (s.bannedBlock == null) s.bannedBlock = new ArrayList<>();
        if (s.mobEffects == null) s.mobEffects = new ArrayList<>();
        if (s.initialItems == null) s.initialItems = new ArrayList<>();
        if (s.disabledTasks == null) s.disabledTasks = new HashSet<>();
        if (s.disabledRoles == null) s.disabledRoles = new HashSet<>();
        if (s.disabledModifiers == null) s.disabledModifiers = new HashSet<>();
        if (s.enabledRoles == null) s.enabledRoles = new HashSet<>();
        if (s.enabledModifiers == null) s.enabledModifiers = new HashSet<>();
        if (s.forcedRoles == null) s.forcedRoles = new HashSet<>();
        if (s.forcedModifiers == null) s.forcedModifiers = new HashSet<>();
        if (s.enableSceneTask == null) s.enableSceneTask = new HashSet<>();
        if (s.meetingPosition == null) s.meetingPosition = new AreasSettingUtils.StoreableVec3(0, 0, 0);
        if (s.meetingChairScanBox == null) s.meetingChairScanBox = new AreasSettingUtils.StoreableAABB(-12, -3, -12, 12, 3, 12);
        if (s.halloweenNpcSpawnPos == null) s.halloweenNpcSpawnPos = new AreasSettingUtils.StoreableBlockPos(0, 0, 0);
        if (s.mapStatusBar == null) s.mapStatusBar = io.wifi.starrailexpress.game.data.MapStatusBarType.NONE;
        if (s.weather == null) s.weather = AreasSettings.MinecraftWeather.clear;
        if (s.fogShape == null) s.fogShape = AreasSettings.FogShape.SPHERE;
        if (s.mapParticleId == null) s.mapParticleId = "";
        if (s.fogColor == null) s.fogColor = "";
        if (s.skyboxType == null) s.skyboxType = io.wifi.starrailexpress.skybox.SkyboxType.PIXEL_NIGHT;
        if (s.worldShaderPreset == null) s.worldShaderPreset = AreasSettings.WorldShaderPreset.NONE;
        if (!Float.isFinite(s.worldShaderStrength) || s.worldShaderStrength <= 0f) s.worldShaderStrength = 0.92f;
        if (s.landscapeHorizonPreset == null) s.landscapeHorizonPreset = AreasSettings.LandscapeHorizonPreset.NONE;
        if (s.sceneInsideSound == null) s.sceneInsideSound = AreasSettings.BackgroundAmbienceSound.train;
        if (s.sceneOutsideSound == null) s.sceneOutsideSound = AreasSettings.BackgroundAmbienceSound.train;
        if (s.meetingVoteProcessor == null) s.meetingVoteProcessor = AreasSettings.VoteResultProcessor.GLOWING;
        if (s.emergencyMeetingVoteProcessor == null) s.emergencyMeetingVoteProcessor = AreasSettings.VoteResultProcessor.DEFAULT;
        if (s.emergencyMeetingNoReporter == null) s.emergencyMeetingNoReporter = io.wifi.starrailexpress.util.TrueFalseResult.PASS;
        if (s.emergencyMeetingVoteEnabled == null) s.emergencyMeetingVoteEnabled = io.wifi.starrailexpress.util.TrueFalseResult.PASS;
    }

    /**
     * 将本清单转换到世界坐标系（不修改自身）。
     *
     * @param targetOrigin 目标放置原点；为 null 时使用 {@link #defaultOrigin}
     */
    public MapPackageManifest resolveToWorld(BlockPos targetOrigin) {
        MapPackageManifest out = copy();
        BlockPos resolvedOrigin = targetOrigin != null ? targetOrigin : out.defaultOrigin.toBlockPos();
        int dx;
        int dy;
        int dz;
        if (out.coordinateSpace == CoordinateSpace.LOCAL) {
            dx = resolvedOrigin.getX();
            dy = resolvedOrigin.getY();
            dz = resolvedOrigin.getZ();
        } else {
            dx = resolvedOrigin.getX() - out.defaultOrigin.x;
            dy = resolvedOrigin.getY() - out.defaultOrigin.y;
            dz = resolvedOrigin.getZ() - out.defaultOrigin.z;
        }
        out.defaultOrigin = IntPos.from(resolvedOrigin);
        out.coordinateSpace = CoordinateSpace.WORLD;
        if (dx == 0 && dy == 0 && dz == 0) {
            return out;
        }
        out.translateAllCoordinates(dx, dy, dz);
        return out;
    }

    /**
     * 将世界坐标系的清单归一化为以 {@code anchorOrigin} 为原点的 {@link CoordinateSpace#LOCAL} 清单（不修改自身）。
     */
    public MapPackageManifest toLocalSpace(BlockPos anchorOrigin) {
        MapPackageManifest out = copy();
        BlockPos anchor = anchorOrigin != null ? anchorOrigin : out.defaultOrigin.toBlockPos();
        if (out.coordinateSpace == CoordinateSpace.LOCAL) {
            out.defaultOrigin = IntPos.from(anchor);
            return out;
        }
        out.translateAllCoordinates(-anchor.getX(), -anchor.getY(), -anchor.getZ());
        out.defaultOrigin = IntPos.from(anchor);
        out.coordinateSpace = CoordinateSpace.LOCAL;
        return out;
    }

    private void translateAllCoordinates(int dx, int dy, int dz) {
        this.spectatorSpawnPos = this.spectatorSpawnPos.offset(dx, dy, dz);
        this.playArea = this.playArea.offset(dx, dy, dz);
        this.resetPasteArea = this.resetPasteArea.offset(dx, dy, dz);
        if (!this.resetTemplateArea.isEmpty()) {
            this.resetTemplateArea = this.resetTemplateArea.offset(dx, dy, dz);
        }
        if (this.sceneAreaConfigured && !this.sceneArea.isEmpty()) {
            this.sceneArea = this.sceneArea.offset(dx, dy, dz);
        }
        Map<Integer, Vec3Data> shiftedRooms = new LinkedHashMap<>();
        for (Map.Entry<Integer, Vec3Data> entry : this.roomPositions.entrySet()) {
            if (entry.getValue() != null) {
                shiftedRooms.put(entry.getKey(), entry.getValue().offset(dx, dy, dz));
            }
        }
        this.roomPositions = shiftedRooms;

        if (this.settings != null) {
            if (this.settings.meetingPosition != null
                    && !(this.settings.meetingPosition.x == 0 && this.settings.meetingPosition.y == 0
                    && this.settings.meetingPosition.z == 0)) {
                this.settings.meetingPosition = new AreasSettingUtils.StoreableVec3(
                        this.settings.meetingPosition.x + dx,
                        this.settings.meetingPosition.y + dy,
                        this.settings.meetingPosition.z + dz);
            }
            if (this.settings.halloweenNpcSpawnPos != null
                    && !(this.settings.halloweenNpcSpawnPos.x == 0 && this.settings.halloweenNpcSpawnPos.y == 0
                    && this.settings.halloweenNpcSpawnPos.z == 0)) {
                this.settings.halloweenNpcSpawnPos = new AreasSettingUtils.StoreableBlockPos(
                        this.settings.halloweenNpcSpawnPos.x + dx,
                        this.settings.halloweenNpcSpawnPos.y + dy,
                        this.settings.halloweenNpcSpawnPos.z + dz);
            }
        }

        List<IntPos> shiftedReset = new ArrayList<>(this.resetPoints.size());
        for (IntPos p : this.resetPoints) {
            shiftedReset.add(p.offset(dx, dy, dz));
        }
        this.resetPoints = shiftedReset;

        List<TaskPointEntry> shiftedTasks = new ArrayList<>(this.taskPoints.size());
        for (TaskPointEntry t : this.taskPoints) {
            shiftedTasks.add(t.offset(dx, dy, dz));
        }
        this.taskPoints = shiftedTasks;

        List<WaypointEntry> shiftedWaypoints = new ArrayList<>(this.waypoints.size());
        for (WaypointEntry w : this.waypoints) {
            shiftedWaypoints.add(w.offset(dx, dy, dz));
        }
        this.waypoints = shiftedWaypoints;

        List<NpcSpawnEntry> shiftedNpcs = new ArrayList<>(this.npcSpawns.size());
        for (NpcSpawnEntry n : this.npcSpawns) {
            if (n != null) shiftedNpcs.add(n.offset(dx, dy, dz));
        }
        this.npcSpawns = shiftedNpcs;
    }

    /** 从当前世界中的 {@link AreasWorldComponent} 与扫描点构建局部坐标清单。 */
    public static MapPackageManifest fromWorldComponent(
            String mapId,
            AreasWorldComponent areas,
            MapConfig.MapEntry voteEntry,
            Collection<BlockPos> resetPoints,
            Map<BlockPos, Integer> taskBlocks,
            List<WaypointData> mapWaypoints) {
        MapPackageManifest m = new MapPackageManifest();
        m.schemaVersion = CURRENT_SCHEMA;
        m.id = mapId == null ? "" : mapId;
        m.coordinateSpace = CoordinateSpace.WORLD;
        m.updatedAtEpochMs = System.currentTimeMillis();

        AABB paste = areas.getResetPasteArea();
        AABB template = areas.getResetTemplateArea();
        AABB play = areas.getPlayArea();
        BlockPos anchor = pickAnchorOrigin(paste, template, play);
        m.defaultOrigin = IntPos.from(anchor);

        AABB blockBounds = !isDegenerate(paste) ? paste : (!isDegenerate(template) ? template : play);
        if (!isDegenerate(blockBounds)) {
            BlockPos minP = BlockPos.containing(blockBounds.getMinPosition());
            BlockPos maxP = BlockPos.containing(blockBounds.getMaxPosition());
            m.blockSize = new IntPos(
                    Math.max(0, maxP.getX() - minP.getX() + 1),
                    Math.max(0, maxP.getY() - minP.getY() + 1),
                    Math.max(0, maxP.getZ() - minP.getZ() + 1));
        }

        m.spectatorSpawnPos = OrientedPos.from(areas.getSpectatorSpawnPos());
        m.playAreaOffset = Vec3Data.from(areas.getPlayAreaOffset());
        m.playArea = BoxData.from(play);
        m.resetPasteArea = BoxData.from(paste);
        m.resetTemplateArea = BoxData.from(template);
        m.roomCount = Math.max(1, areas.getRoomCount());
        if (areas.getRoomPositions() != null) {
            for (Map.Entry<Integer, Vec3> e : areas.getRoomPositions().entrySet()) {
                if (e.getValue() != null) {
                    m.roomPositions.put(e.getKey(), Vec3Data.from(e.getValue()));
                }
            }
        }
        if (areas.gameModes != null) {
            m.gameModes.addAll(areas.gameModes);
        }

        m.sceneId = areas.getSceneId();
        m.sceneAreaConfigured = areas.isSceneAreaConfigured();
        m.sceneArea = BoxData.from(areas.getSceneArea());
        m.sceneScroll = areas.getSceneScroll().name();
        m.sceneDisplayOffset = Vec3Data.from(areas.getSceneDisplayOffset());
        m.sceneAssetHash = areas.getSceneAssetHash();
        m.sceneAssetRemoteUrl = areas.getSceneAssetRemoteUrl();
        m.sceneAssetTrusted = areas.isSceneAssetTrusted();

        m.settings = areas.areasSettings != null
                ? GSON.fromJson(GSON.toJsonTree(areas.areasSettings), AreasSettings.class)
                : new AreasSettings();
        ensureSettingsDefaults(m.settings);

        if (voteEntry != null) {
            m.vote.displayName = voteEntry.displayName != null ? voteEntry.displayName : "";
            m.vote.description = voteEntry.description != null ? voteEntry.description : "";
            m.vote.color = voteEntry.color != null ? voteEntry.color : "0xFFFFFFFF";
            m.vote.minCount = voteEntry.minCount;
            m.vote.maxCount = voteEntry.maxCount;
            m.vote.canSelect = voteEntry.canSelect;
            m.vote.repair = voteEntry.repair;
            if (m.gameModes.isEmpty() && voteEntry.gameModes != null) {
                m.gameModes.addAll(voteEntry.gameModes);
            }
        } else {
            m.vote.displayName = areas.mapDisplayName != null ? areas.mapDisplayName : m.id;
            m.vote.description = areas.mapDescription != null ? areas.mapDescription : "";
        }

        if (resetPoints != null) {
            for (BlockPos p : resetPoints) {
                m.resetPoints.add(IntPos.from(p));
            }
        }
        if (taskBlocks != null) {
            for (Map.Entry<BlockPos, Integer> entry : taskBlocks.entrySet()) {
                BlockPos p = entry.getKey();
                m.taskPoints.add(new TaskPointEntry(p.getX(), p.getY(), p.getZ(), entry.getValue(), "", false));
            }
        }
        m.availableMinigameIds.addAll(areas.availableMinigameIds);
        m.sabotageMinigameIds.addAll(areas.sabotageMinigameIds);

        if (mapWaypoints != null) {
            for (WaypointData wp : mapWaypoints) {
                BlockPos p = wp.getPos();
                if (p != null) {
                    m.waypoints.add(new WaypointEntry(wp.getName(), p.getX(), p.getY(), p.getZ(), wp.getColor()));
                }
            }
        }

        return m.toLocalSpace(anchor).ensureDefaults();
    }

    /**
     * 兼容旧版 {@code train_maps/<id>.json}（含 v1 扁平键、v2 嵌套 {@code settings}）与
     * {@code train_vote_maps.json}，转换为统一 {@link MapPackageManifest}（局部坐标）。
     */
    public static MapPackageManifest fromLegacyJson(
            String mapId,
            JsonObject root,
            MapConfig.MapEntry voteEntry,
            Collection<BlockPos> legacyResetPoints,
            Map<BlockPos, Integer> legacyTasks,
            Collection<String> availableMinigameIds,
            Collection<String> sabotageMinigameIds,
            List<WaypointData> mapWaypoints) {
        MapPackageManifest m = new MapPackageManifest();
        m.schemaVersion = CURRENT_SCHEMA;
        m.id = mapId == null ? "" : mapId;
        m.coordinateSpace = CoordinateSpace.WORLD;
        m.updatedAtEpochMs = System.currentTimeMillis();

        m.settings = parseLegacyAreasSettings(root);
        ensureSettingsDefaults(m.settings);

        if (root.has("spectatorSpawnPos") && root.get("spectatorSpawnPos").isJsonObject()) {
            JsonObject sp = root.getAsJsonObject("spectatorSpawnPos");
            m.spectatorSpawnPos = new OrientedPos(
                    dbl(sp, "x", 0), dbl(sp, "y", 0), dbl(sp, "z", 0),
                    flt(sp, "yaw", 0f), flt(sp, "pitch", 0f));
        }
        if (root.has("playAreaOffset") && root.get("playAreaOffset").isJsonObject()) {
            JsonObject po = root.getAsJsonObject("playAreaOffset");
            m.playAreaOffset = new Vec3Data(dbl(po, "x", 0), dbl(po, "y", 0), dbl(po, "z", 0));
        }
        if (root.has("playArea") && root.get("playArea").isJsonObject()) {
            m.playArea = readBox(root.getAsJsonObject("playArea"));
        }
        if (root.has("resetPasteArea") && root.get("resetPasteArea").isJsonObject()) {
            m.resetPasteArea = readBox(root.getAsJsonObject("resetPasteArea"));
        }
        if (root.has("resetTemplateArea") && root.get("resetTemplateArea").isJsonObject()) {
            m.resetTemplateArea = readBox(root.getAsJsonObject("resetTemplateArea"));
        }

        if (root.has("scene") && root.get("scene").isJsonPrimitive()) {
            m.sceneId = root.get("scene").getAsString().trim();
        } else if (root.has("sceneArea") && root.get("sceneArea").isJsonObject()) {
            m.sceneArea = readBox(root.getAsJsonObject("sceneArea"));
            m.sceneAreaConfigured = true;
            m.sceneScroll = root.has("sceneScroll")
                    ? AreasWorldComponent.parseScrollAxis(root.get("sceneScroll").getAsString(), AreasWorldComponent.ScrollAxis.X).name()
                    : AreasWorldComponent.ScrollAxis.X.name();
            if (root.has("sceneDisplayOffset") && root.get("sceneDisplayOffset").isJsonObject()) {
                JsonObject so = root.getAsJsonObject("sceneDisplayOffset");
                m.sceneDisplayOffset = new Vec3Data(dbl(so, "x", 0), dbl(so, "y", 0), dbl(so, "z", 0));
            }
            if (root.has("sceneAsset") && root.get("sceneAsset").isJsonObject()) {
                JsonObject sa = root.getAsJsonObject("sceneAsset");
                if (sa.has("sha256")) m.sceneAssetHash = sa.get("sha256").getAsString().trim();
                if (sa.has("url")) m.sceneAssetRemoteUrl = sa.get("url").getAsString().trim();
                m.sceneAssetTrusted = !sa.has("trusted") || sa.get("trusted").getAsBoolean();
            }
        }

        if (root.has("enableSceneTask") && root.get("enableSceneTask").isJsonArray()) {
            m.settings.enableSceneTask.clear();
            for (JsonElement el : root.getAsJsonArray("enableSceneTask")) {
                if (el.isJsonPrimitive()) m.settings.enableSceneTask.add(el.getAsString());
            }
        }
        if (root.has("gameModes") && root.get("gameModes").isJsonArray()) {
            for (JsonElement el : root.getAsJsonArray("gameModes")) {
                if (el.isJsonPrimitive()) m.gameModes.add(el.getAsString());
            }
        }
        if (root.has("roomCount")) {
            m.roomCount = Math.max(1, root.get("roomCount").getAsInt());
        }
        if (root.has("roomPositions") && root.get("roomPositions").isJsonObject()) {
            JsonObject rp = root.getAsJsonObject("roomPositions");
            for (String key : rp.keySet()) {
                try {
                    int id = Integer.parseInt(key);
                    JsonObject po = rp.getAsJsonObject(key);
                    m.roomPositions.put(id, new Vec3Data(dbl(po, "x", 0), dbl(po, "y", 0), dbl(po, "z", 0)));
                } catch (Exception ignored) {
                }
            }
        }

        if (voteEntry != null) {
            m.vote.displayName = voteEntry.displayName != null ? voteEntry.displayName : "";
            m.vote.description = voteEntry.description != null ? voteEntry.description : "";
            m.vote.color = voteEntry.color != null ? voteEntry.color : "0xFFFFFFFF";
            m.vote.minCount = voteEntry.minCount;
            m.vote.maxCount = voteEntry.maxCount;
            m.vote.canSelect = voteEntry.canSelect;
            m.vote.repair = voteEntry.repair;
            if (m.gameModes.isEmpty() && voteEntry.gameModes != null) {
                m.gameModes.addAll(voteEntry.gameModes);
            }
        } else {
            m.vote.displayName = m.id;
        }

        if (legacyResetPoints != null) {
            for (BlockPos p : legacyResetPoints) {
                m.resetPoints.add(IntPos.from(p));
            }
        }
        if (legacyTasks != null) {
            for (Map.Entry<BlockPos, Integer> entry : legacyTasks.entrySet()) {
                BlockPos p = entry.getKey();
                m.taskPoints.add(new TaskPointEntry(p.getX(), p.getY(), p.getZ(), entry.getValue(), "", false));
            }
        }
        if (availableMinigameIds != null) m.availableMinigameIds.addAll(availableMinigameIds);
        if (sabotageMinigameIds != null) m.sabotageMinigameIds.addAll(sabotageMinigameIds);
        if (mapWaypoints != null) {
            for (WaypointData wp : mapWaypoints) {
                BlockPos p = wp.getPos();
                if (p != null) {
                    m.waypoints.add(new WaypointEntry(wp.getName(), p.getX(), p.getY(), p.getZ(), wp.getColor()));
                }
            }
        }

        AABB paste = m.resetPasteArea.toAABB();
        AABB template = m.resetTemplateArea.toAABB();
        AABB play = m.playArea.toAABB();
        BlockPos anchor = pickAnchorOrigin(paste, template, play);
        m.defaultOrigin = IntPos.from(anchor);
        AABB bounds = !isDegenerate(paste) ? paste : (!isDegenerate(template) ? template : play);
        if (!isDegenerate(bounds)) {
            BlockPos minP = BlockPos.containing(bounds.getMinPosition());
            BlockPos maxP = BlockPos.containing(bounds.getMaxPosition());
            m.blockSize = new IntPos(
                    Math.max(0, maxP.getX() - minP.getX() + 1),
                    Math.max(0, maxP.getY() - minP.getY() + 1),
                    Math.max(0, maxP.getZ() - minP.getZ() + 1));
        }

        return m.toLocalSpace(anchor).ensureDefaults();
    }

    /** 导出为兼容旧版 {@code train_maps/<id>.json} 格式的 JSON（按指定世界原点展开）。 */
    public JsonObject toLegacyJson(BlockPos targetOrigin) {
        MapPackageManifest world = resolveToWorld(targetOrigin);
        JsonObject root = new JsonObject();
        root.add("settings", GSON.toJsonTree(world.settings));

        JsonObject sp = new JsonObject();
        sp.addProperty("x", world.spectatorSpawnPos.x);
        sp.addProperty("y", world.spectatorSpawnPos.y);
        sp.addProperty("z", world.spectatorSpawnPos.z);
        sp.addProperty("yaw", world.spectatorSpawnPos.yaw);
        sp.addProperty("pitch", world.spectatorSpawnPos.pitch);
        root.add("spectatorSpawnPos", sp);

        JsonObject po = new JsonObject();
        po.addProperty("x", world.playAreaOffset.x);
        po.addProperty("y", world.playAreaOffset.y);
        po.addProperty("z", world.playAreaOffset.z);
        root.add("playAreaOffset", po);

        root.add("playArea", writeBox(world.playArea));
        root.add("resetPasteArea", writeBox(world.resetPasteArea));
        root.add("resetTemplateArea", writeBox(world.resetTemplateArea));

        if (!world.sceneId.isBlank()) {
            root.addProperty("scene", world.sceneId);
        } else if (world.sceneAreaConfigured) {
            root.add("sceneArea", writeBox(world.sceneArea));
            root.addProperty("sceneScroll", world.sceneScroll);
            JsonObject so = new JsonObject();
            so.addProperty("x", world.sceneDisplayOffset.x);
            so.addProperty("y", world.sceneDisplayOffset.y);
            so.addProperty("z", world.sceneDisplayOffset.z);
            root.add("sceneDisplayOffset", so);
            if (!world.sceneAssetHash.isBlank() || !world.sceneAssetRemoteUrl.isBlank() || world.sceneAssetTrusted) {
                JsonObject sa = new JsonObject();
                sa.addProperty("schema", SceneAsset.CURRENT_SCHEMA);
                if (!world.sceneAssetHash.isBlank()) sa.addProperty("sha256", world.sceneAssetHash);
                if (!world.sceneAssetRemoteUrl.isBlank()) sa.addProperty("url", world.sceneAssetRemoteUrl);
                sa.addProperty("trusted", world.sceneAssetTrusted);
                root.add("sceneAsset", sa);
            }
        }

        root.addProperty("roomCount", world.roomCount);
        JsonObject rp = new JsonObject();
        for (Map.Entry<Integer, Vec3Data> entry : world.roomPositions.entrySet()) {
            JsonObject p = new JsonObject();
            p.addProperty("x", entry.getValue().x);
            p.addProperty("y", entry.getValue().y);
            p.addProperty("z", entry.getValue().z);
            rp.add(String.valueOf(entry.getKey()), p);
        }
        root.add("roomPositions", rp);
        root.add("enableSceneTask", GSON.toJsonTree(world.settings.enableSceneTask));
        root.add("gameModes", GSON.toJsonTree(world.gameModes));
        return root;
    }

    /** 将本清单的投票元数据转换为 {@link MapConfig.MapEntry}，用于与 {@code train_vote_maps.json} 融合。 */
    public MapConfig.MapEntry toVoteEntry() {
        MapConfig.MapEntry entry = new MapConfig.MapEntry();
        entry.id = this.id;
        entry.displayName = (this.vote != null && !this.vote.displayName.isBlank()) ? this.vote.displayName : this.id;
        entry.description = this.vote != null ? this.vote.description : "";
        entry.color = (this.vote != null && !this.vote.color.isBlank()) ? this.vote.color : "0xFFFFFFFF";
        entry.minCount = this.vote != null ? this.vote.minCount : -1;
        entry.maxCount = this.vote != null ? this.vote.maxCount : -1;
        entry.canSelect = this.vote == null || this.vote.canSelect;
        entry.gameModes = new ArrayList<>(this.gameModes);
        entry.repair = this.vote != null ? this.vote.repair : null;
        return entry;
    }

    public static BlockPos pickAnchorOrigin(AABB paste, AABB template, AABB play) {
        if (!isDegenerate(paste)) {
            return BlockPos.containing(paste.getMinPosition());
        }
        if (!isDegenerate(template)) {
            return BlockPos.containing(template.getMinPosition());
        }
        if (!isDegenerate(play)) {
            return BlockPos.containing(play.getMinPosition());
        }
        return BlockPos.ZERO;
    }

    public static boolean isDegenerate(AABB box) {
        if (box == null) return true;
        return (box.maxX - box.minX) <= 0.001 && (box.maxY - box.minY) <= 0.001 && (box.maxZ - box.minZ) <= 0.001;
    }

    private static BoxData readBox(JsonObject obj) {
        return new BoxData(
                dbl(obj, "minX", 0), dbl(obj, "minY", 0), dbl(obj, "minZ", 0),
                dbl(obj, "maxX", 0), dbl(obj, "maxY", 0), dbl(obj, "maxZ", 0));
    }

    private static JsonObject writeBox(BoxData b) {
        JsonObject obj = new JsonObject();
        obj.addProperty("minX", b.minX);
        obj.addProperty("minY", b.minY);
        obj.addProperty("minZ", b.minZ);
        obj.addProperty("maxX", b.maxX);
        obj.addProperty("maxY", b.maxY);
        obj.addProperty("maxZ", b.maxZ);
        return obj;
    }

    private static double dbl(JsonObject o, String key, double fallback) {
        return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsDouble() : fallback;
    }

    private static float flt(JsonObject o, String key, float fallback) {
        return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsFloat() : fallback;
    }

    /**
     * 纯数据层的旧版 AreasSettings 解析器（兼容 v1 根级扁平键与 v2 嵌套 settings，不触发模组主类静态初始化）。
     */
    public static AreasSettings parseLegacyAreasSettings(JsonObject root) {
        AreasSettings settings = new AreasSettings();
        if (root == null) {
            ensureSettingsDefaults(settings);
            return settings;
        }
        JsonObject settingsJson = root.has("settings") && root.get("settings").isJsonObject()
                ? root.getAsJsonObject("settings") : null;
        if (settingsJson != null) {
            try {
                AreasSettings parsed = GSON.fromJson(settingsJson, AreasSettings.class);
                if (parsed != null) settings = parsed;
            } catch (Exception ignored) {
            }
        }
        ensureSettingsDefaults(settings);
        settings.disabledTasks = mergeLegacySet(root, settingsJson, "disabledTasks", settings.disabledTasks);
        settings.disabledRoles = mergeLegacySet(root, settingsJson, "disabledRoles", settings.disabledRoles);
        settings.disabledModifiers = mergeLegacySet(root, settingsJson, "disabledModifiers", settings.disabledModifiers);
        try {
            if (root.has("noReset")) settings.noReset = root.get("noReset").getAsBoolean();
            if (root.has("mustCopy")) settings.mustCopy = root.get("mustCopy").getAsBoolean();
            if (root.has("haveOutsideSound")) settings.haveOutsideSound = root.get("haveOutsideSound").getAsBoolean();
            if (root.has("sceneOutsideSound")) {
                settings.sceneOutsideSound = AreasSettings.BackgroundAmbienceSound.valueOf(root.get("sceneOutsideSound").getAsString());
            }
            if (root.has("fallToDeathHeight")) settings.fallToDeathHeight = root.get("fallToDeathHeight").getAsInt();
            if (root.has("canJump")) settings.canJump = root.get("canJump").getAsBoolean();
            if (root.has("canSwim")) settings.canSimpleSwim = root.get("canSwim").getAsBoolean();
            if (root.has("enableOxygenDrowning")) settings.enableOxygenDrowning = root.get("enableOxygenDrowning").getAsBoolean();
            if (root.has("mapStatusBar")) {
                settings.mapStatusBar = io.wifi.starrailexpress.game.data.MapStatusBarType.byName(root.get("mapStatusBar").getAsString());
            }
            if (root.has("snowEnabled")) settings.snowEnabled = root.get("snowEnabled").getAsBoolean();
            if (root.has("sandEnabled")) settings.sandEnabled = root.get("sandEnabled").getAsBoolean();
            if (root.has("mapParticleId") && root.get("mapParticleId").isJsonPrimitive()) settings.mapParticleId = root.get("mapParticleId").getAsString();
            if (root.has("mapParticleCount")) settings.mapParticleCount = root.get("mapParticleCount").getAsInt();
            if (root.has("mapParticleRange")) settings.mapParticleRange = root.get("mapParticleRange").getAsFloat();
            if (root.has("mapParticleSpeedX")) settings.mapParticleSpeedX = root.get("mapParticleSpeedX").getAsFloat();
            if (root.has("mapParticleSpeedY")) settings.mapParticleSpeedY = root.get("mapParticleSpeedY").getAsFloat();
            if (root.has("mapParticleSpeedZ")) settings.mapParticleSpeedZ = root.get("mapParticleSpeedZ").getAsFloat();
            if (root.has("mapParticleRequireSky")) settings.mapParticleRequireSky = root.get("mapParticleRequireSky").getAsBoolean();
            if (root.has("fogEnabled")) settings.fogEnabled = root.get("fogEnabled").getAsBoolean();
            if (root.has("fogEnd")) settings.fogEnd = root.get("fogEnd").getAsFloat();
            if (root.has("fogShape")) settings.fogShape = AreasSettings.FogShape.valueOf(root.get("fogShape").getAsString().toUpperCase(Locale.ROOT));
            if (root.has("fogColor") && root.get("fogColor").isJsonPrimitive()) settings.fogColor = root.get("fogColor").getAsString();
            if (root.has("weather")) settings.weather = AreasSettings.MinecraftWeather.valueOf(root.get("weather").getAsString());
            if (root.has("gravity")) settings.gravityModifier = root.get("gravity").getAsDouble() - 0.08;
            if (root.has("effect")) {
                settings.mobEffects = new ArrayList<>();
                JsonElement el = root.get("effect");
                if (el.isJsonArray()) {
                    for (JsonElement e : el.getAsJsonArray()) settings.mobEffects.add(e.getAsString());
                } else if (el.isJsonPrimitive() && !el.getAsString().isEmpty()) {
                    settings.mobEffects.add(el.getAsString());
                }
            }
            if (root.has("time")) settings.time = root.get("time").getAsLong();
            if (root.has("daylightCycle")) settings.daylightCycle = root.get("daylightCycle").getAsBoolean();
            if (root.has("weatherCycle")) settings.weatherCycle = root.get("weatherCycle").getAsBoolean();
            if (root.has("minigameQuestEnabled")) settings.minigameQuestEnabled = root.get("minigameQuestEnabled").getAsBoolean();
            if (root.has("planeCrashEventEnabled")) settings.planeCrashEventEnabled = root.get("planeCrashEventEnabled").getAsBoolean();
            if (root.has("planeCrashTiltYaw")) settings.planeCrashTiltYaw = root.get("planeCrashTiltYaw").getAsFloat();
            if (root.has("planeCrashSpawnDistance")) settings.planeCrashSpawnDistance = root.get("planeCrashSpawnDistance").getAsFloat();
            if (root.has("planeCrashSpawnHeight")) settings.planeCrashSpawnHeight = root.get("planeCrashSpawnHeight").getAsFloat();
            if (root.has("initialItems") && root.get("initialItems").isJsonArray()) {
                settings.initialItems = new ArrayList<>();
                for (JsonElement e : root.getAsJsonArray("initialItems")) settings.initialItems.add(e.getAsString());
            }
        } catch (Exception ignored) {
        }
        ensureSettingsDefaults(settings);
        return settings;
    }

    private static HashSet<String> mergeLegacySet(JsonObject root, JsonObject settingsJson, String key, HashSet<String> current) {
        HashSet<String> out = current != null ? current : new HashSet<>();
        if ((settingsJson != null && settingsJson.has(key)) || !root.has(key)) return out;
        JsonElement el = root.get(key);
        if (el == null || !el.isJsonArray()) return out;
        out.clear();
        for (JsonElement item : el.getAsJsonArray()) {
            if (item != null && item.isJsonPrimitive()) out.add(item.getAsString());
        }
        return out;
    }

    public static String toJson(MapPackageManifest manifest) {
        return GSON.toJson(manifest);
    }

    public static String toPrettyJson(MapPackageManifest manifest) {
        return PRETTY_GSON.toJson(manifest);
    }

    public static MapPackageManifest fromJson(String json) {
        MapPackageManifest parsed = GSON.fromJson(json, MapPackageManifest.class);
        return parsed == null ? new MapPackageManifest().ensureDefaults() : parsed.ensureDefaults();
    }
}
