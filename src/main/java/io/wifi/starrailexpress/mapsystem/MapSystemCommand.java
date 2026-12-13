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

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.command.argument.MapLoadArgumentType;
import io.wifi.starrailexpress.jiangnan.gen.JiangnanTownPackageService;
import io.wifi.starrailexpress.mapsystem.editor.MapEditSessionManager;
import io.wifi.starrailexpress.mapsystem.editor.MapEditorNetwork;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

/**
 * 统一压缩地图包与 3D 编辑模式指令：{@code /sre:map ...}
 */
public final class MapSystemCommand {

    private MapSystemCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("sre:map")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("gui").executes(ctx -> {
                    ServerPlayer player = ctx.getSource().getPlayer();
                    if (player == null) {
                        ctx.getSource().sendFailure(Component.literal("该命令需要由玩家执行"));
                        return 0;
                    }
                    net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(
                            player, new MapEditorNetwork.OpenWorkbenchS2CPayload());
                    return 1;
                }))
                .then(Commands.literal("tool").executes(ctx -> {
                    ServerPlayer player = ctx.getSource().getPlayer();
                    if (player == null) {
                        ctx.getSource().sendFailure(Component.literal("该命令需要由玩家执行"));
                        return 0;
                    }
                    MapEditSessionManager.handleAction(player,
                            MapEditorNetwork.MapEditorActionC2SPayload.simple(MapEditorNetwork.ActionType.GIVE_EDITOR_WAND));
                    return 1;
                }))
                .then(Commands.literal("placed")
                        .then(Commands.literal("list").executes(ctx -> executePlacedList(ctx.getSource())))
                        .then(Commands.literal("save")
                                .then(Commands.argument("mapName", MapLoadArgumentType.string())
                                        .suggests(MapLoadArgumentType.SUGGESTIONS)
                                        .executes(ctx -> {
                                            MapEditSessionManager.savePlacedMapAsync(ctx.getSource().getLevel(),
                                                    ctx.getSource().getPlayer(), StringArgumentType.getString(ctx, "mapName"));
                                            return 1;
                                        })))
                        .then(Commands.literal("clear")
                                .then(Commands.argument("mapName", MapLoadArgumentType.string())
                                        .suggests(MapLoadArgumentType.SUGGESTIONS)
                                        .executes(ctx -> {
                                            MapEditSessionManager.clearPlacedMapAsync(ctx.getSource().getLevel(),
                                                    ctx.getSource().getPlayer(), StringArgumentType.getString(ctx, "mapName"), false);
                                            return 1;
                                        })
                                        .then(Commands.literal("save_first")
                                                .executes(ctx -> {
                                                    MapEditSessionManager.clearPlacedMapAsync(ctx.getSource().getLevel(),
                                                            ctx.getSource().getPlayer(), StringArgumentType.getString(ctx, "mapName"), true);
                                                    return 1;
                                                })))))
                .then(Commands.literal("cleanup_legacy")
                        .requires(s -> s.hasPermission(3))
                        .then(Commands.argument("mapName", MapLoadArgumentType.string())
                                .suggests(MapLoadArgumentType.SUGGESTIONS)
                                .executes(ctx -> executeCleanupLegacy(ctx.getSource(), StringArgumentType.getString(ctx, "mapName")))))
                .then(Commands.literal("list").executes(ctx -> executeList(ctx.getSource())))
                .then(Commands.literal("generate")
                        .requires(s -> s.hasPermission(3))
                        .then(Commands.literal(JiangnanTownPackageService.MAP_ID)
                                .executes(ctx -> JiangnanTownPackageService.executeGenerateCommand(
                                        ctx.getSource(), JiangnanTownPackageService.DEFAULT_SEED, null))
                                .then(Commands.argument("seed", LongArgumentType.longArg())
                                        .executes(ctx -> JiangnanTownPackageService.executeGenerateCommand(
                                                ctx.getSource(), LongArgumentType.getLong(ctx, "seed"), null))
                                        .then(Commands.argument("origin", BlockPosArgument.blockPos())
                                                .executes(ctx -> JiangnanTownPackageService.executeGenerateCommand(
                                                        ctx.getSource(),
                                                        LongArgumentType.getLong(ctx, "seed"),
                                                        BlockPosArgument.getBlockPos(ctx, "origin")))))))
                .then(Commands.literal("pack")
                        .requires(s -> s.hasPermission(3))
                        .then(Commands.argument("mapName", MapLoadArgumentType.string())
                                .suggests(MapLoadArgumentType.SUGGESTIONS)
                                .executes(ctx -> executePack(ctx.getSource(), StringArgumentType.getString(ctx, "mapName"), false, false))
                                .then(Commands.literal("force")
                                        .executes(ctx -> executePack(ctx.getSource(), StringArgumentType.getString(ctx, "mapName"), true, false))
                                        .then(Commands.literal("global")
                                                .executes(ctx -> executePack(ctx.getSource(), StringArgumentType.getString(ctx, "mapName"), true, true))))))
                .then(Commands.literal("load")
                        .then(Commands.argument("mapName", MapLoadArgumentType.string())
                                .suggests(MapLoadArgumentType.SUGGESTIONS)
                                .executes(ctx -> executeLoad(ctx.getSource(), StringArgumentType.getString(ctx, "mapName"), null, true))
                                .then(Commands.literal("config_only")
                                        .executes(ctx -> executeLoad(ctx.getSource(), StringArgumentType.getString(ctx, "mapName"), null, false)))
                                .then(Commands.argument("origin", BlockPosArgument.blockPos())
                                        .executes(ctx -> executeLoad(ctx.getSource(), StringArgumentType.getString(ctx, "mapName"),
                                                BlockPosArgument.getBlockPos(ctx, "origin"), true))
                                        .then(Commands.literal("config_only")
                                                .executes(ctx -> executeLoad(ctx.getSource(), StringArgumentType.getString(ctx, "mapName"),
                                                        BlockPosArgument.getBlockPos(ctx, "origin"), false))))))
                .then(Commands.literal("export")
                        .requires(s -> s.hasPermission(3))
                        .then(Commands.argument("mapName", MapLoadArgumentType.string())
                                .suggests(MapLoadArgumentType.SUGGESTIONS)
                                .executes(ctx -> executeExport(ctx.getSource(), StringArgumentType.getString(ctx, "mapName"), true))
                                .then(Commands.literal("global")
                                        .executes(ctx -> executeExport(ctx.getSource(), StringArgumentType.getString(ctx, "mapName"), true)))
                                .then(Commands.literal("exports")
                                        .executes(ctx -> executeExport(ctx.getSource(), StringArgumentType.getString(ctx, "mapName"), false)))))
                .then(Commands.literal("import")
                        .requires(s -> s.hasPermission(3))
                        .then(Commands.argument("filename", StringArgumentType.string())
                                .then(Commands.literal("as")
                                        .then(Commands.argument("mapName", MapLoadArgumentType.string())
                                                .suggests(MapLoadArgumentType.SUGGESTIONS)
                                                .executes(ctx -> executeImport(ctx.getSource(),
                                                        StringArgumentType.getString(ctx, "filename"),
                                                        StringArgumentType.getString(ctx, "mapName"), null, false))
                                                .then(Commands.literal("force")
                                                        .executes(ctx -> executeImport(ctx.getSource(),
                                                                StringArgumentType.getString(ctx, "filename"),
                                                                StringArgumentType.getString(ctx, "mapName"), null, true)))
                                                .then(Commands.argument("origin", BlockPosArgument.blockPos())
                                                        .executes(ctx -> executeImport(ctx.getSource(),
                                                                StringArgumentType.getString(ctx, "filename"),
                                                                StringArgumentType.getString(ctx, "mapName"),
                                                                BlockPosArgument.getBlockPos(ctx, "origin"), false))
                                                        .then(Commands.literal("force")
                                                                .executes(ctx -> executeImport(ctx.getSource(),
                                                                        StringArgumentType.getString(ctx, "filename"),
                                                                        StringArgumentType.getString(ctx, "mapName"),
                                                                        BlockPosArgument.getBlockPos(ctx, "origin"), true))))))))
                .then(Commands.literal("migrate")
                        .requires(s -> s.hasPermission(3))
                        .then(Commands.argument("mapName", MapLoadArgumentType.string())
                                .suggests(MapLoadArgumentType.SUGGESTIONS)
                                .executes(ctx -> executeMigrate(ctx.getSource(), StringArgumentType.getString(ctx, "mapName")))))
                .then(Commands.literal("migrate_all")
                        .requires(s -> s.hasPermission(3))
                        .executes(ctx -> executeMigrateAll(ctx.getSource())))
                .then(Commands.literal("edit")
                        .then(Commands.literal("start")
                                .then(Commands.argument("mapName", MapLoadArgumentType.string())
                                        .suggests(MapLoadArgumentType.SUGGESTIONS)
                                        .executes(ctx -> executeEditStart(ctx.getSource(),
                                                StringArgumentType.getString(ctx, "mapName"), null, MapEditSessionManager.ConflictPolicy.PROMPT))
                                        .then(Commands.literal("save_clear_old")
                                                .executes(ctx -> executeEditStart(ctx.getSource(),
                                                        StringArgumentType.getString(ctx, "mapName"), null, MapEditSessionManager.ConflictPolicy.SAVE_AND_CLEAR_OLD)))
                                        .then(Commands.literal("clear_old")
                                                .executes(ctx -> executeEditStart(ctx.getSource(),
                                                        StringArgumentType.getString(ctx, "mapName"), null, MapEditSessionManager.ConflictPolicy.CLEAR_OLD_NO_SAVE)))
                                        .then(Commands.literal("safe_pos")
                                                .executes(ctx -> executeEditStart(ctx.getSource(),
                                                        StringArgumentType.getString(ctx, "mapName"), null, MapEditSessionManager.ConflictPolicy.USE_SAFE_ORIGIN)))
                                        .then(Commands.literal("force")
                                                .executes(ctx -> executeEditStart(ctx.getSource(),
                                                        StringArgumentType.getString(ctx, "mapName"), null, MapEditSessionManager.ConflictPolicy.FORCE)))
                                        .then(Commands.argument("origin", BlockPosArgument.blockPos())
                                                .executes(ctx -> executeEditStart(ctx.getSource(),
                                                        StringArgumentType.getString(ctx, "mapName"),
                                                        BlockPosArgument.getBlockPos(ctx, "origin"), MapEditSessionManager.ConflictPolicy.PROMPT)))))
                        .then(Commands.literal("stop")
                                .executes(ctx -> {
                                    MapEditSessionManager.stopEdit(ctx.getSource().getLevel(), ctx.getSource().getPlayer(), true);
                                    return 1;
                                })
                                .then(Commands.literal("discard")
                                        .executes(ctx -> {
                                            MapEditSessionManager.stopEdit(ctx.getSource().getLevel(), ctx.getSource().getPlayer(), false);
                                            return 1;
                                        })))
                        .then(Commands.literal("save")
                                .executes(ctx -> {
                                    MapEditSessionManager.saveAndPack(ctx.getSource().getLevel(), ctx.getSource().getPlayer(), "", false);
                                    return 1;
                                })
                                .then(Commands.argument("mapName", MapLoadArgumentType.string())
                                        .suggests(MapLoadArgumentType.SUGGESTIONS)
                                        .executes(ctx -> {
                                            MapEditSessionManager.saveAndPack(ctx.getSource().getLevel(), ctx.getSource().getPlayer(),
                                                    StringArgumentType.getString(ctx, "mapName"), false);
                                            return 1;
                                        })
                                        .then(Commands.literal("global")
                                                .executes(ctx -> {
                                                    MapEditSessionManager.saveAndPack(ctx.getSource().getLevel(), ctx.getSource().getPlayer(),
                                                            StringArgumentType.getString(ctx, "mapName"), true);
                                                    return 1;
                                                }))))
                        .then(Commands.literal("discard")
                                .executes(ctx -> {
                                    MapEditSessionManager.discardDraft(ctx.getSource().getLevel(), ctx.getSource().getPlayer(), false);
                                    return 1;
                                })
                                .then(Commands.literal("revert_blocks")
                                        .executes(ctx -> {
                                            MapEditSessionManager.discardDraft(ctx.getSource().getLevel(), ctx.getSource().getPlayer(), true);
                                            return 1;
                                        })))
                        .then(Commands.literal("undo").executes(ctx -> dispatchSimpleEdit(ctx.getSource(), MapEditorNetwork.ActionType.UNDO)))
                        .then(Commands.literal("redo").executes(ctx -> dispatchSimpleEdit(ctx.getSource(), MapEditorNetwork.ActionType.REDO)))
                        .then(Commands.literal("rescan").executes(ctx -> dispatchSimpleEdit(ctx.getSource(), MapEditorNetwork.ActionType.RESCAN_TASKS)))
                        .then(Commands.literal("block")
                                .then(Commands.literal("fill")
                                        .then(Commands.argument("block", StringArgumentType.string())
                                                .executes(ctx -> dispatchBlockAction(ctx.getSource(), MapEditorNetwork.ActionType.BLOCK_FILL,
                                                        StringArgumentType.getString(ctx, "block"), "", BlockPos.ZERO))))
                                .then(Commands.literal("replace")
                                        .then(Commands.argument("from", StringArgumentType.string())
                                                .then(Commands.argument("to", StringArgumentType.string())
                                                        .executes(ctx -> dispatchBlockAction(ctx.getSource(), MapEditorNetwork.ActionType.BLOCK_REPLACE,
                                                                StringArgumentType.getString(ctx, "from"),
                                                                StringArgumentType.getString(ctx, "to"), BlockPos.ZERO)))))
                                .then(Commands.literal("clear").executes(ctx -> dispatchSimpleEdit(ctx.getSource(), MapEditorNetwork.ActionType.BLOCK_CLEAR)))
                                .then(Commands.literal("copy").executes(ctx -> dispatchSimpleEdit(ctx.getSource(), MapEditorNetwork.ActionType.BLOCK_COPY)))
                                .then(Commands.literal("paste")
                                        .executes(ctx -> dispatchBlockAction(ctx.getSource(), MapEditorNetwork.ActionType.BLOCK_PASTE,
                                                "", "", BlockPos.containing(ctx.getSource().getPosition())))
                                        .then(Commands.argument("pos", BlockPosArgument.blockPos())
                                                .executes(ctx -> dispatchBlockAction(ctx.getSource(), MapEditorNetwork.ActionType.BLOCK_PASTE,
                                                        "", "", BlockPosArgument.getBlockPos(ctx, "pos")))))
                                .then(Commands.literal("revert").executes(ctx -> dispatchSimpleEdit(ctx.getSource(), MapEditorNetwork.ActionType.REVERT_BLOCKS))))));
    }

    private static int executeList(CommandSourceStack source) {
        MapPackageRepository.listAllMapsAsync(source.getServer()).thenAccept(list -> source.getServer().execute(() -> {
            if (list.isEmpty()) {
                source.sendSuccess(() -> Component.literal("暂无任何地图配置或 .sremap 地图包").withStyle(ChatFormatting.YELLOW), false);
                return;
            }
            source.sendSuccess(() -> Component.literal("=== 可用地图列表 (" + list.size() + ") ===").withStyle(ChatFormatting.GOLD), false);
            for (MapPackageRepository.MapSummary s : list) {
                String tag = switch (s.source()) {
                    case WORLD_PACKAGE -> "[世界.sremap]";
                    case GLOBAL_PACKAGE -> "[全局共享.sremap]";
                    case LEGACY_JSON -> "[旧版JSON]";
                };
                String info = String.format(Locale.ROOT, " - %s %s  %.1fKB  尺寸:%dx%dx%d  默认原点:(%d,%d,%d)",
                        tag, s.id(), s.fileSize() / 1024.0,
                        s.sizeX(), s.sizeY(), s.sizeZ(), s.originX(), s.originY(), s.originZ());
                source.sendSuccess(() -> Component.literal(info).withStyle(
                        s.source() == MapPackageRepository.MapSource.LEGACY_JSON ? ChatFormatting.GRAY : ChatFormatting.AQUA), false);
            }
        }));
        return 1;
    }

    private static int executePack(CommandSourceStack source, String mapName, boolean overwrite, boolean global) {
        ServerLevel level = source.getLevel();
        if (SREGameWorldComponent.KEY.get(level).isRunning()) {
            source.sendFailure(Component.translatable("commands.sre.switchmap.error.game_running"));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("正在异步打包地图 " + mapName + " ...").withStyle(ChatFormatting.AQUA), false);
        MapPackageRepository.packCurrentWorldMapAsync(level, mapName, overwrite, global)
                .whenComplete((res, err) -> level.getServer().execute(() -> {
                    if (err != null || !res.success()) {
                        source.sendFailure(Component.literal(err != null ? err.getMessage() : res.message()));
                    } else {
                        source.sendSuccess(() -> Component.literal(res.message()).withStyle(ChatFormatting.GREEN), true);
                    }
                }));
        return 1;
    }

    private static int executeLoad(CommandSourceStack source, String mapName, BlockPos origin, boolean pasteBlocks) {
        ServerLevel level = source.getLevel();
        if (SREGameWorldComponent.KEY.get(level).isRunning()) {
            source.sendFailure(Component.translatable("commands.sre.switchmap.error.game_running"));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("正在异步加载地图 " + mapName + " ...").withStyle(ChatFormatting.AQUA), false);
        MapEditSessionManager.loadMapWithOverlapGuard(level, source.getPlayer(), mapName, origin, pasteBlocks,
                MapEditSessionManager.ConflictPolicy.PROMPT);
        return 1;
    }

    private static int executePlacedList(CommandSourceStack source) {
        String dim = source.getLevel().dimension().location().toString();
        List<MapPlacementRegistry.PlacedMapRecord> placed = MapPlacementRegistry.listAll(dim);
        if (placed.isEmpty()) {
            source.sendSuccess(() -> Component.literal("当前维度没有登记已投放的地图").withStyle(ChatFormatting.YELLOW), false);
            return 1;
        }
        source.sendSuccess(() -> Component.literal("=== 世界中已投放地图 (" + placed.size() + ") ===").withStyle(ChatFormatting.GOLD), false);
        for (MapPlacementRegistry.PlacedMapRecord r : placed) {
            String msg = String.format(Locale.ROOT, " - %s  原点:(%d,%d,%d)  范围:[%.0f,%.0f,%.0f -> %.0f,%.0f,%.0f]%s",
                    r.mapId, r.originX, r.originY, r.originZ,
                    r.minX, r.minY, r.minZ, r.maxX, r.maxY, r.maxZ,
                    r.dirty ? " [未保存]" : "");
            source.sendSuccess(() -> Component.literal(msg).withStyle(r.dirty ? ChatFormatting.YELLOW : ChatFormatting.AQUA), false);
        }
        return placed.size();
    }

    private static int executeCleanupLegacy(CommandSourceStack source, String mapName) {
        MapPackageRepository.cleanupLegacyFilesAsync(source.getServer(), mapName)
                .whenComplete((res, err) -> source.getServer().execute(() -> {
                    if (err != null || !res.success()) {
                        source.sendFailure(Component.literal(err != null ? err.getMessage() : res.message()));
                    } else {
                        source.sendSuccess(() -> Component.literal(res.message()).withStyle(ChatFormatting.GREEN), true);
                    }
                }));
        return 1;
    }

    private static int executeExport(CommandSourceStack source, String mapName, boolean toGlobal) {
        MapPackageRepository.exportPackageAsync(source.getServer(), mapName, toGlobal)
                .whenComplete((res, err) -> source.getServer().execute(() -> {
                    if (err != null || !res.success()) {
                        source.sendFailure(Component.literal(err != null ? err.getMessage() : res.message()));
                    } else {
                        source.sendSuccess(() -> Component.literal(res.message()).withStyle(ChatFormatting.GREEN), true);
                    }
                }));
        return 1;
    }

    private static int executeImport(CommandSourceStack source, String filename, String mapName,
                                     BlockPos customOrigin, boolean overwrite) {
        MapPackageRepository.importPackageAsync(source.getServer(), filename, mapName, customOrigin, overwrite)
                .whenComplete((res, err) -> source.getServer().execute(() -> {
                    if (err != null || !res.success()) {
                        source.sendFailure(Component.literal(err != null ? err.getMessage() : res.message()));
                    } else {
                        source.sendSuccess(() -> Component.literal(res.message()).withStyle(ChatFormatting.GREEN), true);
                    }
                }));
        return 1;
    }

    private static int executeMigrate(CommandSourceStack source, String mapName) {
        ServerLevel level = source.getLevel();
        source.sendSuccess(() -> Component.literal("正在异步迁移旧版地图 " + mapName + " 为 .sremap ...").withStyle(ChatFormatting.AQUA), false);
        MapPackageRepository.migrateLegacyMapAsync(level, mapName, true)
                .whenComplete((res, err) -> level.getServer().execute(() -> {
                    if (err != null || !res.success()) {
                        source.sendFailure(Component.literal(err != null ? err.getMessage() : res.message()));
                    } else {
                        source.sendSuccess(() -> Component.literal("迁移完成: " + res.message()).withStyle(ChatFormatting.GREEN), true);
                    }
                }));
        return 1;
    }

    private static int executeMigrateAll(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        MapPackageRepository.listAllMapsAsync(source.getServer()).thenAccept(summaries -> level.getServer().execute(() -> {
            List<String> legacyIds = new ArrayList<>();
            for (MapPackageRepository.MapSummary s : summaries) {
                if (s.source() == MapPackageRepository.MapSource.LEGACY_JSON) {
                    legacyIds.add(s.id());
                }
            }
            if (legacyIds.isEmpty()) {
                source.sendSuccess(() -> Component.literal("没有待迁移的旧版 JSON 地图").withStyle(ChatFormatting.YELLOW), false);
                return;
            }
            source.sendSuccess(() -> Component.literal("开始批量迁移 " + legacyIds.size() + " 张旧版地图 ...").withStyle(ChatFormatting.AQUA), true);
            CompletableFuture<Void> chain = CompletableFuture.completedFuture(null);
            for (String id : legacyIds) {
                chain = chain.thenCompose(ignored -> MapPackageRepository.migrateLegacyMapAsync(level, id, true)
                        .thenAccept(res -> level.getServer().execute(() -> source.sendSuccess(
                                () -> Component.literal("[" + id + "] " + res.message())
                                        .withStyle(res.success() ? ChatFormatting.GREEN : ChatFormatting.RED), false))));
            }
            chain.thenRun(() -> level.getServer().execute(() ->
                    source.sendSuccess(() -> Component.literal("全部旧版地图批量迁移完成！").withStyle(ChatFormatting.GOLD), true)));
        }));
        return 1;
    }

    private static int executeEditStart(CommandSourceStack source, String mapName, BlockPos origin,
                                        MapEditSessionManager.ConflictPolicy policy) {
        MapEditSessionManager.startEdit(source.getLevel(), source.getPlayer(), mapName, origin, true, policy);
        return 1;
    }

    private static int dispatchSimpleEdit(CommandSourceStack source, MapEditorNetwork.ActionType action) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendFailure(Component.literal("该子命令需要由玩家执行"));
            return 0;
        }
        MapEditSessionManager.handleAction(player, MapEditorNetwork.MapEditorActionC2SPayload.simple(action));
        return 1;
    }

    private static int dispatchBlockAction(CommandSourceStack source, MapEditorNetwork.ActionType action,
                                           String paramA, String paramB, BlockPos pos) {
        ServerPlayer player = source.getPlayer();
        if (player == null) {
            source.sendFailure(Component.literal("该子命令需要由玩家执行"));
            return 0;
        }
        MapEditSessionManager.handleAction(player, new MapEditorNetwork.MapEditorActionC2SPayload(
                action, "", paramA, paramB, pos.getX(), pos.getY(), pos.getZ(), 0, 0, 0, 0f, 0f, 0));
        return 1;
    }
}
