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

package org.agmas.noellesroles.game.modes.rival_blades_tournament;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.GameMode;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREArmorPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameRoundEndComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.commands.BroadcastCommand;
import org.agmas.noellesroles.init.RoleInitialItems;
import org.agmas.noellesroles.game.roles.killer.dream.DreamHealthComponent;
import org.agmas.noellesroles.game.roles.neutral.rival_blades.RivalBladeClashManager;
import org.agmas.noellesroles.game.roles.neutral.rival_blades.RivalBladeCombat;
import org.agmas.noellesroles.game.roles.neutral.rival_blades.RivalBladesRole;
import org.agmas.noellesroles.game.roles.neutral.rival_blades.RivalBladesRules;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role_data.neutral.RivalBladesRoleData;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 「对立双刃锦标赛」模式。
 *
 * <p>所有人都是「对立双刃」，开局随机两两配对互为宿敌；击杀自己的目标后立刻获得新目标，
 * 直到全场只剩最后一人，最后一人获胜。</p>
 *
 * <p>与常规对立双刃的关键差异：</p>
 * <ul>
 * <li>全场护盾只有常规曲线的 <b>一半</b>（{@code /2}，向下取整，最低 1 层）；</li>
 * <li>每次击杀目标后：护盾补满到「初始护盾 + 已获得的额外层数」，技能与背包整体重置为初始状态
 * （含战斗计时 {@code duelElapsedTicks} 与技能阶位）；</li>
 * <li>每多击杀一个人，自己的护盾上限永久 <b>+1</b>；</li>
 * <li>人数为奇数时多出的 1 人是「候选」：本轮不参与对决，也<b>绝不触发</b>对立双刃的获胜结算，
 * 下一轮有人倒下后立刻被分配目标；</li>
 * <li>全程不调用 {@link RivalBladesRole#onRivalDefeated}，胜负只由本模式判定。</li>
 * </ul>
 */
public class RivalBladesTournamentGameMode extends GameMode {
    public static final ResourceLocation IDENTIFIER =
            Noellesroles.id("rival_blades_tournament");
    public static final int DEFAULT_START_TIME = 20;
    public static final int MIN_PLAYER_COUNT = 2;

    /** 击杀提示与全场播报的停留时间（ticks）。 */
    private static final int BROADCAST_TICKS = 80;

    /**
     * 当前正在运行的锦标赛状态；同一时刻只可能有一局。
     * 由 {@link #handleKill} 等静态入口查找，避免把状态挂在组件里重复同步。
     */
    @Nullable
    private static volatile RivalBladesTournamentGameMode activeInstance;

    /** 每名玩家的锦标赛护盾基数（开局算好后固定，避免人数变化导致护盾漂移）。 */
    private final Map<UUID, Integer> baseShields = new HashMap<>();

    public RivalBladesTournamentGameMode() {
        super(IDENTIFIER, DEFAULT_START_TIME, MIN_PLAYER_COUNT);
    }

    /** 模式 path，与地图配置里的 {@code gameModes} 对应。 */
    public static String modePath() {
        return IDENTIFIER.getPath();
    }

    /** 当前正在运行的锦标赛实例（没有则为 {@code null}）。 */
    @Nullable
    public static RivalBladesTournamentGameMode active() {
        return activeInstance;
    }

    /**
     * 指定玩家是否处在锦标赛模式的对立双刃状态。
     *
     * <p>击杀/死亡回调靠它决定走锦标赛分支还是常规对立双刃分支，
     * 因此不依赖 {@link #activeInstance} 是否已经赋值。</p>
     */
    public static boolean isTournamentPlayer(@Nullable ServerPlayer player) {
        if (player == null) {
            return false;
        }
        RivalBladesRoleData data = RoleData.getNullable(RivalBladesRoleData.class, player);
        return data != null && data.tournament;
    }

    // ------------------------------------------------------------------
    // 模式生命周期
    // ------------------------------------------------------------------

    @Override
    public void initializeGame(ServerLevel serverLevel, SREGameWorldComponent gameWorldComponent,
            List<ServerPlayer> players) {
        activeInstance = this;
        baseShields.clear();

        int startingCount = Math.max(1, players.size());
        int normalShields = RivalBladesRules.initialShields(startingCount);
        int tournamentShields = RivalBladesTournamentRules.tournamentInitialShields(startingCount, normalShields);
        for (ServerPlayer player : players) {
            baseShields.put(player.getUUID(), tournamentShields);
            gameWorldComponent.addRole(player, ModRoles.RIVAL_BLADES, false);
        }
        gameWorldComponent.syncRolesNow();

        for (ServerPlayer player : players) {
            prepareTournamentPlayer(player, tournamentShields);
        }

        // 开局配对：两两随机，多出的一人作为候选轮空
        reassignAll(serverLevel);

        for (ServerPlayer player : players) {
            player.displayClientMessage(Component.translatable(
                    "message.noellesroles.rival_blades.tournament.start", tournamentShields,
                    participants(serverLevel).size())
                    .withStyle(ChatFormatting.GOLD), false);
        }
    }

    @Override
    public void finalizeGame(ServerLevel serverLevel, SREGameWorldComponent gameWorldComponent) {
        for (ServerPlayer player : serverLevel.players()) {
            RivalBladesRoleData data = RoleData.getNullable(RivalBladesRoleData.class, player);
            if (data != null) {
                data.tournament = false;
                data.tournamentCandidate = false;
                data.sync();
            }
        }
        baseShields.clear();
        if (activeInstance == this) {
            activeInstance = null;
        }
    }

    /**
     * 正式开局时播放与常规对立双刃一致的入场运镜。
     *
     * <p>常规模式由 {@code RivalBladesRole.initializeMatchPairs(level, true)} 在
     * {@code OnGameTrueStarted} 时播放；锦标赛的配对是它自己算的，那条路径会直接跳过，
     * 所以这里显式补播。</p>
     */
    @Override
    public void gameStarted(ServerLevel serverWorld, SREGameWorldComponent gameComponent,
            ArrayList<ServerPlayer> readyPlayerList) {
        super.gameStarted(serverWorld, gameComponent, readyPlayerList);
        for (ServerPlayer player : readyPlayerList) {
            RivalBladesRoleData data = RoleData.getNullable(RivalBladesRoleData.class, player);
            if (data == null || !data.tournament || data.tournamentCandidate || data.rivalUuid == null) {
                continue;
            }
            RivalBladesRole.playOpeningCinematicFor(player);
        }
    }

    @Override
    public void tickServerGameLoop(ServerLevel serverLevel, SREGameWorldComponent gameWorldComponent) {
        super.tickServerGameLoop(serverLevel, gameWorldComponent);
        activeInstance = this;

        List<ServerPlayer> alive = participants(serverLevel);
        if (RivalBladesTournamentRules.isTournamentOver(alive.size())) {
            finishTournament(serverLevel, alive);
            return;
        }
        // 有人离开 / 阵亡导致配对不再成对时，立即重排
        if (needsRepair(alive)) {
            reassignAll(serverLevel);
        }

        // 双方全程发光：常规模式由 RivalBladesRole.tickDueling 维护，
        // 锦标赛里那条判定被跳过，所以在这里统一给参战双方挂上。
        if (serverLevel.getGameTime() % 20L == 0L) {
            refreshGlow(alive);
        }
    }

    @Override
    public boolean canHaveMeeting() {
        return false;
    }

    @Override
    public boolean hasMood() {
        return false;
    }

    @Override
    public boolean isPlayerWinning(ServerLevel world, ServerPlayer player, SRERole playerRole,
            SREGameRoundEndComponent roundEnd, SREGameWorldComponent gameComponent) {
        // 胜负只由 finishTournament 写入的 CustomWinnerPlayers 决定
        return roundEnd != null && roundEnd.CustomWinnerPlayers != null
                && roundEnd.CustomWinnerPlayers.contains(player.getUUID());
    }

    // ------------------------------------------------------------------
    // 击杀回调（由 RivalBladesRole 转发）
    // ------------------------------------------------------------------

    /**
     * 有人倒下时的锦标赛结算入口：把被杀者的目标改配给别人、给击杀者补盾并重置状态。
     *
     * <p>本方法<b>不会</b>调用 {@link RivalBladesRole#onRivalDefeated}，因此不会触发
     * 对立双刃的获胜函数（阵营抉择、胜者播报等一律跳过）。</p>
     *
     * @param victim 倒下（或离开）的玩家
     * @param killer 击杀者；为非目标击杀或环境死亡时为 {@code null}
     */
    public static void handleKill(ServerPlayer victim, @Nullable ServerPlayer killer) {
        RivalBladesTournamentGameMode mode = activeInstance;
        if (mode == null) {
            return;
        }
        mode.onElimination(victim, killer);
    }

    private void onElimination(ServerPlayer victim, @Nullable ServerPlayer killer) {
        ServerLevel level = victim.serverLevel();
        RivalBladesRoleData victimData = RoleData.getNullable(RivalBladesRoleData.class, victim);

        // 只有「击杀了自己当前目标」才算有效击杀
        boolean validKill = killer != null
                && killer != victim
                && victimData != null
                && victimData.rivalUuid != null
                && victimData.rivalUuid.equals(killer.getUUID())
                && GameUtils.isPlayerAliveAndSurvival(killer);

        if (validKill) {
            rewardKiller(killer);
        }

        // 目标已经倒下，重新配对全场
        reassignAll(level);
    }

    // ------------------------------------------------------------------
    // 内部实现
    // ------------------------------------------------------------------

    /** 击杀目标后的奖励：补满护盾（初始值 + 累计额外层数）、额外层数 +1、技能与物品整体重置。 */
    private void rewardKiller(ServerPlayer killer) {
        RivalBladesRoleData data = RoleData.getNullable(RivalBladesRoleData.class, killer);
        if (data == null) {
            return;
        }
        int base = baseShields.getOrDefault(killer.getUUID(),
                Math.max(1, data.tournamentBaseShields));
        SREArmorPlayerComponent armor = SREArmorPlayerComponent.KEY.get(killer);

        RivalBladesTournamentRules.ShieldReward reward = RivalBladesTournamentRules.shieldRewardForKill(
                armor.getArmor(), base, data.tournamentBonusShields);
        armor.setArmor(reward.shields(), true);
        data.tournamentBaseShields = base;
        data.tournamentBonusShields = reward.bonusShields();
        data.tournamentKills++;

        // 技能与物品重置为初始状态（含战斗计时与技能阶位，全部回到 0）
        resetCombatState(killer, data);

        killer.displayClientMessage(Component.translatable(
                "message.noellesroles.rival_blades.tournament.kill_reward",
                reward.shields(), data.tournamentKills)
                .withStyle(ChatFormatting.GOLD), true);
        killer.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.9F, 1.25F);
        data.sync();
    }

    /**
     * 把玩家的战斗状态整体重置：清空背包、回满虚拟血量、清掉战斗冷却与计时、重新发放白板长刀。
     *
     * <p>与 {@link RivalBladesRole} 中「击败宿敌」不同，这里保留 {@code tournament} 等锦标赛累积字段，
     * 只把技能阶位、道具阶段、连招/拼刀状态等回到开局值。</p>
     */
    private void resetCombatState(ServerPlayer player, RivalBladesRoleData data) {
        RivalBladeClashManager.cancelForPlayer(player);
        RivalBladeCombat.clearLungeFor(player.getUUID());

        data.phase = RivalBladesRoleData.Phase.DUELING;
        data.duelElapsedTicks = 0L;
        data.outOfCombatTicks = 0;
        data.combatActiveTicks = 0;
        data.lastCombatGameTime = -1L;
        data.unlockedTier = 0;
        data.itemGrantStage = 0;
        data.slimeFirst = null;
        data.replenishTimerTicks = 0;
        data.soloGraceTicks = 0;
        data.comboStep = 0;
        data.comboResetAt = 0L;
        data.lastSwingTick = -100L;
        data.parryUntil = 0L;
        data.parryPerfectUntil = 0L;
        data.parryCooldownUntil = 0L;
        data.dodgeIFramesUntil = 0L;
        data.staggerUntil = 0L;
        data.clashCooldownUntil = 0L;
        data.inClash = false;
        data.wearingCloak = true;

        grantRoleInitialItems(player);

        DreamHealthComponent.KEY.get(player).setHealth(DreamHealthComponent.maxHealth());
    }

    /**
     * 用统一物品初始化逻辑发放「对立双刃」的初始物品。
     *
     * <p>走 {@link RoleInitialItems#addInitialItemsForRole}，与开局换职业、{@code ModdedRoleAssigned}
     * 事件走同一条路径（{@code INITIAL_ITEMS_MAP} 登记的白板长刀），不再各自手写发刀。</p>
     */
    private static void grantRoleInitialItems(ServerPlayer player) {
        player.getInventory().clearContent();
        RoleInitialItems.addInitialItemsForRole(player, ModRoles.RIVAL_BLADES);
        player.inventoryMenu.broadcastChanges();
    }

    /** 开局为一名玩家准备锦标赛状态：标记模式、清空战功、穿披风、发放护盾与长刀。 */
    private void prepareTournamentPlayer(ServerPlayer player, int tournamentShields) {
        RivalBladesRoleData data = RoleData.getNullable(RivalBladesRoleData.class, player);
        if (data == null) {
            return;
        }
        data.clearTournamentProgress();
        data.resetForMatch();
        data.tournament = true;
        data.tournamentBaseShields = tournamentShields;
        data.wearingCloak = true;
        data.sync();

        SREArmorPlayerComponent.KEY.get(player).setArmor(tournamentShields, true);
        DreamHealthComponent.KEY.get(player).setHealth(DreamHealthComponent.maxHealth());
        grantRoleInitialItems(player);
    }

    /**
     * 给本轮参战的双方刷新发光效果（每 20 tick 一次，持续 40 tick 保证不断档）。
     * 给本轮参战的双方刷新发光效果（每 20 tick 一次，持续 40 tick 保证不断档）。
     *
     * <p>轮空候选不发光：他没有目标，也不该被别人当作目标盯上，
     * 只在轮空提示里单独告知。</p>
     */
    private void refreshGlow(List<ServerPlayer> alive) {
        for (ServerPlayer player : alive) {
            RivalBladesRoleData data = RoleData.getNullable(RivalBladesRoleData.class, player);
            if (data == null || !data.tournament || data.tournamentCandidate || data.rivalUuid == null) {
                continue;
            }
            player.addEffect(new MobEffectInstance(MobEffects.GLOWING, 40, 0, false, false, false));
        }
    }

    /** 存活且仍在场上的锦标赛参与者。 */
    private List<ServerPlayer> participants(ServerLevel level) {
        List<ServerPlayer> alive = new ArrayList<>();
        for (ServerPlayer player : level.players()) {
            if (!GameUtils.isPlayerAliveAndSurvival(player)) {
                continue;
            }
            if (!RivalBladesRole.isRivalBlade(player)) {
                continue;
            }
            alive.add(player);
        }
        return alive;
    }

    /**
     * 现有配对是否需要重排：任意存活玩家的目标已阵亡/离线，或目标关系不成对。
     */
    private boolean needsRepair(List<ServerPlayer> alive) {
        Map<UUID, UUID> aliveIds = new HashMap<>();
        for (ServerPlayer player : alive) {
            aliveIds.put(player.getUUID(), player.getUUID());
        }
        for (ServerPlayer player : alive) {
            RivalBladesRoleData data = RoleData.getNullable(RivalBladesRoleData.class, player);
            if (data == null) {
                continue;
            }
            if (data.tournamentCandidate) {
                // 有候选但人数已经可以两两配对时，补齐配对
                if (alive.size() % 2 == 0) {
                    return true;
                }
                continue;
            }
            if (data.rivalUuid == null || !aliveIds.containsKey(data.rivalUuid)) {
                return true;
            }
        }
        return false;
    }

    /** 把当前所有存活参与者重新两两配对；多出的一人标记为候选。 */
    private void reassignAll(ServerLevel level) {
        List<ServerPlayer> alive = participants(level);
        if (alive.isEmpty()) {
            return;
        }
        List<UUID> ids = new ArrayList<>(alive.size());
        Map<UUID, ServerPlayer> byId = new HashMap<>();
        for (ServerPlayer player : alive) {
            ids.add(player.getUUID());
            byId.put(player.getUUID(), player);
        }

        RivalBladesTournamentRules.Pairing pairing =
                RivalBladesTournamentRules.pairUp(ids, level.getRandom());

        UUID candidateId = pairing.candidate();
        for (List<UUID> pair : pairing.pairs()) {
            ServerPlayer a = byId.get(pair.get(0));
            ServerPlayer b = byId.get(pair.get(1));
            if (a == null || b == null) {
                continue;
            }
            bindPair(a, b, 0);
            bindPair(b, a, 1);
        }
        if (candidateId != null) {
            markCandidate(byId.get(candidateId));
        }
        // 统一把非参与者（旁观者/已阵亡）的仇人清空，避免残留指向
        for (ServerPlayer player : level.players()) {
            if (byId.containsKey(player.getUUID()) || !RivalBladesRole.isRivalBlade(player)) {
                continue;
            }
            RivalBladesRoleData data = RoleData.getNullable(RivalBladesRoleData.class, player);
            if (data != null) {
                data.rivalUuid = null;
                data.tournamentCandidate = false;
                data.sync();
            }
        }

        RivalBladesRole.syncAll(level);
        announceTargets(level, pairing, byId);
    }

    /** 写入单侧目标（保留该玩家已累积的锦标赛战功，只更换 rivalUuid / side）。 */
    private void bindPair(ServerPlayer self, ServerPlayer rival, int side) {
        RivalBladesRoleData data = RoleData.getNullable(RivalBladesRoleData.class, self);
        if (data == null) {
            return;
        }
        data.tournament = true;
        data.tournamentCandidate = false;
        data.phase = RivalBladesRoleData.Phase.DUELING;
        data.rivalUuid = rival.getUUID();
        data.side = side;
        data.wearingCloak = true;
        // 换目标不重置技能/道具，但不允许把旧的脱战计时与短暂 buff 带进新对决
        data.soloGraceTicks = 0;
        data.inClash = false;
        data.sync();
    }

    /** 标记轮空候选人：没有目标，且不会被任何人的攻击命中判定为宿敌。 */
    private void markCandidate(@Nullable ServerPlayer player) {
        if (player == null) {
            return;
        }
        RivalBladesRoleData data = RoleData.getNullable(RivalBladesRoleData.class, player);
        if (data == null) {
            return;
        }
        data.tournament = true;
        data.tournamentCandidate = true;
        data.rivalUuid = null;
        data.phase = RivalBladesRoleData.Phase.DUELING;
        data.inClash = false;
        // 轮空候选不该被当作可攻击目标盯着看，撤掉上一轮的目标发光
        player.removeEffect(MobEffects.GLOWING);
        data.sync();

        player.displayClientMessage(Component.translatable(
                "message.noellesroles.rival_blades.tournament.candidate")
                .withStyle(ChatFormatting.YELLOW), false);
    }

    /** 向全场播报本轮的配对结果。 */
    private void announceTargets(ServerLevel level,
            RivalBladesTournamentRules.Pairing pairing,
            Map<UUID, ServerPlayer> byId) {
        for (ServerPlayer viewer : level.players()) {
            for (List<UUID> pair : pairing.pairs()) {
                ServerPlayer a = byId.get(pair.get(0));
                ServerPlayer b = byId.get(pair.get(1));
                if (a == null || b == null) {
                    continue;
                }
                Component line = Component.translatable(
                        "message.noellesroles.rival_blades.tournament.matchup",
                        a.getDisplayName(), b.getDisplayName())
                        .withStyle(ChatFormatting.AQUA);
                BroadcastCommand.BroadcastMessage(viewer, line, BROADCAST_TICKS);
            }
        }
        // 给每个人单独提示「你的目标是谁」
        for (List<UUID> pair : pairing.pairs()) {
            ServerPlayer a = byId.get(pair.get(0));
            ServerPlayer b = byId.get(pair.get(1));
            if (a == null || b == null) {
                continue;
            }
            a.displayClientMessage(Component.translatable(
                    "message.noellesroles.rival_blades.tournament.your_target", b.getDisplayName())
                    .withStyle(ChatFormatting.RED), true);
            b.displayClientMessage(Component.translatable(
                    "message.noellesroles.rival_blades.tournament.your_target", a.getDisplayName())
                    .withStyle(ChatFormatting.RED), true);
        }
    }

    /** 只剩最后一人（或没人）时结算：最后存活者获胜。 */
    private void finishTournament(ServerLevel level, List<ServerPlayer> alive) {
        SREGameRoundEndComponent roundEnd = SREGameRoundEndComponent.KEY.get(level);
        roundEnd.CustomWinnerPlayers = new ArrayList<>();
        if (!alive.isEmpty()) {
            ServerPlayer winner = alive.getFirst();
            roundEnd.CustomWinnerPlayers.add(winner.getUUID());
            roundEnd.CustomWinnerTitle = Component.translatable(
                    "game.win.star.rival_blades_tournament", winner.getDisplayName());
        } else {
            roundEnd.CustomWinnerTitle = Component.translatable(
                    "game.win.star.rival_blades_tournament.none");
        }
        roundEnd.CustomWinnerID = IDENTIFIER.getPath();
        roundEnd.CustomWinnerSubtitle = Component.translatable(
                "game.win.star.rival_blades_tournament.subtitle");
        roundEnd.setWinStatus(GameUtils.WinStatus.CUSTOM_COMPONENT);
        roundEnd.sync();

        for (ServerPlayer viewer : level.players()) {
            Component banner = alive.isEmpty()
                    ? Component.translatable("game.win.star.rival_blades_tournament.none")
                    : Component.translatable("game.win.star.rival_blades_tournament",
                            alive.getFirst().getDisplayName());
            BroadcastCommand.BroadcastMessage(viewer, banner.copy().withStyle(ChatFormatting.GOLD), 120);
            viewer.sendSystemMessage(banner.copy().withStyle(ChatFormatting.GOLD));
            viewer.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE,
                    SoundSource.MASTER, 0.8F, 1.0F);
        }
        GameUtils.stopGame(level);
    }
}
