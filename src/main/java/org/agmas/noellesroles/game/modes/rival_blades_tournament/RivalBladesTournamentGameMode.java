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

import io.wifi.starrailexpress.api.GameMode;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREArmorPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameRoundEndComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.util.SRENetworkMessageUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffects;
import org.agmas.harpymodloader.events.ModdedRoleAssigned;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.commands.BroadcastCommand;
import org.agmas.noellesroles.game.roles.killer.dream.DreamHealthComponent;
import org.agmas.noellesroles.game.roles.neutral.rival_blades.RivalBladeClashManager;
import org.agmas.noellesroles.game.roles.neutral.rival_blades.RivalBladeCombat;
import org.agmas.noellesroles.game.roles.neutral.rival_blades.RivalBladesRole;
import org.agmas.noellesroles.game.roles.neutral.rival_blades.RivalBladesRules;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.init.RoleInitialItems;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role_data.neutral.RivalBladesRoleData;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 「对立双刃」锦标赛模式。
 *
 * <p>所有人都是「对立双刃」，开局随机两两配对互为宿敌；击杀自己的目标后立刻获得新目标，
 * 直到全场只剩最后一人，最后一人获胜。</p>
 *
 * <p>与常规对立双刃的关键差异：</p>
 * <ul>
 * <li>全场护盾只有常规曲线的 <b>一半</b>（{@code /2}，向下取整，最低 1 层）；</li>
 * <li>每次击杀目标后：护盾补满到「初始护盾 + 已获得的额外层数」，技能与背包整体重置为初始状态
 * （含战斗计时 {@code duelElapsedTicks}、技能阶位、技能冷却与物品冷却）；</li>
 * <li>每次被分配新目标（含轮空候选补位、补配等非击杀途径）时，同样把护盾与虚拟血量补满到当前上限，
 * 不会带着残盾进入下一场对决；</li>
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

    /** 击杀提示与个人目标播报的停留时间（ticks）。 */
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
            // 必须触发 ModdedRoleAssigned，使 RoleData 与职业组件被正确创建与初始化
            ModdedRoleAssigned.EVENT.invoker().assignModdedRole(player, ModRoles.RIVAL_BLADES);
            prepareTournamentPlayer(player, tournamentShields);
        }

        // 开局静默配对（游戏状态在 gameStarted 后才转为 ACTIVE，提示放到 gameStarted 中展示）
        syncPairings(serverLevel, false);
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
     * 正式进入 ACTIVE 阶段：兜底长刀发放、同步客户端双刃状态、展示各自目标与入场运镜。
     */
    @Override
    public void gameStarted(ServerLevel serverWorld, SREGameWorldComponent gameComponent,
            ArrayList<ServerPlayer> readyPlayerList) {
        super.gameStarted(serverWorld, gameComponent, readyPlayerList);

        for (ServerPlayer player : readyPlayerList) {
            if (!player.getInventory().contains(org.agmas.noellesroles.content.item.RivalDuelWeaponItem::isAwakenedDuelWeapon)) {
                grantRoleInitialItems(player);
            } else if (!player.getInventory().contains(s -> s.is(TMMItems.LOCKPICK))) {
                player.getInventory().add(TMMItems.LOCKPICK.getDefaultInstance());
                player.inventoryMenu.broadcastChanges();
            }
        }

        RivalBladesRole.syncAll(serverWorld);

        int participantCount = participants(serverWorld).size();
        for (ServerPlayer player : readyPlayerList) {
            int startShields = baseShields.getOrDefault(player.getUUID(), 1);
            player.displayClientMessage(Component.translatable(
                    "message.noellesroles.rival_blades.tournament.start",
                    startShields, participantCount)
                    .withStyle(ChatFormatting.GOLD), false);

            RivalBladesRoleData data = RoleData.getNullable(RivalBladesRoleData.class, player);
            if (data == null || !data.tournament) {
                continue;
            }
            if (data.tournamentCandidate || data.rivalUuid == null) {
                notifyCandidate(player);
            } else {
                ServerPlayer rival = serverWorld.getServer().getPlayerList().getPlayer(data.rivalUuid);
                if (rival != null) {
                    notifyTargetAssigned(player, rival);
                }
                RivalBladesRole.playOpeningCinematicFor(player);
            }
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
        // 有人离开 / 阵亡或剩余两位候选可配对时，只为未配对者补配，不打断进行中的对决
        if (needsRepair(alive)) {
            syncPairings(serverLevel, true);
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
     * 有人倒下时的锦标赛结算入口：给击杀自己目标的玩家奖励并重置状态，随后仅重配未配对玩家。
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

        // 立刻清空阵亡者的仇人/候选标记，防止 OnPlayerDeathWithKiller + OnPlayerDeath 双重回调重复发奖
        if (victimData != null) {
            victimData.rivalUuid = null;
            victimData.tournamentCandidate = false;
            victimData.sync();
        }

        if (validKill) {
            rewardKiller(killer);
        }

        List<ServerPlayer> alive = participants(level);
        if (RivalBladesTournamentRules.isTournamentOver(alive.size())) {
            finishTournament(level, alive);
            return;
        }

        // 只补配没有目标的玩家（击杀者、前对手失去目标者、轮空候选），不打断场内其他正在进行中的对决
        syncPairings(level, true);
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
        // 击杀后按新盾层同步虚拟血量上限并回满。
        RivalBladeCombat.setShieldsAndVirtualHealth(killer, reward.shields(), true);
        data.tournamentBaseShields = base;
        data.tournamentBonusShields = reward.bonusShields();
        data.tournamentKills++;

        // 技能与物品重置为初始状态（含战斗计时、技能阶位、技能冷却、物品冷却与长刀）
        resetCombatState(killer, data);

        killer.displayClientMessage(Component.translatable(
                "message.noellesroles.rival_blades.tournament.kill_reward",
                reward.shields(), data.tournamentKills)
                .withStyle(ChatFormatting.GOLD), true);
        killer.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.9F, 1.25F);
        data.sync();
    }

    /**
     * 把玩家的战斗状态整体重置：清空背包、回满虚拟血量、清掉战斗冷却与计时、重新发放觉醒长刀。
     *
     * <p>与 {@link RivalBladesRole} 中「击败宿敌」不同，这里保留 {@code tournament} 等锦标赛累积字段，
     * 只把技能阶位、道具阶段、技能冷却、连招/拼刀状态等回到开局值。</p>
     */
    private void resetCombatState(ServerPlayer player, RivalBladesRoleData data) {
        RivalBladeClashManager.cancelForPlayer(player);
        RivalBladeCombat.clearLungeFor(player.getUUID());
        RivalBladesRole.removeAttackSpeedModifier(player);

        data.rivalUuid = null;
        data.tournamentCandidate = false;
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
        data.heavyReadyUntil = 0L;
        data.lastSwingTick = -100L;
        data.parryUntil = 0L;
        data.parryPerfectUntil = 0L;
        data.parryCooldownUntil = 0L;
        data.dodgeIFramesUntil = 0L;
        data.staggerUntil = 0L;
        data.clashCooldownUntil = 0L;
        data.inClash = false;
        data.wearingCloak = true;

        // 重置技能冷却与物品冷却
        SREAbilityPlayerComponent.KEY.get(player).init();
        player.getCooldowns().removeCooldown(ModItems.RIVAL_LONGBLADE);
        player.getCooldowns().removeCooldown(TMMItems.LOCKPICK);
        player.getCooldowns().removeCooldown(ModItems.SLIME_GRENADE);
        player.getCooldowns().removeCooldown(ModItems.INCENDIARY_GRENADE);
        player.getCooldowns().removeCooldown(TMMItems.GRENADE);
        player.getCooldowns().removeCooldown(TMMItems.REVOLVER);
        player.clearFire();

        grantRoleInitialItems(player);

        // 按当前盾层对齐虚拟血量上限后回满。
        DreamHealthComponent healthComp = DreamHealthComponent.KEY.get(player);
        RivalBladeCombat.syncShieldVirtualHealth(player,
                SREArmorPlayerComponent.KEY.get(player).getArmor());
        healthComp.setHealth(healthComp.effectiveMaxHealth());
    }

    /**
     * 用统一物品初始化逻辑发放「对立双刃」的初始物品，并额外发放开锁器。
     */
    private static void grantRoleInitialItems(ServerPlayer player) {
        player.getInventory().clearContent();
        RoleInitialItems.addInitialItemsForRole(player, ModRoles.RIVAL_BLADES);
        player.getInventory().add(TMMItems.LOCKPICK.getDefaultInstance());
        player.inventoryMenu.broadcastChanges();
    }

    /** 开局为一名玩家准备锦标赛状态：标记模式、清空战功、穿披风、清发光、发放半盾与初始装备。 */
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

        player.removeEffect(MobEffects.GLOWING);
        // 设盾后回满虚拟血量。
        RivalBladeCombat.setShieldsAndVirtualHealth(player, tournamentShields, true);
        grantRoleInitialItems(player);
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
     * 现有配对是否需要修补：任意非候选存活玩家没有有效互指的目标，
     * 或当前有 2 名及以上无目标/候选玩家，或仅有 1 名无目标玩家但尚未标记为候选。
     */
    private boolean needsRepair(List<ServerPlayer> alive) {
        Map<UUID, ServerPlayer> byId = new HashMap<>(alive.size());
        for (ServerPlayer player : alive) {
            byId.put(player.getUUID(), player);
        }
        int unpairedOrCandidateCount = 0;
        boolean soloIsAlreadyCandidate = false;
        for (ServerPlayer player : alive) {
            RivalBladesRoleData data = RoleData.getNullable(RivalBladesRoleData.class, player);
            if (data == null) {
                return true;
            }
            if (data.tournamentCandidate) {
                if (data.rivalUuid != null) {
                    return true;
                }
                unpairedOrCandidateCount++;
                soloIsAlreadyCandidate = true;
                continue;
            }
            if (data.rivalUuid == null || !byId.containsKey(data.rivalUuid)
                    || data.rivalUuid.equals(player.getUUID())) {
                return true;
            }
            ServerPlayer partner = byId.get(data.rivalUuid);
            RivalBladesRoleData partnerData = RoleData.getNullable(RivalBladesRoleData.class, partner);
            if (partnerData == null || partnerData.tournamentCandidate
                    || !player.getUUID().equals(partnerData.rivalUuid)) {
                return true;
            }
        }
        if (unpairedOrCandidateCount >= 2) {
            return true;
        }
        return unpairedOrCandidateCount == 1 && !soloIsAlreadyCandidate;
    }

    /**
     * 增量配对：保留全场已经在有效互指对决中的玩家，只把未配对玩家和候选两两匹配；
     * 若仍多出 1 人则标记为候选。
     */
    private void syncPairings(ServerLevel level, boolean announceNewPairs) {
        List<ServerPlayer> alive = participants(level);
        if (alive.isEmpty()) {
            return;
        }
        Map<UUID, ServerPlayer> byId = new HashMap<>(alive.size());
        for (ServerPlayer player : alive) {
            byId.put(player.getUUID(), player);
        }

        // 1. 保留已经成对且双方存活互指的对决，不打断正在进行中的战斗
        Set<UUID> pairedIds = new HashSet<>();
        for (ServerPlayer player : alive) {
            UUID selfId = player.getUUID();
            if (pairedIds.contains(selfId)) {
                continue;
            }
            RivalBladesRoleData data = RoleData.getNullable(RivalBladesRoleData.class, player);
            if (data == null || data.tournamentCandidate || data.rivalUuid == null) {
                continue;
            }
            ServerPlayer partner = byId.get(data.rivalUuid);
            if (partner == null || partner == player) {
                continue;
            }
            RivalBladesRoleData partnerData = RoleData.getNullable(RivalBladesRoleData.class, partner);
            if (partnerData != null && !partnerData.tournamentCandidate
                    && selfId.equals(partnerData.rivalUuid)) {
                pairedIds.add(selfId);
                pairedIds.add(partner.getUUID());
            }
        }

        // 2. 收集尚未配对的存活参与者，并记住原本已是候选的玩家避免重复刷屏
        List<UUID> unpaired = new ArrayList<>();
        Set<UUID> wasCandidateBefore = new HashSet<>();
        for (ServerPlayer player : alive) {
            UUID id = player.getUUID();
            if (pairedIds.contains(id)) {
                continue;
            }
            unpaired.add(id);
            RivalBladesRoleData data = RoleData.getNullable(RivalBladesRoleData.class, player);
            if (data != null && data.tournamentCandidate) {
                wasCandidateBefore.add(id);
            }
        }

        // 3. 统一把非参与者（旁观者/已阵亡）的仇人清空，避免残留指向
        for (ServerPlayer player : level.players()) {
            if (byId.containsKey(player.getUUID()) || !RivalBladesRole.isRivalBlade(player)) {
                continue;
            }
            RivalBladesRoleData data = RoleData.getNullable(RivalBladesRoleData.class, player);
            if (data != null && (data.rivalUuid != null || data.tournamentCandidate)) {
                data.rivalUuid = null;
                data.tournamentCandidate = false;
                data.sync();
            }
        }

        // 4. 为未配对玩家两两配对，剩余 1 人则轮空候选
        if (unpaired.size() >= 2) {
            RivalBladesTournamentRules.Pairing pairing =
                    RivalBladesTournamentRules.pairUp(unpaired, level.getRandom());
            for (List<UUID> pair : pairing.pairs()) {
                ServerPlayer a = byId.get(pair.get(0));
                ServerPlayer b = byId.get(pair.get(1));
                if (a == null || b == null) {
                    continue;
                }
                bindPair(a, b, 0);
                bindPair(b, a, 1);
                if (announceNewPairs) {
                    notifyTargetAssigned(a, b);
                    notifyTargetAssigned(b, a);
                }
            }
            if (pairing.candidate() != null) {
                markCandidate(byId.get(pairing.candidate()),
                        announceNewPairs && !wasCandidateBefore.contains(pairing.candidate()));
            }
        } else if (unpaired.size() == 1) {
            UUID soloId = unpaired.getFirst();
            markCandidate(byId.get(soloId),
                    announceNewPairs && !wasCandidateBefore.contains(soloId));
        }

        RivalBladesRole.syncAll(level);
    }

    /**
     * 写入单侧目标（保留该玩家已累积的锦标赛战功，只更换 rivalUuid / side）。
     *
     * <p>「获得新目标」等同于进入一场全新的对决：护盾与虚拟血量必须补满到该玩家当前的上限
     * （初始护盾 + 已累计的额外层数），否则被一路追着打、护盾早已破碎的玩家会带着残盾进入下一场，
     * 而他的新对手却是满盾开局。累计额外层数 {@code tournamentBonusShields} 只由击杀结算
     * {@link #rewardKiller} 增长，这里只补满、不重复叠加。</p>
     */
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
        data.soloGraceTicks = 0;
        data.inClash = false;
        refillShieldsForNewTarget(self, data);
        data.sync();
    }

    /**
     * 把护盾补满到该玩家的锦标赛护盾上限（初始护盾 + 已累计额外层数），并回满虚拟血量。
     *
     * <p>使用「取当前值与上限的较大者」而不是直接赋值，保证不会把 {@link #rewardKiller}
     * 刚发下来的奖励护盾削回去。</p>
     */
    private void refillShieldsForNewTarget(ServerPlayer player, RivalBladesRoleData data) {
        int base = Math.max(1, baseShields.getOrDefault(player.getUUID(),
                Math.max(1, data.tournamentBaseShields)));
        int bonus = Math.max(0, Math.min(data.tournamentBonusShields,
                RivalBladesTournamentRules.MAX_BONUS_SHIELDS));
        int full = base + bonus;
        data.tournamentBaseShields = base;
        data.tournamentBonusShields = bonus;

        // 补满护盾时同步抬高虚拟血量上限并回满。
        SREArmorPlayerComponent armor = SREArmorPlayerComponent.KEY.get(player);
        int target = Math.max(armor.getArmor(), full);
        RivalBladeCombat.setShieldsAndVirtualHealth(player, target, true);
    }

    /** 标记轮空候选人：没有目标，且不会被任何人的攻击命中判定为宿敌。 */
    private void markCandidate(@Nullable ServerPlayer player, boolean notify) {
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
        player.removeEffect(MobEffects.GLOWING);
        data.sync();

        if (notify) {
            notifyCandidate(player);
        }
    }

    /** 给玩家本人发送「你的目标：XXX」（Title 标题 + 聊天栏 + ActionBar + 个人顶部播报）。 */
    private static void notifyTargetAssigned(ServerPlayer player, ServerPlayer target) {
        Component targetMsg = Component.translatable(
                "message.noellesroles.rival_blades.tournament.your_target", target.getDisplayName())
                .withStyle(ChatFormatting.RED);
        Component titleMsg = Component.translatable(
                "message.noellesroles.rival_blades.tournament.your_target", target.getDisplayName())
                .withStyle(ChatFormatting.RED, ChatFormatting.BOLD);
        SRENetworkMessageUtils.sendTitleTime(player, 10, 50, 15);
        SRENetworkMessageUtils.sendTitle(player, titleMsg);
        SRENetworkMessageUtils.sendSubtitle(player, Component.empty());
        player.displayClientMessage(targetMsg, false);
        player.displayClientMessage(targetMsg, true);
        BroadcastCommand.BroadcastMessage(player, targetMsg, BROADCAST_TICKS);
    }

    /** 给轮空候选玩家发送「本轮轮空等待」提示（Title 标题 + 聊天栏 + ActionBar + 个人顶部播报）。 */
    private static void notifyCandidate(ServerPlayer player) {
        Component candidateMsg = Component.translatable(
                "message.noellesroles.rival_blades.tournament.candidate")
                .withStyle(ChatFormatting.YELLOW);
        SRENetworkMessageUtils.sendTitleTime(player, 10, 50, 15);
        SRENetworkMessageUtils.sendTitle(player, Component.translatable(
                "hud.noellesroles.rival_blades.candidate")
                .withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD));
        SRENetworkMessageUtils.sendSubtitle(player, Component.translatable(
                "message.noellesroles.rival_blades.tournament.candidate")
                .withStyle(ChatFormatting.GRAY));
        player.displayClientMessage(candidateMsg, false);
        player.displayClientMessage(candidateMsg, true);
        BroadcastCommand.BroadcastMessage(player, candidateMsg, BROADCAST_TICKS);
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
