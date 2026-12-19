package io.wifi.starrailexpress.game.modes.doors;

import io.wifi.starrailexpress.api.CustomWinnerRoleInterface;
import io.wifi.starrailexpress.api.GameMode;
import io.wifi.starrailexpress.api.RoleTeam;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREGameRoundEndComponent;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.event.AllowGameInitialize;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.MapManager;
import io.wifi.starrailexpress.game.ServerTaskInfoClasses;
import io.wifi.starrailexpress.game.modes.SREMurderGameMode;
import io.wifi.starrailexpress.game.modes.ProceduralMapPlacement;
import io.wifi.starrailexpress.game.modes.doors.container.DoorClosetManager;
import io.wifi.starrailexpress.game.modes.doors.economy.DoorJeffShopManager;
import io.wifi.starrailexpress.game.modes.doors.item.DoorConsumableItem;
import io.wifi.starrailexpress.game.modes.doors.item.DoorDirectorToolItem;
import io.wifi.starrailexpress.game.modes.doors.item.DoorItems;
import io.wifi.starrailexpress.game.modes.doors.killer.AbstractDoorKillerRole;
import io.wifi.starrailexpress.game.modes.doors.killer.DoorKillerDirector;
import io.wifi.starrailexpress.game.modes.doors.killer.DoorKillerRoles;
import io.wifi.starrailexpress.game.modes.doors.map.DoorMapConfig;
import io.wifi.starrailexpress.game.modes.doors.map.DoorMapManager;
import io.wifi.starrailexpress.game.modes.doors.map.DoorProceduralBuildTask;
import io.wifi.starrailexpress.game.modes.doors.network.DoorStateS2CPayload;
import io.wifi.starrailexpress.mapsystem.MapPackageLoader;
import io.wifi.starrailexpress.scenery.server.SceneLibrary;
import io.wifi.starrailexpress.game.utils.RoleInstance;
import io.wifi.starrailexpress.network.original.AnnounceWelcomePayload;
import io.wifi.starrailexpress.rules.DropRules;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.harpymodloader.commands.RoleCountManager;
import org.agmas.harpymodloader.config.HarpyModLoaderConfig;
import org.agmas.harpymodloader.events.ModdedRoleAssigned;
import org.agmas.harpymodloader.modded_murder.RoleAssignmentPool;
import org.agmas.noellesroles.role.ModRoles;

import java.util.*;

/**
 * Door 模式（诡门酒店）：
 * - 100 关滑动窗口程序化酒店 + Void 落后惩罚
 * - 8 大双态特殊杀手（暗影导演 + 实体降临）与多重灵核
 * - 好人保留原版平民/警长/非独立胜利中立（屏蔽独立获胜中立）
 * - 低 SAN 最高降低 50% 移速 + 双类柜体与实体商店
 */
public final class SREDoorGameMode extends GameMode {
    /** 程序化酒店落点：固定落「很远的负 X、Z 避开 ±5000」的专属坐标带，与轮椅大战等程序化地图互不重叠。 */
    public static final BlockPos PROCEDURAL_ORIGIN = ProceduralMapPlacement.DOOR_HOTEL_ORIGIN;
    private static final int DEFAULT_TIME_MINUTES = 25;
    private static final int MIN_PLAYER_COUNT = 2;
    private static final int SURVIVOR_STARTING_COINS = 35;
    private static final int KILLER_STARTING_COINS = 60;

    private static volatile SREDoorGameMode activeInstance;

    private DoorMapManager mapManager;
    private DoorScalingProfile activeProfile = DoorScalingProfile.forPlayerCount(12);
    private int pendingPlayerCount = -1;
    private final DoorClosetManager closetManager = new DoorClosetManager();
    private final DoorKillerDirector killerDirector = new DoorKillerDirector();
    private DoorMapConfig.AreasBackup backupAreas;
    private boolean savedNaturalRegen = true;
    private boolean hasNaturalRegenBackup = false;
    private boolean roundEnding = false;

    public static final float MOOD_TASK_SPEED_MULTIPLIER = 1.5f;

    public static int scaleMoodTaskDuration(int baseDuration, float speedMultiplier) {
        if (baseDuration <= 0 || speedMultiplier <= 1.0f) {
            return baseDuration;
        }
        return Math.max(1, Math.round(baseDuration / speedMultiplier));
    }

    public SREDoorGameMode(ResourceLocation identifier) {
        super(identifier, DEFAULT_TIME_MINUTES, MIN_PLAYER_COUNT);
    }

    public static DoorMapManager activeMapManager() {
        return activeInstance != null ? activeInstance.mapManager : null;
    }

    /**
     * 好人在酒店内完成日常室内任务（跑步机/餐盘进食/饮品/睡床等）时发放 +12 金币客房探索津贴。
     */
    public static void onSurvivorTaskCompleted(ServerPlayer sp) {
        if (sp == null || activeInstance == null) return;
        SREGameWorldComponent game = SREGameWorldComponent.KEY.maybeGet(sp.level()).orElse(null);
        if (game == null || !game.isRunning() || !(game.getGameMode() instanceof SREDoorGameMode)) return;
        if (!GameUtils.isPlayerAliveAndSurvival(sp) || DoorKillerRoles.isDoorKiller(game.getRole(sp))) return;
        SREPlayerShopComponent.KEY.get(sp).addToBalance(12);
        sp.displayClientMessage(Component.translatable("message.sre.door_mode.task_coin_bonus", 12)
                .withStyle(ChatFormatting.GOLD), true);
    }

    public DoorScalingProfile getActiveProfile() {
        return activeProfile;
    }

    public DoorScalingProfile resolveOpeningScalingProfile(ServerLevel world) {
        int count = pendingPlayerCount;
        if (count <= 0 && world != null) {
            int ready = GameUtils.getReadyPlayerCount(world);
            count = ready > 0 ? ready : GameUtils.getParticipatingPlayerCount(world);
            if (count <= 0) {
                count = world.players().size();
            }
        }
        return DoorScalingProfile.forPlayerCount(Math.max(2, count));
    }

    public DoorClosetManager getClosetManager() {
        return closetManager;
    }

    public DoorKillerDirector getKillerDirector() {
        return killerDirector;
    }

    public void applyDoorMapContext(ServerLevel world, AreasWorldComponent areas, DoorMapManager manager) {
        if (this.backupAreas == null) {
            this.backupAreas = DoorMapConfig.AreasBackup.capture(areas);
        }
        this.mapManager = manager;
        if (areas == null || world == null) {
            return;
        }
        if (DoorMapConfig.hasCustomOverrideOnDisk(world.getServer())) {
            MapManager.loadMap(world, DoorMapConfig.MAP_ID);
        } else if (DoorMapConfig.isBuiltInId(areas.mapName)) {
            // 已手动切换为 door_hotel 时保留服主自定义调优，仅清理遗留场景绑定；否则整包替换阻断旧图效果继承
            if (areas.areasSettings == null) {
                areas.areasSettings = DoorMapConfig.createDefaultSettings();
            }
            SceneLibrary.clearScene(areas);
            MapPackageLoader.clearDimension(world);
        } else {
            DoorMapConfig.applyBuiltInMap(world);
        }
        // 所有房间 / 复活出生点统一登记为 Door 酒店出生点，避免沿用上一张地图的房间坐标
        DoorMapConfig.applyDoorSpawnAnchor(areas, manager.resolveSpawnPoint());
    }

    /**
     * 过滤 Door 模式的中立角色池：屏蔽独立获胜中立。
     */
    public static boolean isAllowedDoorNeutralRole(SRERole role) {
        if (role == null || Harpymodloader.VANNILA_ROLES.contains(role) || role == TMMRoles.CIVILIAN) {
            return false;
        }
        return isAllowedDoorNeutralFlags(
                role.isIndependentWinNeutral(),
                role instanceof CustomWinnerRoleInterface,
                role.canUseKiller(),
                role.isInnocent(),
                role.isOtherModeRole(),
                role.isNeutrals() || role.isNeutralForInnocent() || role.isNeutralForKiller()
        );
    }

    public static boolean isAllowedDoorNeutralFlags(boolean independentWin, boolean customWinner,
                                                    boolean canUseKiller, boolean isInnocent,
                                                    boolean otherModeRole, boolean hasNeutralAffiliation) {
        if (independentWin || customWinner || canUseKiller || isInnocent || otherModeRole) {
            return false;
        }
        return hasNeutralAffiliation;
    }

    public static void registerEvents() {
        DoorCombatManager.registerEvents();

        AllowGameInitialize.EVENT.register((level, mode, players) -> {
            if (mode instanceof SREDoorGameMode doorMode) {
                doorMode.pendingPlayerCount = players != null ? players.size() : -1;
            }
            return true;
        });

        UseBlockCallback.EVENT.register((player, world, hand, hitResult) -> {
            if (world.isClientSide || hand != InteractionHand.MAIN_HAND || !(player instanceof ServerPlayer sp)) {
                return InteractionResult.PASS;
            }
            SREGameWorldComponent game = SREGameWorldComponent.KEY.maybeGet(world).orElse(null);
            if (game == null || !game.isRunning() || !(game.getGameMode() instanceof SREDoorGameMode doorMode)) {
                return InteractionResult.PASS;
            }
            if (!GameUtils.isPlayerAliveAndSurvival(sp) || doorMode.mapManager == null) {
                return InteractionResult.PASS;
            }
            ServerLevel serverLevel = sp.serverLevel();
            InteractionResult closetRes = doorMode.closetManager.handleBlockUse(
                    serverLevel, sp, hitResult.getBlockPos(), doorMode.mapManager, game);
            if (closetRes != InteractionResult.PASS) {
                return closetRes;
            }
            return doorMode.mapManager.handleBlockUse(serverLevel, sp, hitResult.getBlockPos(), doorMode, game);
        });

        UseEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            if (world.isClientSide || !(player instanceof ServerPlayer sp)) {
                return InteractionResult.PASS;
            }
            InteractionResult shopRes = DoorJeffShopManager.onInteractEntity(sp, entity, hand);
            if (shopRes != InteractionResult.PASS) {
                return shopRes;
            }
            if (entity instanceof ServerPlayer targetPlayer) {
                return DoorConsumableItem.tryBandageTeammate(sp, targetPlayer, hand);
            }
            return InteractionResult.PASS;
        });

        DropRules.canDrop.add(player -> {
            SREGameWorldComponent game = SREGameWorldComponent.KEY.maybeGet(player.level()).orElse(null);
            if (game != null && game.isRunning() && game.getGameMode() instanceof SREDoorGameMode) {
                return !DoorItems.isDirectorTool(player.getMainHandItem());
            }
            // 全局丢弃规则按任一命中放行，非 Doors 对局不能在此授予权限。
            return false;
        });
    }

    @Override
    public boolean usesProceduralMap() {
        return true;
    }

    @Override
    public ServerTaskInfoClasses.ServerTaskInfo createProceduralMapTask(ServerLevel world, AreasWorldComponent areas, int time) {
        return new DoorProceduralBuildTask(world, areas, this, time);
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
     * 本模式自带程序生成的酒店楼层，玩家和旁观者都不在 Areas 游玩区内，
     * 因此不再把旁观者限制在游玩区域里。
     */
    @Override
    public void limitSpectatorPlayer(ServerPlayer player, SREGameWorldComponent gameWorldComponent,
            AreasWorldComponent areas) {
    }

    @Override
    public boolean canHaveMeeting() {
        return false;
    }

    @Override
    public boolean canHaveMeetingVote() {
        return false;
    }

    @Override
    public boolean isPlayerWinning(ServerLevel world, ServerPlayer player, SRERole playerRole,
                                   SREGameRoundEndComponent roundEnd, SREGameWorldComponent gameComponent) {
        if (roundEnd == null || playerRole == null) return false;
        GameUtils.WinStatus status = roundEnd.getWinStatus();
        boolean isKiller = DoorKillerRoles.isDoorKiller(playerRole) || RoleTeam.isKillerTeamReal(playerRole);
        if (status == GameUtils.WinStatus.PASSENGERS) {
            return !isKiller;
        }
        if (status == GameUtils.WinStatus.KILLERS || status == GameUtils.WinStatus.TIME) {
            return isKiller;
        }
        return false;
    }

    @Override
    public boolean shouldRecordPlayerStats() {
        return false;
    }

    @Override
    public boolean hasSafeTime() {
        return true;
    }

    @Override
    public boolean hasMood() {
        return true;
    }

    @Override
    public void initializeGame(ServerLevel serverWorld, SREGameWorldComponent gameWorldComponent,
                               List<ServerPlayer> players) {
        activeInstance = this;
        roundEnding = false;
        activeProfile = DoorScalingProfile.forPlayerCount(players.size());
        pendingPlayerCount = -1;
        closetManager.clear();
        killerDirector.clear(serverWorld);
        DoorJeffShopManager.resetForNewMatch(activeProfile);
        DoorSanityHandler.clear();
        DoorBlindnessController.clear();
        Harpymodloader.refreshRoles();
        gameWorldComponent.clearRoleMap();

        if (mapManager == null) {
            mapManager = new DoorMapManager(PROCEDURAL_ORIGIN, serverWorld.random.nextLong(), activeProfile);
        } else {
            mapManager.setScalingProfile(activeProfile);
        }

        // 关闭自然回血以支撑 20 HP 混合承伤机制
        GameRules.BooleanValue regenRule = serverWorld.getGameRules().getRule(GameRules.RULE_NATURAL_REGENERATION);
        savedNaturalRegen = regenRule.get();
        hasNaturalRegenBackup = true;
        regenRule.set(false, serverWorld.getServer());

        Map<Player, SRERole> assignments = assignDoorRoles(serverWorld, players, activeProfile);
        int killerCount = (int) assignments.values().stream().filter(DoorKillerRoles::isDoorKiller).count();
        int coreCount = activeProfile.computeCoresPerKiller(killerCount);

        for (Map.Entry<Player, SRERole> entry : assignments.entrySet()) {
            Player p = entry.getKey();
            SRERole role = entry.getValue() != null ? entry.getValue() : TMMRoles.CIVILIAN;
            gameWorldComponent.addRole(p, role, false);
        }
        gameWorldComponent.syncRolesNow();

        // 开局出生点与房间锚点统一取 Door 酒店入口：往后复生 / 回房间也落在这里
        BlockPos spawnPos = mapManager.resolveSpawnPoint();
        DoorMapConfig.applyDoorSpawnAnchor(AreasWorldComponent.KEY.get(serverWorld), spawnPos);

        for (ServerPlayer player : players) {
            SRERole role = gameWorldComponent.getRole(player);
            if (role == null) role = TMMRoles.CIVILIAN;
            boolean isKiller = DoorKillerRoles.isDoorKiller(role);

            player.setGameMode(GameType.ADVENTURE);
            player.setHealth(player.getMaxHealth());
            player.getInventory().clearContent();

            if (isKiller && role instanceof AbstractDoorKillerRole doorKillerRole) {
                for (ItemStack item : doorKillerRole.getDefaultItems()) {
                    player.getInventory().add(item.copy());
                }
                SREPlayerShopComponent.KEY.get(player).setBalance(KILLER_STARTING_COINS);
                killerDirector.initKiller(player, doorKillerRole.getKillerType(), coreCount);
                ServerPlayNetworking.send(player, new AnnounceWelcomePayload(
                        role.identifier().toString(), killerCount, players.size() - killerCount));
            } else {
                SREPlayerShopComponent.KEY.get(player).setBalance(SURVIVOR_STARTING_COINS);
                ModdedRoleAssigned.EVENT.invoker().assignModdedRole(player, role);
                ServerPlayNetworking.send(player, new AnnounceWelcomePayload(
                        role.identifier().toString(), killerCount, players.size() - killerCount));
            }

            player.teleportTo(serverWorld, spawnPos.getX() + 0.5, spawnPos.getY() + 0.1, spawnPos.getZ() + 0.5,
                    Set.of(), 0f, 0f);
        }

        int modifierCount = (int) ((float) players.size() * HarpyModLoaderConfig.HANDLER.instance().modifierMultiplier);
        SREMurderGameMode.assignModifiers(modifierCount, serverWorld, gameWorldComponent, players);

        Harpymodloader.clearAllForcedRoles();
        Harpymodloader.clearAllForcedModifiers();
        broadcastStateToAll(serverWorld, gameWorldComponent);
        Component summary = Component.translatable(
                "message.sre.door_mode.match_profile",
                players.size(),
                killerCount,
                killerCount * coreCount,
                activeProfile.voidLagThreshold(),
                activeProfile.wardrobeCapacity()
        ).withStyle(ChatFormatting.GOLD);
        for (ServerPlayer player : players) {
            player.sendSystemMessage(summary);
        }
    }

    private Map<Player, SRERole> assignDoorRoles(ServerLevel serverWorld, List<ServerPlayer> players,
                                                 DoorScalingProfile profile) {
        Map<Player, SRERole> result = new HashMap<>();
        int total = players.size();
        Integer extKillerOverride = io.wifi.starrailexpress.event.GameplayExtensionEvents.KILLER_COUNT_OVERRIDE
                .invoker().get(total);
        int rawDesiredKillers;
        if (extKillerOverride != null) {
            rawDesiredKillers = extKillerOverride;
        } else if (RoleCountManager.forcedKillerCount >= 0) {
            rawDesiredKillers = RoleCountManager.forcedKillerCount;
        } else {
            rawDesiredKillers = profile.recommendedKillers();
        }
        int desiredKillers = Math.max(1, Math.min(DoorKillerRoles.ALL_DOOR_KILLERS.size(), rawDesiredKillers));
        if (total >= 2 && desiredKillers >= total) {
            desiredKillers = total - 1;
        }

        List<AbstractDoorKillerRole> availableKillers = new ArrayList<>(DoorKillerRoles.ALL_DOOR_KILLERS);
        Collections.shuffle(availableKillers, new Random(serverWorld.random.nextLong()));

        List<ServerPlayer> unassigned = new ArrayList<>();
        List<SRERole> forcedNonKillers = new ArrayList<>();
        int assignedKillers = 0;

        // 1. 优先响应管理员强制职业
        for (ServerPlayer sp : players) {
            SRERole forced = Harpymodloader.FORCED_MODDED_ROLE.get(sp.getUUID());
            if (forced instanceof AbstractDoorKillerRole dk && assignedKillers < desiredKillers) {
                result.put(sp, dk);
                availableKillers.remove(dk);
                assignedKillers++;
            } else if (forced != null && !forced.canUseKiller()) {
                result.put(sp, forced);
                forcedNonKillers.add(forced);
            } else {
                unassigned.add(sp);
            }
        }

        // 2. 从 8 个特殊杀手中不重复抽取补足杀手名额
        Collections.shuffle(unassigned, new Random(serverWorld.random.nextLong()));
        Iterator<ServerPlayer> it = unassigned.iterator();
        while (assignedKillers < desiredKillers && it.hasNext() && !availableKillers.isEmpty()) {
            ServerPlayer sp = it.next();
            it.remove();
            result.put(sp, availableKillers.removeFirst());
            assignedKillers++;
        }

        // 3. 剩余好人名额走原版警长 / 平民 / 非独立胜利中立池
        int remainCount = unassigned.size();
        if (remainCount > 0) {
            int rawVigilantes = RoleCountManager.forcedVigilanteCount >= 0
                    ? RoleCountManager.forcedVigilanteCount
                    : profile.recommendedVigilantes();
            int vigilanteCount = Math.min(remainCount, Math.max(1, rawVigilantes));
            int neutralCount = Math.min(Math.max(0, remainCount - vigilanteCount),
                    RoleCountManager.getNeutralCount(total));

            if (vigilanteCount > 0) {
                Harpymodloader.setRoleMaximum(ModRoles.SHERIFF_ID, 100);
            }
            RoleAssignmentPool emptyKillerPool = RoleAssignmentPool.create("DoorEmptyKiller", r -> false);
            RoleAssignmentPool vigilantePool = RoleAssignmentPool.create("DoorVigilante",
                    role -> !Harpymodloader.VANNILA_ROLES.contains(role)
                            && role.isVigilanteTeam() && !role.isOtherModeRole());
            RoleAssignmentPool neutralsPool = RoleAssignmentPool.create("DoorNeutrals",
                    SREDoorGameMode::isAllowedDoorNeutralRole);
            RoleAssignmentPool civilianPool = RoleAssignmentPool.create("DoorCivilian",
                    role -> !Harpymodloader.VANNILA_ROLES.contains(role)
                            && !role.isOtherModeRole()
                            && !role.isVigilanteTeam()
                            && !role.canUseKiller()
                            && !role.isNeutrals()
                            && role.isInnocent()
                            && role != TMMRoles.CIVILIAN);

            List<RoleInstance> instances = SREMurderGameMode.getAllRoles(
                    0, vigilanteCount, neutralCount, remainCount + forcedNonKillers.size(),
                    forcedNonKillers.size(), emptyKillerPool, neutralsPool, vigilantePool, civilianPool,
                    true, forcedNonKillers);
            List<SRERole> drawn = new ArrayList<>();
            for (RoleInstance ri : instances) {
                if (ri.role() != null && !ri.role().canUseKiller()) {
                    drawn.add(ri.role());
                }
            }
            Collections.shuffle(drawn, new Random(serverWorld.random.nextLong()));
            for (int i = 0; i < unassigned.size(); i++) {
                SRERole role = i < drawn.size() ? drawn.get(i) : TMMRoles.CIVILIAN;
                result.put(unassigned.get(i), role);
            }
        }
        return result;
    }

    @Override
    public void tickServerGameLoop(ServerLevel serverWorld, SREGameWorldComponent gameWorldComponent) {
        super.tickServerGameLoop(serverWorld, gameWorldComponent);
        if (roundEnding || !gameWorldComponent.isRunning() || mapManager == null) {
            return;
        }
        long now = serverWorld.getGameTime();
        mapManager.tick(serverWorld, this, gameWorldComponent);
        closetManager.tick(serverWorld, this);
        killerDirector.tick(serverWorld, this, mapManager, gameWorldComponent);
        DoorJeffShopManager.tickAnimations(serverWorld);

        if (now % 20L == 0L) {
            List<ServerPlayer> killers = collectLivingKillers(serverWorld, gameWorldComponent);
            DoorSanityHandler.tickSecond(serverWorld, gameWorldComponent, mapManager, killers);

            // 杀手每 5 秒被动获得 10 恶念金币
            if ((now / 20L) % 5L == 0L) {
                for (ServerPlayer k : killers) {
                    SREPlayerShopComponent.KEY.get(k).addToBalance(10);
                }
            }

            AreasWorldComponent areas = AreasWorldComponent.KEY.get(serverWorld);
            areas.setPlayArea(mapManager.computeActivePlayArea());
            DoorMapConfig.applyDoorSpawnAnchor(areas, mapManager.resolveSpawnPoint());
            areas.sync();

            broadcastStateToAll(serverWorld, gameWorldComponent);
            checkWinConditions(serverWorld, gameWorldComponent);
        }
    }

    private List<ServerPlayer> collectLivingKillers(ServerLevel level, SREGameWorldComponent game) {
        List<ServerPlayer> out = new ArrayList<>();
        for (ServerPlayer p : level.players()) {
            if (GameUtils.isPlayerAliveAndSurvival(p) && DoorKillerRoles.isDoorKiller(game.getRole(p))) {
                out.add(p);
            }
        }
        return out;
    }

    public boolean triggerDirectorAction(ServerPlayer killer, DoorDirectorToolItem.Action action) {
        if (mapManager == null) return false;
        return killerDirector.handleToolAction(killer.serverLevel(), this, mapManager, killer, action);
    }

    public boolean isDupeDecoy(UUID entityId) {
        return killerDirector.isDupeDecoy(entityId);
    }

    public void popDupeDecoy(ServerLevel level, ServerPlayer shooter, Entity decoy) {
        killerDirector.popDupeDecoy(level, shooter, decoy);
    }

    public void sendVoidAlert(ServerPlayer player) {
        sendClientAlert(player, DoorStateS2CPayload.ALERT_VOID, 35);
    }

    public void sendClientAlert(ServerPlayer player, int alertType, int ticks) {
        if (mapManager == null) return;
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(player.level());
        boolean killer = DoorKillerRoles.isDoorKiller(game.getRole(player));
        boolean manifestedOrNearby = killer
                ? killerDirector.isManifested(player.getUUID())
                : killerDirector.anyManifestedNearby(player);
        boolean hidingFlag = killer
                ? closetManager.isHideKillerAmbushing(player.getUUID())
                : closetManager.isHiding(player.getUUID());
        ServerPlayNetworking.send(player, new DoorStateS2CPayload(
                true,
                mapManager.getHighestOpenedDoor(),
                mapManager.resolvePlayerRoomNumber(player),
                killerDirector.getTotalLivingCores(),
                killerDirector.getMaxTotalCores(),
                manifestedOrNearby,
                alertType,
                ticks,
                hidingFlag,
                player.getHealth(),
                player.getMaxHealth(),
                killer,
                activeProfile.voidLagThreshold()
        ));
    }

    private void broadcastStateToAll(ServerLevel level, SREGameWorldComponent game) {
        int highest = mapManager != null ? mapManager.getHighestOpenedDoor() : 0;
        int cores = killerDirector.getTotalLivingCores();
        int maxCores = killerDirector.getMaxTotalCores();
        int voidThreshold = activeProfile.voidLagThreshold();
        for (ServerPlayer p : level.players()) {
            boolean killer = DoorKillerRoles.isDoorKiller(game.getRole(p));
            int pDoor = mapManager != null ? mapManager.resolvePlayerRoomNumber(p) : 0;
            boolean manifestedOrNearby = killer
                    ? killerDirector.isManifested(p.getUUID())
                    : killerDirector.anyManifestedNearby(p);
            boolean hidingFlag = killer
                    ? closetManager.isHideKillerAmbushing(p.getUUID())
                    : closetManager.isHiding(p.getUUID());
            ServerPlayNetworking.send(p, new DoorStateS2CPayload(
                    true, highest, pDoor, cores, maxCores,
                    manifestedOrNearby,
                    DoorStateS2CPayload.ALERT_NONE, 0,
                    hidingFlag,
                    p.getHealth(), p.getMaxHealth(), killer, voidThreshold
            ));
        }
    }

    public void triggerSurvivorsEscapedWin(ServerLevel level, ServerPlayer finisher) {
        if (roundEnding) return;
        endDoorRound(level, GameUtils.WinStatus.PASSENGERS,
                Component.translatable("game.win.star.door_mode.escaped"),
                Component.translatable("game.win.star.door_mode.escaped_sub", finisher.getName()));
    }

    private void checkWinConditions(ServerLevel level, SREGameWorldComponent game) {
        if (roundEnding) return;

        // 1. 特殊杀手全部死亡 -> 好人获胜
        if (!killerDirector.hasLivingKiller(level)) {
            endDoorRound(level, GameUtils.WinStatus.PASSENGERS,
                    Component.translatable("game.win.star.door_mode.slain"),
                    Component.translatable("game.win.star.door_mode.slain_sub"));
            return;
        }

        // 2. 所有非杀手存活玩家阵亡 -> 杀手获胜
        boolean anyLivingGood = false;
        for (ServerPlayer p : level.players()) {
            if (!GameUtils.isPlayerAliveAndSurvival(p)) continue;
            SRERole role = game.getRole(p);
            if (!DoorKillerRoles.isDoorKiller(role) && !RoleTeam.isKillerTeamReal(role)) {
                anyLivingGood = true;
                break;
            }
        }
        if (!anyLivingGood) {
            endDoorRound(level, GameUtils.WinStatus.KILLERS,
                    Component.translatable("game.win.star.door_mode.killers"),
                    Component.translatable("game.win.star.door_mode.killers_sub"));
            return;
        }

        // 3. 时间耗尽 -> 杀手获胜
        if (!SREGameTimeComponent.KEY.get(level).hasTime()) {
            endDoorRound(level, GameUtils.WinStatus.TIME,
                    Component.translatable("game.win.star.door_mode.timeout"),
                    Component.translatable("game.win.star.door_mode.timeout_sub"));
        }
    }

    private void endDoorRound(ServerLevel level, GameUtils.WinStatus status, Component title, Component sub) {
        roundEnding = true;
        SREGameRoundEndComponent roundEnd = SREGameRoundEndComponent.KEY.get(level);
        roundEnd.CustomWinnerID = "door_mode";
        roundEnd.CustomWinnerTitle = title;
        roundEnd.CustomWinnerSubtitle = sub;
        roundEnd.setWinStatus(status);
        roundEnd.sync();
        GameUtils.stopGame(level);
    }

    @Override
    public void finalizeGame(ServerLevel serverWorld, SREGameWorldComponent gameWorldComponent) {
        if (activeInstance == this) {
            activeInstance = null;
        }
        closetManager.clear();
        killerDirector.clear(serverWorld);
        DoorJeffShopManager.clear();
        DoorSanityHandler.clear();
        DoorBlindnessController.clear();
        if (mapManager != null) {
            mapManager.cleanupAll(serverWorld);
            mapManager = null;
        }
        if (hasNaturalRegenBackup) {
            serverWorld.getGameRules().getRule(GameRules.RULE_NATURAL_REGENERATION)
                    .set(savedNaturalRegen, serverWorld.getServer());
            hasNaturalRegenBackup = false;
        }
        if (backupAreas != null) {
            AreasWorldComponent areas = AreasWorldComponent.KEY.get(serverWorld);
            if (DoorMapConfig.isBuiltInId(backupAreas.originalMapName())) {
                backupAreas.restorePlayAreaOnly(areas);
            } else {
                backupAreas.restore(serverWorld, areas);
            }
            backupAreas = null;
        }
        for (ServerPlayer p : serverWorld.players()) {
            ServerPlayNetworking.send(p, new DoorStateS2CPayload(
                    false, 0, 0, 0, 0, false,
                    DoorStateS2CPayload.ALERT_NONE, 0, false, 20f, 20f, false, 5));
        }
        roundEnding = false;
    }
}
