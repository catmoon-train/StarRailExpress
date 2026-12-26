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

package io.wifi.starrailexpress.game.modes.funny;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.backpack.FactionCardForcing;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.cca.SREPlayerTaskComponent;
import io.wifi.starrailexpress.cca.SRERoleWorldComponent;
import io.wifi.starrailexpress.event.OnGameTrueStarted;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.modes.SREMurderGameMode;
import io.wifi.starrailexpress.game.modes.funny.draft.DraftRoleConstraints;
import io.wifi.starrailexpress.game.modes.funny.rotation.LightningDraftState;
import io.wifi.starrailexpress.game.modes.funny.rotation.RotationVoiceMute;
import io.wifi.starrailexpress.game.roles.SpecialGameModeRoles;
import io.wifi.starrailexpress.game.utils.RoleInstance;
import io.wifi.starrailexpress.network.packet.RoleRotationConfirmC2SPacket;
import io.wifi.starrailexpress.network.packet.RoleRotationRerollC2SPacket;
import io.wifi.starrailexpress.network.packet.RoleRotationSelectC2SPacket;
import io.wifi.starrailexpress.network.packet.RoleRotationSyncS2CPacket;
import io.wifi.starrailexpress.network.CloseUiPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.harpymodloader.SREDisableManager;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.harpymodloader.config.HarpyModLoaderConfig;
import org.agmas.harpymodloader.events.ModdedRoleAssigned;
import org.agmas.harpymodloader.events.ModifierAssigned;
import org.agmas.harpymodloader.modded_murder.PlayerRoleWeightManager;
import org.agmas.harpymodloader.modded_murder.ForceTeamInfo.ForceTeamType;
import org.agmas.harpymodloader.modifiers.SREModifier;
import org.agmas.harpymodloader.modifiers.ModifierOpposingHelper;
import org.agmas.noellesroles.game.modifier.NRModifiers;
import org.agmas.noellesroles.game.roles.killer.navigator.NavigatorRole;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.utils.RoleUtils;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;

import java.util.*;
import io.wifi.starrailexpress.game.RoundOverrides;

public class SRERoleRotationGameMode extends SREMurderGameMode {

    private static final int ROTATION_SAFE_TIME = 5 * 60 * 20;
    private final boolean hideSelectedRoles;
    protected final boolean rerollEnabled;
    private boolean isInRotationPhase = false;
    private long rotationTimeout = -1;
    private LightningDraftState draftState;

    public SRERoleRotationGameMode(ResourceLocation identifier) {
        this(identifier, false, false);
    }

    public SRERoleRotationGameMode(ResourceLocation identifier, boolean hideSelectedRoles) {
        this(identifier, hideSelectedRoles, false);
    }

    public SRERoleRotationGameMode(ResourceLocation identifier, boolean hideSelectedRoles, boolean rerollEnabled) {
        super(identifier, 10, 3);
        this.hideSelectedRoles = hideSelectedRoles;
        this.rerollEnabled = rerollEnabled;
    }

    public boolean isHideSelectedRoles() {
        return hideSelectedRoles;
    }

    public boolean isRerollEnabled() {
        return rerollEnabled;
    }

    @Override
    public boolean hasPreSounds() {
        return true;
    }

    // 静态注册网络接收器。同时处理 SRERoleRotationGameMode 和 SRERoleRotationSingleSelectGameMode。
    public static void registerServerPacketRecievers() {
        ServerPlayNetworking.registerGlobalReceiver(RoleRotationSelectC2SPacket.TYPE, (packet, context) -> {
            context.player().server.execute(() -> {
                ServerPlayer player = context.player();
                if (player.level() instanceof ServerLevel serverLevel) {
                    var gameMode = SREGameWorldComponent.getInstance(serverLevel).getGameMode();
                    if (gameMode instanceof SRERoleRotationGameMode rotationMode) {
                        rotationMode.handlePlayerSelection(player, packet.choiceIndex());
                    } else if (gameMode instanceof SRERoleRotationSingleSelectGameMode singleMode) {
                        singleMode.handlePlayerSelection(player, packet.choiceIndex());
                    }
                }
            });
        });
        ServerPlayNetworking.registerGlobalReceiver(RoleRotationConfirmC2SPacket.TYPE, (packet, context) -> {
            context.player().server.execute(() -> {
                ServerPlayer player = context.player();
                if (player.level() instanceof ServerLevel serverLevel) {
                    var gameMode = SREGameWorldComponent.getInstance(serverLevel).getGameMode();
                    if (gameMode instanceof SRERoleRotationGameMode rotationMode) {
                        rotationMode.handlePlayerConfirm(player);
                    } else if (gameMode instanceof SREVolunteerOpenSelectGameMode volunteerOpenMode) {
                        volunteerOpenMode.handlePlayerConfirm(player);
                    }
                }
            });
        });
        ServerPlayNetworking.registerGlobalReceiver(RoleRotationRerollC2SPacket.TYPE, (packet, context) -> {
            context.player().server.execute(() -> {
                ServerPlayer player = context.player();
                if (player.level() instanceof ServerLevel serverLevel) {
                    var gameMode = SREGameWorldComponent.getInstance(serverLevel).getGameMode();
                    if (gameMode instanceof SRERoleRotationGameMode rotationMode) {
                        rotationMode.handlePlayerReroll(player);
                    }
                }
            });
        });
    }

    @Override
    public void initializeGame(ServerLevel world, SREGameWorldComponent gameComp, List<ServerPlayer> players) {
        startRotationDraft(world, gameComp, players, Set.of());
    }

    protected void startRotationDraft(ServerLevel world, SREGameWorldComponent gameComp,
            List<ServerPlayer> players, Set<ResourceLocation> bannedRoleIds) {
        gameComp.clearRoleMap(false);
        SREGameTimeComponent.KEY.get(world).setTimeFrozen(true);
        for (ServerPlayer p : players) {
            gameComp.addRole(p, SpecialGameModeRoles.CUSTOM_PENDING, false);
            p.addEffect(new MobEffectInstance(ModEffects.SAFE_TIME, ROTATION_SAFE_TIME + 40, 10, true, false, false));
            p.addEffect(
                    new MobEffectInstance(MobEffects.INVISIBILITY, ROTATION_SAFE_TIME + 40, 10, true, false, false));
            p.addEffect(new MobEffectInstance(ModEffects.MOVE_BANED, ROTATION_SAFE_TIME + 40, 10, true, false, false));
            p.addEffect(new MobEffectInstance(ModEffects.SKILL_BANED, ROTATION_SAFE_TIME + 40, 10, true, false, false));
            p.addEffect(new MobEffectInstance(ModEffects.CCA_FREEZED, ROTATION_SAFE_TIME + 40, 10, true, false, false));
        }

        // 轮选界面打开期间全员禁言：谁都无法用语音（svc）说话，避免通过语音串通职业选择
        RotationVoiceMute.apply(world, ROTATION_SAFE_TIME + 40);

        // 保底
        final var random = new Random(world.getGameTime());
        for (var p : players) {
            if (PlayerRoleWeightManager.ForcePlayerTeam.containsKey(p.getUUID())
                    || FactionCardForcing.hasPending(p.getUUID()))
                continue;
            var manager = PlayerRoleWeightManager.playerWeights.get(p.getUUID());
            if (manager != null) {
                if (manager.getStreakCount() >= random.nextInt(4, 7)) {
                    int highestWeightType = PlayerRoleWeightManager.getHighestScoredType(p.getUUID());
                    if (highestWeightType == manager.getLastAssignedFactionGroup())
                        continue;
                    PlayerRoleWeightManager.forceTeam(p.getUUID(), highestWeightType, ForceTeamType.ROLE_WEIGHTS);
                }
            }
        }
        // 初始化闪电轮抽
        draftState = new LightningDraftState(new ArrayList<>(players));
        draftState.initializeRolePool(world, true, bannedRoleIds);
        draftState.assignRotationOrder();
        draftState.startNextRound(world);

        isInRotationPhase = true;
        rotationTimeout = world.getGameTime() + ROTATION_SAFE_TIME;
        broadcastSync(world);
    }

    protected boolean shouldHideSelectedRoles() {
        return hideSelectedRoles;
    }

    public static RoleRotationSyncS2CPacket buildSyncPacketForReceiver(LightningDraftState state, UUID receiver,
            boolean hideSelectedRoles) {
        return buildSyncPacketForReceiver(state, receiver, hideSelectedRoles, false);
    }

    public static RoleRotationSyncS2CPacket buildSyncPacketForReceiver(LightningDraftState state, UUID receiver,
            boolean hideSelectedRoles, boolean rerollEnabled) {
        Map<UUID, Integer> remaining = rerollEnabled ? state.getRemainingRerollsMap() : Map.of();
        Map<UUID, Integer> used = rerollEnabled ? state.getUsedRerollsMap() : Map.of();
        if (!hideSelectedRoles) {
            return new RoleRotationSyncS2CPacket(
                    state.isSelecting,
                    state.currentRoundIndex,
                    state.totalPlayers,
                    state.confirmCountdown,
                    state.perPlayerTimeLimit,
                    state.roundStartTime,
                    state.playerOrder,
                    state.getSelectedRolesAsStrings(),
                    state.randomChoosers,
                    state.getRoundCandidatesAsStrings(),
                    state.confirmRequired,
                    state.confirmedPlayers,
                    false,
                    rerollEnabled,
                    remaining,
                    used);
        }
        Map<UUID, String> filteredSelected = new LinkedHashMap<>();
        for (Map.Entry<UUID, SRERole> entry : state.selectedRoles.entrySet()) {
            if (entry.getKey().equals(receiver) && entry.getValue() != null) {
                filteredSelected.put(entry.getKey(), entry.getValue().identifier().toString());
            } else {
                filteredSelected.put(entry.getKey(), "");
            }
        }
        Set<UUID> filteredRandomChoosers = (receiver != null && state.randomChoosers.contains(receiver))
                ? Set.of(receiver)
                : Set.of();
        // 保留本轮所有玩家 key 供左侧高亮“正在选”，但隐藏其他人的候选职业列表
        Map<UUID, List<String>> filteredCandidates = new LinkedHashMap<>();
        for (Map.Entry<UUID, List<RoleInstance>> entry : state.roundCandidates.entrySet()) {
            if (entry.getKey().equals(receiver)) {
                filteredCandidates.put(entry.getKey(),
                        entry.getValue().stream().map(ri -> ri.role().identifier().toString()).toList());
            } else {
                filteredCandidates.put(entry.getKey(), List.of());
            }
        }
        Map<UUID, Integer> filteredRemaining = (rerollEnabled && receiver != null && remaining.containsKey(receiver))
                ? Map.of(receiver, remaining.get(receiver))
                : Map.of();
        Map<UUID, Integer> filteredUsed = (rerollEnabled && receiver != null && used.containsKey(receiver))
                ? Map.of(receiver, used.get(receiver))
                : Map.of();
        return new RoleRotationSyncS2CPacket(
                state.isSelecting,
                state.currentRoundIndex,
                state.totalPlayers,
                state.confirmCountdown,
                state.perPlayerTimeLimit,
                state.roundStartTime,
                state.playerOrder,
                filteredSelected,
                filteredRandomChoosers,
                filteredCandidates,
                state.confirmRequired,
                state.confirmedPlayers,
                true,
                rerollEnabled,
                filteredRemaining,
                filteredUsed);
    }

    private void broadcastSync(ServerLevel world) {
        boolean hide = shouldHideSelectedRoles();
        if (!hide) {
            RoleRotationSyncS2CPacket packet = buildSyncPacketForReceiver(draftState, null, false, rerollEnabled);
            for (ServerPlayer p : world.players()) {
                ServerPlayNetworking.send(p, packet);
            }
            return;
        }
        for (ServerPlayer p : world.players()) {
            ServerPlayNetworking.send(p, buildSyncPacketForReceiver(draftState, p.getUUID(), true, rerollEnabled));
        }
    }

    private void handlePlayerSelection(ServerPlayer player, int choiceIndex) {
        if (!isInRotationPhase || draftState == null)
            return;
        if (draftState.processSelection(player.serverLevel(), player.getUUID(), choiceIndex)) {
            broadcastSync(player.serverLevel());
        }
    }

    private void handlePlayerConfirm(ServerPlayer player) {
        if (!isInRotationPhase || draftState == null)
            return;
        if (draftState.confirm(player.getUUID())) {
            broadcastSync(player.serverLevel());
        }
    }

    private void handlePlayerReroll(ServerPlayer player) {
        if (!rerollEnabled || !isInRotationPhase || draftState == null)
            return;
        if (draftState.rerollCandidates(player.serverLevel(), player.getUUID())) {
            broadcastSync(player.serverLevel());
        }
    }

    /**
     * 手动确认阶段是否已收齐所有（在线且已分配职业）玩家的确认。
     * 离线玩家不阻塞开局，由确认倒计时兜底。
     */
    private boolean allDraftPlayersConfirmed(ServerLevel world) {
        for (UUID uuid : draftState.playerOrder) {
            if (!draftState.selectedRoles.containsKey(uuid))
                continue;
            ServerPlayer player = world.getServer().getPlayerList().getPlayer(uuid);
            if (player == null || player.isRemoved())
                continue;
            if (!draftState.confirmedPlayers.contains(uuid))
                return false;
        }
        return true;
    }

    @Override
    public void tickServerGameLoop(ServerLevel world, SREGameWorldComponent gameComp) {
        if (!isInRotationPhase || draftState == null) {
            super.tickServerGameLoop(world, gameComp);
            return;
        }
        // 轮选期间每 tick 补一次禁言：掉线重连的玩家会被 DecServerJoinPlayer 清掉全部效果，
        // 中途加入的玩家也不该漏掉；时长按剩余轮选时间给，最坏情况也会随总超时自然过期
        RotationVoiceMute.ensure(world, (int) Math.max(40L, rotationTimeout - world.getGameTime() + 40L));
        // ★ 处理离线玩家
        if (draftState.handleOfflinePlayers(world)) {
            // 状态有变动，广播同步
            broadcastSync(world);
        }

        // 总超时
        if (world.getGameTime() >= rotationTimeout) {
            forceFinishRotation(world, gameComp);
            return;
        }

        // 确认倒计时
        if (!draftState.isSelecting && draftState.confirmCountdown > 0) {
            // 手动确认模式：全部在线玩家确认后立刻开局（否则等倒计时走完兜底）
            if (draftState.confirmRequired && allDraftPlayersConfirmed(world)) {
                finishRotationPhase(world, gameComp);
                return;
            }
            draftState.confirmCountdown--;
            if (draftState.confirmCountdown % 20 == 0)
                broadcastSync(world);
            if (draftState.confirmCountdown <= 0) {
                finishRotationPhase(world, gameComp);
                return;
            }
        }

        // 轮选超时
        if (draftState.isSelecting) {
            long elapsed = world.getGameTime() - draftState.roundStartTime;
            if (elapsed >= draftState.perPlayerTimeLimit) {
                draftState.timeoutUnfinishedPlayers(world);
                broadcastSync(world);
            }
        }
    }

    private void forceFinishRotation(ServerLevel world, SREGameWorldComponent gameComp) {
        for (UUID uuid : draftState.playerOrder) {
            if (!draftState.selectedRoles.containsKey(uuid)) {
                SRERole role = draftState.rolePool.isEmpty() ? TMMRoles.CIVILIAN : draftState.rolePool.remove(0).role();
                draftState.selectedRoles.put(uuid, role);
            }
        }
        draftState.remainingPlayerCount = 0;
        finishRotationPhase(world, gameComp);
    }

    private void finishRotationPhase(ServerLevel world, SREGameWorldComponent gameComp) {
        Map<UUID, SRERole> finalRoles = new HashMap<>(draftState.selectedRoles);
        Map<UUID, Integer> rerollCountsSnapshot = rerollEnabled ? new HashMap<>(draftState.rerollCounts) : Map.of();
        // 无论轮选以何种路径结束（确认倒计时归零 / 总超时强制收尾 / 最后一名选完），
        // 都向客户端广播一次“轮选已结束”的终态同步，避免 isSelecting/confirmCountdown
        // 在客户端残留，冻结角色公布 welcome 或把轮选界面反复顶出。
        draftState.isSelecting = false;
        draftState.confirmCountdown = -1;
        broadcastSync(world);
        isInRotationPhase = false;
        draftState = null;
        completeRoleSelection(world, gameComp, finalRoles, rerollCountsSnapshot);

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
        io.wifi.starrailexpress.backpack.FactionCardForcing.settleRound(world);
    }

    private void completeRoleSelection(ServerLevel world, SREGameWorldComponent gameComp,
            Map<UUID, SRERole> selectedRoles, Map<UUID, Integer> rerollCounts) {
        // 轮选模式不由 OnGamePlayerRolesConfirm 派发职业，这里补上迷航者的潜伏落位：
        // 选到迷航者的玩家先以带「迷途」修饰符的船长身份潜伏（与随机模式一致）。
        NavigatorRole.applyLostWayDisguise(selectedRoles);
        SRERoleWorldComponent roleComp = SRERoleWorldComponent.KEY.get(world);
        // 轮选阶段结束：解除全员禁言（svc 语音恢复）
        RotationVoiceMute.clear(world);
        for (ServerPlayer p : world.players()) {
            SRERole role = selectedRoles.get(p.getUUID());
            if (role != null) {
                gameComp.addRole(p, role, false);
                p.displayClientMessage(
                        Component.translatable("gui.sre.role_rotation.selected",
                                RoleUtils.getRoleName(role).withColor(role.getColor()))
                                .withStyle(ChatFormatting.GREEN),
                        true);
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
                if (role.canUseKiller()) {
                    SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(p);
                    if (shop.balance < RoundOverrides.startingMoney()) {
                        shop.setBalance(RoundOverrides.startingMoney());
                    }
                }
                ModdedRoleAssigned.EVENT.invoker().assignModdedRole(p, role);
            }
            ServerPlayNetworking.send(p, new CloseUiPayload());
        }

        int safeTime = SREConfig.instance().safeTimeCooldown * 20;
        GameUtils.addItemCooldowns(world, safeTime);

        int modifierCount = (int) (alive.size() * HarpyModLoaderConfig.HANDLER.instance().modifierMultiplier);
        assignModifiers(modifierCount, world, gameComp, alive);
        if (rerollEnabled && !rerollCounts.isEmpty()) {
            applyHiddenRerollPenalties(world, gameComp, alive, rerollCounts);
        }
        GameUtils.recordPlayerStats(world, gameComp, new ArrayList<>(world.players()));
        SRE.REPLAY_MANAGER.updateReplayInitialRoles(alive, gameComp.getRoles());
    }

    private void applyHiddenRerollPenalties(ServerLevel world, SREGameWorldComponent gameComp,
            List<ServerPlayer> alive, Map<UUID, Integer> rerollCounts) {
        List<SREModifier> pool = List.of(
                NRModifiers.FRAIL,
                NRModifiers.TAXED,
                NRModifiers.HOARSE,
                SEModifiers.PARANOID,
                NRModifiers.COWARDICE,
                NRModifiers.HUNGRY);
        WorldModifierComponent modifierComp = WorldModifierComponent.KEY.get(world);
        Random random = new Random(world.getGameTime() ^ 0x5DEECE66DL);
        boolean changed = false;
        for (ServerPlayer player : alive) {
            int count = rerollCounts.getOrDefault(player.getUUID(), 0);
            if (count <= 0)
                continue;
            SRERole role = gameComp.getRole(player);
            List<SREModifier> candidates = new ArrayList<>();
            Set<SREModifier> existing = modifierComp.getModifiers(player.getUUID());
            for (SREModifier mod : pool) {
                if (!DraftRoleConstraints.isModifierAllowedInMapAndLobby(mod, world, alive.size()))
                    continue;
                if (existing.contains(mod))
                    continue;
                // 阵营限制按实际阵营判定（潜伏中的迷途船长 = 杀手），职业白 / 黑名单仍按能力职业
                // 迷途船长：按阵营划分的修饰符（平民专属 / 杀手专属 / 阵营白黑名单）一律不发
                if (NavigatorRole.blocksTeamScopedModifier(player, mod))
                    continue;
                if (role != null && !RoleUtils.isModifierApplicable(mod, role, gameComp.getAllegianceRole(player)))
                    continue;
                // 互斥判定统一走 ModifierOpposingHelper（与随机分配阶段同一口径：双向判定）
                if (!ModifierOpposingHelper.hasOpposingModifier(mod, existing)) {
                    candidates.add(mod);
                }
            }
            Collections.shuffle(candidates, random);
            int applied = 0;
            for (SREModifier mod : candidates) {
                if (applied >= count)
                    break;
                Set<SREModifier> current = modifierComp.getModifiers(player.getUUID());
                if (ModifierOpposingHelper.hasOpposingModifier(mod, current))
                    continue;
                modifierComp.addHiddenModifier(player.getUUID(), mod, false);
                ModifierAssigned.EVENT.invoker().assignModifier(player, mod);
                applied++;
                changed = true;
            }
        }
        if (changed) {
            modifierComp.syncNow();
        }
    }

    @Override
    public void finalizeGame(ServerLevel world, SREGameWorldComponent gameComp) {
        super.finalizeGame(world, gameComp);
        isInRotationPhase = false;
        rotationTimeout = -1;
        draftState = null;
        // 轮选被强制打断（例如管理员直接结算）时兜底解禁，避免禁言效果残留到下一局
        RotationVoiceMute.clear(world);
    }

    @Override
    public boolean autoTriggerGameTrueStarted() {
        return false;
    }

    @Override
    public GameUtils.WinStatus allowGameEnd(ServerLevel world, GameUtils.WinStatus winStatus, boolean looseEnds,
            SREGameWorldComponent gameComp) {
        if (isInRotationPhase)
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