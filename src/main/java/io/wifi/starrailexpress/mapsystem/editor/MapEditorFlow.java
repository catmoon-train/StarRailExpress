package io.wifi.starrailexpress.mapsystem.editor;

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
            String reason = "对局或地图操作正在进行，请稍后再试";
            if (player != null) player.sendSystemMessage(net.minecraft.network.chat.Component.literal(reason));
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
                result = OperationResult.fail("", "操作失败：" + error.getMessage());
            }
            if (result == null) result = OperationResult.fail("", "操作未返回结果");
            MapEditorSafety.broadcast(level, player, false, result.message());
            if (player != null && !player.isRemoved()) player.sendSystemMessage(net.minecraft.network.chat.Component.literal(result.message()));
            return result;
        }, level.getServer());
    }

    static CompletableFuture<MapPackageCodec.MapPackage> readPackage(ServerLevel level, String id) {
        return MapPackageRepository.loadPackageAsync(level.getServer(), id).thenApply(opt -> {
            var pkg = opt.orElseThrow(() -> new IllegalArgumentException("地图包缺失或校验失败：" + id));
            if (!id.equals(pkg.manifest().id) || !pkg.hasBlocks())
                throw new IllegalArgumentException("地图包 ID 不匹配或不含地形：" + id);
            return pkg;
        });
    }

    static CompletableFuture<OperationResult> place(ServerLevel level, ServerPlayer player, String id,
            BlockPos requested, boolean edit, ConflictPolicy policy) {
        if (MapEditSessionManager.isEditing(level)) throw new IllegalStateException("请先退出当前编辑会话");
        if (edit && player == null) throw new IllegalArgumentException("请由玩家进入地图编辑模式");
        var source = MapPackageRepository.hasPackage(level.getServer(), id) ? readPackage(level, id)
                : MapPackageRepository.readLegacyTerrainAsync(level, id);
        return source.thenComposeAsync(pkg -> {
            BlockPos origin = requested != null ? requested : pkg.manifest().defaultOrigin.toBlockPos();
            if (pkg.blocks() == null || !pkg.hasBlocks())
                return completedFuture(OperationResult.fail(id, "地图包不含可投放地形"));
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
                if (!conflicts.isEmpty()) return completedFuture(OperationResult.fail(id, "未找到无重叠安全投放点"));
            }
            final BlockPos finalOrigin = origin;
            var prep = completedFuture(OperationResult.ok(id, "", 0));
            if (!conflicts.isEmpty()) {
                if (policy == ConflictPolicy.SAVE_AND_CLEAR_OLD || policy == ConflictPolicy.CLEAR_OLD_NO_SAVE) {
                    for (var conflict : conflicts) MapEditorSafety.requirePlacedTerrain(level, conflict.mapId);
                    for (var conflict : conflicts) {
                        prep = prep.thenComposeAsync(previous -> previous.success()
                                ? MapEditSessionManager.clearTerrain(level, conflict.mapId, policy == ConflictPolicy.SAVE_AND_CLEAR_OLD)
                                : completedFuture(previous), level.getServer());
                    }
                } else if (policy != ConflictPolicy.FORCE) {
                    BlockPos safe = MapPlacementRegistry.suggestSafeOrigin(dim, id, origin,
                            (int) Math.ceil(bounds.getXsize()), (int) Math.ceil(bounds.getYsize()), (int) Math.ceil(bounds.getZsize()), 32);
                    var ids = conflicts.stream().map(c -> c.mapId).toList();
                    String message = "投放区域与 " + String.join(", ", ids) + " 重叠，请确认处理方式";
                    if (player != null) ServerPlayNetworking.send(player, new MapEditorNetwork.MapOverlapConflictS2CPayload(
                            id, origin, safe, edit, ids, message));
                    return completedFuture(OperationResult.fail(id, message));
                }
            }
            return prep.thenComposeAsync(previous -> {
                if (!previous.success()) return completedFuture(previous);
                if (edit) return MapEditorSafety.deployAndEdit(level, player, id, pkg, finalOrigin,
                        session -> MapEditSessionManager.activateSession(level, session, "已进入地图编辑区 " + id));
                return MapPackageLoader.placePackageAsync(level, id, pkg, finalOrigin, true).thenApply(result ->
                        new OperationResult(result.success(), id, result.message(), 0));
            }, level.getServer());
        }, level.getServer());
    }
    static void broadcast(ServerLevel level, ServerPlayer player, boolean busy, String message) {
        MapEditorSafety.broadcast(level, player, busy, message);
    }
}
