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

package org.agmas.noellesroles.game.modes;
import io.wifi.utils.SreI18n;

import io.wifi.starrailexpress.api.GameMode;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREGameRoundEndComponent;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerAFKComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.ServerTaskInfoClasses;
import net.fabricmc.loader.impl.util.log.Log;
import net.fabricmc.loader.impl.util.log.LogCategory;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import org.agmas.noellesroles.commands.BroadcastCommand;
import org.agmas.noellesroles.content.entity.WheelchairEntity;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModEntities;
import io.wifi.starrailexpress.game.data.MapConfig;
import io.wifi.starrailexpress.game.data.ServerMapConfig;

import java.util.ArrayList;
import java.util.Optional;
import java.util.List;

public class ChairWheelRaceGame extends GameMode {
    public static final ResourceLocation identifier = ResourceLocation.tryBuild("noellesroles", "chair_wheel_race");
    public static final int defaultStartTime = 10;
    public static final int minPlayerCount = 2;
    /** 地图池里随机用的“随机”占位条目 id，与地图投票一致。 */
    private static final String RANDOM_MAP_ID = "random";
    /** 轮椅模式下发给玩家的地图池声明，key 对应 {@code commands.sre.start.error.chair_wheel_race_map.*}。 */
    private static final String MAP_POOL_I18N_KEY = "commands.sre.start.error.chair_wheel_race_map.";

    public ChairWheelRaceGame() {
        super(identifier, defaultStartTime, minPlayerCount);
    }

    /** 游戏模式 path，与地图配置里的 {@code gameModes} 对应。 */
    public static String modePath() {
        return identifier.getPath();
    }

    /**
     * 轮椅模式专属地图池：当前可用地图中，地图配置显式声明支持 {@code chair_wheel_race} 的那一批。
     *
     * <p>
     * 只用 {@link ServerMapConfig#getSelectableMaps(String)} 按模式过滤，不回退到全部地图，
     * 保证轮椅模式只会落在真正为它准备的地图上。
     *
     * @return 可用轮椅地图；没有配置/全部被过滤掉时返回空列表
     */
    public static List<MapConfig.MapEntry> getMapPool(ServerLevel serverLevel) {
        if (serverLevel == null) {
            return List.of();
        }
        List<MapConfig.MapEntry> selectable = ServerMapConfig.getInstance(serverLevel)
                .getSelectableMaps(modePath());
        List<MapConfig.MapEntry> pool = new ArrayList<>();
        for (MapConfig.MapEntry entry : selectable) {
            if (entry == null || entry.id == null || RANDOM_MAP_ID.equals(entry.id)) {
                continue;
            }
            pool.add(entry);
        }
        return pool;
    }

    /**
     * 当前地图是否允许开始轮椅模式。
     *
     * @return 空表示允许；否则是给玩家看的失败原因
     */
    public static Optional<Component> checkCurrentMap(ServerLevel serverLevel) {
        if (serverLevel == null) {
            return Optional.of(Component.translatable(MAP_POOL_I18N_KEY + "none"));
        }
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(serverLevel);
        // 必须显式声明（空列表不算），命名空间写法与旧 path 写法都认。
        boolean declared = areas != null && areas.gameModes != null && !areas.gameModes.isEmpty()
                && io.wifi.starrailexpress.api.GameModeIds.matchesAny(areas.gameModes,
                        identifier.toString());
        if (!declared) {
            return Optional.of(Component.translatable(MAP_POOL_I18N_KEY + "not_declared",
                    currentMapName(areas)));
        }
        List<MapConfig.MapEntry> pool = getMapPool(serverLevel);
        if (pool.isEmpty()) {
            // 已经在地图池里，却因为人数等原因被过滤掉了
            return Optional.of(Component.translatable(MAP_POOL_I18N_KEY
                    + (serverLevel.getServer() == null || serverLevel.getServer().getPlayerCount() < minPlayerCount
                            ? "not_enough_players"
                            : "filtered"),
                    minPlayerCount));
        }
        String currentMap = areas.mapName;
        if (currentMap == null || currentMap.isBlank()) {
            return Optional.of(Component.translatable(MAP_POOL_I18N_KEY + "none"));
        }
        for (MapConfig.MapEntry entry : pool) {
            if (entry.id.equals(currentMap)) {
                return Optional.empty();
            }
        }
        List<String> names = new ArrayList<>();
        for (MapConfig.MapEntry entry : pool) {
            names.add(mapDisplayName(entry));
        }
        return Optional.of(Component.translatable(MAP_POOL_I18N_KEY + "not_in_pool",
                mapDisplayName(currentMap), String.join("、", names)));
    }

    private static String currentMapName(AreasWorldComponent areas) {
        if (areas == null) {
            return "unknown";
        }
        return mapDisplayName(areas.mapName);
    }

    private static String mapDisplayName(AreasWorldComponent areas) {
        return areas == null ? "unknown" : mapDisplayName(areas.mapName);
    }

    private static String mapDisplayName(String mapId) {
        if (mapId == null || mapId.isBlank()) {
            return "unknown";
        }
        if (SRE.SERVER != null) {
            MapConfig.MapEntry entry = ServerMapConfig.getInstance(SRE.SERVER).getMapById(mapId);
            if (entry != null) {
                return mapDisplayName(entry);
            }
        }
        return mapId;
    }

    private static String mapDisplayName(MapConfig.MapEntry entry) {
        if (entry == null) {
            return "unknown";
        }
        if (entry.displayName == null || entry.displayName.isBlank()) {
            return entry.id;
        }
        // 地图 displayName 通常是语言键，解析失败时退回原值
        return Component.translatableWithFallback(entry.displayName, entry.displayName).getString();
    }

    private static void executeFunction(CommandSourceStack source, String function) {
        try {
            source.getServer().getCommands().performPrefixedCommand(source, "function " + function);
        } catch (Exception e) {
            Log.warn(LogCategory.GENERAL, "Failed to execute function: " + function + ", error: " + e.getMessage());
        }
    }

    /** 当前地图不适合轮椅模式时中止本局，并把玩家放回大厅。 */
    private void abortOnUnsupportedMap(ServerLevel serverLevel, SREGameWorldComponent gameWorldComponent) {
        SRE.LOGGER.warn("ChairWheelRace aborted: current map is not in the wheelchair map pool");
        executeFunction(serverLevel.getServer().createCommandSourceStack(), "harpymodloader:chair_wheel_race/over");
        gameWorldComponent.syncRoles();
        GameUtils.stopGame(serverLevel);
    }

    public List<ServerPlayer> isWin = new ArrayList<>();

    @Override
    public void tickServerGameLoop(ServerLevel serverLevel, SREGameWorldComponent gameWorldComponent) {
        // 倒计时逻辑
        if (serverLevel.getGameTime() % 60 == 0) {
            for (ServerPlayer player : serverLevel.players()) {
                SREPlayerAFKComponent.KEY.get(player).updateActivity();
            }
        }
        if (gamePrepareTime > 0) {
            gamePrepareTime--;
            if (gamePrepareTime % 20 == 0) { // 每秒执行一次
                int secondsLeft = gamePrepareTime / 20;
                serverLevel.getServer().getCommands().performPrefixedCommand(
                        serverLevel.getServer().createCommandSourceStack(),
                        "title @a times 5 40 5");
                serverLevel.getServer().getCommands().performPrefixedCommand(
                        serverLevel.getServer().createCommandSourceStack(),
                        SreI18n.tr("sre.auto.deab3b5d8240") + secondsLeft + SreI18n.tr("sre.auto.f15136abfb6b"));
                serverLevel.getServer().getCommands().performPrefixedCommand(
                        serverLevel.getServer().createCommandSourceStack(),
                        SreI18n.tr("sre.auto.6131881bcd21"));
            }
        }

        serverLevel.players().forEach(player -> {
            if (GameUtils.isPlayerAliveAndSurvival(player)) {
                if (player.getVehicle() instanceof WheelchairEntity wheelchairEntity) {
                    BlockPos base = player.getOnPos();
                    boolean onDiamond = false;
                    for (int dy = -3; dy <= 3; dy++) {
                        if (serverLevel.getBlockState(base.above(dy)).is(Blocks.DIAMOND_BLOCK)) {
                            onDiamond = true;
                            break;
                        }
                    }
                    if (onDiamond) {
                        isWin.add(player);
                        player.startRiding(wheelchairEntity);
                        wheelchairEntity.remove(Entity.RemovalReason.DISCARDED);
                        player.setGameMode(GameType.SPECTATOR);
                        serverLevel.players().forEach(op -> {
                            op.playNotifySound(SoundEvents.FIREWORK_ROCKET_SHOOT, SoundSource.PLAYERS, 1.0F, 1.0F);
                            op.playNotifySound(SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.PLAYERS, 1.0F, 1.0F);
                        });
                        Component msg = Component.translatable("announcement.star.wheelgame.win.star.prefix")
                                .withStyle(ChatFormatting.GOLD)
                                .append(Component.translatable("announcement.star.wheelgame.win.star.rank",
                                        player.getScoreboardName(), isWin.indexOf(player) + 1))
                                .withStyle(ChatFormatting.AQUA);
                        serverLevel.players().forEach((o) -> {
                            BroadcastCommand.BroadcastMessage(o, msg);
                        });
                        executeFunction(player.createCommandSourceStack(),
                                "harpymodloader:chair_wheel_race/win");
                    }
                }
            }
        });

        if (!((SREGameTimeComponent) SREGameTimeComponent.KEY.get(serverLevel)).hasTime()
                || isWin.size() >= serverLevel.getPlayers(GameUtils::isPlayerAliveAndSurvival).size()) {
            endGame(serverLevel, gameWorldComponent);
        }
    }

    int gamePrepareTime = 0;

    public void endGame(ServerLevel serverLevel, SREGameWorldComponent gameWorldComponent) {
        var roundComponent = SREGameRoundEndComponent.KEY.get(serverLevel);
        // 必须与 role_name_goals 语言文件里的 game.win.star.chair_wheel_race 完全一致；
        // 旧值曾经拼成 chiar_…，导致语言键查不到而直接把键名当成标题显示。
        roundComponent.CustomWinnerID = "chair_wheel_race";
        // roundComponent
        var player = isWin.isEmpty() ? null : isWin.getFirst();
        roundComponent.CustomWinnerSubtitle = Component.translatable("game.win.star.chair_wheel_race.subtitle");
        roundComponent.CustomWinnerTitle = Component.translatable("game.win.star.chair_wheel_race",
                player == null ? SreI18n.tr("sre.auto.659f01e146d8") : player.getScoreboardName());
        roundComponent.setWinStatus(GameUtils.WinStatus.CUSTOM_COMPONENT);
        roundComponent.sync();
        executeFunction(serverLevel.getServer().createCommandSourceStack(), "harpymodloader:chair_wheel_race/over");
        GameUtils.stopGame(serverLevel);
    }

    @Override
    public void initializeGame(ServerLevel serverLevel, SREGameWorldComponent gameWorldComponent,
            List<ServerPlayer> list) {
        // 兜底：非轮椅地图上绝不开赛，避免没有钻石终点/赛道的地图让本局无法结束
        Optional<Component> mapError = checkCurrentMap(serverLevel);
        if (mapError.isPresent()) {
            for (ServerPlayer player : list) {
                player.displayClientMessage(mapError.get(), false);
            }
            abortOnUnsupportedMap(serverLevel, gameWorldComponent);
            return;
        }
        isWin.clear();
        gamePrepareTime = 20 * 10;
        executeFunction(serverLevel.getServer().createCommandSourceStack(), "harpymodloader:chair_wheel_race/init");
        for (ServerPlayer player : list) {
            player.addEffect(new MobEffectInstance(ModEffects.MOVE_BANED, 20 * 10));
            gameWorldComponent.addRole(player, TMMRoles.DISCOVERY_CIVILIAN, false);
        }
        GameUtils.serverAsynTaskLists.add(new ServerTaskInfoClasses.SchedulerTask(120, () -> {
            for (ServerPlayer player : list) {
                var chair = new WheelchairEntity(ModEntities.WHEELCHAIR, serverLevel);
                chair.setPos(player.getX(), player.getY(), player.getZ());
                serverLevel.addFreshEntity(chair);
                player.startRiding(chair, true);
            }
        }));
        gameWorldComponent.syncRoles();
    }

    public boolean hasMood() {
        return false;
    }

    public boolean hasSafeTime() {
        return false;
    }

    @Override
    public boolean canHaveMeeting() {
        return false;
    }

    @Override
    public boolean isPlayerWinning(ServerLevel world, ServerPlayer player, SRERole playerRole,
            SREGameRoundEndComponent roundEnd, SREGameWorldComponent gameComponent) {
        return false;
    }
}
