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

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.tree.LiteralCommandNode;

import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.GameMode;
import io.wifi.starrailexpress.api.SREGameModes;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.ParticipationComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.command.argument.GameModeArgumentType;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.modes.funny.SRERandomGameMode;
import io.wifi.starrailexpress.game.modes.funny.nianshou.NianConfigData;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.noellesroles.game.modes.fourthroom.game.FourthRoomGameManager;

import java.util.List;
import java.util.UUID;
import io.wifi.starrailexpress.game.RoundOverrides;

public class StartCommand {
  public static LiteralCommandNode<CommandSourceStack> START_COMMAND_NODE;

  public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
    START_COMMAND_NODE = dispatcher.register(
        Commands.literal("tmm:start")
            .requires(source -> source.hasPermission(SREConfig.instance().startGameRequiredPermission))
            .then(Commands.argument("gameMode", GameModeArgumentType.gameMode())
                // tmm:start <gameMode> [startTimeInMinutes] — 常规模式，仅准备区域内的玩家加入
                .then(Commands.argument("startTimeInMinutes", IntegerArgumentType.integer(1))
                    .executes(context -> execute(context.getSource(),
                        GameModeArgumentType.getGameModeArgument(context, "gameMode"),
                        IntegerArgumentType.getInteger(context, "startTimeInMinutes"),
                        false)))
                .then(Commands.literal("force_all_players")
                    .then(Commands.argument("startTimeInMinutes", IntegerArgumentType.integer(1))
                        .executes(context -> execute(context.getSource(),
                            GameModeArgumentType.getGameModeArgument(context, "gameMode"),
                            IntegerArgumentType.getInteger(context, "startTimeInMinutes"),
                            true)))
                    .executes(context -> {
                      GameMode gameMode = GameModeArgumentType.getGameModeArgument(context, "gameMode");
                      return execute(context.getSource(), gameMode, -1, true);
                    }))
                .executes(context -> {
                  GameMode gameMode = GameModeArgumentType.getGameModeArgument(context, "gameMode");
                  return execute(context.getSource(), gameMode, -1, false);
                })));
  }

  private static int execute(CommandSourceStack source, GameMode gameMode, int minutes, boolean forceAll) {
    if (SREGameWorldComponent.KEY.get(source.getLevel()).isRunning()) {
      source.sendFailure(Component.translatable("game.start_error.game_running"));
      return -1;
    }
    if (gameMode.identifier.equals(org.agmas.noellesroles.game.modes.echo.EchoBootstrap.ID) && minutes >= 0) {
      source.sendFailure(Component.translatable("echo.error.fixed_duration"));
      return -1;
    }

    // 检查当前地图是否支持该游戏模式
    AreasWorldComponent areas = AreasWorldComponent.KEY.get(source.getLevel());
    if (gameMode == SREGameModes.NIANSHOU_MODE) {
      if (areas.mapName != null && !io.wifi.starrailexpress.game.modes.funny.nianshou.NianMaps.allowsCurrent(source.getLevel())) {
        source.sendFailure(Component.translatable("commands.sre.start.error.map_not_supported", gameMode.getName(), areas.mapName));
        return -1;
      }
    } else if (!gameMode.identifier.equals(SREGameModes.MOB_RIOT_MODE_ID)
        && !(gameMode instanceof org.agmas.noellesroles.game.modes.breach.BreachMode)
        && areas.gameModes != null && !areas.gameModes.isEmpty()) {
      // 随机模式按候选池判断：只要地图支持池内至少一个模式即可，
      // 抽取时会优先从地图支持的模式里选（见 SRERandomGameMode.pick）。
      boolean isSupported = gameMode instanceof SRERandomGameMode randomMode
          ? !randomMode.candidatesFor(areas.gameModes).isEmpty()
          : io.wifi.starrailexpress.api.GameModeIds.matchesAny(areas.gameModes,
              gameMode.identifier.toString());
      if (!isSupported) {
        source.sendFailure(Component.translatable("commands.sre.start.error.map_not_supported",
            gameMode.getName(), areas.mapName != null ? areas.mapName : "unknown"));
        return -1;
      }
    }
    if (gameMode.identifier.equals(SREGameModes.MOB_RIOT_MODE_ID)
        && !io.wifi.starrailexpress.game.modes.funny.mob.MobRiotRules.isCurrentMapEligible(areas)) {
      source.sendFailure(Component.translatable("commands.sre.start.error.mob_riot_map",
          areas.mapName != null ? areas.mapName : "unknown", gameMode.getName()));
      return -1;
    }
    // 轮椅模式只能开在轮椅地图池里的地图上（地图配置需显式声明 chair_wheel_race）
    if (gameMode.identifier.equals(org.agmas.noellesroles.game.modes.ChairWheelRaceGame.identifier)) {
      var chairMapError = org.agmas.noellesroles.game.modes.ChairWheelRaceGame.checkCurrentMap(source.getLevel());
      if (chairMapError.isPresent()) {
        source.sendFailure(chairMapError.get());
        return -1;
      }
    }
    int startMinutes = minutes;
    if (gameMode == SREGameModes.FOURTH_ROOM) {
      int requestedPlayers = minutes >= 0 ? minutes : 8;
      FourthRoomGameManager.setRequestedPlayerCount(source.getLevel(), requestedPlayers);
      startMinutes = gameMode.defaultStartTime;
    } else if (gameMode == SREGameModes.NIANSHOU_MODE) {
      var settings = NianConfigData.get(source.getServer()).settings();
      startMinutes = settings.startMinutes(minutes, RoundOverrides.minutes());
      if (startMinutes > Integer.MAX_VALUE / GameConstants.getInTicks(1, 0)) {
        source.sendFailure(Component.translatable("screen.sre.nianconfig.error.minutes"));
        return -1;
      }
      if ((long) startMinutes * 60 <= SREConfig.instance().safeTimeCooldown) {
        source.sendFailure(Component.translatable("screen.sre.nianconfig.error.safety", SREConfig.instance().safeTimeCooldown));
        return -1;
      }
    }

    // forceAll: 将所有参与中的玩家（未准备/opt-out 的除外）强制纳入就绪列表，
    // 使其无论身处何地都能加入游戏
    if (forceAll) {
      ParticipationComponent participation = ParticipationComponent.KEY.get(source.getLevel());
      List<ServerPlayer> allPlayers = source.getLevel().getServer().getPlayerList().getPlayers();
      List<UUID> forcedReady = allPlayers.stream()
          .filter(participation::isParticipating)
          .map(ServerPlayer::getUUID)
          .toList();
      GameUtils.setForcedReadyPlayers(forcedReady);
    }

    final int resolvedStartMinutes = startMinutes;
    if (gameMode != SREGameModes.MURDER) {
      if (!Harpymodloader.officialVerify) {
        source.sendFailure(Component.translatable("game.start_error.credit"));
        return 0;
      }
    }
    if (gameMode == SREGameModes.LOOSE_ENDS) {
      GameUtils.startGame(source.getLevel(), gameMode,
          resolvedStartMinutes >= 0
          ? GameConstants.getInTicks(resolvedStartMinutes, 0)
          : RoundOverrides.resolveStartTicks(gameMode.defaultStartTime));
      source.sendSuccess(
          () -> Component.translatable("commands.sre.start", gameMode.toString(), resolvedStartMinutes)
              .withStyle(style -> style.withColor(0x00FF00)),
          true);
      return 1;
    } else {
      GameUtils.startGame(source.getLevel(), gameMode,
          resolvedStartMinutes >= 0
          ? GameConstants.getInTicks(resolvedStartMinutes, 0)
          : RoundOverrides.resolveStartTicks(gameMode.defaultStartTime));
      source.sendSuccess(
          () -> Component.translatable("commands.sre.start", gameMode.toString(), resolvedStartMinutes)
              .withStyle(style -> style.withColor(0x00FF00)),
          true);
      return 1;
    }
  }
}