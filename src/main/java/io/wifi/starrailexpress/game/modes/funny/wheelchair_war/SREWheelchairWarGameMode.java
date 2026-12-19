package io.wifi.starrailexpress.game.modes.funny.wheelchair_war;

import io.wifi.starrailexpress.api.GameMode;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREGameRoundEndComponent;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.event.AllowPlayerDeathWithKiller;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.ServerTaskInfoClasses;
import io.wifi.starrailexpress.game.modes.ProceduralMapPlacement;
import io.wifi.starrailexpress.game.roles.SpecialGameModeRoles;
import io.wifi.starrailexpress.network.original.AnnounceWelcomePayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.harpymodloader.events.ModdedRoleAssigned;
import org.agmas.noellesroles.content.entity.WheelchairEntity;

import java.util.*;

/**
 * 轮椅大战模式（搜打撤）：
 * - 截断原地图加载，清空并生成程序化 3D 迷宫与遗迹容器
 * - 根据人数自动划分单人/双人/三人赛，队友蓝框/敌人红框
 * - 局前通过战备仓库与战备背包整备，局中搜索普通箱子/炸开保险箱并从撤离点带出战利品
 */
public final class SREWheelchairWarGameMode extends GameMode {
    private static final int DEFAULT_TIME_IN_MINUTES = 12;
    private static final int MIN_PLAYER_COUNT = 2;
    private static final int STARTING_COINS = 150;
    private static final int EXTRACTION_TICKS = 100; // 5 秒撤离读条
    private static final double EXTRACTION_RADIUS_SQ = 2.8D * 2.8D;

    private AABB mapBounds;
    private final List<BlockPos> spawnPoints = new ArrayList<>();
    private final List<BlockPos> extractionPoints = new ArrayList<>();
    private final Map<UUID, Integer> extractionProgress = new HashMap<>();
    private final Set<UUID> extractedPlayers = new HashSet<>();
    private int initialTeamCount = 0;
    private boolean roundEnding = false;

    public SREWheelchairWarGameMode(ResourceLocation identifier) {
        super(identifier, DEFAULT_TIME_IN_MINUTES, MIN_PLAYER_COUNT);
    }

    public static void registerEvents() {
        // 组队保护：轮椅大战中禁止同队玩家互相击杀
        AllowPlayerDeathWithKiller.EVENT.register((player, killer, deathReason) -> {
            if (killer == null || player == null) return true;
            SREGameWorldComponent game = SREGameWorldComponent.KEY.maybeGet(player.level()).orElse(null);
            if (game != null && game.isRunning() && game.getGameMode() instanceof SREWheelchairWarGameMode) {
                return !WheelchairWarTeamManager.isSameTeam(player.getUUID(), killer.getUUID());
            }
            return true;
        });
    }

    @Override
    public boolean usesProceduralMap() {
        return true;
    }

    @Override
    public ServerTaskInfoClasses.ServerTaskInfo createProceduralMapTask(ServerLevel world, AreasWorldComponent areas, int time) {
        return new ProceduralMazeBuildTask(world, areas, this, time);
    }

    void onProceduralMapBuilt(AABB bounds, List<BlockPos> spawns, List<BlockPos> extractions) {
        this.mapBounds = bounds;
        this.spawnPoints.clear();
        this.spawnPoints.addAll(spawns);
        this.extractionPoints.clear();
        this.extractionPoints.addAll(extractions);
    }

    @Override
    public boolean enableEnvironmentDetection() {
        return false;
    }

    @Override
    public boolean enablePlayAreaDetections() {
        return false;
    }

    /**
     * 本模式自带程序生成的地图，玩家和旁观者都不在 Areas 游玩区内，
     * 因此不再把旁观者限制在游玩区域里。
     */
    @Override
    public void limitSpectatorPlayer(ServerPlayer player, SREGameWorldComponent gameWorldComponent,
            AreasWorldComponent areas) {
    }

    @Override
    public boolean hasMood() {
        return false;
    }

    @Override
    public boolean suppressMoodTasks() {
        return true;
    }

    @Override
    public boolean hasSafeTime() {
        return true;
    }

    @Override
    public boolean canHaveMeeting() {
        return false;
    }

    @Override
    public boolean shouldRecordPlayerStats() {
        return false;
    }

    @Override
    public boolean canAllPeopleSeeTime() {
        return true;
    }

    @Override
    public void initializeGame(ServerLevel serverWorld, SREGameWorldComponent gameWorldComponent,
                               List<ServerPlayer> players) {
        roundEnding = false;
        extractionProgress.clear();
        extractedPlayers.clear();

        gameWorldComponent.clearRoleMap();
        for (ServerPlayer player : players) {
            gameWorldComponent.addRole(player, SpecialGameModeRoles.WHEELCHAIR_ENGINEER, false);
        }
        gameWorldComponent.syncRolesNow();

        WheelchairWarTeamManager.setupRound(serverWorld, players);
        initialTeamCount = Math.max(1, WheelchairWarTeamManager.getTeamCount());

        int teamSize = WheelchairWarTeamManager.teamSizeForPlayerCount(players.size());
        Component modeNotice = Component.translatable("message.sre.wheelchair_war.team_mode",
                teamSize == 1 ? Component.translatable("message.sre.wheelchair_war.mode_solo")
                        : teamSize == 2 ? Component.translatable("message.sre.wheelchair_war.mode_duo")
                        : Component.translatable("message.sre.wheelchair_war.mode_trio"))
                .withStyle(ChatFormatting.GOLD);

        for (ServerPlayer player : players) {
            SRERole role = gameWorldComponent.getRole(player);
            if (role != null) {
                ModdedRoleAssigned.EVENT.invoker().assignModdedRole(player, role);
                ServerPlayNetworking.send(player,
                        new AnnounceWelcomePayload(role.identifier().toString(), -1, -1));
            }
            SREPlayerShopComponent.KEY.get(player).setBalance(STARTING_COINS);

            // 清理基础初始化发放的列车钥匙/信件，改为发放职业默认物品 + 战备背包带入物资
            player.getInventory().clearContent();
            if (role != null) {
                for (ItemStack def : role.getDefaultItems()) {
                    if (!def.isEmpty()) {
                        player.getInventory().add(def.copy());
                    }
                }
            }
            WheelchairWarStashManager.deployBackpackToGame(player);

            int teamId = WheelchairWarTeamManager.getTeamId(player.getUUID());
            BlockPos spawn = resolveTeamSpawn(teamId);
            player.setGameMode(GameType.ADVENTURE);
            player.teleportTo(serverWorld, spawn.getX() + 0.5, spawn.getY() + 0.5, spawn.getZ() + 0.5,
                    Set.of(), player.getYRot(), player.getXRot());
            player.displayClientMessage(modeNotice, false);
        }
    }

    private BlockPos resolveTeamSpawn(int teamId) {
        if (!spawnPoints.isEmpty()) {
            int idx = Math.floorMod(teamId, spawnPoints.size());
            return spawnPoints.get(idx);
        }
        // 兜底：直接落到「很远的负 X」专属坐标带上十字干道的中心，绝不回退到正常游玩区原点。
        return ProceduralMapPlacement.WHEELCHAIR_WAR_ORIGIN.offset(
                ProceduralMazeGenerator.DEFAULT_SIZE_X / 2,
                2,
                ProceduralMazeGenerator.DEFAULT_SIZE_Z / 2);
    }

    @Override
    public void tickServerGameLoop(ServerLevel serverWorld, SREGameWorldComponent gameWorldComponent) {
        super.tickServerGameLoop(serverWorld, gameWorldComponent);
        if (roundEnding) {
            return;
        }
        WheelchairWarRuinManager.tick(serverWorld);
        emitExtractionParticles(serverWorld);
        tickExtractions(serverWorld);
        checkRoundEnd(serverWorld, gameWorldComponent);
    }

    private void emitExtractionParticles(ServerLevel level) {
        if (level.getGameTime() % 10 != 0) return;
        for (BlockPos pos : extractionPoints) {
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER,
                    pos.getX() + 0.5, pos.getY() + 1.5, pos.getZ() + 0.5,
                    8, 0.8, 1.5, 0.8, 0.02);
        }
    }

    private void tickExtractions(ServerLevel level) {
        for (ServerPlayer player : level.players()) {
            if (!GameUtils.isPlayerAliveAndSurvival(player)) {
                extractionProgress.remove(player.getUUID());
                continue;
            }
            boolean inZone = false;
            for (BlockPos pos : extractionPoints) {
                if (player.position().distanceToSqr(Vec3.atCenterOf(pos)) <= EXTRACTION_RADIUS_SQ) {
                    inZone = true;
                    break;
                }
            }
            if (!inZone) {
                extractionProgress.remove(player.getUUID());
                continue;
            }
            int ticks = extractionProgress.getOrDefault(player.getUUID(), 0) + 1;
            if (ticks >= EXTRACTION_TICKS) {
                extractionProgress.remove(player.getUUID());
                extractPlayer(level, player);
            } else {
                extractionProgress.put(player.getUUID(), ticks);
                if (ticks % 10 == 0) {
                    int remainSec = Math.max(1, (EXTRACTION_TICKS - ticks + 19) / 20);
                    player.displayClientMessage(
                            Component.translatable("message.sre.wheelchair_war.extracting", remainSec)
                                    .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD),
                            true);
                }
            }
        }
    }

    private void extractPlayer(ServerLevel level, ServerPlayer player) {
        extractedPlayers.add(player.getUUID());
        player.stopRiding();
        WheelchairWarStashManager.extractFromGame(player);
        player.setGameMode(GameType.SPECTATOR);
        GameUtils.normalizeSpectatorFlightAbilities(player);
        level.playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1.0F, 1.2F);
        Component msg = Component.translatable("message.sre.wheelchair_war.player_extracted", player.getName())
                .withStyle(ChatFormatting.GREEN);
        for (ServerPlayer other : level.players()) {
            other.displayClientMessage(msg, false);
        }
    }

    private void checkRoundEnd(ServerLevel level, SREGameWorldComponent gameWorldComponent) {
        boolean timeUp = !SREGameTimeComponent.KEY.get(level).hasTime();
        Set<Integer> aliveTeams = WheelchairWarTeamManager.getAliveTeamIds(level);
        boolean lastTeamStanding = initialTeamCount > 1 && aliveTeams.size() <= 1;
        boolean noAlivePlayers = aliveTeams.isEmpty();

        if (!timeUp && !lastTeamStanding && !noAlivePlayers) {
            return;
        }
        roundEnding = true;

        // 吃鸡/最后存活队获胜时自动带出其局内战利品；时间耗尽时视为撤离失败（已撤离者保留战利品）
        if (!timeUp && lastTeamStanding) {
            for (ServerPlayer player : level.players()) {
                if (GameUtils.isPlayerAliveAndSurvival(player)) {
                    extractedPlayers.add(player.getUUID());
                    player.stopRiding();
                    WheelchairWarStashManager.extractFromGame(player);
                }
            }
        }

        SREGameRoundEndComponent roundEnd = SREGameRoundEndComponent.KEY.get(level);
        roundEnd.CustomWinnerID = "wheelchair_war";
        roundEnd.CustomWinnerPlayers.clear();
        roundEnd.CustomWinnerPlayers.addAll(extractedPlayers);
        if (!extractedPlayers.isEmpty()) {
            roundEnd.CustomWinnerTitle = Component.translatable("game.win.star.wheelchair_war.extracted");
            roundEnd.CustomWinnerSubtitle = Component.translatable("game.win.star.wheelchair_war.subtitle",
                    extractedPlayers.size());
        } else {
            roundEnd.CustomWinnerTitle = Component.translatable("game.win.star.wheelchair_war.none");
            roundEnd.CustomWinnerSubtitle = Component.translatable("game.win.star.wheelchair_war.none_subtitle");
        }
        roundEnd.setWinStatus(GameUtils.WinStatus.CUSTOM_COMPONENT);
        roundEnd.sync();
        GameUtils.stopGame(level);
    }

    @Override
    public void finalizeGame(ServerLevel serverWorld, SREGameWorldComponent gameWorldComponent) {
        if (mapBounds != null) {
            for (Entity entity : serverWorld.getEntities((Entity) null, mapBounds.inflate(4),
                    e -> e instanceof WheelchairEntity)) {
                entity.discard();
            }
        }
        WheelchairWarRuinManager.clear();
        WheelchairWarTeamManager.clear();
        WheelchairWarTeamManager.syncAll(serverWorld);
        extractionProgress.clear();
        extractedPlayers.clear();
        spawnPoints.clear();
        extractionPoints.clear();
        roundEnding = false;
    }

    @Override
    public boolean isPlayerWinning(ServerLevel world, ServerPlayer player, SRERole playerRole,
                                   SREGameRoundEndComponent roundEnd, SREGameWorldComponent gameComponent) {
        return player != null && extractedPlayers.contains(player.getUUID());
    }
}
