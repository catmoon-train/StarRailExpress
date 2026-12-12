package io.wifi.starrailexpress.mapsystem.editor;

import io.wifi.starrailexpress.mapsystem.*;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import java.io.IOException;
import java.nio.file.Files;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/** 地图编辑的精确地形范围与落脚规则。 */
final class MapEditorSafety {
    private MapEditorSafety() {}

    static void preparePlayer(ServerLevel level, ServerPlayer player, MapEditSession session) {
        if (player == null || player.isRemoved() || player.serverLevel() != level || !player.hasPermissions(2))
            throw new IllegalStateException("请以有权限的在线玩家进入地图编辑");
        if (session.editor != null && !session.editor.equals(player.getUUID()))
            throw new IllegalStateException("该地图已有编辑者，请等待其退出");
        var box = requireTerrain(session, level);
        var spawn = session.draft.spectatorSpawnPos;
        BlockPos landing = spawn == null ? null : BlockPos.containing(spawn.x, spawn.y, spawn.z);
        if (landing == null || !safeAt(level, box, landing)) {
            BlockPos center = box.getCenter();
            landing = null;
            for (int radius = 0; radius <= 12 && landing == null; radius++) {
                for (int dx = -radius; dx <= radius && landing == null; dx++) {
                    int dz = radius - Math.abs(dx);
                    for (int z : dz == 0 ? new int[]{0} : new int[]{-dz, dz}) {
                        int x = center.getX() + dx, zz = center.getZ() + z;
                        if (x < box.minX() || x > box.maxX() || zz < box.minZ() || zz > box.maxZ()) continue;
                        for (int y = box.maxY() - 1; y > box.minY(); y--) {
                            BlockPos candidate = new BlockPos(x, y, zz);
                            if (safeAt(level, box, candidate)) { landing = candidate; break; }
                        }
                        if (landing != null) break;
                    }
                }
            }
        }
        if (landing == null) throw new IllegalStateException("目标地形内找不到安全落脚点，未进入编辑");
        if (session.editor == null) {
            session.editor = player.getUUID();
            session.previousPosition = player.position();
            session.previousYaw = player.getYRot();
            session.previousPitch = player.getXRot();
            session.previousGameType = player.gameMode.getGameModeForPlayer();
        }
        player.setGameMode(GameType.CREATIVE);
        MapEditSessionManager.giveEditorWandIfMissing(player);
        player.teleportTo(level, landing.getX() + .5, landing.getY(), landing.getZ() + .5,
                spawn == null ? player.getYRot() : spawn.yaw, spawn == null ? player.getXRot() : spawn.pitch);
    }

    private static boolean safeAt(ServerLevel level, BoundingBox box, BlockPos pos) {
        if (!box.isInside(pos) || pos.getY() >= box.maxY() || pos.getY() <= level.getMinBuildHeight()) return false;
        var floorPos = pos.below();
        var floor = level.getBlockState(floorPos);
        return level.isEmptyBlock(pos) && level.isEmptyBlock(pos.above())
                && floor.isFaceSturdy(level, floorPos, Direction.UP) && floor.getFluidState().isEmpty()
                && !floor.is(Blocks.MAGMA_BLOCK) && !floor.is(Blocks.CACTUS);
    }

    static void returnPlayer(ServerLevel level, MapEditSession session) {
        if (session.editor == null) return;
        var player = level.getServer().getPlayerList().getPlayer(session.editor);
        if (player != null && !player.isRemoved()) {
            var pos = session.previousPosition;
            if (pos != null) player.teleportTo(level, pos.x, pos.y, pos.z, session.previousYaw, session.previousPitch);
            if (session.previousGameType != null) player.setGameMode(session.previousGameType);
        }
        session.editor = null;
    }

    static BoundingBox requireTerrain(MapEditSession session, ServerLevel level) {
        var box = session.terrainBox(level.dimension().location().toString());
        MapTerrain.checkOutsideLobby(level, box);
        return box;
    }

    static BoundingBox requirePlacedTerrain(ServerLevel level, String id) {
        var rec = MapPlacementRegistry.get(level.dimension().location().toString(), id);
        var box = rec == null ? null : rec.exactBox();
        if (box == null) throw new IllegalStateException("地图 " + id + " 缺少精确地形登记，拒绝破坏性操作");
        MapTerrain.checkOutsideLobby(level, box);
        return box;
    }

    static CompletableFuture<MapPackageRepository.OperationResult> deployAndEdit(ServerLevel level, ServerPlayer player,
            String id, MapPackageCodec.MapPackage pkg, BlockPos origin, Consumer<MapEditSession> activate) {
        if (pkg == null || !id.equals(pkg.manifest().id) || !pkg.hasBlocks())
            throw new IllegalArgumentException("地图包损坏、ID 不符或缺少地形");
        var box = MapTerrain.bounds(origin, pkg.blocks().sizeX, pkg.blocks().sizeY, pkg.blocks().sizeZ);
        MapTerrain.checkOutsideLobby(level, box);
        var session = new MapEditSession(id, origin, pkg.manifest().resolveToWorld(origin));
        session.bindTerrain(level.dimension().location().toString(), box);
        MapEditorFlow.broadcast(level, player, true, "正在还原 " + id + "：" + box);
        return FastMapPaster.pastePayloadAsync(level, pkg.blocks(), origin, true).thenApplyAsync(stats -> {
            if (stats == null) throw new IllegalStateException("地形还原失败");
            MapPackageLoader.applyManifestToWorld(level, pkg, origin);
            enter(level, player, session, activate, true);
            return MapPackageRepository.OperationResult.ok(id, "已进入地图编辑区 " + id, 0);
        }, level.getServer());
    }

    static MapPackageRepository.OperationResult createNew(ServerLevel level, ServerPlayer player, String id,
            BlockPos origin, Consumer<MapEditSession> activate) {
        String dim = level.dimension().location().toString();
        try {
            if (MapPackageRepository.hasPackage(level.getServer(), id) || MapPlacementRegistry.get(dim, id) != null
                    || Files.exists(MapPackageRepository.resolveLegacyJsonPath(level.getServer(), id)))
                throw new IllegalStateException("地图 ID 已存在，请打开现有地图编辑");
        } catch (IOException e) { throw new IllegalArgumentException("无法验证地图 ID", e); }
        var box = MapTerrain.bounds(origin, 32, 16, 32);
        MapTerrain.checkOutsideLobby(level, box);
        if (!MapPlacementRegistry.findOverlaps(dim, id, AABB.of(box)).isEmpty())
            throw new IllegalStateException("新建地图范围与已登记地图重叠");
        var manifest = new MapPackageManifest().ensureDefaults();
        manifest.id = id;
        manifest.defaultOrigin = MapPackageManifest.IntPos.from(origin);
        manifest.blockSize = new MapPackageManifest.IntPos(32, 16, 32);
        manifest.playArea = new MapPackageManifest.BoxData(0, 0, 0, 31, 15, 31);
        manifest.resetPasteArea = manifest.playArea.copy();
        manifest.spectatorSpawnPos = new MapPackageManifest.OrientedPos(16.5, 2, 16.5, player.getYRot(), player.getXRot());
        var session = new MapEditSession(id, origin, manifest.resolveToWorld(origin));
        session.bindTerrain(dim, box);
        session.dirtyMeta = true;
        enter(level, player, session, activate, false);
        return MapPackageRepository.OperationResult.ok(id, "已新建空白地图草稿 " + id, 0);
    }

    static void enter(ServerLevel level, ServerPlayer player, MapEditSession session,
                      Consumer<MapEditSession> activate, boolean fromPackage) {
        var box = requireTerrain(session, level);
        var anchor = session.terrainOrigin.toBlockPos();
        var bounds = MapPlacementRegistry.computeWorldBounds(session.draft, session.origin).minmax(AABB.of(box));
        try {
            preparePlayer(level, player, session);
            MapPlacementRegistry.registerExact(level.getServer(), session.terrainDimension, session.mapId, anchor,
                    bounds, box, session.dirtyMeta || session.dirtyBlocks, fromPackage);
            activate.accept(session);
        } catch (RuntimeException error) {
            if (player != null && player.getUUID().equals(session.editor)) returnPlayer(level, session);
            throw error;
        }
    }

    static void broadcast(ServerLevel level, ServerPlayer player, boolean busy, String message) {
        String text = message == null ? "" : message;
        var payload = new MapEditorNetwork.OperationStatus(busy, text.substring(0, Math.min(2048, text.length())));
        for (ServerPlayer p : level.players()) if ((player == null || p == player) && p.hasPermissions(2)
                && ServerPlayNetworking.canSend(p, payload.type())) ServerPlayNetworking.send(p, payload);
    }
}
