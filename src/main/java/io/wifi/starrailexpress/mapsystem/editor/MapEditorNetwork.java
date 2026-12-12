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

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.mapsystem.MapPackageRepository;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

/**
 * 地图编辑模式与压缩地图包列表的异步网络协议（S2C 状态使用透明 DEFLATE 压缩，快速同步大清单）。
 */
public final class MapEditorNetwork {

    private MapEditorNetwork() {
    }

    public static void registerPayloadTypes() {
        PayloadTypeRegistry.playS2C().register(MapEditorStateS2CPayload.ID, MapEditorStateS2CPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(MapPackageListS2CPayload.ID, MapPackageListS2CPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(MapOverlapConflictS2CPayload.ID, MapOverlapConflictS2CPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(OperationStatus.ID, OperationStatus.CODEC);
        PayloadTypeRegistry.playS2C().register(OpenWorkbenchS2CPayload.ID, OpenWorkbenchS2CPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(MapEditorActionC2SPayload.ID, MapEditorActionC2SPayload.CODEC);
    }

    public static void registerServerReceivers() {
        ServerPlayNetworking.registerGlobalReceiver(MapEditorActionC2SPayload.ID, (payload, context) ->
                context.server().execute(() -> MapEditSessionManager.handleAction(context.player(), payload)));
    }

    public enum ActionType {
        REQUEST_STATE,
        REQUEST_MAP_LIST,
        START_EDIT,
        STOP_EDIT,
        SAVE_AND_PACK,
        DISCARD_DRAFT,
        UNDO,
        REDO,
        SELECT,
        MOVE_POINT,
        SET_ORIENTED_POINT,
        SET_AREA,
        MOVE_AREA,
        SET_ORIGIN,
        ADD_ROOM,
        REMOVE_ROOM,
        SET_ROOM_COUNT,
        ADD_TASK,
        UPDATE_TASK,
        REMOVE_TASK,
        RESCAN_TASKS,
        ADD_WAYPOINT,
        REMOVE_WAYPOINT,
        UPDATE_VOTE_META,
        SET_BLOCK_SEL,
        BLOCK_FILL,
        BLOCK_REPLACE,
        BLOCK_CLEAR,
        BLOCK_COPY,
        BLOCK_PASTE,
        EXPAND_PASTE_BOUNDS,
        REVERT_BLOCKS,
        TELEPORT_TO,
        LOAD_MAP_AT,
        EXPORT_MAP,
        IMPORT_MAP,
        MIGRATE_LEGACY,
        CREATE_NEW_MAP,
        RESOLVE_CONFLICT,
        CLEAR_PLACED_MAP,
        SAVE_PLACED_MAP,
        CLEANUP_LEGACY_DATA,
        STOP_EDIT_AND_CLEAR,
        GIVE_EDITOR_WAND,
        PREVIEW_IMPORT,
        TP_MAP_REGION,
        SWITCH_ACTIVE_MAP
    }

    public record OpenWorkbenchS2CPayload() implements CustomPacketPayload {
        public static final Type<OpenWorkbenchS2CPayload> ID = new Type<>(
                ResourceLocation.fromNamespaceAndPath(SRE.MOD_ID, "open_map_workbench"));
        public static final StreamCodec<RegistryFriendlyByteBuf, OpenWorkbenchS2CPayload> CODEC =
                StreamCodec.unit(new OpenWorkbenchS2CPayload());

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    public record OperationStatus(boolean busy, String message) implements CustomPacketPayload {
        public static final Type<OperationStatus> ID = new Type<>(ResourceLocation.fromNamespaceAndPath(SRE.MOD_ID, "map_operation_status"));
        public static final StreamCodec<RegistryFriendlyByteBuf, OperationStatus> CODEC = StreamCodec.of(
                (buf, status) -> { buf.writeBoolean(status.busy); buf.writeUtf(status.message, 2048); },
                buf -> new OperationStatus(buf.readBoolean(), buf.readUtf(2048)));
        @Override public Type<OperationStatus> type() { return ID; }
    }

    public record MapEditorActionC2SPayload(
            ActionType action,
            String targetId,
            String paramA,
            String paramB,
            double x,
            double y,
            double z,
            double x2,
            double y2,
            double z2,
            float yaw,
            float pitch,
            int intParam) implements CustomPacketPayload {

        public static final Type<MapEditorActionC2SPayload> ID = new Type<>(
                ResourceLocation.fromNamespaceAndPath(SRE.MOD_ID, "map_editor_action"));

        public static final StreamCodec<RegistryFriendlyByteBuf, MapEditorActionC2SPayload> CODEC = StreamCodec.of(
                MapEditorActionC2SPayload::encode, MapEditorActionC2SPayload::decode);

        public static MapEditorActionC2SPayload simple(ActionType action) {
            return new MapEditorActionC2SPayload(action, "", "", "", 0, 0, 0, 0, 0, 0, 0f, 0f, 0);
        }

        public static MapEditorActionC2SPayload target(ActionType action, String targetId) {
            return new MapEditorActionC2SPayload(action, nonNull(targetId), "", "", 0, 0, 0, 0, 0, 0, 0f, 0f, 0);
        }

        private static void encode(RegistryFriendlyByteBuf buf, MapEditorActionC2SPayload p) {
            buf.writeVarInt(p.action.ordinal());
            buf.writeUtf(nonNull(p.targetId), 256);
            buf.writeUtf(nonNull(p.paramA), 4096);
            buf.writeUtf(nonNull(p.paramB), 4096);
            buf.writeDouble(p.x);
            buf.writeDouble(p.y);
            buf.writeDouble(p.z);
            buf.writeDouble(p.x2);
            buf.writeDouble(p.y2);
            buf.writeDouble(p.z2);
            buf.writeFloat(p.yaw);
            buf.writeFloat(p.pitch);
            buf.writeVarInt(p.intParam);
        }

        private static MapEditorActionC2SPayload decode(RegistryFriendlyByteBuf buf) {
            ActionType[] vals = ActionType.values();
            int ord = buf.readVarInt();
            ActionType act = (ord >= 0 && ord < vals.length) ? vals[ord] : ActionType.REQUEST_STATE;
            return new MapEditorActionC2SPayload(
                    act,
                    buf.readUtf(256),
                    buf.readUtf(4096),
                    buf.readUtf(4096),
                    buf.readDouble(),
                    buf.readDouble(),
                    buf.readDouble(),
                    buf.readDouble(),
                    buf.readDouble(),
                    buf.readDouble(),
                    buf.readFloat(),
                    buf.readFloat(),
                    buf.readVarInt());
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    public record MapEditorStateS2CPayload(
            boolean active,
            String mapId,
            String displayName,
            BlockPos origin,
            boolean dirtyMeta,
            boolean dirtyBlocks,
            int dirtyBlockCount,
            int revision,
            int undoCount,
            int redoCount,
            String selectedId,
            BlockPos selPos1,
            BlockPos selPos2,
            boolean hasClipboard,
            int clipX,
            int clipY,
            int clipZ,
            String manifestJson,
            String statusMessage) implements CustomPacketPayload {

        public static final Type<MapEditorStateS2CPayload> ID = new Type<>(
                ResourceLocation.fromNamespaceAndPath(SRE.MOD_ID, "map_editor_state"));

        public static final StreamCodec<RegistryFriendlyByteBuf, MapEditorStateS2CPayload> CODEC = StreamCodec.of(
                MapEditorStateS2CPayload::encode, MapEditorStateS2CPayload::decode);

        public static MapEditorStateS2CPayload inactive(String statusMessage) {
            return new MapEditorStateS2CPayload(false, "", "", BlockPos.ZERO, false, false, 0, 0, 0, 0,
                    "", null, null, false, 0, 0, 0, "", nonNull(statusMessage));
        }

        private static void encode(RegistryFriendlyByteBuf buf, MapEditorStateS2CPayload p) {
            buf.writeBoolean(p.active);
            buf.writeUtf(nonNull(p.mapId), 256);
            buf.writeUtf(nonNull(p.displayName), 256);
            buf.writeBlockPos(p.origin != null ? p.origin : BlockPos.ZERO);
            buf.writeBoolean(p.dirtyMeta);
            buf.writeBoolean(p.dirtyBlocks);
            buf.writeVarInt(p.dirtyBlockCount);
            buf.writeVarInt(p.revision);
            buf.writeVarInt(p.undoCount);
            buf.writeVarInt(p.redoCount);
            buf.writeUtf(nonNull(p.selectedId), 256);
            buf.writeBoolean(p.selPos1 != null);
            if (p.selPos1 != null) buf.writeBlockPos(p.selPos1);
            buf.writeBoolean(p.selPos2 != null);
            if (p.selPos2 != null) buf.writeBlockPos(p.selPos2);
            buf.writeBoolean(p.hasClipboard);
            buf.writeVarInt(p.clipX);
            buf.writeVarInt(p.clipY);
            buf.writeVarInt(p.clipZ);
            byte[] compressedJson = compressUtf(nonNull(p.manifestJson));
            buf.writeByteArray(compressedJson);
            buf.writeUtf(nonNull(p.statusMessage), 1024);
        }

        private static MapEditorStateS2CPayload decode(RegistryFriendlyByteBuf buf) {
            boolean active = buf.readBoolean();
            String mapId = buf.readUtf(256);
            String displayName = buf.readUtf(256);
            BlockPos origin = buf.readBlockPos();
            boolean dirtyMeta = buf.readBoolean();
            boolean dirtyBlocks = buf.readBoolean();
            int dirtyBlockCount = buf.readVarInt();
            int revision = buf.readVarInt();
            int undoCount = buf.readVarInt();
            int redoCount = buf.readVarInt();
            String selectedId = buf.readUtf(256);
            BlockPos sel1 = buf.readBoolean() ? buf.readBlockPos() : null;
            BlockPos sel2 = buf.readBoolean() ? buf.readBlockPos() : null;
            boolean hasClip = buf.readBoolean();
            int cx = buf.readVarInt();
            int cy = buf.readVarInt();
            int cz = buf.readVarInt();
            byte[] compressedJson = buf.readByteArray(2 * 1024 * 1024);
            String manifestJson = decompressUtf(compressedJson);
            String status = buf.readUtf(1024);
            return new MapEditorStateS2CPayload(active, mapId, displayName, origin, dirtyMeta, dirtyBlocks,
                    dirtyBlockCount, revision, undoCount, redoCount, selectedId, sel1, sel2, hasClip,
                    cx, cy, cz, manifestJson, status);
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    public record MapPackageListS2CPayload(List<MapPackageRepository.MapSummary> maps) implements CustomPacketPayload {
        public static final Type<MapPackageListS2CPayload> ID = new Type<>(
                ResourceLocation.fromNamespaceAndPath(SRE.MOD_ID, "map_package_list"));

        public static final StreamCodec<RegistryFriendlyByteBuf, MapPackageListS2CPayload> CODEC = StreamCodec.of(
                MapPackageListS2CPayload::encode, MapPackageListS2CPayload::decode);

        private static void encode(RegistryFriendlyByteBuf buf, MapPackageListS2CPayload p) {
            buf.writeVarInt(p.maps.size());
            for (MapPackageRepository.MapSummary s : p.maps) {
                buf.writeUtf(nonNull(s.id()), 256);
                buf.writeVarInt(s.source().ordinal());
                buf.writeUtf(nonNull(s.displayName()), 256);
                buf.writeBoolean(s.hasBlocks());
                buf.writeVarLong(s.fileSize());
                buf.writeVarInt(s.sizeX());
                buf.writeVarInt(s.sizeY());
                buf.writeVarInt(s.sizeZ());
                buf.writeInt(s.originX());
                buf.writeInt(s.originY());
                buf.writeInt(s.originZ());
                buf.writeUtf(nonNull(s.sha256()), 128);
            }
        }

        private static MapPackageListS2CPayload decode(RegistryFriendlyByteBuf buf) {
            int n = buf.readVarInt();
            List<MapPackageRepository.MapSummary> list = new ArrayList<>(Math.min(n, 512));
            MapPackageRepository.MapSource[] sources = MapPackageRepository.MapSource.values();
            for (int i = 0; i < n; i++) {
                String id = buf.readUtf(256);
                int srcOrd = buf.readVarInt();
                MapPackageRepository.MapSource src = (srcOrd >= 0 && srcOrd < sources.length)
                        ? sources[srcOrd] : MapPackageRepository.MapSource.LEGACY_JSON;
                String display = buf.readUtf(256);
                boolean hasBlocks = buf.readBoolean();
                long fileSize = buf.readVarLong();
                int sx = buf.readVarInt();
                int sy = buf.readVarInt();
                int sz = buf.readVarInt();
                int ox = buf.readInt();
                int oy = buf.readInt();
                int oz = buf.readInt();
                String sha = buf.readUtf(128);
                list.add(new MapPackageRepository.MapSummary(id, src, display, hasBlocks, fileSize,
                        sx, sy, sz, ox, oy, oz, sha));
            }
            return new MapPackageListS2CPayload(list);
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    /** 检测到两张地图坐标重叠时下发给管理员客户端的冲突处理提示包。 */
    public record MapOverlapConflictS2CPayload(
            String requestedMapId,
            BlockPos requestedOrigin,
            BlockPos suggestedSafeOrigin,
            boolean forEditMode,
            List<String> conflictingMapIds,
            String summary) implements CustomPacketPayload {

        public static final Type<MapOverlapConflictS2CPayload> ID = new Type<>(
                ResourceLocation.fromNamespaceAndPath(SRE.MOD_ID, "map_overlap_conflict"));

        public static final StreamCodec<RegistryFriendlyByteBuf, MapOverlapConflictS2CPayload> CODEC = StreamCodec.of(
                MapOverlapConflictS2CPayload::encode, MapOverlapConflictS2CPayload::decode);

        private static void encode(RegistryFriendlyByteBuf buf, MapOverlapConflictS2CPayload p) {
            buf.writeUtf(nonNull(p.requestedMapId), 256);
            buf.writeBlockPos(p.requestedOrigin != null ? p.requestedOrigin : BlockPos.ZERO);
            buf.writeBlockPos(p.suggestedSafeOrigin != null ? p.suggestedSafeOrigin : BlockPos.ZERO);
            buf.writeBoolean(p.forEditMode);
            buf.writeVarInt(p.conflictingMapIds.size());
            for (String id : p.conflictingMapIds) {
                buf.writeUtf(nonNull(id), 256);
            }
            buf.writeUtf(nonNull(p.summary), 1024);
        }

        private static MapOverlapConflictS2CPayload decode(RegistryFriendlyByteBuf buf) {
            String reqId = buf.readUtf(256);
            BlockPos reqOrigin = buf.readBlockPos();
            BlockPos safeOrigin = buf.readBlockPos();
            boolean forEdit = buf.readBoolean();
            int n = buf.readVarInt();
            List<String> conflicts = new ArrayList<>(Math.min(n, 64));
            for (int i = 0; i < n; i++) {
                conflicts.add(buf.readUtf(256));
            }
            String summary = buf.readUtf(1024);
            return new MapOverlapConflictS2CPayload(reqId, reqOrigin, safeOrigin, forEdit, conflicts, summary);
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    private static String nonNull(String s) {
        return s == null ? "" : s;
    }

    private static byte[] compressUtf(String text) {
        if (text == null || text.isEmpty()) return new byte[0];
        byte[] raw = text.getBytes(StandardCharsets.UTF_8);
        ByteArrayOutputStream out = new ByteArrayOutputStream(Math.min(raw.length, 4096));
        Deflater deflater = new Deflater(Deflater.BEST_SPEED, false);
        try (DeflaterOutputStream dos = new DeflaterOutputStream(out, deflater)) {
            dos.write(raw);
        } catch (IOException e) {
            return raw;
        } finally {
            deflater.end();
        }
        return out.toByteArray();
    }

    private static String decompressUtf(byte[] bytes) {
        if (bytes == null || bytes.length == 0) return "";
        ByteArrayOutputStream out = new ByteArrayOutputStream(bytes.length * 2);
        try (InflaterInputStream iis = new InflaterInputStream(new ByteArrayInputStream(bytes))) {
            byte[] buf = new byte[4096];
            int read;
            while ((read = iis.read(buf)) >= 0) {
                out.write(buf, 0, read);
                if (out.size() > 8 * 1024 * 1024) break;
            }
            return out.toString(StandardCharsets.UTF_8);
        } catch (IOException e) {
            return new String(bytes, StandardCharsets.UTF_8);
        }
    }
}
