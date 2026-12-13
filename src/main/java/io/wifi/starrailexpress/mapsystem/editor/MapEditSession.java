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

package io.wifi.starrailexpress.mapsystem.editor;
import io.wifi.utils.SreI18n;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import io.wifi.starrailexpress.mapsystem.MapBlockPayload;
import io.wifi.starrailexpress.mapsystem.MapPackageManifest;
import io.wifi.starrailexpress.mapsystem.MapPackageRepository;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

/**
 * 地图编辑会话（支持草稿修改、Undo/Redo 栈、方块选区/剪贴板与跨重启磁盘持久化）。
 *
 * <p>
 * {@link #draft} 恒以世界坐标系工作以便与 3D 视口直接对齐；保存/打包到 {@code .sremap} 时自动以
 * {@link #origin} 归一化为 {@link MapPackageManifest.CoordinateSpace#LOCAL}。
 */
public final class MapEditSession {
    public static final int MAX_UNDO = 48;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    public String mapId;
    public BlockPos origin;
    public MapPackageManifest draft;
    /** 所属维度及实际方块体；与点位范围和冲突检测范围分开。 */
    public String terrainDimension;
    public MapPackageManifest.IntPos terrainOrigin;
    public MapPackageManifest.IntPos terrainSize;
    public net.minecraft.world.phys.Vec3 previousPosition;
    public float previousYaw;
    public float previousPitch;
    public net.minecraft.world.level.GameType previousGameType;
    public transient java.util.UUID editor;

    public void bindTerrain(String dimension, net.minecraft.world.level.levelgen.structure.BoundingBox box) {
        terrainDimension = dimension;
        terrainOrigin = new MapPackageManifest.IntPos(box.minX(), box.minY(), box.minZ());
        terrainSize = new MapPackageManifest.IntPos(box.getXSpan(), box.getYSpan(), box.getZSpan());
    }

    public net.minecraft.world.level.levelgen.structure.BoundingBox terrainBox(String dimension) {
        if (!dimension.equals(terrainDimension) || terrainSize == null || terrainOrigin == null)
            throw new IllegalStateException(SreI18n.tr("sre.auto.835db685c0f0"));
        return io.wifi.starrailexpress.mapsystem.MapTerrain.bounds(terrainOrigin.toBlockPos(), terrainSize.x, terrainSize.y, terrainSize.z);
    }

    public boolean acknowledgeSave(int savedRevision) {
        if (revision != savedRevision) return false;
        dirtyMeta = dirtyBlocks = false;
        dirtyBlockCount = 0;
        return true;
    }
    public String selectedId = "area:playArea";
    public boolean dirtyMeta = false;
    public boolean dirtyBlocks = false;
    public int dirtyBlockCount = 0;
    public int revision = 1;
    public BlockPos selPos1 = null;
    public BlockPos selPos2 = null;
    public long lastModifiedEpochMs = System.currentTimeMillis();

    /** 运行时方块剪贴板（不落盘）。 */
    public transient MapBlockPayload blockClipboard = null;

    /** 运行时 Undo / Redo 历史栈。 */
    private final transient Deque<UndoStep> undoStack = new ArrayDeque<>();
    private final transient Deque<UndoStep> redoStack = new ArrayDeque<>();

    public sealed interface UndoStep permits ManifestUndoStep, BlockUndoStep {
        String description();
    }

    public record ManifestUndoStep(MapPackageManifest before, BlockPos beforeOrigin, String description) implements UndoStep {
    }

    public record BlockChangeRecord(int x, int y, int z, String beforeSpec, CompoundTag beforeBE,
                                    String afterSpec, CompoundTag afterBE) {
    }

    public record BlockUndoStep(List<BlockChangeRecord> changes, String description) implements UndoStep {
    }

    /** 跨重启持久化的磁盘数据结构。 */
    public static final class PersistedState {
        public int schemaVersion = 1;
        public String mapId = "";
        public int originX;
        public int originY;
        public int originZ;
        public String selectedId = "area:playArea";
        public boolean dirtyMeta;
        public boolean dirtyBlocks;
        public int dirtyBlockCount;
        public int revision = 1;
        public MapPackageManifest.IntPos selPos1;
        public MapPackageManifest.IntPos selPos2;
        public long lastModifiedEpochMs;
        public MapPackageManifest draft;
        public String terrainDimension;
        public MapPackageManifest.IntPos terrainOrigin;
        public MapPackageManifest.IntPos terrainSize;
        public MapPackageManifest.Vec3Data previousPosition;
        public float previousYaw;
        public String previousGameType;
        public float previousPitch;
        public String editorUuid;
    }
    public MapEditSession(String mapId, BlockPos origin, MapPackageManifest worldSpaceDraft) {
        this.mapId = mapId;
        this.origin = origin == null ? BlockPos.ZERO : origin.immutable();
        this.draft = worldSpaceDraft == null ? new MapPackageManifest().ensureDefaults() : worldSpaceDraft.copy();
        this.draft.id = mapId;
        this.draft.coordinateSpace = MapPackageManifest.CoordinateSpace.WORLD;
        this.draft.defaultOrigin = MapPackageManifest.IntPos.from(this.origin);
    }

    /** 在修改 draft 之前压入快照，支持撤回/重做。 */
    public void pushManifestUndo(String description) {
        undoStack.push(new ManifestUndoStep(draft.copy(), origin, description));
        while (undoStack.size() > MAX_UNDO) {
            undoStack.removeLast();
        }
        redoStack.clear();
        dirtyMeta = true;
        touch();
    }

    public void pushBlockUndo(List<BlockChangeRecord> changes, String description) {
        if (changes == null || changes.isEmpty()) return;
        undoStack.push(new BlockUndoStep(List.copyOf(changes), description));
        while (undoStack.size() > MAX_UNDO) {
            undoStack.removeLast();
        }
        redoStack.clear();
        dirtyBlocks = true;
        dirtyBlockCount += changes.size();
        touch();
    }

    public void markBlockDirty(int deltaCount) {
        dirtyBlocks = true;
        dirtyBlockCount += Math.max(1, deltaCount);
        touch();
    }

    public void touch() {
        revision++;
        lastModifiedEpochMs = System.currentTimeMillis();
    }

    public UndoStep popUndo() {
        return undoStack.isEmpty() ? null : undoStack.pop();
    }

    public void pushRedo(UndoStep step) {
        if (step == null) return;
        redoStack.push(step);
        while (redoStack.size() > MAX_UNDO) {
            redoStack.removeLast();
        }
    }

    public UndoStep popRedo() {
        return redoStack.isEmpty() ? null : redoStack.pop();
    }

    public void pushUndoRaw(UndoStep step) {
        if (step == null) return;
        undoStack.push(step);
        while (undoStack.size() > MAX_UNDO) {
            undoStack.removeLast();
        }
    }

    public int undoCount() {
        return undoStack.size();
    }

    public int redoCount() {
        return redoStack.size();
    }

    /** 把当前编辑中的世界坐标草稿导出为归一化 LOCAL 坐标清单，准备打包写入 {@code .sremap}。 */
    public MapPackageManifest toLocalManifestForSave() {
        MapPackageManifest local = draft.copy();
        local.id = this.mapId;
        local.coordinateSpace = MapPackageManifest.CoordinateSpace.WORLD;
        local.defaultOrigin = MapPackageManifest.IntPos.from(this.origin);
        local.updatedAtEpochMs = System.currentTimeMillis();
        return local.toLocalSpace(this.origin).ensureDefaults();
    }

    public PersistedState toPersistedState() {
        PersistedState ps = new PersistedState();
        ps.mapId = this.mapId;
        ps.originX = this.origin.getX();
        ps.originY = this.origin.getY();
        ps.originZ = this.origin.getZ();
        ps.selectedId = this.selectedId;
        ps.dirtyMeta = this.dirtyMeta;
        ps.dirtyBlocks = this.dirtyBlocks;
        ps.dirtyBlockCount = this.dirtyBlockCount;
        ps.revision = this.revision;
        ps.selPos1 = this.selPos1 != null ? MapPackageManifest.IntPos.from(this.selPos1) : null;
        ps.selPos2 = this.selPos2 != null ? MapPackageManifest.IntPos.from(this.selPos2) : null;
        ps.lastModifiedEpochMs = this.lastModifiedEpochMs;
        ps.terrainDimension = terrainDimension;
        ps.terrainOrigin = terrainOrigin;
        ps.terrainSize = terrainSize;
        ps.previousPosition = previousPosition == null ? null
                : new MapPackageManifest.Vec3Data(previousPosition.x, previousPosition.y, previousPosition.z);
        ps.previousYaw = previousYaw;
        ps.previousPitch = previousPitch;
        ps.previousGameType = previousGameType == null ? null : previousGameType.getName();
        ps.editorUuid = editor == null ? null : editor.toString();
        ps.draft = this.draft.copy();
        return ps;
    }
    public static MapEditSession fromPersistedState(PersistedState ps) {
        if (ps == null || ps.mapId == null || ps.mapId.isBlank()) {
            return null;
        }
        BlockPos origin = new BlockPos(ps.originX, ps.originY, ps.originZ);
        MapPackageManifest draft = ps.draft != null ? ps.draft.ensureDefaults() : new MapPackageManifest().ensureDefaults();
        MapEditSession s = new MapEditSession(ps.mapId, origin, draft);
        s.selectedId = ps.selectedId != null ? ps.selectedId : "area:playArea";
        s.dirtyMeta = ps.dirtyMeta;
        s.dirtyBlocks = ps.dirtyBlocks;
        s.dirtyBlockCount = ps.dirtyBlockCount;
        s.revision = Math.max(1, ps.revision);
        s.selPos1 = ps.selPos1 != null ? ps.selPos1.toBlockPos() : null;
        s.selPos2 = ps.selPos2 != null ? ps.selPos2.toBlockPos() : null;
        s.lastModifiedEpochMs = ps.lastModifiedEpochMs;
        s.terrainDimension = ps.terrainDimension;
        s.terrainOrigin = ps.terrainOrigin;
        s.terrainSize = ps.terrainSize;
        if (ps.previousPosition != null) {
            s.previousPosition = new net.minecraft.world.phys.Vec3(
                    ps.previousPosition.x, ps.previousPosition.y, ps.previousPosition.z);
        }
        s.previousYaw = ps.previousYaw;
        s.previousPitch = ps.previousPitch;
        if (ps.previousGameType != null) {
            try { s.previousGameType = net.minecraft.world.level.GameType.valueOf(ps.previousGameType.toUpperCase(java.util.Locale.ROOT)); }
            catch (IllegalArgumentException ignored) { s.previousGameType = null; }
        }
        if (ps.editorUuid != null) {
            try { s.editor = java.util.UUID.fromString(ps.editorUuid); }
            catch (IllegalArgumentException ignored) { s.editor = null; }
        }
        return s;
    }

    public void saveDraftTo(Path file) throws IOException {
        String json = GSON.toJson(toPersistedState());
        MapPackageRepository.writeAtomic(file, json.getBytes(StandardCharsets.UTF_8));
    }

    public static MapEditSession loadDraftFrom(Path file) throws IOException {
        if (!Files.isRegularFile(file)) return null;
        String json = Files.readString(file, StandardCharsets.UTF_8);
        PersistedState ps = GSON.fromJson(json, PersistedState.class);
        return fromPersistedState(ps);
    }
}
