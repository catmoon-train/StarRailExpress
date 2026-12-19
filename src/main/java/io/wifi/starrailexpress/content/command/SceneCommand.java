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

package io.wifi.starrailexpress.content.command;
import io.wifi.utils.SreI18n;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;

import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.game.MapManager;
import io.wifi.starrailexpress.scenery.SceneGeometry;
import io.wifi.starrailexpress.scenery.network.SceneAssetNetwork;
import io.wifi.starrailexpress.scenery.server.SceneAssetServer;
import io.wifi.starrailexpress.scenery.server.SceneLibrary;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class SceneCommand {
    private SceneCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("sre:scene")
                .then(Commands.literal("editor")
                        .requires(source -> source.hasPermission(2))
                        .executes(context -> openEditor(context.getSource())))
                .then(Commands.literal("wizard")
                        .requires(source -> source.hasPermission(2))
                        .executes(context -> openEditor(context.getSource())))
                .then(Commands.literal("manager")
                        .requires(source -> source.hasPermission(2))
                        .executes(context -> openManager(context.getSource())))
                .then(Commands.literal("help")
                        .requires(source -> source.hasPermission(2))
                        .executes(context -> help(context.getSource())))
                .then(Commands.literal("select")
                        .requires(source -> source.hasPermission(3))
                        .then(Commands.literal("source")
                                .then(selectionCorner("min"))
                                .then(selectionCorner("max"))
                                .then(Commands.literal("from-play-area")
                                        .executes(context -> copyPlayArea(context.getSource())))))
                .then(Commands.literal("axis")
                        .requires(source -> source.hasPermission(3))
                        .then(axis("x", AreasWorldComponent.ScrollAxis.X))
                        .then(axis("y", AreasWorldComponent.ScrollAxis.Y))
                        .then(axis("z", AreasWorldComponent.ScrollAxis.Z))
                        .then(axis("none", AreasWorldComponent.ScrollAxis.NONE))
                        .then(Commands.literal("auto")
                                .executes(context -> autoAxis(context.getSource()))))
                .then(Commands.literal("offset")
                        .requires(source -> source.hasPermission(3))
                        .then(Commands.literal("reset")
                                .executes(context -> setOffset(context.getSource(), Vec3.ZERO)))
                        .then(Commands.argument("x", DoubleArgumentType.doubleArg())
                                .then(Commands.argument("y", DoubleArgumentType.doubleArg())
                                        .then(Commands.argument("z", DoubleArgumentType.doubleArg())
                                                .executes(context -> setOffset(context.getSource(), new Vec3(
                                                        DoubleArgumentType.getDouble(context, "x"),
                                                        DoubleArgumentType.getDouble(context, "y"),
                                                        DoubleArgumentType.getDouble(context, "z"))))))))
                .then(Commands.literal("remote")
                        .requires(source -> source.hasPermission(3))
                        .then(Commands.literal("off")
                                .executes(context -> setRemote(context.getSource(), "")))
                        .then(Commands.argument("url", StringArgumentType.greedyString())
                                .executes(context -> setRemote(context.getSource(),
                                        StringArgumentType.getString(context, "url")))))
                .then(Commands.literal("trust")
                        .requires(source -> source.hasPermission(3))
                        .then(Commands.literal("on")
                                .executes(context -> setTrusted(context.getSource(), true)))
                        .then(Commands.literal("off")
                                .executes(context -> setTrusted(context.getSource(), false))))
                .then(Commands.literal("library")
                        .requires(source -> source.hasPermission(3))
                        .then(Commands.literal("save")
                                .then(Commands.argument("id", StringArgumentType.string())
                                        .executes(context -> saveScene(
                                                context.getSource(),
                                                StringArgumentType.getString(context, "id"), false))
                                        .then(Commands.literal("force")
                                                .executes(context -> saveScene(
                                                        context.getSource(),
                                                        StringArgumentType.getString(context, "id"), true)))))
                        .then(Commands.literal("assign")
                                .then(Commands.argument("id", StringArgumentType.string())
                                        .executes(context -> assignScene(
                                                context.getSource(),
                                                StringArgumentType.getString(context, "id")))))
                        .then(Commands.literal("delete")
                                .then(Commands.argument("id", StringArgumentType.string())
                                        .executes(context -> deleteScene(
                                                context.getSource(),
                                                StringArgumentType.getString(context, "id")))))
                        .then(Commands.literal("detach")
                                .executes(context -> detachScene(context.getSource())))
                        .then(Commands.literal("list")
                                .executes(context -> listScenes(context.getSource()))))
                .then(Commands.literal("preview")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.literal("refresh")
                                .executes(context -> refreshPreview(context.getSource()))))
                .then(Commands.literal("status")
                        .requires(source -> source.hasPermission(2))
                        .executes(context -> status(context.getSource()))
                        .then(Commands.argument("map", StringArgumentType.word())
                                .executes(context -> status(context.getSource()))))
                .then(Commands.literal("validate")
                        .requires(source -> source.hasPermission(2))
                        .executes(context -> validate(context.getSource()))
                        .then(Commands.argument("map", StringArgumentType.word())
                                .executes(context -> validate(context.getSource()))))
                .then(Commands.literal("publish")
                        .requires(source -> source.hasPermission(3))
                        .executes(context -> publish(context.getSource(), currentMap(context.getSource()), false))
                        .then(Commands.literal("force")
                                .executes(context -> publish(context.getSource(), currentMap(context.getSource()), true)))
                        .then(Commands.argument("map", StringArgumentType.word())
                                .executes(context -> publish(context.getSource(),
                                        StringArgumentType.getString(context, "map"), false))
                                .then(Commands.literal("force")
                                        .executes(context -> publish(context.getSource(),
                                                StringArgumentType.getString(context, "map"), true)))))
                .then(Commands.literal("publish-save")
                        .requires(source -> source.hasPermission(3))
                        .then(Commands.argument("id", StringArgumentType.string())
                                .executes(context -> publishAndSave(
                                        context.getSource(),
                                        StringArgumentType.getString(context, "id"), false))
                                .then(Commands.literal("force")
                                        .executes(context -> publishAndSave(
                                                context.getSource(),
                                                StringArgumentType.getString(context, "id"), true)))))
                .then(Commands.literal("invalidate")
                        .requires(source -> source.hasPermission(3))
                        .executes(context -> invalidate(context.getSource()))
                        .then(Commands.argument("map", StringArgumentType.word())
                                .executes(context -> invalidate(context.getSource())))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> selectionCorner(String corner) {
        return Commands.literal(corner)
                .executes(context -> select(context.getSource(), corner,
                        BlockPos.containing(context.getSource().getPosition())))
                .then(Commands.argument("pos", BlockPosArgument.blockPos())
                        .executes(context -> select(context.getSource(), corner,
                                BlockPosArgument.getBlockPos(context, "pos"))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> axis(
            String name, AreasWorldComponent.ScrollAxis axis) {
        return Commands.literal(name).executes(context -> {
            ServerLevel level = context.getSource().getLevel();
            AreasWorldComponent areas = AreasWorldComponent.KEY.get(level);
            areas.setSceneScroll(axis);
            areas.sync();
            persistSceneConfig(level, areas);
            SceneAssetNetwork.sendManifestToAll(level);
            context.getSource().sendSuccess(() -> Component.translatable("sre.auto.bb21076ac87d").append(String.valueOf(axis)), true);
            return 1;
        });
    }

    private static int openEditor(CommandSourceStack source) {
        try {


            SceneAssetNetwork.openEditor(source.getPlayerOrException());
        } catch (Exception e) {
            e.printStackTrace();
        }
        return 1;
    }

    private static int openManager(CommandSourceStack source) {
        try {
            SceneAssetNetwork.openSceneManager(source.getPlayerOrException());
            return 1;
        } catch (Exception e) {
            source.sendFailure(Component.translatable("sre.auto.e4ab67d45ecd").append(String.valueOf(e.getMessage())));
            return 0;
        }
    }

    private static int saveScene(CommandSourceStack source, String id, boolean overwrite) {
        ServerLevel level = source.getLevel();
        SceneLibrary.Result result = SceneLibrary.saveCurrent(level, id, overwrite);
        if (!result.success()) {
            source.sendFailure(Component.literal(result.message()));
            return 0;
        }
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(level);
        try {
            if (areas.mapName != null && !areas.mapName.isBlank()) {
                MapManager.updateMapSceneReference(level, areas.mapName, result.id());
            }
        } catch (Exception e) {
            source.sendFailure(Component.literal(String.valueOf(result.message())).append(Component.translatable("sre.auto.993185e6fc66")));
            return 0;
        }
        SceneAssetServer.activate(level);
        SceneAssetNetwork.sendManifestToAll(level);
        source.sendSuccess(() -> Component.literal(String.valueOf(result.message())).append(Component.translatable("sre.auto.9278a3184e25")), true);
        return 1;
    }

    private static int assignScene(CommandSourceStack source, String id) {
        ServerLevel level = source.getLevel();
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(level);
        if (areas.mapName == null || areas.mapName.isBlank()) {
            source.sendFailure(Component.translatable("sre.auto.a3e27d80d31a"));
            return 0;
        }
        SceneLibrary.Result result = SceneLibrary.loadInto(level, id);
        if (!result.success()) {
            source.sendFailure(Component.literal(result.message()));
            return 0;
        }
        try {
            MapManager.updateMapSceneReference(level, areas.mapName, result.id());
        } catch (Exception e) {
            source.sendFailure(Component.translatable("sre.auto.21cfab4228ff").append(String.valueOf(e.getMessage())));
            return 0;
        }
        areas.sync();
        SceneAssetServer.activate(level);
        SceneAssetNetwork.sendManifestToAll(level);
        source.sendSuccess(() -> Component.translatable("sre.auto.bf60e2678971").append(String.valueOf(areas.mapName)).append(Component.translatable("sre.auto.4ad0ff2fca5c")).append(String.valueOf(result.id())), true);
        return 1;
    }

    private static int deleteScene(CommandSourceStack source, String id) {
        SceneLibrary.Result result = SceneLibrary.delete(source.getLevel(), id);
        if (!result.success()) {
            source.sendFailure(Component.literal(result.message()));
            return 0;
        }
        source.sendSuccess(() -> Component.literal(result.message()), true);
        return 1;
    }

    private static int detachScene(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(level);
        try {
            if (areas.mapName != null && !areas.mapName.isBlank()) {
                MapManager.updateMapSceneReference(level, areas.mapName, "");
            }
            SceneLibrary.clearScene(areas);
            areas.sync();
            SceneAssetServer.activate(level);
            SceneAssetNetwork.sendManifestToAll(level);
            source.sendSuccess(() -> Component.translatable("sre.auto.f626770fc00a"), true);
            return 1;
        } catch (Exception e) {
            source.sendFailure(Component.translatable("sre.auto.60b73a6b6604").append(String.valueOf(e.getMessage())));
            return 0;
        }
    }

    private static int listScenes(CommandSourceStack source) {
        java.util.List<String> scenes = SceneLibrary.list(source.getLevel());
        source.sendSuccess(() -> Component.translatable("sre.auto.9410ed8c6cb4").append(String.valueOf(scenes.size())).append("):"), false);
        scenes.forEach(id -> source.sendSuccess(() -> Component.literal(" - " + id), false));
        return Math.max(1, scenes.size());
    }

    private static int refreshPreview(CommandSourceStack source) {
        try {


            SceneAssetNetwork.openEditor(source.getPlayerOrException());
            source.sendSuccess(() -> Component.translatable("sre.auto.7fb9d01949be"), false);
        } catch (Exception e) {
            e.printStackTrace();
        }
        return 1;
    }

    private static int select(CommandSourceStack source, String corner, BlockPos pos) {
        ServerLevel level = source.getLevel();
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(level);
        AABB old = areas.getSceneArea();
        AABB next;
        if ("min".equals(corner)) {
            next = normalized(pos.getX(), pos.getY(), pos.getZ(), old.maxX, old.maxY, old.maxZ);
        } else {
            next = normalized(old.minX, old.minY, old.minZ,
                    pos.getX() + 1.0D, pos.getY() + 1.0D, pos.getZ() + 1.0D);
        }
        areas.setSceneArea(next);
        areas.setSceneAreaConfigured(true);
        if (areas.getSceneScroll() == AreasWorldComponent.ScrollAxis.NONE) {
            areas.setSceneScroll(AreasWorldComponent.ScrollAxis.X);
        }
        areas.sync();
        SceneAssetServer.invalidate(level, SreI18n.tr("sre.auto.01e3a5937d33"));
        SceneAssetNetwork.sendManifestToAll(level);
        source.sendSuccess(() -> Component.translatable("sre.auto.e553cc267578").append(String.valueOf(corner)).append(Component.translatable("sre.auto.9b14ab8ce3a0")).append(String.valueOf(pos.toShortString())), true);
        return 1;
    }

    private static int copyPlayArea(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(level);
        areas.setSceneArea(areas.getPlayArea());
        areas.setSceneAreaConfigured(true);
        areas.setSceneScroll(AreasWorldComponent.ScrollAxis.NONE);
        areas.sync();
        SceneAssetServer.invalidate(level, SreI18n.tr("sre.auto.337f2d26f8fe"));
        SceneAssetNetwork.sendManifestToAll(level);
        source.sendSuccess(() -> Component.translatable("sre.auto.4740096dc986"), true);
        return 1;
    }

    private static int autoAxis(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(level);
        AreasWorldComponent.ScrollAxis axis = suggestedAxis(areas.getSceneArea());
        areas.setSceneScroll(axis);
        areas.sync();
        persistSceneConfig(level, areas);
        SceneAssetNetwork.sendManifestToAll(level);
        source.sendSuccess(() -> Component.translatable("sre.auto.6143e41d7a7e").append(String.valueOf(axis)), true);
        return 1;
    }

    private static AreasWorldComponent.ScrollAxis suggestedAxis(AABB area) {
        double x = area.getXsize();
        double y = area.getYsize();
        double z = area.getZsize();
        if (y > x && y > z) {
            return AreasWorldComponent.ScrollAxis.Y;
        }
        return z > x ? AreasWorldComponent.ScrollAxis.Z : AreasWorldComponent.ScrollAxis.X;
    }

    private static int setOffset(CommandSourceStack source, Vec3 offset) {
        ServerLevel level = source.getLevel();
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(level);
        areas.setSceneDisplayOffset(offset);
        areas.sync();
        if (!persistSceneConfig(level, areas)) {
            source.sendFailure(Component.translatable("sre.auto.5b5685d8a6f5"));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("sre.auto.53c0823a3a80",
                offset.x, offset.y, offset.z), true);
        return 1;
    }

    private static int setRemote(CommandSourceStack source, String value) {
        String url = value == null ? "" : value.trim();
        if (!url.isBlank() && !isRemoteTemplate(url)) {
            source.sendFailure(Component.translatable("sre.auto.871eb37eb165"));
            return 0;
        }
        ServerLevel level = source.getLevel();
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(level);
        areas.setSceneAssetRemoteUrl(url);
        areas.sync();
        if (!persistSceneConfig(level, areas)) {
            source.sendFailure(Component.translatable("sre.auto.5259a5c86838"));
            return 0;
        }
        SceneAssetNetwork.sendManifestToAll(level);
        source.sendSuccess(() -> url.isBlank()
                ? Component.translatable("sre.auto.f1cb8dc6bbf5")
                : Component.translatable("sre.auto.76746159da15").append(url), true);
        return 1;
    }

    private static int setTrusted(CommandSourceStack source, boolean trusted) {
        ServerLevel level = source.getLevel();
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(level);
        areas.setSceneAssetTrusted(trusted);
        areas.sync();
        if (!persistSceneConfig(level, areas)) {
            source.sendFailure(Component.translatable("sre.auto.73675b616f5e"));
            return 0;
        }
        SceneAssetNetwork.sendManifestToAll(level);
        source.sendSuccess(() -> trusted
                ? Component.translatable("sre.auto.ca0f69940ebc")
                : Component.translatable("sre.auto.6156817dd4d0"), true);
        return 1;
    }

    private static boolean isRemoteTemplate(String value) {
        if (value.length() > 4096 || value.chars().anyMatch(Character::isWhitespace)) {
            return false;
        }
        try {
            String sample = value.replace("{sha256}", "0".repeat(64)).replace("{map}", "map");
            java.net.URI uri = java.net.URI.create(sample);
            return uri.getHost() != null
                    && ("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()));
        } catch (IllegalArgumentException ignored) {
            return false;
        }
    }

    private static boolean persistSceneConfig(ServerLevel level, AreasWorldComponent areas) {
        if (areas.mapName == null || areas.mapName.isBlank()) {
            return false;
        }
        try {
            MapManager.updateSceneAssetMetadata(
                    level, areas.mapName, areas.getSceneAssetHash(), areas.getSceneScroll());
            return true;
        } catch (Exception e) {
            io.wifi.starrailexpress.SRE.LOGGER.error("Failed to persist scene map settings", e);
            return false;
        }
    }

    private static int help(CommandSourceStack source) {
        source.sendSuccess(() -> Component.translatable("sre.auto.84721e23e2d4"), false);
        source.sendSuccess(() -> Component.translatable("sre.auto.f63de7493159"), false);
        source.sendSuccess(() -> Component.translatable("sre.auto.a3dbb7401d9c"), false);
        source.sendSuccess(() -> Component.translatable("sre.auto.43d2d1e1009e"), false);
        source.sendSuccess(() -> Component.translatable("sre.auto.643f09225a15"), false);
        source.sendSuccess(() -> Component.translatable("sre.auto.56ac3a8d0e97"), false);
        return 1;
    }

    private static AABB normalized(double x1, double y1, double z1, double x2, double y2, double z2) {
        return new AABB(Math.min(x1, x2), Math.min(y1, y2), Math.min(z1, z2),
                Math.max(x1, x2), Math.max(y1, y2), Math.max(z1, z2));
    }

    private static int status(CommandSourceStack source) {
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(source.getLevel());
        SceneAssetServer.Status status = SceneAssetServer.status(source.getLevel());
        SceneGeometry.SectionBounds bounds = SceneGeometry.sectionBounds(areas.getSceneArea());
        source.sendSuccess(() -> Component.translatable("sre.auto.753b189372ac",
                areas.getSceneId().isBlank() ? "-" : areas.getSceneId(),
                areas.isSceneAreaConfigured(), areas.getSceneScroll(),
                areas.getSceneDisplayOffset().x, areas.getSceneDisplayOffset().y,
                areas.getSceneDisplayOffset().z,
                status.sourceArea().minX, status.sourceArea().minY, status.sourceArea().minZ,
                status.sourceArea().maxX, status.sourceArea().maxY, status.sourceArea().maxZ,
                bounds.sectionCount(), bounds.chunkCount(), status.size() / 1048576.0D,
                shortHash(status.hash()),
                areas.getSceneAssetRemoteUrl().isBlank() ? "off" : "on",
                areas.isSceneAssetTrusted(),
                status.publishing() ? "publishing" : status.dirty() ? "stale: " + status.dirtyReason() : "ready"),
                false);
        return 1;
    }

    private static int validate(CommandSourceStack source) {
        source.sendSuccess(() -> Component.translatable("sre.auto.772c1f9350bf"), false);
        SceneAssetServer.validate(source.getLevel()).thenAccept(result -> source.getServer().execute(() -> {
            if (result.success()) {
                source.sendSuccess(() -> Component.literal(result.message() + " " + shortHash(result.currentHash())),
                        false);
            } else {
                source.sendFailure(Component.literal(result.message()));
            }
        }));
        return 1;
    }

    private static int publish(CommandSourceStack source, String mapName, boolean force) {
        if (mapName == null || mapName.isBlank()) {
            source.sendFailure(Component.translatable("sre.auto.13b82f4b527a"));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("sre.scene.publish.start"), false);
        SceneAssetServer.publish(source.getLevel(), mapName, force).whenComplete((result, error) ->
                source.getServer().execute(() -> {
                    if (error != null) {
                        source.sendFailure(Component.translatable(
                                "sre.scene.publish.failed", rootMessage(error)));
                        return;
                    }
                    if (result.success()) {
                        source.sendSuccess(() -> Component.translatable(
                                "sre.scene.publish.complete", shortHash(result.hash()),
                                String.format(java.util.Locale.ROOT, "%.1f", result.size() / 1048576.0D)), true);
                    } else if (SreI18n.tr("sre.auto.7332f40fefef").equals(result.message())) {
                        source.sendFailure(Component.translatable("sre.scene.publish.busy"));
                    } else {
                        source.sendFailure(Component.literal(result.message()));
                    }
                }));
        return 1;
    }

    private static int publishAndSave(CommandSourceStack source, String sceneId, boolean force) {
        ServerLevel level = source.getLevel();
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(level);
        String mapName = currentMap(source);
        if (mapName == null || mapName.isBlank()) {
            source.sendFailure(Component.translatable("sre.auto.a3e27d80d31a"));
            return 0;
        }

        SceneLibrary.Result saved = SceneLibrary.saveCurrent(level, sceneId, true);
        if (!saved.success()) {
            source.sendFailure(Component.literal(saved.message()));
            return 0;
        }
        try {
            MapManager.updateMapSceneReference(level, mapName, saved.id());
        } catch (Exception e) {
            source.sendFailure(Component.translatable("sre.auto.785bdba1bdeb").append(String.valueOf(e.getMessage())));
            return 0;
        }

        areas.sync();
        source.sendSuccess(() -> Component.translatable(
                "sre.scene.publish.saved", saved.id(), mapName), false);
        return publish(source, mapName, force);
    }

    private static int invalidate(CommandSourceStack source) {
        SceneAssetServer.invalidate(source.getLevel(), SreI18n.tr("sre.auto.4ecabc0e6995"));
        SceneAssetNetwork.sendManifestToAll(source.getLevel());
        source.sendSuccess(() -> Component.translatable("sre.auto.3f220c3c8cd6"), true);
        return 1;
    }

    private static String currentMap(CommandSourceStack source) {
        return AreasWorldComponent.KEY.get(source.getLevel()).mapName;
    }

    private static String shortHash(String hash) {
        return hash == null || hash.isBlank() ? "-" : hash.substring(0, Math.min(12, hash.length()));
    }

    private static String rootMessage(Throwable error) {
        Throwable current = error;
        while (current.getCause() != null) {
            current = current.getCause();
        }
        return current.getMessage() == null ? current.getClass().getSimpleName() : current.getMessage();
    }
}
