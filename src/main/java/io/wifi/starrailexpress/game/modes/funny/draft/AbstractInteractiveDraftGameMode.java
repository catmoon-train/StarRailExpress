package io.wifi.starrailexpress.game.modes.funny.draft;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.backpack.FactionCardForcing;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.cca.SREPlayerTaskComponent;
import io.wifi.starrailexpress.cca.SRERoleWorldComponent;
import io.wifi.starrailexpress.event.OnGameTrueStarted;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.RoundOverrides;
import io.wifi.starrailexpress.game.modes.SREMurderGameMode;
import io.wifi.starrailexpress.game.modes.funny.rotation.RotationVoiceMute;
import io.wifi.starrailexpress.game.roles.SpecialGameModeRoles;
import io.wifi.starrailexpress.game.utils.RoleInstance;
import io.wifi.starrailexpress.network.CloseUiPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.harpymodloader.commands.RoleCountManager;
import org.agmas.harpymodloader.config.HarpyModLoaderConfig;
import org.agmas.harpymodloader.events.ModdedRoleAssigned;
import org.agmas.harpymodloader.modded_murder.ForceTeamInfo.ForceTeamType;
import org.agmas.harpymodloader.modded_murder.ForcedRolePlanner;
import org.agmas.harpymodloader.modded_murder.PlayerRoleWeightManager;
import org.agmas.harpymodloader.modded_murder.RoleAssignmentPool;
import org.agmas.noellesroles.game.roles.killer.navigator.NavigatorRole;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;

import java.util.*;

public abstract class AbstractInteractiveDraftGameMode extends SREMurderGameMode {

    protected static final int DRAFT_SAFE_TIME = 5 * 60 * 20;

    protected boolean isInDraftPhase = false;
    protected long draftTimeout = -1;

    protected AbstractInteractiveDraftGameMode(ResourceLocation identifier) {
        super(identifier, 10, 3);
    }

    @Override
    public boolean hasPreSounds() {
        return true;
    }

    @Override
    public boolean autoTriggerGameTrueStarted() {
        return false;
    }

    protected void prepareDraftPlayers(ServerLevel world, SREGameWorldComponent gameComp, List<ServerPlayer> players) {
        gameComp.clearRoleMap(false);
        SREGameTimeComponent.KEY.get(world).setTimeFrozen(true);
        for (ServerPlayer p : players) {
            gameComp.addRole(p, SpecialGameModeRoles.CUSTOM_PENDING, false);
            p.addEffect(new MobEffectInstance(ModEffects.SAFE_TIME, DRAFT_SAFE_TIME + 40, 10, true, false, false));
            p.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, DRAFT_SAFE_TIME + 40, 10, true, false, false));
            p.addEffect(new MobEffectInstance(ModEffects.MOVE_BANED, DRAFT_SAFE_TIME + 40, 10, true, false, false));
            p.addEffect(new MobEffectInstance(ModEffects.SKILL_BANED, DRAFT_SAFE_TIME + 40, 10, true, false, false));
            p.addEffect(new MobEffectInstance(ModEffects.CCA_FREEZED, DRAFT_SAFE_TIME + 40, 10, true, false, false));
        }
        RotationVoiceMute.apply(world, DRAFT_SAFE_TIME + 40);

        final Random random = new Random(world.getGameTime());
        for (ServerPlayer p : players) {
            if (PlayerRoleWeightManager.ForcePlayerTeam.containsKey(p.getUUID())
                    || FactionCardForcing.hasPending(p.getUUID())) {
                continue;
            }
            var manager = PlayerRoleWeightManager.playerWeights.get(p.getUUID());
            if (manager != null && manager.getStreakCount() >= random.nextInt(4, 7)) {
                int highestWeightType = PlayerRoleWeightManager.getHighestScoredType(p.getUUID());
                if (highestWeightType != manager.getLastAssignedFactionGroup()) {
                    PlayerRoleWeightManager.forceTeam(p.getUUID(), highestWeightType, ForceTeamType.ROLE_WEIGHTS);
                }
            }
        }
    }

    protected List<RoleInstance> buildRoundRoleInstances(ServerLevel world, List<ServerPlayer> players,
            Set<ResourceLocation> bannedRoleIds) {
        int totalPlayers = players.size();
        int killerCount = Math.max(1, RoleCountManager.getKillerCount(totalPlayers));
        int vigilanteCount = Math.max(0, RoleCountManager.getVigilanteCount(totalPlayers));
        int neutralsCount = Math.max(0, RoleCountManager.getNeutralCount(totalPlayers));
        if (vigilanteCount > 0) {
            Harpymodloader.setRoleMaximum(ModRoles.SHERIFF_ID, 100);
        }
        boolean enableCivilianInPool = HarpyModLoaderConfig.HANDLER.instance().enableCivilianInPool;
        if (enableCivilianInPool) {
            Harpymodloader.setRoleMaximum(TMMRoles.CIVILIAN.getIdentifier(), 1);
        }
        Set<ResourceLocation> banned = bannedRoleIds == null ? Set.of() : bannedRoleIds;

        RoleAssignmentPool killerPool = RoleAssignmentPool.create("Killer",
                role -> DraftRoleConstraints.isAllowedInMainDraftPool(role, world, totalPlayers, banned) &&
                        role.canUseKiller() && !role.isNeutrals() && !role.isNeutralForKiller() &&
                        !role.isInnocent() &&
                        role != TMMRoles.CIVILIAN);
        RoleAssignmentPool vigilantePool = RoleAssignmentPool.create("Vigilante",
                role -> DraftRoleConstraints.isAllowedInMainDraftPool(role, world, totalPlayers, banned) &&
                        role.isVigilanteTeam());
        RoleAssignmentPool neutralsPool = RoleAssignmentPool.create("Neutrals",
                role -> DraftRoleConstraints.isAllowedInMainDraftPool(role, world, totalPlayers, banned) &&
                        ((!role.canUseKiller() && !role.isInnocent()) || role.isNeutrals()) &&
                        role != TMMRoles.CIVILIAN);
        RoleAssignmentPool civilianPool = RoleAssignmentPool.create("Civilian",
                role -> DraftRoleConstraints.isAllowedInMainDraftPool(role, world, totalPlayers, banned) &&
                        !role.isVigilanteTeam() &&
                        !role.canUseKiller() &&
                        !role.isNeutrals() &&
                        role.isInnocent() &&
                        (enableCivilianInPool || role != TMMRoles.CIVILIAN));
        civilianPool.ignoreeRoleOccupiedCount = true;

        for (RoleAssignmentPool pool : List.of(killerPool, vigilantePool, neutralsPool, civilianPool)) {
            pool.prioritizeCards(players);
        }

        List<RoleInstance> result = new ArrayList<>();
        // 强制职业解析：展开绑定生成链、按真实占位扣减名额、safe 模式校验
        Map<UUID, SRERole> applicableForcedRoles = new LinkedHashMap<>();
        for (var entry : Harpymodloader.FORCED_MODDED_ROLE.entrySet()) {
            if (players.stream().noneMatch(p -> p.getUUID().equals(entry.getKey())))
                continue;
            SRERole role = entry.getValue();
            if (role == null)
                continue;
            applicableForcedRoles.put(entry.getKey(), role);
        }
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(world);
        ForcedRolePlanner.ForcedSet forcedSet = ForcedRolePlanner.resolve(applicableForcedRoles,
                areas != null ? areas.mapName : null,
                areas != null ? areas.areasSettings : null,
                totalPlayers);
        for (var entry : forcedSet.applied().entrySet()) {
            result.add(new RoleInstance(UUID.randomUUID(), entry.getValue()));
        }
        // 强制职业占用的名额：迪奥占 2 位、教父占 3 位、迷失杀手不占位
        int forceRoleCount = forcedSet.memberCount();
        killerCount -= forcedSet.killerSlots();
        vigilanteCount -= forcedSet.vigilanteSlots();
        neutralsCount -= forcedSet.neutralSlots();
        killerCount = Math.max(0, killerCount);
        vigilanteCount = Math.max(0, vigilanteCount);
        neutralsCount = Math.max(0, neutralsCount);

        List<RoleInstance> generated = DraftRoleConstraints.sanitizePostExpandPool(
                SREMurderGameMode.getAllRoles(
                        killerCount, vigilanteCount, neutralsCount,
                        totalPlayers, forceRoleCount,
                        killerPool, neutralsPool, vigilantePool, civilianPool, true, forcedSet),
                banned,
                r -> DraftRoleConstraints.isAllowedByMapAndLobby(r, world, totalPlayers));
        for (RoleInstance inst : generated) {
            if (inst.role() != null) {
                result.add(inst);
            }
        }
        // safe 模式的强制职业被作废（例如领袖场上没有可被招募的中立）：
        // 把它从池子里剔除，该玩家改由轮抽决定
        if (!forcedSet.voided().isEmpty()) {
            result.removeIf(inst -> inst != null && inst.role() != null && forcedSet.isVoided(inst.role()));
        }
        while (result.size() < totalPlayers) {
            result.add(new RoleInstance(UUID.randomUUID(), TMMRoles.CIVILIAN));
        }
        return result;
    }

    protected Map<UUID, SRERole> reserveForcedAndCustomCards(ServerLevel world, List<ServerPlayer> players,
            List<RoleInstance> pool, Random random) {
        Map<UUID, SRERole> reserved = new LinkedHashMap<>();
        List<SRERole> roster = pool.stream().map(RoleInstance::role).toList();
        for (ServerPlayer player : players) {
            UUID id = player.getUUID();
            SRERole forced = Harpymodloader.FORCED_MODDED_ROLE.get(id);
            if (forced != null) {
                RoleInstance match = null;
                for (RoleInstance ri : pool) {
                    if (ri.role().equals(forced)) {
                        match = ri;
                        break;
                    }
                }
                if (match != null) {
                    pool.remove(match);
                }
                reserved.put(id, forced);
            }
        }
        List<ServerPlayer> shuffled = new ArrayList<>(players);
        Collections.shuffle(shuffled, random);
        for (ServerPlayer player : shuffled) {
            UUID id = player.getUUID();
            if (reserved.containsKey(id) || !FactionCardForcing.hasRoleTarget(id))
                continue;
            RoleInstance match = FactionCardForcing.findAvailableTarget(id, pool, roster, world, players.size());
            if (match == null) {
                FactionCardForcing.handleRoleFailure(player, id);
                continue;
            }
            reserved.put(id, match.role());
            pool.remove(match);
        }
        return reserved;
    }

    protected void finishDraftAndStartGame(ServerLevel world, SREGameWorldComponent gameComp,
            Map<UUID, SRERole> finalRoles, Map<UUID, Integer> bonusGold) {
        isInDraftPhase = false;
        draftTimeout = -1;
        RotationVoiceMute.clear(world);

        // 抽签 / 抢选等选角模式不由 OnGamePlayerRolesConfirm 派发职业，这里补上迷航者的潜伏落位：
        // 选到迷航者的玩家先以带「迷途」修饰符的船长身份潜伏（与随机模式一致）。
        NavigatorRole.applyLostWayDisguise(finalRoles);
        SRERoleWorldComponent roleComp = SRERoleWorldComponent.KEY.get(world);
        for (ServerPlayer p : world.players()) {
            SRERole role = finalRoles.get(p.getUUID());
            if (role != null) {
                gameComp.addRole(p, role, false);
            }
        }
        roleComp.syncNow();

        List<ServerPlayer> alive = world.getPlayers(GameUtils::isPlayerAliveAndSurvivalIgnoreShitSplit);
        for (ServerPlayer p : alive) {
            var role = gameComp.getRole(p);
            p.removeEffect(ModEffects.SKILL_BANED);
            p.removeEffect(ModEffects.SAFE_TIME);
            p.removeEffect(ModEffects.MOVE_BANED);
            p.removeEffect(MobEffects.INVISIBILITY);
            p.removeEffect(ModEffects.CCA_FREEZED);

            if (role != null) {
                RoleUtils.sendWelcomeAnnouncement(p);
                SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(p);
                if (role.canUseKiller() && shop.balance < RoundOverrides.startingMoney()) {
                    shop.setBalance(RoundOverrides.startingMoney());
                }
                int extraGold = bonusGold == null ? 0 : Math.max(0, bonusGold.getOrDefault(p.getUUID(), 0));
                if (extraGold > 0) {
                    shop.addToBalance(extraGold);
                }
                ModdedRoleAssigned.EVENT.invoker().assignModdedRole(p, role);
            }
            ServerPlayNetworking.send(p, new CloseUiPayload());
        }

        int safeTime = SREConfig.instance().safeTimeCooldown * 20;
        GameUtils.addItemCooldowns(world, safeTime);

        int modifierCount = (int) (alive.size() * HarpyModLoaderConfig.HANDLER.instance().modifierMultiplier);
        assignModifiers(modifierCount, world, gameComp, alive);
        GameUtils.recordPlayerStats(world, gameComp, new ArrayList<>(world.players()));
        SRE.REPLAY_MANAGER.updateReplayInitialRoles(alive, gameComp.getRoles());

        world.players().forEach(p -> {
            SREPlayerMoodComponent mood = SREPlayerMoodComponent.KEY.get(p);
            mood.setMood(1);
            mood.sync();
            SREPlayerTaskComponent task = SREPlayerTaskComponent.KEY.get(p);
            task.nextTaskTimer = GameConstants.TIME_TO_FIRST_TASK;
        });
        OnGameTrueStarted.EVENT.invoker().onGameTrueStarted(world);
        SREGameTimeComponent.KEY.get(world).setTimeFrozen(false);
        Harpymodloader.clearAllForcedRoles();
        Harpymodloader.clearAllForcedModifiers();
        FactionCardForcing.settleRound(world);
    }

    @Override
    public void finalizeGame(ServerLevel world, SREGameWorldComponent gameComp) {
        super.finalizeGame(world, gameComp);
        isInDraftPhase = false;
        draftTimeout = -1;
        RotationVoiceMute.clear(world);
    }

    @Override
    public GameUtils.WinStatus allowGameEnd(ServerLevel world, GameUtils.WinStatus winStatus, boolean looseEnds,
            SREGameWorldComponent gameComp) {
        if (isInDraftPhase)
            return GameUtils.WinStatus.NONE;
        return super.allowGameEnd(world, winStatus, looseEnds, gameComp);
    }

    @Override
    public void gameStarted(ServerLevel world, SREGameWorldComponent gameComp, ArrayList<ServerPlayer> ready) {
    }

    @Override
    public void recordPlayerStats(ServerLevel world, SREGameWorldComponent gameComp, ArrayList<ServerPlayer> ready) {
    }
}
