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
import com.mojang.brigadier.arguments.*;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import io.wifi.starrailexpress.api.AreasSettings;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.AreasWorldComponent.PosWithOrientation;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.block_entity.SecurityMonitorBlockEntity;
import io.wifi.starrailexpress.content.command.argument.MapLoadArgumentType;
import io.wifi.starrailexpress.content.item.BindingToolItem;
import io.wifi.starrailexpress.game.MapManager;
import io.wifi.starrailexpress.index.TMMBlocks;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.stream.Collectors;

public class MapManagerCommand {
  public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
    MapManagerSettingsCommand.register(dispatcher);
    dispatcher.register(
        Commands.literal("sre:monitor").requires(source -> source.hasPermission(2))
            .then(Commands.literal("search")
                .then(Commands.argument("block_pos", BlockPosArgument.blockPos())
                    .then(Commands.literal("in_reset_template").executes((ctx) -> {

                      BlockPos blockPos = BlockPosArgument.getBlockPos(ctx, "block_pos");
                      var source = ctx.getSource();
                      var level = source.getLevel();
                      var areas = AreasWorldComponent.KEY.get(level);
                      if (level.getBlockState(blockPos).is(TMMBlocks.SECURITY_MONITOR)) {
                        if (level.getBlockEntity(blockPos) instanceof SecurityMonitorBlockEntity smbe) {
                          smbe.clearCameraPositions();
                          int count = 0;
                          BlockPos trainMinPos = BlockPos.containing(areas.getResetTemplateArea().getMinPosition());
                          BlockPos trainMaxPos = BlockPos.containing(areas.getResetTemplateArea().getMaxPosition());
                          BoundingBox trainBox = BoundingBox.fromCorners(trainMinPos, trainMaxPos);
                          for (int z = trainBox.minZ(); z <= trainBox.maxZ(); z++) {
                            for (int y = trainBox.minY(); y <= trainBox.maxY(); y++) {
                              for (int x = trainBox.minX(); x <= trainBox.maxX(); x++) {
                                if (level.getBlockState(new BlockPos(x, y, z)).is(TMMBlocks.CAMERA)) {
                                  smbe.addCameraPosition(
                                      BindingToolItem.CalcRelativePosition(blockPos, new BlockPos(x, y, z)));
                                  source.sendSystemMessage(
                                      Component.translatable("- Found camera at [%s, %s, %s]", x, y, z)
                                          .withStyle(ChatFormatting.GRAY));
                                  count++;
                                }
                              }
                            }
                          }
                          smbe.setChanged();
                          final int ccount = count;
                          source.sendSuccess(
                              () -> Component.translatable("Successfully added %s cameras to security monitor %s",
                                  ccount, blockPos.toShortString()).withStyle(ChatFormatting.GREEN),
                              true);
                          return count;
                        }
                      }
                      source.sendFailure(Component.literal("Not a security monitor or invaild position!")
                          .withStyle(ChatFormatting.RED));
                      return 0;
                    }))
                    .then(Commands.argument("range", IntegerArgumentType.integer(0, 200)).executes((ctx) -> {
                      int range = IntegerArgumentType.getInteger(ctx, "range");
                      BlockPos blockPos = BlockPosArgument.getBlockPos(ctx, "block_pos");
                      var source = ctx.getSource();
                      var level = source.getLevel();
                      if (level.getBlockState(blockPos).is(TMMBlocks.SECURITY_MONITOR)) {
                        if (level.getBlockEntity(blockPos) instanceof SecurityMonitorBlockEntity smbe) {
                          smbe.clearCameraPositions();
                          int count = 0;
                          int miny = Math.max(blockPos.getY() - range, level.getMinBuildHeight());
                          int maxy = Math.min(blockPos.getY() + range, level.getMaxBuildHeight());
                          for (int x = blockPos.getX() - range; x <= blockPos.getX() + range; x++) {
                            for (int y = miny; y <= maxy; y++) {
                              for (int z = blockPos.getZ() - range; z <= blockPos.getZ() + range; z++) {
                                if (level.getBlockState(new BlockPos(x, y, z)).is(TMMBlocks.CAMERA)) {
                                  smbe.addCameraPosition(
                                      BindingToolItem.CalcRelativePosition(blockPos, new BlockPos(x, y, z)));
                                  source.sendSystemMessage(
                                      Component.translatable("- Found camera at [%s, %s, %s]", x, y, z)
                                          .withStyle(ChatFormatting.GRAY));
                                  count++;
                                }
                              }
                            }
                          }
                          smbe.setChanged();
                          final int ccount = count;
                          source.sendSuccess(
                              () -> Component.translatable("Successfully added %s cameras to security monitor %s",
                                  ccount, blockPos.toShortString()).withStyle(ChatFormatting.GREEN),
                              true);
                          return count;
                        }
                      }
                      source.sendFailure(Component.literal("Not a security monitor or invaild position!")
                          .withStyle(ChatFormatting.RED));
                      return 0;
                    })))));
    dispatcher.register(
        Commands.literal("sre:area_manager")
            .requires(source -> source.hasPermission(2))
            .then(Commands.literal("create_new")
                .requires(source -> source.hasPermission(3))
                .executes((ctx) -> {
                  var areas = AreasWorldComponent.KEY.get(ctx.getSource().getLevel());
                  // new AreasSettings() 的所有集合字段（含 enableSceneTask）均为空项
                  areas.areasSettings = new AreasSettings();
                  areas.mapName = "new_area";
                  io.wifi.starrailexpress.scenery.server.SceneLibrary.clearScene(areas);
                  areas.sync();
                  ctx.getSource().sendSuccess(
                      () -> Component.literal("Created new area configuration")
                          .withStyle(style -> style.withColor(0x00FF00)),
                      true);
                  return 1;
                }))
            .then(Commands.literal("set")
                .then(setSpawnPos())
                .then(setSpectatorSpawnPos())
                .then(setReadyArea())
                .then(setPlayArea())
                .then(setSceneArea())
                .then(setResetTemplateArea())
                .then(setResetPasteArea())
                .then(setPlayAreaOffset())
                .then(setRoomCount())
                .then(setRoomPositions())
                .then(setMapName())
                .then(setDisabledTasks())
                .then(setDisabledRoles())
                .then(setDisabledModifiers())
                .then(setEnabledRoles())
                .then(setEnabledModifiers())
                .then(setForcedRoles())
                .then(setForcedModifiers())
                .then(setEnableSceneTask()))
            .then(Commands.literal("get")
                .requires(source -> source.hasPermission(2))
                .then(getSpawnPos())
                .then(getSpectatorSpawnPos())
                .then(buildGetAABB("readyArea", AreasWorldComponent::getReadyArea))
                .then(buildGetAABB("playArea", AreasWorldComponent::getPlayArea))
                .then(buildGetAABB("sceneArea", AreasWorldComponent::getSceneArea))
                .then(buildGetAABB("resetTemplateArea", AreasWorldComponent::getResetTemplateArea))
                .then(buildGetAABB("resetPasteArea", AreasWorldComponent::getResetPasteArea))
                .then(getPlayAreaOffset())
                .then(getRoomCount())
                .then(getRoomPositions())
                .then(getDisabledTasks())
                .then(getDisabledRoles())
                .then(getDisabledModifiers())
                .then(getEnabledRoles())
                .then(getEnabledModifiers())
                .then(getForcedRoles())
                .then(getForcedModifiers())
                .then(getEnableSceneTask()))
            .then(buildGetSimple("mapName", a -> "\"" + a.mapName + "\""))
            .then(Commands.literal("remove")
                .requires(source -> source.hasPermission(3))
                .then(Commands.argument("mapName", MapLoadArgumentType.string())
                    .executes(context -> executeRemove(
                        context.getSource(),
                        StringArgumentType.getString(context, "mapName")))))
            .then(Commands.literal("save")
                .then(Commands.argument("mapName", MapLoadArgumentType.string())
                    .executes(context -> executeSave(
                        context.getSource(),
                        StringArgumentType.getString(context, "mapName"),
                        false))
                    .then(Commands.literal("force")
                        .requires(source -> source.hasPermission(3))
                        .executes(context -> executeSave(
                            context.getSource(),
                            StringArgumentType.getString(context, "mapName"),
                            true)))))
            .then(buildMapTools())
            .then(Commands.literal("info")
                .requires(source -> source.hasPermission(2))
                .executes(ctx -> executeList(ctx.getSource()))));
  }

  // ======================== 辅助方法 ========================

  private static String formatPosWithOrientation(PosWithOrientation pos) {
    if (pos == null)
      return "null";
    return String.format("[%.2f, %.2f, %.2f, %.2f, %.2f]",
        pos.pos.x, pos.pos.y, pos.pos.z, pos.yaw, pos.pitch);
  }

  private static String formatAABB(AABB box) {
    if (box == null)
      return "null";
    return String.format("[%.2f, %.2f, %.2f, %.2f, %.2f, %.2f]",
        box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ);
  }

  private static String formatAABBMin(AABB box) {
    if (box == null)
      return "null";
    return String.format("[%.2f, %.2f, %.2f]", box.minX, box.minY, box.minZ);
  }

  private static String formatAABBMax(AABB box) {
    if (box == null)
      return "null";
    return String.format("[%.2f, %.2f, %.2f]", box.maxX, box.maxY, box.maxZ);
  }

  private static String formatVec3(Vec3 vec) {
    if (vec == null)
      return "null";
    return String.format("[%.2f, %.2f, %.2f]", vec.x, vec.y, vec.z);
  }

  private static String formatRoomPositions(Map<Integer, Vec3> map) {
    if (map == null || map.isEmpty())
      return "{}";
    return map.entrySet().stream()
        .map(e -> e.getKey() + ": " + formatVec3(e.getValue()))
        .collect(Collectors.joining(", ", "{", "}"));
  }

  private static String formatDisabledTasks(Set<String> set) {
    if (set == null || set.isEmpty())
      return "[]";
    return set.stream().collect(Collectors.joining(", ", "[", "]"));
  }

  private static void sendSetFeedback(CommandSourceStack source, String fieldName, String value) {
    source.sendSuccess(
        () -> Component.translatable("sre.auto.5ae7cd584e7f").append(String.valueOf(fieldName)).append("：").append(String.valueOf(value))
            .withStyle(style -> style.withColor(0x00FF00)),
        true);
  }

  private static void sendGetFeedback(CommandSourceStack source, String fieldName, String value) {
    source.sendSuccess(
        () -> Component.translatable("sre.auto.e18463491063").append(String.valueOf(fieldName)).append(" = ").append(String.valueOf(value))
            .withStyle(style -> style.withColor(ChatFormatting.AQUA)),
        false);
  }

  // ======================== set 实现方法 ========================

  // 1. spawnPos
  private static void setSpawnPos(CommandSourceStack source, Vec3 pos, float yaw, float pitch) {

    sendSetFeedback(source, "spawnPos", "Not support this anymore!");
  }

  private static void setSpectatorSpawnPos(CommandSourceStack source, Vec3 pos, float yaw, float pitch) {
    AreasWorldComponent areas = AreasWorldComponent.KEY.get(source.getLevel());
    PosWithOrientation newPos = new PosWithOrientation(pos.x, pos.y, pos.z, yaw, pitch);
    areas.setSpectatorSpawnPos(newPos);
    areas.sync();
    sendSetFeedback(source, "spectatorSpawnPos", formatPosWithOrientation(newPos));
  }

  // 2. AABB 通用设置（基于 BlockPos）
  private static void updateAABB(AreasWorldComponent areas,
      BiConsumer<AreasWorldComponent, AABB> setter,
      AABB newBox, CommandSourceStack source, String fieldName) {
    setter.accept(areas, newBox);
    if (fieldName.startsWith("sceneArea")) {
      areas.setSceneAreaConfigured(true);
      if (areas.getSceneScroll() == AreasWorldComponent.ScrollAxis.NONE) {
        areas.setSceneScroll(AreasWorldComponent.ScrollAxis.X);
      }
      io.wifi.starrailexpress.scenery.server.SceneAssetServer.invalidate(source.getLevel(), SreI18n.tr("sre.auto.01e3a5937d33"));
    }
    areas.sync();
    sendSetFeedback(source, fieldName, formatAABB(newBox));
  }

  private static void setAABBFull(AreasWorldComponent areas,
      BiConsumer<AreasWorldComponent, AABB> setter,
      BlockPos min, BlockPos max,
      CommandSourceStack source, String fieldName) {
    AABB box = new AABB(min.getX(), min.getY(), min.getZ(),
        max.getX(), max.getY(), max.getZ());
    updateAABB(areas, setter, box, source, fieldName);
  }

  // 3. playAreaOffset
  private static void setPlayAreaOffset(CommandSourceStack source, Vec3 offset) {
    AreasWorldComponent areas = AreasWorldComponent.KEY.get(source.getLevel());
    areas.setPlayAreaOffset(offset);
    areas.sync();
    sendSetFeedback(source, "playAreaOffset", formatVec3(offset));
  }

  // 4. roomCount
  private static void setRoomCount(CommandSourceStack source, int count) {
    AreasWorldComponent areas = AreasWorldComponent.KEY.get(source.getLevel());
    areas.setRoomCount(count);
    areas.sync();
    sendSetFeedback(source, "roomCount", String.valueOf(count));
  }

  // 5. roomPositions
  private static void addRoomPosition(CommandSourceStack source, int roomId, Vec3 pos) {
    AreasWorldComponent areas = AreasWorldComponent.KEY.get(source.getLevel());
    areas.setRoomPosition(roomId, pos);
    areas.sync();
    sendSetFeedback(source, "roomPositions." + roomId, formatVec3(pos));
  }

  private static void removeRoomPosition(CommandSourceStack source, int roomId) {
    AreasWorldComponent areas = AreasWorldComponent.KEY.get(source.getLevel());
    if (areas.getRoomPositions().remove(roomId) != null) {
      areas.sync();
      sendSetFeedback(source, "roomPositions.remove", String.valueOf(roomId));
    } else {
      source.sendFailure(Component.translatable("sre.auto.9ca57e61a412").append(String.valueOf(roomId)).append(Component.translatable("sre.auto.2f75e93e2042")));
    }
  }

  // 8. mapName
  private static void setMapName(CommandSourceStack source, String name) {
    AreasWorldComponent areas = AreasWorldComponent.KEY.get(source.getLevel());
    areas.mapName = name;
    areas.sync();
    sendSetFeedback(source, "mapName", "\"" + name + "\"");
  }

  // 9. disabledTasks / disabledRoles / disabledModifiers / enabled* / forced*
  // 数据已迁移到 AreasSettings（见 AreasSettings#disabledRoles 等），命令路径保持不变。
  private static AreasWorldComponent areasOf(CommandSourceStack source) {
    return AreasWorldComponent.KEY.get(source.getLevel());
  }

  /** 只读地取地图设置里的集合；设置缺失时返回 null（调用方/格式化方法需能处理 null）。 */
  private static Set<String> settingsOf(AreasSettings settings, Function<AreasSettings, HashSet<String>> getter) {
    return settings == null ? null : getter.apply(settings);
  }

  /** 取地图设置里的职业/修饰符/任务列表，设置缺失时补一个空集合，避免命令写空指针。 */
  private static HashSet<String> settingsSet(CommandSourceStack source, Function<AreasSettings,
      HashSet<String>> getter, BiConsumer<AreasSettings, HashSet<String>> setter) {
    AreasWorldComponent areas = areasOf(source);
    if (areas.areasSettings == null)
      areas.areasSettings = new AreasSettings();
    HashSet<String> current = getter.apply(areas.areasSettings);
    if (current == null) {
      current = new HashSet<>();
      setter.accept(areas.areasSettings, current);
    }
    return current;
  }

  private static void addDisabledTask(CommandSourceStack source, String taskId) {
    settingsSet(source, s -> s.disabledTasks, (s, v) -> s.disabledTasks = v).add(taskId);
    areasOf(source).sync();
    sendSetFeedback(source, "disabledTasks.add", taskId);
  }

  private static void removeDisabledTask(CommandSourceStack source, String taskId) {
    if (settingsSet(source, s -> s.disabledTasks, (s, v) -> s.disabledTasks = v).remove(taskId)) {
      areasOf(source).sync();
      sendSetFeedback(source, "disabledTasks.remove", taskId);
    } else {
      source.sendFailure(Component.translatable("sre.auto.3775f1915258").append(String.valueOf(taskId)).append(Component.translatable("sre.auto.df6c0c92e035")));
    }
  }

  private static void addDisabledRole(CommandSourceStack source, String roleId) {
    settingsSet(source, s -> s.disabledRoles, (s, v) -> s.disabledRoles = v).add(roleId);
    areasOf(source).sync();
    sendSetFeedback(source, "disabledRoles.add", roleId);
  }

  private static void removeDisabledRole(CommandSourceStack source, String roleId) {
    if (settingsSet(source, s -> s.disabledRoles, (s, v) -> s.disabledRoles = v).remove(roleId)) {
      areasOf(source).sync();
      sendSetFeedback(source, "disabledRoles.remove", roleId);
    } else {
      source.sendFailure(Component.translatable("sre.auto.ee0b3d830d43").append(String.valueOf(roleId)).append(Component.translatable("sre.auto.df6c0c92e035")));
    }
  }

  private static void addDisabledModifiers(CommandSourceStack source, String roleId) {
    settingsSet(source, s -> s.disabledModifiers, (s, v) -> s.disabledModifiers = v).add(roleId);
    areasOf(source).sync();
    sendSetFeedback(source, "disabledModifiers.add", roleId);
  }

  private static void removeDisabledModifiers(CommandSourceStack source, String roleId) {
    if (settingsSet(source, s -> s.disabledModifiers, (s, v) -> s.disabledModifiers = v).remove(roleId)) {
      areasOf(source).sync();
      sendSetFeedback(source, "disabledModifiers.remove", roleId);
    } else {
      source.sendFailure(Component.literal("Modifier " + roleId + " not disabled in the map!"));
    }
  }

  private static void addEnabledRole(CommandSourceStack source, String roleId) {
    settingsSet(source, s -> s.enabledRoles, (s, v) -> s.enabledRoles = v).add(roleId);
    areasOf(source).sync();
    sendSetFeedback(source, "enabledRoles.add", roleId);
  }

  private static void removeEnabledRole(CommandSourceStack source, String roleId) {
    if (settingsSet(source, s -> s.enabledRoles, (s, v) -> s.enabledRoles = v).remove(roleId)) {
      areasOf(source).sync();
      sendSetFeedback(source, "enabledRoles.remove", roleId);
    } else {
      source.sendFailure(Component.translatable("sre.auto.ee0b3d830d43").append(String.valueOf(roleId)).append(Component.translatable("sre.auto.38678961a1f0")));
    }
  }

  private static void addEnabledModifiers(CommandSourceStack source, String roleId) {
    settingsSet(source, s -> s.enabledModifiers, (s, v) -> s.enabledModifiers = v).add(roleId);
    areasOf(source).sync();
    sendSetFeedback(source, "enabledModifiers.add", roleId);
  }

  private static void removeEnabledModifiers(CommandSourceStack source, String roleId) {
    if (settingsSet(source, s -> s.enabledModifiers, (s, v) -> s.enabledModifiers = v).remove(roleId)) {
      areasOf(source).sync();
      sendSetFeedback(source, "enabledModifiers.remove", roleId);
    } else {
      source.sendFailure(Component.literal("Modifier " + roleId + " not enabled in the map!"));
    }
  }

  private static void addForcedRole(CommandSourceStack source, String roleId) {
    settingsSet(source, s -> s.forcedRoles, (s, v) -> s.forcedRoles = v).add(roleId);
    areasOf(source).sync();
    sendSetFeedback(source, "forcedRoles.add", roleId);
  }

  private static void removeForcedRole(CommandSourceStack source, String roleId) {
    if (settingsSet(source, s -> s.forcedRoles, (s, v) -> s.forcedRoles = v).remove(roleId)) {
      areasOf(source).sync();
      sendSetFeedback(source, "forcedRoles.remove", roleId);
    } else {
      source.sendFailure(Component.translatable("sre.auto.ee0b3d830d43").append(String.valueOf(roleId)).append(Component.translatable("sre.auto.fe317952ddfc")));
    }
  }

  private static void addForcedModifiers(CommandSourceStack source, String roleId) {
    settingsSet(source, s -> s.forcedModifiers, (s, v) -> s.forcedModifiers = v).add(roleId);
    areasOf(source).sync();
    sendSetFeedback(source, "forcedModifiers.add", roleId);
  }

  private static void removeForcedModifiers(CommandSourceStack source, String roleId) {
    if (settingsSet(source, s -> s.forcedModifiers, (s, v) -> s.forcedModifiers = v).remove(roleId)) {
      areasOf(source).sync();
      sendSetFeedback(source, "forcedModifiers.remove", roleId);
    } else {
      source.sendFailure(Component.literal("Modifier " + roleId + " not forced in the map!"));
    }
  }

  // ======================== list 子命令实现 ========================

  private static int executeList(CommandSourceStack source) {
    AreasWorldComponent areas = AreasWorldComponent.KEY.get(source.getLevel());
    StringBuilder sb = new StringBuilder();
    sb.append(SreI18n.tr("sre.auto.89df90ea1458"));
    sb.append("AreasSettings: ").append(MapManagerSettingsCommand.GSON.toJson(areas.areasSettings)).append("\n");
    sb.append("spawnPos: ").append("Not support this anymore!").append("\n");
    sb.append("spectatorSpawnPos: ").append(formatPosWithOrientation(areas.getSpectatorSpawnPos())).append("\n");
    sb.append("readyArea: ").append(formatAABB(areas.getReadyArea())).append("\n");
    sb.append("playArea: ").append(formatAABB(areas.getPlayArea())).append("\n");
    sb.append("sceneArea: ").append(formatAABB(areas.getSceneArea())).append("\n");
    sb.append("resetTemplateArea: ").append(formatAABB(areas.getResetTemplateArea())).append("\n");
    sb.append("resetPasteArea: ").append(formatAABB(areas.getResetPasteArea())).append("\n");
    sb.append("playAreaOffset: ").append(formatVec3(areas.getPlayAreaOffset())).append("\n");
    sb.append("roomCount: ").append(areas.getRoomCount()).append("\n");
    sb.append("roomPositions: ").append(formatRoomPositions(areas.getRoomPositions())).append("\n");
    sb.append("Vote List Display Name: \"").append(areas.mapDisplayName).append("\"\n");
    sb.append("mapName: \"").append(areas.mapName).append("\"\n");
    sb.append("Config Source: ").append(MapManager.describeConfigSource(source.getLevel(), areas.mapName)).append("\n");
    AreasSettings settings = areas.areasSettings;
    sb.append("disabledTasks: ").append(formatDisabledTasks(settingsOf(settings, s -> s.disabledTasks))).append("\n");
    sb.append("disabledRoles: ").append(formatDisabledTasks(settingsOf(settings, s -> s.disabledRoles))).append("\n");
    sb.append("disabledModifiers: ").append(formatDisabledTasks(settingsOf(settings, s -> s.disabledModifiers)))
        .append("\n");
    sb.append("enabledRoles: ").append(formatDisabledTasks(settingsOf(settings, s -> s.enabledRoles))).append("\n");
    sb.append("enabledModifiers: ").append(formatDisabledTasks(settingsOf(settings, s -> s.enabledModifiers)))
        .append("\n");
    sb.append("forcedRoles: ").append(formatDisabledTasks(settingsOf(settings, s -> s.forcedRoles))).append("\n");
    sb.append("forcedModifiers: ").append(formatDisabledTasks(settingsOf(settings, s -> s.forcedModifiers)))
        .append("\n");
    sb.append("enableSceneTask: ")
        .append(formatDisabledTasks(settingsOf(settings, s -> s.enableSceneTask)));
    source.sendSuccess(
        () -> Component.literal(sb.toString()).withStyle(style -> style.withColor(ChatFormatting.AQUA)),
        false);
    return 1;
  }

  // ======================== 保存命令 ========================

  private static int executeSave(CommandSourceStack source, String mapName, boolean overwriteFile)
      throws CommandSyntaxException {
    ServerLevel serverWorld = source.getLevel();
    SREGameWorldComponent gameComponent = SREGameWorldComponent.KEY.get(serverWorld);
    if (gameComponent.isRunning()) {
      source.sendFailure(Component.translatable("commands.sre.switchmap.error.game_running"));
      return 1;
    }
    try {
      if (MapManager.saveCurrentMapWithoutTry(serverWorld, mapName, overwriteFile)) {
        source.sendSuccess(
            () -> Component.translatable("commands.sre.switchmap.save.success", mapName)
                .withStyle(style -> style.withColor(0x00FF00)),
            true);
      } else {
        source.sendFailure(Component.translatable("commands.sre.switchmap.error.save_failed", mapName));
      }
    } catch (Exception e) {
      throw ConfigCommand.createSimpleSyntaxException(e);
    }

    return 1;
  }

  private static LiteralArgumentBuilder<CommandSourceStack> buildMapTools() {
    return Commands.literal("map")
        .requires(source -> source.hasPermission(3))
        .then(Commands.literal("name")
            .then(Commands.argument("name", MapLoadArgumentType.string())
                .executes(context -> executeMapName(
                    context.getSource(),
                    StringArgumentType.getString(context, "name")))))
        .then(Commands.literal("save")
            .then(Commands.argument("mapName", MapLoadArgumentType.string())
                .executes(context -> executeSave(
                    context.getSource(),
                    StringArgumentType.getString(context, "mapName"),
                    false))
                .then(Commands.literal("force")
                    .executes(context -> executeSave(
                        context.getSource(),
                        StringArgumentType.getString(context, "mapName"),
                        true)))))
        .then(Commands.literal("load")
            .then(Commands.argument("mapName", MapLoadArgumentType.string())
                .executes(context -> executeMapLoad(
                    context.getSource(),
                    StringArgumentType.getString(context, "mapName")))))
        .then(Commands.literal("import")
            .then(Commands.argument("filename", StringArgumentType.string())
                .then(Commands.literal("as")
                    .then(Commands.argument("mapName", MapLoadArgumentType.string())
                        .executes(context -> executeMapImport(
                            context.getSource(),
                            StringArgumentType.getString(context, "filename"),
                            StringArgumentType.getString(context, "mapName"),
                            false))
                        .then(Commands.literal("force")
                            .executes(context -> executeMapImport(
                                context.getSource(),
                                StringArgumentType.getString(context, "filename"),
                                StringArgumentType.getString(context, "mapName"),
                                true)))))))
        .then(Commands.literal("list")
            .executes(context -> executeMapList(context.getSource())));
  }

  private static int executeMapName(CommandSourceStack source, String mapName) {
    if (!MapManager.isValidMapName(mapName)) {
      source.sendFailure(Component.translatable("sre.auto.ce031df88a6d"));
      return 0;
    }
    setMapName(source, mapName.endsWith(".json")
        ? mapName.substring(0, mapName.length() - 5)
        : mapName);
    return 1;
  }

  private static int executeMapLoad(CommandSourceStack source, String mapName) {
    if (SREGameWorldComponent.KEY.get(source.getLevel()).isRunning()) {
      source.sendFailure(Component.translatable("commands.sre.switchmap.error.game_running"));
      return 0;
    }
    if (!MapManager.isValidMapName(mapName)) {
      source.sendFailure(Component.translatable("sre.auto.ce38b6350bc9"));
      return 0;
    }
    if (!MapManager.loadMap(source.getLevel(), mapName)) {
      source.sendFailure(Component.translatable("sre.auto.38a7462738d3").append(String.valueOf(mapName)));
      return 0;
    }
    source.sendSuccess(() -> Component.translatable("sre.auto.b73cbaf7f4c7").append(String.valueOf(mapName))
        .withStyle(style -> style.withColor(0x00FF00)), true);
    return 1;
  }

  private static int executeMapImport(CommandSourceStack source, String filename, String mapName,
      boolean overwrite) {
    if (SREGameWorldComponent.KEY.get(source.getLevel()).isRunning()) {
      source.sendFailure(Component.translatable("commands.sre.switchmap.error.game_running"));
      return 0;
    }
    MapManager.ImportResult result = MapManager.importMapConfig(
        source.getLevel(), filename, mapName, overwrite);
    if (!result.imported() || !result.loaded()) {
      source.sendFailure(Component.literal(result.message()));
      return 0;
    }
    source.sendSuccess(() -> Component.literal(result.message())
        .withStyle(style -> style.withColor(0x00FF00)), true);
    return 1;
  }

  private static int executeMapList(CommandSourceStack source) {
    List<String> maps = MapManager.getAvailableMaps(source.getLevel(), true);
    if (maps.isEmpty()) {
      source.sendSuccess(() -> Component.translatable("sre.auto.0c8910f9530d"), false);
      return 1;
    }
    source.sendSuccess(() -> Component.translatable("sre.auto.36bacd8124cb").append(String.valueOf(maps.size())).append("):"), false);
    maps.forEach(map -> source.sendSuccess(() -> Component.literal(" - " + map), false));
    source.sendSuccess(() -> Component.translatable("sre.auto.977db5f11f49"), false);
    return maps.size();
  }
  // ======================== 删除命令 ========================

  private static int executeRemove(CommandSourceStack source, String mapName)
      throws CommandSyntaxException {
    ServerLevel serverWorld = source.getLevel();
    SREGameWorldComponent gameComponent = SREGameWorldComponent.KEY.get(serverWorld);
    if (gameComponent.isRunning()) {
      source.sendFailure(Component.translatable("commands.sre.switchmap.error.game_running"));
      return 1;
    }
    try {
      if (MapManager.removeMapWithoutTry(serverWorld, mapName)) {
        source.sendSuccess(
            () -> Component.translatable("commands.sre.switchmap.remove.success", mapName)
                .withStyle(style -> style.withColor(0x00FF00)),
            true);
      } else {
        source.sendFailure(Component.translatable("commands.sre.switchmap.error.remove_failed", mapName));
      }
    } catch (Exception e) {
      throw ConfigCommand.createSimpleSyntaxException(e);
    }

    return 1;
  }

  // ======================== set 命令树构建 ========================

  private static LiteralArgumentBuilder<CommandSourceStack> setSpawnPos() {
    return Commands.literal("spawnPos")
        .then(Commands.argument("pos", Vec3Argument.vec3())
            .then(Commands.argument("yaw", FloatArgumentType.floatArg())
                .then(Commands.argument("pitch", FloatArgumentType.floatArg())
                    .executes(ctx -> {
                      Vec3 pos = Vec3Argument.getVec3(ctx, "pos");
                      float yaw = FloatArgumentType.getFloat(ctx, "yaw");
                      float pitch = FloatArgumentType.getFloat(ctx, "pitch");
                      setSpawnPos(ctx.getSource(), pos, yaw, pitch);
                      return 1;
                    }))));
  }

  private static LiteralArgumentBuilder<CommandSourceStack> setSpectatorSpawnPos() {
    return Commands.literal("spectatorSpawnPos")
        .then(Commands.argument("pos", Vec3Argument.vec3())
            .then(Commands.argument("yaw", FloatArgumentType.floatArg())
                .then(Commands.argument("pitch", FloatArgumentType.floatArg())
                    .executes(ctx -> {
                      Vec3 pos = Vec3Argument.getVec3(ctx, "pos");
                      float yaw = FloatArgumentType.getFloat(ctx, "yaw");
                      float pitch = FloatArgumentType.getFloat(ctx, "pitch");
                      setSpectatorSpawnPos(ctx.getSource(), pos, yaw, pitch);
                      return 1;
                    }))));
  }

  private static LiteralArgumentBuilder<CommandSourceStack> buildSetAABB(
      String name,
      Function<AreasWorldComponent, AABB> getter,
      BiConsumer<AreasWorldComponent, AABB> setter) {

    return Commands.literal(name)
        // 完整设置：min <BlockPos> max <BlockPos>
        .then(Commands.literal("min")
            .then(Commands.argument("min", BlockPosArgument.blockPos())
                .then(Commands.literal("max")
                    .then(Commands.argument("max", BlockPosArgument.blockPos())
                        .executes(ctx -> {
                          CommandSourceStack src = ctx.getSource();
                          AreasWorldComponent areas = AreasWorldComponent.KEY.get(src.getLevel());
                          BlockPos min = BlockPosArgument.getBlockPos(ctx, "min");
                          BlockPos max = BlockPosArgument.getBlockPos(ctx, "max");
                          setAABBFull(areas, setter, min, max, src, name);
                          return 1;
                        })))));
  }

  private static LiteralArgumentBuilder<CommandSourceStack> setReadyArea() {
    return buildSetAABB("readyArea",
        AreasWorldComponent::getReadyArea,
        (a, box) -> a.setReadyArea(box));
  }

  private static LiteralArgumentBuilder<CommandSourceStack> setPlayArea() {
    return buildSetAABB("playArea",
        AreasWorldComponent::getPlayArea,
        (a, box) -> a.setPlayArea(box));
  }

  private static LiteralArgumentBuilder<CommandSourceStack> setSceneArea() {
    return buildSetAABB("sceneArea",
        AreasWorldComponent::getSceneArea,
        AreasWorldComponent::setSceneArea);
  }

  private static LiteralArgumentBuilder<CommandSourceStack> setResetTemplateArea() {
    return buildSetAABB("resetTemplateArea",
        AreasWorldComponent::getResetTemplateArea,
        (a, box) -> a.setResetTemplateArea(box));
  }

  private static LiteralArgumentBuilder<CommandSourceStack> setResetPasteArea() {
    return buildSetAABB("resetPasteArea",
        AreasWorldComponent::getResetPasteArea,
        (a, box) -> a.setResetPasteArea(box));
  }

  private static LiteralArgumentBuilder<CommandSourceStack> setPlayAreaOffset() {
    return Commands.literal("playAreaOffset")
        .then(Commands.argument("offset", Vec3Argument.vec3())
            .executes(ctx -> {
              Vec3 offset = Vec3Argument.getVec3(ctx, "offset");
              setPlayAreaOffset(ctx.getSource(), offset);
              return 1;
            }));
  }

  private static LiteralArgumentBuilder<CommandSourceStack> setRoomCount() {
    return Commands.literal("roomCount")
        .then(Commands.argument("count", IntegerArgumentType.integer(1))
            .executes(ctx -> {
              setRoomCount(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "count"));
              return 1;
            }));
  }

  private static LiteralArgumentBuilder<CommandSourceStack> setRoomPositions() {
    return Commands.literal("roomPositions")
        .then(Commands.literal("add")
            .then(Commands.argument("roomId", IntegerArgumentType.integer())
                .then(Commands.argument("pos", Vec3Argument.vec3())
                    .executes(ctx -> {
                      int roomId = IntegerArgumentType.getInteger(ctx, "roomId");
                      Vec3 pos = Vec3Argument.getVec3(ctx, "pos");
                      addRoomPosition(ctx.getSource(), roomId, pos);
                      return 1;
                    }))))
        .then(Commands.literal("remove")
            .then(Commands.argument("roomId", IntegerArgumentType.integer())
                .executes(ctx -> {
                  removeRoomPosition(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "roomId"));
                  return 1;
                })));
  }

  private static LiteralArgumentBuilder<CommandSourceStack> setMapName() {
    return Commands.literal("mapName")
        .then(Commands.argument("name", StringArgumentType.string())
            .executes(ctx -> {
              setMapName(ctx.getSource(), StringArgumentType.getString(ctx, "name"));
              return 1;
            }));
  }

  /** 生成 disabled / enabled / forced 这类集合的 set add/remove 子树。 */
  private static LiteralArgumentBuilder<CommandSourceStack> buildSetStringSet(String name, String idArgName,
      BiConsumer<CommandSourceStack, String> addAction, BiConsumer<CommandSourceStack, String> removeAction) {
    return Commands.literal(name)
        .then(Commands.literal("add")
            .then(Commands.argument(idArgName, StringArgumentType.string())
                .executes(ctx -> {
                  addAction.accept(ctx.getSource(), StringArgumentType.getString(ctx, idArgName));
                  return 1;
                })))
        .then(Commands.literal("remove")
            .then(Commands.argument(idArgName, StringArgumentType.string())
                .executes(ctx -> {
                  removeAction.accept(ctx.getSource(), StringArgumentType.getString(ctx, idArgName));
                  return 1;
                })));
  }

  private static LiteralArgumentBuilder<CommandSourceStack> setDisabledTasks() {
    return buildSetStringSet("disabledTasks", "taskId", MapManagerCommand::addDisabledTask,
        MapManagerCommand::removeDisabledTask);
  }

  private static LiteralArgumentBuilder<CommandSourceStack> setDisabledModifiers() {
    return buildSetStringSet("disabledModifiers", "roleId", MapManagerCommand::addDisabledModifiers,
        MapManagerCommand::removeDisabledModifiers);
  }

  private static LiteralArgumentBuilder<CommandSourceStack> setDisabledRoles() {
    return buildSetStringSet("disabledRoles", "roleId", MapManagerCommand::addDisabledRole,
        MapManagerCommand::removeDisabledRole);
  }

  private static LiteralArgumentBuilder<CommandSourceStack> setEnabledRoles() {
    return buildSetStringSet("enabledRoles", "roleId", MapManagerCommand::addEnabledRole,
        MapManagerCommand::removeEnabledRole);
  }

  private static LiteralArgumentBuilder<CommandSourceStack> setEnabledModifiers() {
    return buildSetStringSet("enabledModifiers", "roleId", MapManagerCommand::addEnabledModifiers,
        MapManagerCommand::removeEnabledModifiers);
  }

  private static LiteralArgumentBuilder<CommandSourceStack> setForcedRoles() {
    return buildSetStringSet("forcedRoles", "roleId", MapManagerCommand::addForcedRole,
        MapManagerCommand::removeForcedRole);
  }

  private static LiteralArgumentBuilder<CommandSourceStack> setForcedModifiers() {
    return buildSetStringSet("forcedModifiers", "roleId", MapManagerCommand::addForcedModifiers,
        MapManagerCommand::removeForcedModifiers);
  }

  // enableSceneTask（数据在 areasSettings.enableSceneTask）
  private static void addEnableSceneTask(CommandSourceStack source, String taskId) {
    AreasWorldComponent areas = AreasWorldComponent.KEY.get(source.getLevel());
    if (areas.areasSettings == null)
      areas.areasSettings = new AreasSettings();
    if (areas.areasSettings.enableSceneTask == null)
      areas.areasSettings.enableSceneTask = new HashSet<>();
    areas.areasSettings.enableSceneTask.add(taskId);
    areas.sync();
    sendSetFeedback(source, "enableSceneTask.add", taskId);
  }

  private static void removeEnableSceneTask(CommandSourceStack source, String taskId) {
    AreasWorldComponent areas = AreasWorldComponent.KEY.get(source.getLevel());
    if (areas.areasSettings != null && areas.areasSettings.enableSceneTask != null
        && areas.areasSettings.enableSceneTask.remove(taskId)) {
      areas.sync();
      sendSetFeedback(source, "enableSceneTask.remove", taskId);
    } else {
      source.sendFailure(Component.translatable("sre.auto.8e4750b2c169").append(String.valueOf(taskId)).append(Component.translatable("sre.auto.6b1c512d3b59")));
    }
  }

  private static LiteralArgumentBuilder<CommandSourceStack> setEnableSceneTask() {
    return Commands.literal("enableSceneTask")
        .then(Commands.literal("add")
            .then(Commands.argument("taskId", StringArgumentType.string())
                .executes(ctx -> {
                  addEnableSceneTask(ctx.getSource(), StringArgumentType.getString(ctx, "taskId"));
                  return 1;
                })))
        .then(Commands.literal("remove")
            .then(Commands.argument("taskId", StringArgumentType.string())
                .executes(ctx -> {
                  removeEnableSceneTask(ctx.getSource(), StringArgumentType.getString(ctx, "taskId"));
                  return 1;
                })));
  }

  // ======================== get 命令树构建 ========================

  private static LiteralArgumentBuilder<CommandSourceStack> getSpawnPos() {
    return Commands.literal("spawnPos")
        .executes(ctx -> {
          sendGetFeedback(ctx.getSource(), "spawnPos", "Not support this anymore!");
          return 1;
        });
  }

  private static LiteralArgumentBuilder<CommandSourceStack> getSpectatorSpawnPos() {
    return Commands.literal("spectatorSpawnPos")
        .executes(ctx -> {
          AreasWorldComponent a = AreasWorldComponent.KEY.get(ctx.getSource().getLevel());
          sendGetFeedback(ctx.getSource(), "spectatorSpawnPos", formatPosWithOrientation(a.getSpectatorSpawnPos()));
          return 1;
        });
  }

  private static LiteralArgumentBuilder<CommandSourceStack> buildGetAABB(
      String name, Function<AreasWorldComponent, AABB> getter) {
    return Commands.literal(name)
        .executes(ctx -> {
          AreasWorldComponent a = AreasWorldComponent.KEY.get(ctx.getSource().getLevel());
          sendGetFeedback(ctx.getSource(), name, formatAABB(getter.apply(a)));
          return 1;
        })
        .then(Commands.literal("min")
            .executes(ctx -> {
              AreasWorldComponent a = AreasWorldComponent.KEY.get(ctx.getSource().getLevel());
              sendGetFeedback(ctx.getSource(), name + ".min", formatAABBMin(getter.apply(a)));
              return 1;
            }))
        .then(Commands.literal("max")
            .executes(ctx -> {
              AreasWorldComponent a = AreasWorldComponent.KEY.get(ctx.getSource().getLevel());
              sendGetFeedback(ctx.getSource(), name + ".max", formatAABBMax(getter.apply(a)));
              return 1;
            }));
  }

  private static LiteralArgumentBuilder<CommandSourceStack> getPlayAreaOffset() {
    return Commands.literal("playAreaOffset")
        .executes(ctx -> {
          AreasWorldComponent a = AreasWorldComponent.KEY.get(ctx.getSource().getLevel());
          sendGetFeedback(ctx.getSource(), "playAreaOffset", formatVec3(a.getPlayAreaOffset()));
          return 1;
        });
  }

  private static LiteralArgumentBuilder<CommandSourceStack> getRoomCount() {
    return Commands.literal("roomCount")
        .executes(ctx -> {
          AreasWorldComponent a = AreasWorldComponent.KEY.get(ctx.getSource().getLevel());
          sendGetFeedback(ctx.getSource(), "roomCount", String.valueOf(a.getRoomCount()));
          return 1;
        });
  }

  private static LiteralArgumentBuilder<CommandSourceStack> getRoomPositions() {
    return Commands.literal("roomPositions")
        .executes(ctx -> {
          AreasWorldComponent a = AreasWorldComponent.KEY.get(ctx.getSource().getLevel());
          sendGetFeedback(ctx.getSource(), "roomPositions", formatRoomPositions(a.getRoomPositions()));
          return 1;
        })
        .then(Commands.argument("roomId", IntegerArgumentType.integer())
            .executes(ctx -> {
              int id = IntegerArgumentType.getInteger(ctx, "roomId");
              AreasWorldComponent a = AreasWorldComponent.KEY.get(ctx.getSource().getLevel());
              Vec3 pos = a.getRoomPositions().get(id);
              if (pos == null) {
                ctx.getSource().sendFailure(Component.translatable("sre.auto.9ca57e61a412").append(String.valueOf(id)).append(Component.translatable("sre.auto.2f75e93e2042")));
              } else {
                sendGetFeedback(ctx.getSource(), "roomPositions." + id, formatVec3(pos));
              }
              return 1;
            }));
  }

  private static LiteralArgumentBuilder<CommandSourceStack> buildGetSimple(
      String name, Function<AreasWorldComponent, String> valueGetter) {
    return Commands.literal(name)
        .executes(ctx -> {
          AreasWorldComponent a = AreasWorldComponent.KEY.get(ctx.getSource().getLevel());
          sendGetFeedback(ctx.getSource(), name, valueGetter.apply(a));
          return 1;
        });
  }

  /** 生成 disabled / enabled / forced 这类「集合 + contains 查询」的 get 子树。 */
  private static LiteralArgumentBuilder<CommandSourceStack> buildGetStringSet(String name,
      Function<AreasSettings, HashSet<String>> getter, String idArgName) {
    return Commands.literal(name)
        .executes(ctx -> {
          AreasSettings settings = areasOf(ctx.getSource()).areasSettings;
          sendGetFeedback(ctx.getSource(), name, formatDisabledTasks(settingsOf(settings, getter)));
          return 1;
        })
        .then(Commands.argument(idArgName, StringArgumentType.string())
            .executes(ctx -> {
              String id = StringArgumentType.getString(ctx, idArgName);
              Set<String> values = settingsOf(areasOf(ctx.getSource()).areasSettings, getter);
              boolean has = values != null && values.contains(id);
              sendGetFeedback(ctx.getSource(), name + ".contains(" + id + ")", String.valueOf(has));
              return 1;
            }));
  }

  private static LiteralArgumentBuilder<CommandSourceStack> getDisabledTasks() {
    return buildGetStringSet("disabledTasks", s -> s.disabledTasks, "taskId");
  }

  private static LiteralArgumentBuilder<CommandSourceStack> getDisabledRoles() {
    return buildGetStringSet("disabledRoles", s -> s.disabledRoles, "roleId");
  }

  private static LiteralArgumentBuilder<CommandSourceStack> getDisabledModifiers() {
    return buildGetStringSet("disabledModifiers", s -> s.disabledModifiers, "roleId");
  }

  private static LiteralArgumentBuilder<CommandSourceStack> getEnabledRoles() {
    return buildGetStringSet("enabledRoles", s -> s.enabledRoles, "roleId");
  }

  private static LiteralArgumentBuilder<CommandSourceStack> getEnabledModifiers() {
    return buildGetStringSet("enabledModifiers", s -> s.enabledModifiers, "roleId");
  }

  private static LiteralArgumentBuilder<CommandSourceStack> getForcedRoles() {
    return buildGetStringSet("forcedRoles", s -> s.forcedRoles, "roleId");
  }

  private static LiteralArgumentBuilder<CommandSourceStack> getForcedModifiers() {
    return buildGetStringSet("forcedModifiers", s -> s.forcedModifiers, "roleId");
  }

  private static LiteralArgumentBuilder<CommandSourceStack> getEnableSceneTask() {
    return Commands.literal("enableSceneTask")
        .executes(ctx -> {
          AreasWorldComponent a = AreasWorldComponent.KEY.get(ctx.getSource().getLevel());
          sendGetFeedback(ctx.getSource(), "enableSceneTask",
              formatDisabledTasks(a.areasSettings == null ? new HashSet<>() : a.areasSettings.enableSceneTask));
          return 1;
        })
        .then(Commands.argument("taskId", StringArgumentType.string())
            .executes(ctx -> {
              String taskId = StringArgumentType.getString(ctx, "taskId");
              AreasWorldComponent a = AreasWorldComponent.KEY.get(ctx.getSource().getLevel());
              boolean has = a.areasSettings != null && a.areasSettings.enableSceneTask != null
                  && a.areasSettings.enableSceneTask.contains(taskId);
              sendGetFeedback(ctx.getSource(), "enableSceneTask.contains(" + taskId + ")", String.valueOf(has));
              return 1;
            }));
  }
}
