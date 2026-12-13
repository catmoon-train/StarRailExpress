package io.wifi.starrailexpress.mapsystem.editor;
import io.wifi.utils.SreI18n;

import io.wifi.starrailexpress.mapsystem.*;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.io.IOException;
import java.nio.file.Files;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/** 地图编辑的精确地形范围与落脚规则。 */
final class MapEditorSafety {
    private MapEditorSafety() {}

    private record TeleportTarget(Vec3 pos, float yaw, float pitch, boolean shouldFly) {}

    static boolean hasNonAirBlocks(ServerLevel level, BoundingBox box) {
        if (level == null || box == null) return false;
        int yStart = Math.max(box.minY(), level.getMinBuildHeight());
        int yEnd = Math.min(box.maxY(), level.getMaxBuildHeight() - 1);
        if (yStart > yEnd) return false;
        int minChunkX = box.minX() >> 4;
        int maxChunkX = box.maxX() >> 4;
        int minChunkZ = box.minZ() >> 4;
        int maxChunkZ = box.maxZ() >> 4;
        int minSecY = yStart >> 4;
        int maxSecY = yEnd >> 4;

        for (int cx = minChunkX; cx <= maxChunkX; cx++) {
            int xStart = Math.max(box.minX(), cx << 4);
            int xEnd = Math.min(box.maxX(), (cx << 4) + 15);
            for (int cz = minChunkZ; cz <= maxChunkZ; cz++) {
                LevelChunk chunk = level.getChunk(cx, cz);
                LevelChunkSection[] sections = chunk.getSections();
                int zStart = Math.max(box.minZ(), cz << 4);
                int zEnd = Math.min(box.maxZ(), (cz << 4) + 15);
                for (int secY = minSecY; secY <= maxSecY; secY++) {
                    int secIdx = chunk.getSectionIndexFromSectionY(secY);
                    if (secIdx < 0 || secIdx >= sections.length) continue;
                    LevelChunkSection section = sections[secIdx];
                    if (section == null || section.hasOnlyAir()) continue;
                    int syStart = Math.max(yStart, secY << 4);
                    int syEnd = Math.min(yEnd, (secY << 4) + 15);
                    for (int wy = syStart; wy <= syEnd; wy++) {
                        int ry = wy & 15;
                        for (int wz = zStart; wz <= zEnd; wz++) {
                            int rz = wz & 15;
                            for (int wx = xStart; wx <= xEnd; wx++) {
                                if (!section.getBlockState(wx & 15, ry, rz).isAir()) {
                                    return true;
                                }
                            }
                        }
                    }
                }
            }
        }
        return false;
    }

    static void preparePlayer(ServerLevel level, ServerPlayer player, MapEditSession session) {
        if (player == null || player.isRemoved() || player.serverLevel() != level || !player.hasPermissions(2))
            throw new IllegalStateException(SreI18n.tr("sre.auto.cf6f9ac86448"));
        if (session.editor != null && !session.editor.equals(player.getUUID()))
            throw new IllegalStateException(SreI18n.tr("sre.auto.b2c16c68cdf7"));
        var box = requireTerrain(session, level);
        TeleportTarget target = resolveTeleportTarget(level, box, session.draft, player.getYRot(), player.getXRot());
        if (session.editor == null) {
            session.editor = player.getUUID();
            session.previousPosition = player.position();
            session.previousYaw = player.getYRot();
            session.previousPitch = player.getXRot();
            session.previousGameType = player.gameMode.getGameModeForPlayer();
        }
        player.setGameMode(GameType.CREATIVE);
        MapEditSessionManager.giveEditorWandIfMissing(player);
        applyTeleport(level, player, target);
    }

    static void teleportEditorToMap(ServerLevel level, ServerPlayer player, MapEditSession session) {
        if (player == null || player.isRemoved() || player.serverLevel() != level || !player.hasPermissions(2))
            throw new IllegalStateException(SreI18n.tr("sre.auto.093c1b38bbb3"));
        var box = requireTerrain(session, level);
        TeleportTarget target = resolveTeleportTarget(level, box, session.draft, player.getYRot(), player.getXRot());
        applyTeleport(level, player, target);
    }

    private static void applyTeleport(ServerLevel level, ServerPlayer player, TeleportTarget target) {
        if (target.shouldFly()) {
            player.getAbilities().mayfly = true;
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
        }
        player.setDeltaMovement(Vec3.ZERO);
        player.fallDistance = 0f;
        player.teleportTo(level, target.pos().x, target.pos().y, target.pos().z, target.yaw(), target.pitch());
    }

    private static TeleportTarget resolveTeleportTarget(ServerLevel level, BoundingBox box,
            MapPackageManifest draft, float fallbackYaw, float fallbackPitch) {
        if (draft != null && draft.spectatorSpawnPos != null) {
            var spawn = draft.spectatorSpawnPos;
            Vec3 pos = new Vec3(spawn.x, spawn.y, spawn.z);
            if (isNearBox(box, pos) && canStandOrHover(level, pos)) {
                boolean fly = !hasSturdyFloor(level, BlockPos.containing(pos.x, pos.y, pos.z));
                return new TeleportTarget(pos, spawn.yaw, spawn.pitch, fly);
            }
        }
        if (draft != null && draft.roomPositions != null) {
            for (var room : draft.roomPositions.values()) {
                if (room == null) continue;
                Vec3 pos = room.toVec3();
                if (isNearBox(box, pos) && canStandOrHover(level, pos)) {
                    boolean fly = !hasSturdyFloor(level, BlockPos.containing(pos.x, pos.y, pos.z));
                    return new TeleportTarget(pos, fallbackYaw, fallbackPitch, fly);
                }
            }
        }
        BlockPos center = box.getCenter();
        for (int radius = 0; radius <= 12; radius++) {
            for (int dx = -radius; dx <= radius; dx++) {
                int dz = radius - Math.abs(dx);
                for (int z : dz == 0 ? new int[]{0} : new int[]{-dz, dz}) {
                    int x = center.getX() + dx, zz = center.getZ() + z;
                    if (x < box.minX() || x > box.maxX() || zz < box.minZ() || zz > box.maxZ()) continue;
                    for (int y = box.maxY(); y > box.minY(); y--) {
                        BlockPos candidate = new BlockPos(x, y, zz);
                        if (safeAt(level, box, candidate)) {
                            return new TeleportTarget(new Vec3(candidate.getX() + 0.5, candidate.getY(), candidate.getZ() + 0.5),
                                    fallbackYaw, fallbackPitch, false);
                        }
                    }
                }
            }
        }
        Vec3 centerPos = new Vec3(center.getX() + 0.5, center.getY(), center.getZ() + 0.5);
        double y = canStandOrHover(level, centerPos) ? center.getY()
                : Math.min(level.getMaxBuildHeight() - 2, box.maxY() + 2);
        return new TeleportTarget(new Vec3(center.getX() + 0.5, y, center.getZ() + 0.5),
                fallbackYaw, fallbackPitch, true);
    }

    private static boolean isNearBox(BoundingBox box, Vec3 pos) {
        return pos.x >= box.minX() && pos.x <= box.maxX() + 1.0
                && pos.z >= box.minZ() && pos.z <= box.maxZ() + 1.0
                && pos.y >= box.minY() && pos.y <= box.maxY() + 2.0;
    }

    private static boolean canStandOrHover(ServerLevel level, Vec3 pos) {
        BlockPos bp = BlockPos.containing(pos.x, pos.y, pos.z);
        return bp.getY() > level.getMinBuildHeight() && bp.getY() + 1 < level.getMaxBuildHeight()
                && !level.getBlockState(bp).blocksMotion()
                && !level.getBlockState(bp.above()).blocksMotion();
    }

    private static boolean hasSturdyFloor(ServerLevel level, BlockPos pos) {
        var floorPos = pos.below();
        var floor = level.getBlockState(floorPos);
        return floor.isFaceSturdy(level, floorPos, Direction.UP) && floor.getFluidState().isEmpty()
                && !floor.is(Blocks.MAGMA_BLOCK) && !floor.is(Blocks.CACTUS);
    }

    private static boolean safeAt(ServerLevel level, BoundingBox box, BlockPos pos) {
        if (!box.isInside(pos) || pos.getY() > box.maxY() || pos.getY() <= level.getMinBuildHeight()) return false;
        return level.isEmptyBlock(pos) && level.isEmptyBlock(pos.above()) && hasSturdyFloor(level, pos);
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
        MapTerrain.check(level, box);
        return box;
    }

    static BoundingBox requirePlacedTerrain(ServerLevel level, String id) {
        var rec = MapPlacementRegistry.get(level.dimension().location().toString(), id);
        var box = rec == null ? null : rec.exactBox();
        if (box == null) throw new IllegalStateException(SreI18n.tr("sre.auto.bf60e2678971") + id + SreI18n.tr("sre.auto.a79bf06653f0"));
        MapTerrain.checkOutsideLobby(level, box);
        return box;
    }

    static void openExistingInPlace(ServerLevel level, ServerPlayer player, String id,
            MapPackageManifest worldManifest, BlockPos origin, BoundingBox box,
            boolean fromPackage, Consumer<MapEditSession> activate) {
        MapTerrain.check(level, box);
        var session = new MapEditSession(id, origin, worldManifest);
        session.bindTerrain(level.dimension().location().toString(), box);
        enter(level, player, session, activate, fromPackage);
    }

    static CompletableFuture<MapPackageRepository.OperationResult> deployAndEdit(ServerLevel level, ServerPlayer player,
            String id, MapPackageCodec.MapPackage pkg, BlockPos origin, Consumer<MapEditSession> activate) {
        if (pkg == null || !id.equals(pkg.manifest().id) || !pkg.hasBlocks())
            throw new IllegalArgumentException(SreI18n.tr("sre.auto.f16a9114c6f0"));
        var box = MapTerrain.bounds(origin, pkg.blocks().sizeX, pkg.blocks().sizeY, pkg.blocks().sizeZ);
        MapTerrain.checkOutsideLobby(level, box);
        var session = new MapEditSession(id, origin, pkg.manifest().resolveToWorld(origin));
        session.bindTerrain(level.dimension().location().toString(), box);
        MapEditorFlow.broadcast(level, player, true, SreI18n.tr("sre.auto.2b4397f3cf42") + id + "：" + box);
        return FastMapPaster.pastePayloadAsync(level, pkg.blocks(), origin, true).thenApplyAsync(stats -> {
            if (stats == null) throw new IllegalStateException(SreI18n.tr("sre.auto.133840d2840e"));
            enter(level, player, session, activate, true);
            return MapPackageRepository.OperationResult.ok(id, SreI18n.tr("sre.auto.950e63af2e95") + id, 0);
        }, level.getServer());
    }

    static MapPackageRepository.OperationResult createNew(ServerLevel level, ServerPlayer player, String id,
            BlockPos origin, Consumer<MapEditSession> activate) {
        String dim = level.dimension().location().toString();
        try {
            if (MapPackageRepository.hasPackage(level.getServer(), id) || MapPlacementRegistry.get(dim, id) != null
                    || Files.exists(MapPackageRepository.resolveLegacyJsonPath(level.getServer(), id)))
                throw new IllegalStateException(SreI18n.tr("sre.auto.7474c708d2a2"));
        } catch (IOException e) { throw new IllegalArgumentException(SreI18n.tr("sre.auto.7051813a4b46"), e); }
        var box = MapTerrain.bounds(origin, 32, 16, 32);
        MapTerrain.checkOutsideLobby(level, box);
        if (!MapPlacementRegistry.findOverlaps(dim, id, AABB.of(box)).isEmpty())
            throw new IllegalStateException(SreI18n.tr("sre.auto.6ee12122473d"));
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
        return MapPackageRepository.OperationResult.ok(id, SreI18n.tr("sre.auto.3b243ed00cc5") + id, 0);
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
