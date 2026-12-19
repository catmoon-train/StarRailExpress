package io.wifi.starrailexpress.mapsystem.editor;
import io.wifi.utils.SreI18n;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.mapsystem.*;
import io.wifi.starrailexpress.mapsystem.MapPackageRepository.OperationResult;
import io.wifi.starrailexpress.mapsystem.editor.MapEditSessionManager.ConflictPolicy;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;

import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

import static java.util.concurrent.CompletableFuture.completedFuture;

/** 工作台和命令共用的操作生命周期。世界读写和结果提交统一回到服务端线程。 */
final class MapEditorFlow {
    private MapEditorFlow() {}

    static CompletableFuture<OperationResult> run(ServerLevel level, ServerPlayer player, String status,
                                                   Supplier<CompletableFuture<OperationResult>> task) {
        if (GameUtils.isStartingGame || SREGameWorldComponent.KEY.get(level).isRunning() || !MapOperationLock.acquire(level)) {
            String reason = SreI18n.tr("sre.auto.dc01f198780f");
            if (player != null) player.sendSystemMessage(net.minecraft.network.chat.Component.translatable("sre.auto.dc01f198780f"));
            return completedFuture(OperationResult.fail("", reason));
        }
        CompletableFuture<OperationResult> future;
        try {
            MapEditorSafety.broadcast(level, player, true, status);
            future = java.util.Objects.requireNonNull(task.get());
        } catch (RuntimeException error) {
            future = CompletableFuture.failedFuture(error);
        }
        return future.handleAsync((result, error) -> {
            MapOperationLock.release(level);
            if (error != null) {
                while (error instanceof java.util.concurrent.CompletionException && error.getCause() != null) error = error.getCause();
                result = OperationResult.fail("", SreI18n.tr("sre.auto.79585f92fe27") + error.getMessage());
            }
            if (result == null) result = OperationResult.fail("", SreI18n.tr("sre.auto.9c8b6c8413fc"));
            MapEditorSafety.broadcast(level, player, false, result.message());
            if (player != null && !player.isRemoved()) player.sendSystemMessage(net.minecraft.network.chat.Component.literal(result.message()));
            return result;
        }, level.getServer());
    }

    static CompletableFuture<MapPackageCodec.MapPackage> readPackage(ServerLevel level, String id) {
        return MapPackageRepository.loadPackageAsync(level.getServer(), id).thenApply(opt -> {
            var pkg = opt.orElseThrow(() -> new IllegalArgumentException(SreI18n.tr("sre.auto.2129a003d66b") + id));
            if (!id.equals(pkg.manifest().id) || !pkg.hasBlocks())
                throw new IllegalArgumentException(SreI18n.tr("sre.auto.afb7c65cc302") + id);
            return pkg;
        });
    }

    static CompletableFuture<OperationResult> edit(ServerLevel level, ServerPlayer player, String id,
            BlockPos requested, ConflictPolicy policy) {
        if (MapEditSessionManager.isEditing(level)) throw new IllegalStateException(SreI18n.tr("sre.auto.69e466874921"));
        if (player == null) throw new IllegalArgumentException(SreI18n.tr("sre.auto.154a7fbd335b"));
        String dim = level.dimension().location().toString();
        var placed = MapPlacementRegistry.get(dim, id);
        boolean hasPackage = MapPackageRepository.hasPackage(level.getServer(), id);

        if (placed != null && placed.exactBox() != null && requested == null) {
            var manifestFuture = hasPackage
                    ? readPackage(level, id).thenApply(MapPackageCodec.MapPackage::manifest)
                    : MapPackageRepository.readLegacyManifestAsync(level, id);
            return manifestFuture.thenApplyAsync(manifest -> {
                BlockPos origin = placed.originPos();
                BoundingBox box = placed.exactBox();
                MapPackageManifest worldManifest = manifest.resolveToWorld(origin);
                worldManifest.blockSize = new MapPackageManifest.IntPos(box.getXSpan(), box.getYSpan(), box.getZSpan());
                MapEditorSafety.openExistingInPlace(level, player, id, worldManifest, origin, box, placed.fromPackage,
                        session -> MapEditSessionManager.activateSession(level, session, SreI18n.tr("sre.auto.2e31a4035677") + id + SreI18n.tr("sre.auto.e22b90794da2")));
                return OperationResult.ok(id, SreI18n.tr("sre.auto.2e31a4035677") + id + SreI18n.tr("sre.auto.b374a6da2d48"), 0);
            }, level.getServer());
        }

        if (!hasPackage) {
            return MapPackageRepository.readLegacyManifestAsync(level, id).thenComposeAsync(manifest -> {
                MapPackageManifest world = manifest.resolveToWorld(manifest.defaultOrigin.toBlockPos());
                AABB pasteAabb = world.resetPasteArea.toAABB();
                AABB playAabb = world.playArea.toAABB();
                AABB templateAabb = world.resetTemplateArea.toAABB();
                AABB primaryAabb = !MapPackageManifest.isDegenerate(pasteAabb) ? pasteAabb
                        : (!MapPackageManifest.isDegenerate(playAabb) ? playAabb : templateAabb);
                BoundingBox box = MapTerrain.box(primaryAabb);
                if (!MapPackageManifest.isDegenerate(pasteAabb) && !MapPackageManifest.isDegenerate(templateAabb)
                        && !MapEditorSafety.hasNonAirBlocks(level, box)) {
                    BoundingBox templateBox = MapTerrain.box(templateAabb);
                    if (MapEditorSafety.hasNonAirBlocks(level, templateBox)) {
                        BlockPos pasteMin = new BlockPos(box.minX(), box.minY(), box.minZ());
                        BlockPos templateMin = new BlockPos(templateBox.minX(), templateBox.minY(), templateBox.minZ());
                        world = world.toLocalSpace(pasteMin).resolveToWorld(templateMin);
                        box = templateBox;
                    }
                }
                MapTerrain.check(level, box);
                String lobbyHint = overlapsLobby(level, box) ? SreI18n.tr("sre.auto.a1daf4f6c81a") : "";
                BlockPos origin = new BlockPos(box.minX(), box.minY(), box.minZ());
                world.defaultOrigin = MapPackageManifest.IntPos.from(origin);
                world.blockSize = new MapPackageManifest.IntPos(box.getXSpan(), box.getYSpan(), box.getZSpan());
                world.resetPasteArea = new MapPackageManifest.BoxData(
                        box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ());
                world.resetTemplateArea = world.resetPasteArea.copy();
                AABB bounds = MapPlacementRegistry.computeWorldBounds(world, origin).minmax(AABB.of(box));
                var conflicts = MapPlacementRegistry.findOverlaps(dim, id, bounds);
                var prep = prepareConflictClearOrStop(level, player, id, origin, bounds, true, policy, conflicts);
                if (prep == null) {
                    return completedFuture(OperationResult.fail(id, SreI18n.tr("sre.auto.bfa261eae4dc")));
                }
                final MapPackageManifest finalWorld = world;
                final BoundingBox finalBox = box;
                return prep.thenApplyAsync(previous -> {
                    if (!previous.success()) return previous;
                    String msg = SreI18n.tr("sre.auto.70bcdbf4ff7d") + id + SreI18n.tr("sre.auto.d65d8b673b46") + lobbyHint;
                    MapEditorSafety.openExistingInPlace(level, player, id, finalWorld, origin, finalBox, false,
                            session -> MapEditSessionManager.activateSession(level, session, msg));
                    return OperationResult.ok(id, msg, 0);
                }, level.getServer());
            }, level.getServer());
        }

        return readPackage(level, id).thenComposeAsync(pkg -> {
            BlockPos origin = requested != null ? requested : pkg.manifest().defaultOrigin.toBlockPos();
            if (pkg.blocks() == null || !pkg.hasBlocks())
                return completedFuture(OperationResult.fail(id, SreI18n.tr("sre.auto.f8a646f34b0c")));
            BoundingBox actual = MapTerrain.bounds(origin, pkg.blocks().sizeX, pkg.blocks().sizeY, pkg.blocks().sizeZ);
            MapTerrain.check(level, actual);
            var bounds = MapPlacementRegistry.computeWorldBounds(pkg.manifest(), origin).minmax(AABB.of(actual));
            var conflicts = MapPlacementRegistry.findOverlaps(dim, id, bounds);
            if (policy == ConflictPolicy.USE_SAFE_ORIGIN && !conflicts.isEmpty()) {
                origin = MapPlacementRegistry.suggestSafeOrigin(dim, id, origin, actual.getXSpan(), actual.getYSpan(), actual.getZSpan(), 32);
                actual = MapTerrain.bounds(origin, pkg.blocks().sizeX, pkg.blocks().sizeY, pkg.blocks().sizeZ);
                MapTerrain.checkOutsideLobby(level, actual);
                bounds = MapPlacementRegistry.computeWorldBounds(pkg.manifest(), origin).minmax(AABB.of(actual));
                conflicts = MapPlacementRegistry.findOverlaps(dim, id, bounds);
                if (!conflicts.isEmpty()) return completedFuture(OperationResult.fail(id, SreI18n.tr("sre.auto.55348f223f8e")));
            }
            var prep = prepareConflictClearOrStop(level, player, id, origin, bounds, true, policy, conflicts);
            if (prep == null) {
                return completedFuture(OperationResult.fail(id, SreI18n.tr("sre.auto.bfa261eae4dc")));
            }
            final BlockPos finalOrigin = origin;
            final BoundingBox finalActual = actual;
            return prep.thenComposeAsync(previous -> {
                if (!previous.success()) return completedFuture(previous);
                boolean hasBlocks = MapEditorSafety.hasNonAirBlocks(level, finalActual);
                if (hasBlocks && policy != ConflictPolicy.FORCE) {
                    String lobbyHint = overlapsLobby(level, finalActual) ? SreI18n.tr("sre.auto.a1daf4f6c81a") : "";
                    String msg = SreI18n.tr("sre.auto.7a2451d0587c") + id + SreI18n.tr("sre.auto.0be8514b271a") + lobbyHint;
                    MapEditorSafety.openExistingInPlace(level, player, id,
                            pkg.manifest().resolveToWorld(finalOrigin), finalOrigin, finalActual, true,
                            session -> MapEditSessionManager.activateSession(level, session, msg));
                    return completedFuture(OperationResult.ok(id, msg, 0));
                }
                MapTerrain.checkOutsideLobby(level, finalActual);
                return MapEditorSafety.deployAndEdit(level, player, id, pkg, finalOrigin,
                        session -> MapEditSessionManager.activateSession(level, session, SreI18n.tr("sre.auto.950e63af2e95") + id));
            }, level.getServer());
        }, level.getServer());
    }

    private static boolean overlapsLobby(ServerLevel level, BoundingBox box) {
        var lobby = io.wifi.starrailexpress.cca.AreasWorldComponent.KEY.get(level).getReadyArea();
        return !MapPackageManifest.isDegenerate(lobby) && lobby.intersects(AABB.of(box));
    }

    private static CompletableFuture<OperationResult> prepareConflictClearOrStop(ServerLevel level, ServerPlayer player,
            String id, BlockPos origin, AABB bounds, boolean edit, ConflictPolicy policy,
            java.util.List<MapPlacementRegistry.PlacedMapRecord> conflicts) {
        var prep = completedFuture(OperationResult.ok(id, "", 0));
        if (conflicts.isEmpty()) return prep;
        if (policy == ConflictPolicy.SAVE_AND_CLEAR_OLD || policy == ConflictPolicy.CLEAR_OLD_NO_SAVE) {
            for (var conflict : conflicts) MapEditorSafety.requirePlacedTerrain(level, conflict.mapId);
            for (var conflict : conflicts) {
                prep = prep.thenComposeAsync(previous -> previous.success()
                        ? MapEditSessionManager.clearTerrain(level, conflict.mapId, policy == ConflictPolicy.SAVE_AND_CLEAR_OLD)
                        : completedFuture(previous), level.getServer());
            }
            return prep;
        }
        if (policy == ConflictPolicy.FORCE) return prep;
        String dim = level.dimension().location().toString();
        BlockPos safe = MapPlacementRegistry.suggestSafeOrigin(dim, id, origin,
                (int) Math.ceil(bounds.getXsize()), (int) Math.ceil(bounds.getYsize()), (int) Math.ceil(bounds.getZsize()), 32);
        var ids = conflicts.stream().map(c -> c.mapId).toList();
        String message = SreI18n.tr("sre.auto.04faca6009a1") + String.join(", ", ids) + SreI18n.tr("sre.auto.11105b37e94f");
        if (player != null) ServerPlayNetworking.send(player, new MapEditorNetwork.MapOverlapConflictS2CPayload(
                id, origin, safe, edit, ids, message));
        return null;
    }

    static CompletableFuture<OperationResult> place(ServerLevel level, ServerPlayer player, String id,
            BlockPos requested, boolean edit, ConflictPolicy policy) {
        if (MapEditSessionManager.isEditing(level)) throw new IllegalStateException(SreI18n.tr("sre.auto.69e466874921"));
        if (edit && player == null) throw new IllegalArgumentException(SreI18n.tr("sre.auto.154a7fbd335b"));
        var source = MapPackageRepository.hasPackage(level.getServer(), id) ? readPackage(level, id)
                : MapPackageRepository.readLegacyTerrainAsync(level, id);
        return source.thenComposeAsync(pkg -> {
            BlockPos origin = requested != null ? requested : pkg.manifest().defaultOrigin.toBlockPos();
            if (pkg.blocks() == null || !pkg.hasBlocks())
                return completedFuture(OperationResult.fail(id, SreI18n.tr("sre.auto.f8a646f34b0c")));
            BoundingBox actual = MapTerrain.bounds(origin, pkg.blocks().sizeX, pkg.blocks().sizeY, pkg.blocks().sizeZ);
            MapTerrain.checkOutsideLobby(level, actual);
            var bounds = MapPlacementRegistry.computeWorldBounds(pkg.manifest(), origin).minmax(AABB.of(actual));
            String dim = level.dimension().location().toString();
            var conflicts = MapPlacementRegistry.findOverlaps(dim, id, bounds);
            if (policy == ConflictPolicy.USE_SAFE_ORIGIN && !conflicts.isEmpty()) {
                origin = MapPlacementRegistry.suggestSafeOrigin(dim, id, origin, actual.getXSpan(), actual.getYSpan(), actual.getZSpan(), 32);
                actual = MapTerrain.bounds(origin, pkg.blocks().sizeX, pkg.blocks().sizeY, pkg.blocks().sizeZ);
                MapTerrain.checkOutsideLobby(level, actual);
                bounds = MapPlacementRegistry.computeWorldBounds(pkg.manifest(), origin).minmax(AABB.of(actual));
                conflicts = MapPlacementRegistry.findOverlaps(dim, id, bounds);
                if (!conflicts.isEmpty()) return completedFuture(OperationResult.fail(id, SreI18n.tr("sre.auto.55348f223f8e")));
            }
            final BlockPos finalOrigin = origin;
            var prep = prepareConflictClearOrStop(level, player, id, origin, bounds, edit, policy, conflicts);
            if (prep == null) {
                return completedFuture(OperationResult.fail(id, SreI18n.tr("sre.auto.bfa261eae4dc")));
            }
            return prep.thenComposeAsync(previous -> {
                if (!previous.success()) return completedFuture(previous);
                if (edit) return MapEditorSafety.deployAndEdit(level, player, id, pkg, finalOrigin,
                        session -> MapEditSessionManager.activateSession(level, session, SreI18n.tr("sre.auto.950e63af2e95") + id));
                return MapPackageLoader.placePackageAsync(level, id, pkg, finalOrigin, true).thenApply(result ->
                        new OperationResult(result.success(), id, result.message(), 0));
            }, level.getServer());
        }, level.getServer());
    }
    static void broadcast(ServerLevel level, ServerPlayer player, boolean busy, String message) {
        MapEditorSafety.broadcast(level, player, busy, message);
    }
}
