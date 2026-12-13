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

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;

import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.command.argument.MapLoadArgumentType;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.MapManager;
import io.wifi.starrailexpress.game.MapResetManager;
import io.wifi.starrailexpress.game.ServerTaskInfoClasses;
import io.wifi.starrailexpress.game.data.ServerMapConfig;
import io.wifi.starrailexpress.mapsystem.MapPackageLoader;
import io.wifi.starrailexpress.mapsystem.MapPackageManifest;
import io.wifi.starrailexpress.mapsystem.MapPackageRepository;
import io.wifi.starrailexpress.mapsystem.MapTerrain;
import io.wifi.starrailexpress.mapsystem.editor.MapEditorNetwork;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.utils.MapScannerManager;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class SwitchMapCommand {
  public static final List<String> TP_TARGETS = List.of("template", "paste", "play", "spectator", "room");

  public static LiteralArgumentBuilder<CommandSourceStack> node = Commands.literal("tmm:switchmap")
      .requires(source -> source.hasPermission(SREConfig.instance().switchMapRequiredPermission))
      .then(Commands.literal("gui")
          .executes(context -> executeOpenGui(context.getSource())))
      .then(Commands.literal("reset_and_scan_all")
          .requires(source -> source.hasPermission(3))
          .executes(SwitchMapCommand::executeScanWithReset))
      .then(Commands.literal("scan_all")
          .requires(source -> source.hasPermission(3))
          .executes(SwitchMapCommand::executeScanWithoutReset))
      .then(Commands.literal("load")
          .then(Commands.argument("mapName",
              MapLoadArgumentType.string())
              .suggests(MapLoadArgumentType.SUGGESTIONS)
              .executes(context -> executeLoad(
                  context.getSource(),
                  StringArgumentType
                      .getString(context,
                          "mapName")))))
      .then(Commands.literal("tp")
          .then(Commands.argument("mapName",
              MapLoadArgumentType.string())
              .suggests(MapLoadArgumentType.SUGGESTIONS)
              .executes(context -> executeTp(
                  context.getSource(),
                  StringArgumentType
                      .getString(context,
                          "mapName"),
                  "auto"))
              .then(Commands.argument("target", StringArgumentType.word())
                  .suggests((context, builder) -> SharedSuggestionProvider.suggest(TP_TARGETS, builder))
                  .executes(context -> executeTp(
                      context.getSource(),
                      StringArgumentType.getString(context, "mapName"),
                      StringArgumentType.getString(context, "target"))))))
      .then(Commands.literal("list")
          .executes(context -> executeList(context.getSource())))
      .then(Commands.literal("list_vote_map")
          .executes(context -> executeListVoteConfig(context.getSource())))
      .then(Commands.literal("random")
          .executes(context -> executeRandom(
              context.getSource())))
      .executes(context -> {
        // 没有参数时，显示当前地图信息
        return showCurrentMap(context.getSource());
      });

  public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
    dispatcher.register(
        node);
  }

  private static int executeListVoteConfig(CommandSourceStack source) {
    ServerLevel serverWorld = source.getLevel();
    ServerMapConfig serverMapConfig = ServerMapConfig.getInstance(serverWorld);

    if (serverMapConfig == null || serverMapConfig.getMaps().isEmpty()) {
      source.sendSuccess(
          () -> Component.translatable("commands.sre.switchmap.list_vote_map.none")
              .withStyle(style -> style.withColor(0xFFFF00)),
          false);
    } else {
      source.sendSuccess(
          () -> Component.translatable("commands.sre.switchmap.list_vote_map.header")
              .withStyle(style -> style.withColor(0x00FFFF)),
          false);

      for (final var mapEntry : serverMapConfig.getMaps()) {
        source.sendSuccess(
            () -> Component
                .translatable(" - [%s] (%s)", Component.translatable(mapEntry.getDisplayName()),
                    mapEntry.id)
                .withStyle(style -> style.withColor(0xFFFFFF)
                    .withHoverEvent(new HoverEvent(
                        HoverEvent.Action.SHOW_TEXT,
                        Component.literal(
                            "CLICK TO SWITCH")))
                    .withClickEvent(new ClickEvent(
                        ClickEvent.Action.RUN_COMMAND,
                        "/tmm:switchmap load '"
                            + mapEntry.id
                            + "'")))
                .append(tpTag(mapEntry.id)),
            false);
      }
    }
    return 1;
  }

  private static int executeScanWithoutReset(CommandContext<CommandSourceStack> context) {
    try {
      CommandSourceStack source = context.getSource();
      ServerLevel serverWorld = source.getLevel();
      final PlayerList playerList = serverWorld.getServer().getPlayerList();
      // 检查游戏是否正在运行
      SREGameWorldComponent gameComponent = SREGameWorldComponent.KEY.get(serverWorld);
      if (gameComponent.isRunning()) {
        source.sendFailure(Component.translatable("commands.sre.switchmap.error.game_running"));
        return -1;
      }
      ServerLevel serverLevel = context.getSource().getLevel();
      // 子文件夹里的地图也要扫描（id 形如 "文件夹名/地图配置名"）
      List<String> availableMaps = MapManager.getAvailableMaps(serverLevel, true);
      int idx = 0;
      final int total = availableMaps.size();
      final AreasWorldComponent areas = AreasWorldComponent.KEY.get(serverWorld);
      for (final String mapName : availableMaps) {
        if (io.wifi.starrailexpress.game.modes.doors.map.DoorMapConfig.isBuiltInId(mapName)
            && !io.wifi.starrailexpress.game.modes.doors.map.DoorMapConfig.hasCustomOverrideOnDisk(serverWorld.getServer())) {
          continue;
        }
        idx++;
        final int now = idx;
        GameUtils.serverTaskQueue.add(new ServerTaskInfoClasses.SchedulerTask(20, () -> {
          if (MapManager.loadMap(serverWorld, mapName)) {
            playerList.broadcastSystemMessage(
                Component.translatable(
                    "Loading maps...\nNow: %s [%s / %s]",
                    mapName,
                    now, total)
                    .withStyle(ChatFormatting.AQUA),
                false);
            GameUtils.serverTaskQueue.addFirst(
                new ServerTaskInfoClasses.SchedulerTask(20, () -> {
                  playerList.broadcastSystemMessage(
                      Component.translatable(
                          "Scanning points...")
                          .withStyle(ChatFormatting.YELLOW),
                      false);
                  MapResetManager.scanArea(serverWorld, areas);
                  MapResetManager.saveArea(serverWorld);
                  playerList.broadcastSystemMessage(
                      Component
                          .translatable(
                              "Scanned and saved reset points for map %s ! Total %s blocks!",
                              Component.nullToEmpty(
                                  areas.mapName),
                              GameUtils.resetPoints
                                  .size())
                          .withStyle(ChatFormatting.GRAY),
                      false);
                  MapScannerManager.scanAndSaveScannerArea(
                      serverWorld, areas);
                  HashMap<Integer, Boolean> map = new HashMap<>();
                  for (Map.Entry<BlockPos, Integer> entry : GameUtils.taskBlocks
                      .entrySet()) {
                    map.putIfAbsent(entry.getValue(), true);
                  }
                  playerList.broadcastSystemMessage(
                      Component.translatable(
                          "Scanned Task points! Total %s types!",
                          map.size())
                          .withStyle(ChatFormatting.GRAY),
                      false);
                }));
          } else {
            playerList.broadcastSystemMessage(
                Component.translatable(
                    "Reseting and scaning map %s failed. [%s / %s]",
                    mapName, now,
                    total).withStyle(ChatFormatting.RED),
                false);
          }
        }));

      }
      GameUtils.serverTaskQueue.add(new ServerTaskInfoClasses.SchedulerTask(10, () -> {
        playerList.broadcastSystemMessage(
            Component.translatable("\n\nAll scan have finished!")
                .withStyle(ChatFormatting.GREEN),
            false);
      }));
      source.sendSuccess(() -> Component.literal("Successfully add scan tasks."), true);
      // AreasWorldComponent areas = AreasWorldComponent.KEY.get(serverLevel);
      // MapResetManager.scanArea(serverLevel, areas);
      // MapResetManager.saveArea(serverLevel);
      // context.getSource().sendSuccess(() -> Component.literal(
      // "Scanned Successfully! Found " + GameUtils.resetPoints.size() + " blocks
      // should be reseted!"),
      // true);
    } catch (Exception e) {
      e.printStackTrace();
      context.getSource().sendSuccess(() -> Component.literal(
          "Scanned Failed! " + e.getMessage()), true);
      return 0;
    }
    return 1;
  }

  private static int executeScanWithReset(CommandContext<CommandSourceStack> context) {
    try {
      CommandSourceStack source = context.getSource();
      ServerLevel serverWorld = source.getLevel();
      final PlayerList playerList = serverWorld.getServer().getPlayerList();
      // 检查游戏是否正在运行
      SREGameWorldComponent gameComponent = SREGameWorldComponent.KEY.get(serverWorld);
      if (gameComponent.isRunning()) {
        source.sendFailure(Component.translatable("commands.sre.switchmap.error.game_running"));
        return -1;
      }
      ServerLevel serverLevel = context.getSource().getLevel();
      // 子文件夹里的地图也要扫描（id 形如 "文件夹名/地图配置名"）
      List<String> availableMaps = MapManager.getAvailableMaps(serverLevel, true);
      int idx = 0;
      final int total = availableMaps.size();
      final AreasWorldComponent areas = AreasWorldComponent.KEY.get(serverWorld);
      for (final String mapName : availableMaps) {
        if (io.wifi.starrailexpress.game.modes.doors.map.DoorMapConfig.isBuiltInId(mapName)
            && !io.wifi.starrailexpress.game.modes.doors.map.DoorMapConfig.hasCustomOverrideOnDisk(serverWorld.getServer())) {
          continue;
        }
        idx++;
        final int now = idx;
        GameUtils.serverTaskQueue.add(new ServerTaskInfoClasses.SchedulerTask(20, () -> {
          if (MapManager.loadMap(serverWorld, mapName)) {
            playerList.broadcastSystemMessage(
                Component.translatable(
                    "Loading maps...\nNow: %s [%s / %s]\nReseting maps...",
                    mapName,
                    now, total)
                    .withStyle(ChatFormatting.AQUA),
                false);
            GameUtils.serverTaskQueue.addFirst(
                new ServerTaskInfoClasses.SchedulerTask(20, () -> {
                  playerList.broadcastSystemMessage(
                      Component.translatable(
                          "Scanning points...")
                          .withStyle(ChatFormatting.YELLOW),
                      false);
                  MapResetManager.scanArea(serverWorld, areas);
                  MapResetManager.saveArea(serverWorld);
                  playerList.broadcastSystemMessage(
                      Component
                          .translatable(
                              "Scanned and saved reset points for map %s ! Total %s blocks!",
                              Component.nullToEmpty(
                                  areas.mapName),
                              GameUtils.resetPoints
                                  .size())
                          .withStyle(ChatFormatting.GRAY),
                      false);
                  MapScannerManager.scanAndSaveScannerArea(
                      serverWorld, areas);
                  HashMap<Integer, Boolean> map = new HashMap<>();
                  for (Map.Entry<BlockPos, Integer> entry : GameUtils.taskBlocks
                      .entrySet()) {
                    map.putIfAbsent(entry.getValue(), true);
                  }
                  playerList.broadcastSystemMessage(
                      Component.translatable(
                          "Scanned Task points! Total %s types!",
                          map.size())
                          .withStyle(ChatFormatting.GRAY),
                      false);
                }));
            GameUtils.serverTaskQueue
                .addFirst(new ServerTaskInfoClasses.FullTrainResetTask(
                    areas, serverWorld, null, 0,
                    false));
          } else {
            playerList.broadcastSystemMessage(
                Component.translatable(
                    "Reseting and scaning map %s failed. [%s / %s]",
                    mapName, now,
                    total).withStyle(ChatFormatting.RED),
                false);
          }
        }));

      }
      GameUtils.serverTaskQueue.add(new ServerTaskInfoClasses.SchedulerTask(10, () -> {
        playerList.broadcastSystemMessage(
            Component.translatable("\n\nAll scan and resets have finished!")
                .withStyle(ChatFormatting.GREEN),
            false);
      }));
      source.sendSuccess(() -> Component.literal("Successfully add scan and reset tasks."), true);
      // AreasWorldComponent areas = AreasWorldComponent.KEY.get(serverLevel);
      // MapResetManager.scanArea(serverLevel, areas);
      // MapResetManager.saveArea(serverLevel);
      // context.getSource().sendSuccess(() -> Component.literal(
      // "Scanned Successfully! Found " + GameUtils.resetPoints.size() + " blocks
      // should be reseted!"),
      // true);
    } catch (Exception e) {
      e.printStackTrace();
      context.getSource().sendSuccess(() -> Component.literal(
          "Scanned Failed! " + e.getMessage()), true);
      return 0;
    }
    return 1;
  }

  private static int executeLoad(CommandSourceStack source, String mapName) {
    ServerLevel serverWorld = source.getLevel();

    // 检查游戏是否正在运行
    SREGameWorldComponent gameComponent = SREGameWorldComponent.KEY.get(serverWorld);
    if (gameComponent.isRunning()) {
      source.sendFailure(Component.translatable("commands.sre.switchmap.error.game_running"));
      return -1;
    }

    // 加载地图
    if (MapManager.loadMap(serverWorld, mapName)) {
      source.sendSuccess(
          () -> Component.translatable("commands.sre.switchmap.load.success", mapName)
              .withStyle(style -> style.withColor(0x00FF00)),
          true);
      return 1;
    } else {
      source.sendFailure(Component.translatable("commands.sre.switchmap.error.invalid_map", mapName));
      return -1;
    }
  }

  private record TargetArea(AABB box, Vec3 fallbackPoint, String label) {}

  private static int executeOpenGui(CommandSourceStack source) {
    ServerPlayer player = source.getPlayer();
    if (player == null) {
      source.sendFailure(Component.literal(SreI18n.tr("sre.auto.7f942f75e19a")));
      return 0;
    }
    ServerPlayNetworking.send(player, new MapEditorNetwork.OpenWorkbenchS2CPayload());
    return 1;
  }

  private static Component tpTag(String mapId) {
    return Component.literal(" [TP]")
        .withStyle(style -> style.withColor(0x72C17B)
            .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                Component.literal(SreI18n.tr("sre.auto.af00ffda7896"))))
            .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND,
                "/tmm:switchmap tp " + MapLoadArgumentType.escapeIfRequired(mapId))));
  }

  private static int executeTp(CommandSourceStack source, String mapName, String regionKind) {
    ServerPlayer player = source.getPlayer();
    if (player == null) {
      source.sendFailure(Component.literal(SreI18n.tr("sre.auto.7f942f75e19a")));
      return 0;
    }
    var result = teleportToMapRegion(source.getLevel(), player, mapName, regionKind);
    if (!result.success()) {
      source.sendFailure(Component.literal(result.message()));
      return 0;
    }
    source.sendSuccess(() -> Component.literal(result.message()).withStyle(ChatFormatting.GREEN), false);
    return 1;
  }

  public static MapPackageRepository.OperationResult teleportToMapRegion(
      ServerLevel level, ServerPlayer player, String mapName, String regionKind) {
    if (level == null || player == null || player.isRemoved()) {
      return MapPackageRepository.OperationResult.fail(mapName, SreI18n.tr("sre.auto.7d264059f0e0"));
    }
    String normalized;
    try {
      normalized = MapPackageRepository.normalizeMapId(mapName);
    } catch (IllegalArgumentException e) {
      return MapPackageRepository.OperationResult.fail(mapName, e.getMessage());
    }
    String mode = regionKind == null || regionKind.isBlank() ? "auto" : regionKind.trim().toLowerCase(Locale.ROOT);
    TargetArea target = resolveTeleportArea(level, normalized, mode);
    if (target == null) {
      return MapPackageRepository.OperationResult.fail(normalized,
          Component.translatable("commands.sre.switchmap.error.invalid_map", mapName).getString());
    }

    Vec3 dest = null;
    boolean shouldFly = false;
    if (target.box() != null) {
      BoundingBox bb = MapTerrain.box(target.box());
      BlockPos center = bb.getCenter();
      for (int radius = 0; radius <= 12 && dest == null; radius++) {
        for (int dx = -radius; dx <= radius && dest == null; dx++) {
          int dz = radius - Math.abs(dx);
          for (int z : dz == 0 ? new int[]{0} : new int[]{-dz, dz}) {
            int x = center.getX() + dx, zz = center.getZ() + z;
            if (x < bb.minX() || x > bb.maxX() || zz < bb.minZ() || zz > bb.maxZ()) continue;
            for (int y = bb.maxY(); y > bb.minY(); y--) {
              BlockPos candidate = new BlockPos(x, y, zz);
              if (isSafeGround(level, bb, candidate)) {
                dest = new Vec3(candidate.getX() + 0.5, candidate.getY(), candidate.getZ() + 0.5);
                break;
              }
            }
            if (dest != null) break;
          }
        }
      }
      if (dest == null) {
        Vec3 centerPos = new Vec3(center.getX() + 0.5, center.getY(), center.getZ() + 0.5);
        double y = canHover(level, centerPos) ? center.getY()
            : Math.min(level.getMaxBuildHeight() - 2, bb.maxY() + 2);
        dest = new Vec3(center.getX() + 0.5, y, center.getZ() + 0.5);
        shouldFly = true;
      }
    } else if (target.fallbackPoint() != null) {
      dest = target.fallbackPoint();
      shouldFly = !hasSturdyFloor(level, BlockPos.containing(dest.x, dest.y, dest.z));
    }
    if (dest == null) {
      return MapPackageRepository.OperationResult.fail(normalized,
          Component.translatable("commands.sre.switchmap.error.invalid_map", mapName).getString());
    }

    if (shouldFly && (player.isCreative() || player.isSpectator() || player.getAbilities().mayfly)) {
      player.getAbilities().flying = true;
      player.onUpdateAbilities();
    }
    player.setDeltaMovement(Vec3.ZERO);
    player.fallDistance = 0f;
    player.teleportTo(level, dest.x, dest.y, dest.z, player.getYRot(), player.getXRot());
    return MapPackageRepository.OperationResult.ok(normalized,
        String.format(Locale.ROOT, SreI18n.tr("sre.auto.c2ad69b6e394"),
            normalized, target.label(), dest.x, dest.y, dest.z), 0);
  }

  private static TargetArea resolveTeleportArea(ServerLevel level, String normalized, String mode) {
    AABB template = null, paste = null, play = null;
    Vec3 spectator = null, firstRoom = null;

    var peekOpt = MapPackageRepository.peekManifestSync(level.getServer(), normalized);
    if (peekOpt.isPresent()) {
      var manifest = peekOpt.get().manifest();
      if (manifest != null && normalized.equals(manifest.id)) {
        BlockPos origin = MapPackageLoader.getCustomOriginOverride(normalized);
        if (origin == null && manifest.defaultOrigin != null) {
          origin = manifest.defaultOrigin.toBlockPos();
        }
        MapPackageManifest world = manifest.resolveToWorld(origin);
        template = world.resetTemplateArea.toAABB();
        paste = world.resetPasteArea.toAABB();
        play = world.playArea.toAABB();
        if (world.spectatorSpawnPos != null) {
          spectator = new Vec3(world.spectatorSpawnPos.x, world.spectatorSpawnPos.y, world.spectatorSpawnPos.z);
        }
        for (var v : world.roomPositions.values()) {
          if (v != null) { firstRoom = v.toVec3(); break; }
        }
      }
    }

    if (template == null && paste == null && play == null && spectator == null && firstRoom == null) {
      try {
        Path legacyPath = MapPackageRepository.resolveLegacyJsonPath(level.getServer(), normalized);
        if (Files.isRegularFile(legacyPath)) {
          JsonObject root = JsonParser.parseString(Files.readString(legacyPath, StandardCharsets.UTF_8)).getAsJsonObject();
          template = readJsonAabb(root, "resetTemplateArea");
          paste = readJsonAabb(root, "resetPasteArea");
          play = readJsonAabb(root, "playArea");
          if (root.has("spectatorSpawnPos") && root.get("spectatorSpawnPos").isJsonObject()) {
            JsonObject sp = root.getAsJsonObject("spectatorSpawnPos");
            if (sp.has("x") && sp.has("y") && sp.has("z")) {
              spectator = new Vec3(sp.get("x").getAsDouble(), sp.get("y").getAsDouble(), sp.get("z").getAsDouble());
            }
          }
          if (root.has("roomPositions") && root.get("roomPositions").isJsonObject()) {
            JsonObject rp = root.getAsJsonObject("roomPositions");
            for (String k : rp.keySet()) {
              if (rp.get(k).isJsonObject()) {
                JsonObject ro = rp.getAsJsonObject(k);
                if (ro.has("x") && ro.has("y") && ro.has("z")) {
                  firstRoom = new Vec3(ro.get("x").getAsDouble(), ro.get("y").getAsDouble(), ro.get("z").getAsDouble());
                  break;
                }
              }
            }
          }
        }
      } catch (Exception ignored) {
      }
    }

    TargetArea explicit = switch (mode) {
      case "template" -> !MapPackageManifest.isDegenerate(template) ? new TargetArea(template, null, SreI18n.tr("sre.auto.851be5d15947")) : null;
      case "paste" -> !MapPackageManifest.isDegenerate(paste) ? new TargetArea(paste, null, SreI18n.tr("sre.auto.1838bcc05f9d")) : null;
      case "play" -> !MapPackageManifest.isDegenerate(play) ? new TargetArea(play, null, SreI18n.tr("sre.auto.ed134c943103")) : null;
      case "spectator" -> spectator != null ? new TargetArea(null, spectator, SreI18n.tr("sre.auto.6568da09750c")) : null;
      case "room" -> firstRoom != null ? new TargetArea(null, firstRoom, SreI18n.tr("sre.auto.32ddf43df355")) : null;
      default -> null;
    };
    if (explicit != null) return explicit;
    if (!MapPackageManifest.isDegenerate(template)) return new TargetArea(template, null, SreI18n.tr("sre.auto.851be5d15947"));
    if (!MapPackageManifest.isDegenerate(paste)) return new TargetArea(paste, null, SreI18n.tr("sre.auto.1838bcc05f9d"));
    if (!MapPackageManifest.isDegenerate(play)) return new TargetArea(play, null, SreI18n.tr("sre.auto.ed134c943103"));
    if (spectator != null) return new TargetArea(null, spectator, SreI18n.tr("sre.auto.6568da09750c"));
    if (firstRoom != null) return new TargetArea(null, firstRoom, SreI18n.tr("sre.auto.32ddf43df355"));
    return null;
  }

  private static AABB readJsonAabb(JsonObject root, String key) {
    if (root == null || !root.has(key) || !root.get(key).isJsonObject()) return null;
    JsonObject obj = root.getAsJsonObject(key);
    if (!obj.has("minX") || !obj.has("minY") || !obj.has("minZ")
        || !obj.has("maxX") || !obj.has("maxY") || !obj.has("maxZ")) return null;
    double x1 = obj.get("minX").getAsDouble(), y1 = obj.get("minY").getAsDouble(), z1 = obj.get("minZ").getAsDouble();
    double x2 = obj.get("maxX").getAsDouble(), y2 = obj.get("maxY").getAsDouble(), z2 = obj.get("maxZ").getAsDouble();
    return new AABB(Math.min(x1, x2), Math.min(y1, y2), Math.min(z1, z2),
        Math.max(x1, x2), Math.max(y1, y2), Math.max(z1, z2));
  }

  private static boolean canHover(ServerLevel level, Vec3 pos) {
    BlockPos bp = BlockPos.containing(pos.x, pos.y, pos.z);
    return bp.getY() > level.getMinBuildHeight() && bp.getY() + 1 < level.getMaxBuildHeight()
        && !level.getBlockState(bp).blocksMotion()
        && !level.getBlockState(bp.above()).blocksMotion();
  }

  private static boolean hasSturdyFloor(ServerLevel level, BlockPos pos) {
    BlockPos floorPos = pos.below();
    var floor = level.getBlockState(floorPos);
    return floor.isFaceSturdy(level, floorPos, Direction.UP) && floor.getFluidState().isEmpty()
        && !floor.is(Blocks.MAGMA_BLOCK) && !floor.is(Blocks.CACTUS);
  }

  private static boolean isSafeGround(ServerLevel level, BoundingBox box, BlockPos pos) {
    if (!box.isInside(pos) || pos.getY() > box.maxY() || pos.getY() <= level.getMinBuildHeight()) return false;
    return level.isEmptyBlock(pos) && level.isEmptyBlock(pos.above()) && hasSturdyFloor(level, pos);
  }

  private static int executeList(CommandSourceStack source) {
    ServerLevel serverWorld = source.getLevel();
    List<String> availableMaps = MapManager.getAvailableMaps(serverWorld, true);

    if (availableMaps.isEmpty()) {
      source.sendSuccess(
          () -> Component.translatable("commands.sre.switchmap.list.none")
              .withStyle(style -> style.withColor(0xFFFF00)),
          false);
    } else {
      source.sendSuccess(
          () -> Component.translatable("commands.sre.switchmap.list.header")
              .withStyle(style -> style.withColor(0x00FFFF)),
          false);

      for (String mapName : availableMaps) {
        source.sendSuccess(
            () -> Component.literal(" - [" + mapName + "]")
                .withStyle(style -> style.withColor(0xFFFFFF)
                    .withHoverEvent(new HoverEvent(
                        HoverEvent.Action.SHOW_TEXT,
                        Component.literal(
                            "CLICK TO SWITCH")))
                    .withClickEvent(new ClickEvent(
                        ClickEvent.Action.RUN_COMMAND,
                        "/tmm:switchmap load '"
                            + mapName
                            + "'")))
                .append(tpTag(mapName)),
            false);
      }
    }

    return 1;
  }

  private static int executeRandom(CommandSourceStack source) {
    ServerLevel serverWorld = source.getLevel();

    // 检查游戏是否正在运行
    SREGameWorldComponent gameComponent = SREGameWorldComponent.KEY.get(serverWorld);
    if (gameComponent.isRunning()) {
      source.sendFailure(Component.translatable("commands.sre.switchmap.error.game_running"));
      return -1;
    }

    // 随机加载地图
    if (MapManager.loadRandomMap(serverWorld)) {
      source.sendSuccess(
          () -> Component.translatable("commands.sre.switchmap.random.success")
              .withStyle(style -> style.withColor(0x00FF00)),
          true);
      return 1;
    } else {
      source.sendFailure(Component.translatable("commands.sre.switchmap.random.error.no_maps"));
      return -1;
    }
  }

  public static int showCurrentMap(CommandSourceStack source) {
    ServerLevel serverWorld = source.getLevel();
    AreasWorldComponent areas = AreasWorldComponent.KEY.get(serverWorld);

    source.sendSuccess(
        () -> Component.translatable("commands.sre.switchmap.current_map_info")
            .withStyle(style -> style.withColor(0x00FFFF)),
        false);
    // 显示当前配置信息
    source.sendSuccess(
        () -> Component
            .literal("Map ID: " + areas.mapName)
            .withStyle(style -> style.withColor(0x00FFFF)),
        false);
    // 显示当前配置信息
    source.sendSuccess(
        () -> Component
            .translatable("Map Name: %s", Component.translatable(areas.mapDisplayName))
            .withStyle(style -> style.withColor(0x00FFFF)),
        false);
    // 显示当前配置信息
    source.sendSuccess(
        () -> Component
            .literal("Spawn Pos: " + areas.getSpawnPos().pos.x() + ", "
                + areas.getSpawnPos().pos.y() + ", "
                + areas.getSpawnPos().pos.z())
            .withStyle(style -> style.withColor(0x00FFFF)),
        false);

    source.sendSuccess(
        () -> Component.literal("Room Count: " + areas.getRoomCount())
            .withStyle(style -> style.withColor(0x00FFFF)),
        false);
    source.sendSuccess(
        () -> Component.literal("Can Jump: " + (areas.areasSettings.canJump ? "Yes" : "No"))
            .withStyle(style -> style.withColor(0x00FFFF)),
        false);
    source.sendSuccess(
        () -> Component.literal("Can SimpleSwim: " + (areas.areasSettings.canSimpleSwim ? "Yes" : "No"))
            .withStyle(style -> style.withColor(0x00FFFF)),
        false);
    source.sendSuccess(
        () -> Component.literal("Outside Noise: " + (areas.areasSettings.haveOutsideSound ? "Yes" : "No"))
            .withStyle(style -> style.withColor(0x00FFFF)),
        false);
    source.sendSuccess(
        () -> Component.literal("Scene Outside Sound: " + areas.areasSettings.sceneOutsideSound.name())
            .withStyle(style -> style.withColor(0x00FFFF)),
        false);
    source.sendSuccess(
        () -> Component.literal("Reset must copy: " + (areas.areasSettings.mustCopy ? "Yes" : "No"))
            .withStyle(style -> style.withColor(0x00FFFF)),
        false);
    source.sendSuccess(
        () -> Component.literal("Shouldn't Reset: " + (areas.areasSettings.noReset ? "Yes" : "No"))
            .withStyle(style -> style.withColor(0x00FFFF)),
        false);
    source.sendSuccess(
        () -> Component.literal("Ready Area: [" +
            String.format("%.2f", areas.getReadyArea().minX) + ", " +
            String.format("%.2f", areas.getReadyArea().minY) + ", " +
            String.format("%.2f", areas.getReadyArea().minZ) + "] to [" +
            String.format("%.2f", areas.getReadyArea().maxX) + ", " +
            String.format("%.2f", areas.getReadyArea().maxY) + ", " +
            String.format("%.2f", areas.getReadyArea().maxZ) + "]")
            .withStyle(style -> style.withColor(0x00FFFF)),
        false);

    source.sendSuccess(
        () -> Component.literal("Template Area: [" +
            String.format("%.2f", areas.getResetTemplateArea().minX) + ", " +
            String.format("%.2f", areas.getResetTemplateArea().minY) + ", " +
            String.format("%.2f", areas.getResetTemplateArea().minZ) + "] to [" +
            String.format("%.2f", areas.getResetTemplateArea().maxX) + ", " +
            String.format("%.2f", areas.getResetTemplateArea().maxY) + ", " +
            String.format("%.2f", areas.getResetTemplateArea().maxZ) + "]")
            .withStyle(style -> style.withColor(0x00FFFF)),
        false);
    source.sendSuccess(
        () -> Component.literal("Play Area: [" +
            String.format("%.2f", areas.getPlayArea().minX) + ", " +
            String.format("%.2f", areas.getPlayArea().minY) + ", " +
            String.format("%.2f", areas.getPlayArea().minZ) + "] to [" +
            String.format("%.2f", areas.getPlayArea().maxX) + ", " +
            String.format("%.2f", areas.getPlayArea().maxY) + ", " +
            String.format("%.2f", areas.getPlayArea().maxZ) + "]")
            .withStyle(style -> style.withColor(0x00FFFF)),
        false);
    return 1;
  }
}