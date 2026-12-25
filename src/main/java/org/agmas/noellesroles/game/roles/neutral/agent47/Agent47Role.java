package org.agmas.noellesroles.game.roles.neutral.agent47;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.CustomWinnerRole;
import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREArmorPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameRoundEndComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.content.item.SleepingBagManager;
import io.wifi.starrailexpress.event.OnGameTrueStarted;
import io.wifi.starrailexpress.event.OnPlayerDeath;
import io.wifi.starrailexpress.event.OnPlayerDeathWithKiller;
import io.wifi.starrailexpress.game.DiscountShopEntry;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.GameUtils.WinStatus;
import io.wifi.starrailexpress.game.KillerKnifeShopEntry;
import io.wifi.starrailexpress.game.ShopContent;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.morph.MorphApi;
import io.wifi.starrailexpress.morph.MorphAppearance;
import io.wifi.starrailexpress.util.ShopEntry;
import io.wifi.starrailexpress.util.Scheduler;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.economy.MoneyFlow;
import org.agmas.noellesroles.game.roles.innocence.magician.MagicianDisguiseHelper;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role_data.neutral.Agent47RoleData;
import org.agmas.noellesroles.utils.MoneyUtils;
import org.agmas.noellesroles.utils.RoleUtils;
import org.agmas.noellesroles.utils.TestRoleHelper;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class Agent47Role extends CustomWinnerRole {
    /** 职业主题色：墨绿（#2F5D3A），与旗帜贴图 mood_agent47.png 的色阶保持一致。 */
    public static final int THEME_COLOR = 0xFF2F5D3A;
    public static final ResourceLocation DEATH_REASON_MISKILL_CIVILIAN = Noellesroles.id("agent47_miskill_civilian");
    public static final ResourceLocation SKILL_STUN_ID = Noellesroles.id("agent47_stun");
    public static final ResourceLocation SKILL_STEAL_ID = Noellesroles.id("agent47_steal");

    public static final int KILL_TARGET_REWARD = 150;
    public static final int MISKILL_PENALTY = 200;
    public static final int STUN_DURATION_TICKS = 10 * 20;
    public static final int STUN_COOLDOWN_SECONDS = 60;
    public static final int STEAL_COOLDOWN_SECONDS = 100;
    private static final double SKILL_RANGE = 4.0D;

    private static final Map<UUID, Long> STUNNED_UNTIL = new ConcurrentHashMap<>();
    private static final ThreadLocal<Boolean> SHOP_BUILDING = ThreadLocal.withInitial(() -> Boolean.FALSE);
    private static boolean registered = false;

    public Agent47Role(ResourceLocation id) {
        super(id, THEME_COLOR, NormalRole.RoleType.INDEPENDENT_WIN_NEUTRAL, SRERole.MoodType.FAKE,
                Integer.MAX_VALUE, true);
        setRoleData(Agent47RoleData::new);
        setNeutrals(true);
        setCanSeeCoin(true);
        setCanUseInstinctAndNightVision(true);
        setKillExtraCoinAwards(0);
        setCustomMoodFlag("noellesroles:hud/mood_agent47");
        setTaskReward(3, 1, ModItems.SILENCED_REVOLVER.getDefaultInstance());
        setTaskRewardMessage("message.noellesroles.agent47.revolver_received");
        // 代号47是新加入的职业，标记为测试中职业
        TestRoleHelper.markAsTestRole(this);
    }

    @Nullable
    public static Agent47RoleData data(@Nullable Player player) {
        return player == null ? null : RoleData.getNullable(Agent47RoleData.class, player);
    }

    public static boolean isAgent47(@Nullable Player player) {
        return player != null && player.level() != null
                && SREGameWorldComponent.KEY.get(player.level()).getRole(player) instanceof Agent47Role;
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;

        // 一次注册双技能：主技能击晕（60s），副技能潜行+技能键窃取（100s）
        RoleSkill.register(ModRoles.AGENT47,
                RoleSkill.skill(SKILL_STUN_ID, "skill.noellesroles.agent47.stun", Agent47Role::useStunSkill)
                        .cooldownSeconds(STUN_COOLDOWN_SECONDS)
                        .showOnHud(true)
                        .recordReplay()
                        .noAnnouncement()
                        .build(),
                RoleSkill.skill(SKILL_STEAL_ID, "skill.noellesroles.agent47.steal", Agent47Role::useStealSkill)
                        .cooldownSeconds(STEAL_COOLDOWN_SECONDS)
                        .shifted(true)
                        .showOnHud(true)
                        .recordReplay()
                        .noAnnouncement()
                        .build());

        OnGameTrueStarted.EVENT.register(level -> {
            STUNNED_UNTIL.clear();
            for (ServerPlayer player : level.players()) {
                if (isAgent47(player) && GameUtils.isPlayerAliveAndSurvival(player)) {
                    Agent47RoleData data = data(player);
                    if (data != null && !data.initialized) {
                        initializeTargets(player, data);
                    }
                }
            }
        });

        OnPlayerDeathWithKiller.EVENT.register((victim, killer, deathReason) -> {
            if (victim != null) {
                STUNNED_UNTIL.remove(victim.getUUID());
            }
            if (!(victim instanceof ServerPlayer victimSp) || !(victim.level() instanceof ServerLevel level)) {
                return;
            }
            handlePlayerKilled(level, victimSp, killer instanceof ServerPlayer sp ? sp : null);
        });

        OnPlayerDeath.EVENT.register((victim, deathReason) -> {
            if (victim != null) {
                STUNNED_UNTIL.remove(victim.getUUID());
            }
            if (!(victim instanceof ServerPlayer victimSp) || !(victim.level() instanceof ServerLevel level)) {
                return;
            }
            // 死亡管线先触发 OnPlayerDeath，再触发 OnPlayerDeathWithKiller。
            // 此处只记录"死者曾是我的目标"的快照，不动目标名单；名单的移除与补位统一留到击杀结算阶段，
            // 否则结算时名单里已无此人，会被误判成"误杀非目标"从而扣钱甚至自杀。
            markPendingTargetDeath(level, victimSp.getUUID());
        });
    }

    public static void tick(ServerPlayer agent47, Agent47RoleData data) {
        if (!GameUtils.isGameStarted || !isAgent47(agent47) || !GameUtils.isPlayerAliveAndSurvival(agent47)) {
            return;
        }
        if (!data.initialized) {
            initializeTargets(agent47, data);
            return;
        }

        ServerLevel level = agent47.serverLevel();
        if (agent47.tickCount % 10 == 0) {
            boolean changed = false;
            boolean invincibleReplaced = false;
            boolean invisibleReplaced = false;

            for (int i = data.explicitTargets.size() - 1; i >= 0; i--) {
                UUID targetId = data.explicitTargets.get(i);
                ServerPlayer target = level.getServer().getPlayerList().getPlayer(targetId);
                if (!isEligibleTarget(agent47, target)) {
                    boolean invincible = isInvincibleTarget(target);
                    boolean invisible = !invincible && isInvisibleTarget(target);
                    data.explicitTargets.remove(i);
                    changed = true;
                    if (invincible) {
                        invincibleReplaced = true;
                    }
                    if (invisible) {
                        invisibleReplaced = true;
                    }
                }
            }

            for (int i = data.hiddenTargets.size() - 1; i >= 0; i--) {
                UUID targetId = data.hiddenTargets.get(i);
                ServerPlayer target = level.getServer().getPlayerList().getPlayer(targetId);
                if (!isEligibleTarget(agent47, target)) {
                    boolean invincible = isInvincibleTarget(target);
                    boolean invisible = !invincible && isInvisibleTarget(target);
                    data.hiddenTargets.remove(i);
                    changed = true;
                    if (invincible) {
                        invincibleReplaced = true;
                    }
                    if (invisible) {
                        invisibleReplaced = true;
                    }
                }
            }

            // 无论是首次选目标时候选者暂时都不可选，还是目标失效后当场没有合适的补位人选，
            // 都按名额持续补满；否则 initialized 会永久定死在 0/0，HUD 与本能透视都看不到目标。
            boolean refilled = fillMissingTargets(agent47, data);
            if (refilled) {
                changed = true;
            }

            if (changed) {
                data.sync();
                if (refilled) {
                    if (invincibleReplaced) {
                        agent47.displayClientMessage(
                                Component.translatable("message.noellesroles.agent47.target_invincible_replaced")
                                        .withStyle(ChatFormatting.YELLOW),
                                true);
                    }
                    if (invisibleReplaced) {
                        agent47.displayClientMessage(
                                Component.translatable("message.noellesroles.agent47.target_invisible_replaced")
                                        .withStyle(ChatFormatting.YELLOW),
                                true);
                    }
                }
            }
            announceContractIfNeeded(agent47, data);
        }

        if (data.hasMetKillGoal() && isSleepingOnBed(agent47)) {
            RoleUtils.customWinnerWin(level, WinStatus.CUSTOM, ModRoles.AGENT47_ID.getPath(),
                    OptionalInt.of(ModRoles.AGENT47.color()));
        }
    }

    private static void initializeTargets(ServerPlayer agent47, Agent47RoleData data) {
        ServerLevel level = agent47.serverLevel();
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);
        int startingCount = game.getStartingPlayerCount();
        if (startingCount <= 0) {
            startingCount = level.getPlayers(GameUtils::isPlayerAliveAndSurvival).size();
        }
        int total = Math.max(1, startingCount / 6);

        data.explicitTargets.clear();
        data.hiddenTargets.clear();
        data.pendingTargetDeaths.clear();
        data.requiredKills = total;
        data.killedTargets = 0;
        data.contractAnnounced = false;

        // 候选者分两档：优先档（无护盾 / 不在里世界 / 不在领域里）排在前面，
        // 名额不够时才用兜底档补齐；两档各自洗牌，避免总是同一批人。
        fillMissingTargets(agent47, data);
        // 放在选目标之后：即使选目标过程中途异常，也不会把 initialized 卡死在空名单状态。
        data.initialized = true;
        data.sync();
        announceContractIfNeeded(agent47, data);
    }

    /**
     * 按当前契约名额补齐缺失的明确 / 隐藏目标。
     *
     * <p>优先从「没有护盾、不在里世界、不在领域里」的候选者中挑选，优先档不够时才用兜底档；
     * 候选者暂时全是无敌 / 隐身 / 未存活时返回 {@code false}，由下一次检查继续重试。</p>
     */
    private static boolean fillMissingTargets(ServerPlayer agent47, Agent47RoleData data) {
        if (data.requiredKills <= 0) {
            return false;
        }
        int explicitQuota = (data.requiredKills + 1) / 2;
        int hiddenQuota = data.requiredKills / 2;
        int explicitNeed = Math.max(0, explicitQuota - data.explicitTargets.size());
        int hiddenNeed = Math.max(0, hiddenQuota - data.hiddenTargets.size());
        if (explicitNeed <= 0 && hiddenNeed <= 0) {
            return false;
        }

        CandidatePool pool = collectCandidates(agent47, data);
        Collections.shuffle(pool.preferred());
        Collections.shuffle(pool.fallback());
        List<ServerPlayer> candidates = new ArrayList<>(pool.preferred());
        candidates.addAll(pool.fallback());

        int idx = 0;
        boolean added = false;
        for (int i = 0; i < explicitNeed && idx < candidates.size(); i++) {
            data.explicitTargets.add(candidates.get(idx++).getUUID());
            added = true;
        }
        for (int i = 0; i < hiddenNeed && idx < candidates.size(); i++) {
            data.hiddenTargets.add(candidates.get(idx++).getUUID());
            added = true;
        }
        return added;
    }

    /** 首次拿到明确目标后，把明确目标姓名与隐藏目标数量播报给代号47。 */
    private static void announceContractIfNeeded(ServerPlayer agent47, Agent47RoleData data) {
        if (data.contractAnnounced || data.explicitTargets.isEmpty()) {
            return;
        }
        data.contractAnnounced = true;
        var names = Component.empty();
        boolean first = true;
        for (UUID targetId : data.explicitTargets) {
            ServerPlayer target = agent47.serverLevel().getServer().getPlayerList().getPlayer(targetId);
            Component name = target != null ? target.getName() : Component.literal(targetId.toString());
            if (!first) {
                names.append(Component.literal(", "));
            }
            names.append(name);
            first = false;
        }
        agent47.displayClientMessage(
                Component.translatable("message.noellesroles.agent47.contract_started",
                        names, Integer.toString(data.hiddenTargets.size()))
                        .withStyle(ChatFormatting.GOLD),
                false);
    }

    private static void handlePlayerKilled(ServerLevel level, ServerPlayer victim, @Nullable ServerPlayer killer) {
        if (killer != null && isAgent47(killer) && !killer.getUUID().equals(victim.getUUID())
                && GameUtils.isPlayerAliveAndSurvival(killer)) {
            Agent47RoleData data = data(killer);
            if (data != null) {
                boolean wasExplicit = data.explicitTargets.remove(victim.getUUID());
                boolean wasHidden = data.hiddenTargets.remove(victim.getUUID());
                // 名单可能已被 tick 补位逻辑清掉，此时用快照兜底，避免把击杀目标误判成误杀
                boolean wasTarget = data.pendingTargetDeaths.remove(victim.getUUID());
                if (wasExplicit || wasHidden || wasTarget) {
                    if (wasExplicit) {
                        addReplacementTarget(killer, data, true);
                    }
                    if (wasHidden) {
                        addReplacementTarget(killer, data, false);
                    }
                    data.killedTargets++;
                    data.sync();

                    MoneyFlow.recordIncome(killer, MoneyFlow.IncomeType.KILL, KILL_TARGET_REWARD);
                    MoneyUtils.addToBalance(killer, KILL_TARGET_REWARD);

                    if (data.hasMetKillGoal()) {
                        killer.displayClientMessage(
                                Component.translatable("message.noellesroles.agent47.goal_completed",
                                        KILL_TARGET_REWARD)
                                        .withStyle(ChatFormatting.GOLD),
                                true);
                    } else {
                        killer.displayClientMessage(
                                Component.translatable("message.noellesroles.agent47.kill_target_reward",
                                        KILL_TARGET_REWARD, data.killedTargets, data.requiredKills)
                                        .withStyle(ChatFormatting.GREEN),
                                true);
                    }
                } else {
                    int balance = MoneyUtils.getBalance(killer);
                    if (balance >= MISKILL_PENALTY) {
                        MoneyUtils.cost(killer, MISKILL_PENALTY);
                        killer.displayClientMessage(
                                Component.translatable("message.noellesroles.agent47.miskill_penalty",
                                        MISKILL_PENALTY)
                                        .withStyle(ChatFormatting.RED),
                                true);
                    } else {
                        killer.displayClientMessage(
                                Component.translatable("message.noellesroles.agent47.miskill_death")
                                        .withStyle(ChatFormatting.DARK_RED),
                                true);
                        Scheduler.schedule(() -> {
                            if (GameUtils.isPlayerAliveAndSurvival(killer)) {
                                GameUtils.forceKillPlayer(killer, true, null, DEATH_REASON_MISKILL_CIVILIAN);
                            }
                        }, 1);
                    }
                }
            }
        }

        // 若目标是其他途径（或由他人击杀）死亡，仍需补充同类型目标
        reassignTargetAcrossAgents(level, victim.getUUID());
    }

    /**
     * 记录"该死者曾是某些代号47 的目标"的快照，不修改目标名单。
     *
     * <p>死亡管线会先触发 {@code OnPlayerDeath}、再触发 {@code OnPlayerDeathWithKiller}，
     * 若在前者里就把目标从名单移除，击杀结算阶段就再也认不出这是自己的目标。</p>
     */
    private static void markPendingTargetDeath(ServerLevel level, UUID deadId) {
        for (ServerPlayer player : level.players()) {
            if (!isAgent47(player) || !GameUtils.isPlayerAliveAndSurvival(player)) {
                continue;
            }
            Agent47RoleData data = data(player);
            if (data == null || !data.initialized) {
                continue;
            }
            if (data.isAnyTarget(deadId)) {
                data.pendingTargetDeaths.add(deadId);
            }
        }
    }

    /**
     * 把死者从所有代号47 的目标名单中移除，并补上同类型的新目标。
     *
     * <p>由击杀结算阶段统一调用，避免在死亡事件阶段提前清空名单导致目标被误判成"误杀"。</p>
     */
    private static void reassignTargetAcrossAgents(ServerLevel level, UUID deadId) {
        for (ServerPlayer player : level.players()) {
            if (!isAgent47(player) || !GameUtils.isPlayerAliveAndSurvival(player)) {
                continue;
            }
            Agent47RoleData data = data(player);
            if (data == null || !data.initialized) {
                continue;
            }
            boolean removedExplicit = data.explicitTargets.remove(deadId);
            boolean removedHidden = data.hiddenTargets.remove(deadId);
            data.pendingTargetDeaths.remove(deadId);
            if (removedExplicit) {
                addReplacementTarget(player, data, true);
            }
            if (removedHidden) {
                addReplacementTarget(player, data, false);
            }
            if (removedExplicit || removedHidden) {
                data.sync();
            }
        }
    }

    private static boolean addReplacementTarget(ServerPlayer agent47, Agent47RoleData data, boolean explicit) {
        CandidatePool pool = collectCandidates(agent47, data);
        // 补位时同样优先挑「没有护盾、不在里世界、不在领域里」的候选者，
        // 优先档一个都没有时才退而求其次用兜底档，保证目标名额尽量补满。
        List<ServerPlayer> pickFrom = pool.preferred().isEmpty() ? pool.fallback() : pool.preferred();
        if (pickFrom.isEmpty()) {
            return false;
        }
        ServerPlayer picked = pickFrom.get(agent47.getRandom().nextInt(pickFrom.size()));
        if (explicit) {
            data.explicitTargets.add(picked.getUUID());
        } else {
            data.hiddenTargets.add(picked.getUUID());
        }
        return true;
    }

    /**
     * 把候选者分成两档的候选池：
     * <ul>
     *   <li>优先档 {@code preferred}：既没有护盾、也不在里世界、也不在任何领域里；</li>
     *   <li>兜底档 {@code fallback}：其余已通过 {@link Agent47Role#isEligibleTarget} 的合格目标。</li>
     * </ul>
     *
     * <p>两档里的玩家全都是「可被锁定」的合格目标，分档只影响挑选顺序：
     * 只要优先档还有人，就不会把兜底档的人选为契约目标。</p>
     */
    private record CandidatePool(List<ServerPlayer> preferred, List<ServerPlayer> fallback) {
    }

    private static CandidatePool collectCandidates(ServerPlayer agent47, Agent47RoleData data) {
        List<ServerPlayer> preferred = new ArrayList<>();
        List<ServerPlayer> fallback = new ArrayList<>();
        for (ServerPlayer other : agent47.serverLevel().players()) {
            if (other == agent47 || data.isAnyTarget(other.getUUID())) {
                continue;
            }
            if (!isEligibleTarget(agent47, other)) {
                continue;
            }
            if (isPreferredTarget(other)) {
                preferred.add(other);
            } else {
                fallback.add(other);
            }
        }
        return new CandidatePool(preferred, fallback);
    }

    /**
     * 硬性门槛：只有「存活且未被无敌 / 隐身药水效果保护」的现界玩家才能成为契约目标。
     *
     * <p>隐身判定按药水效果来：怀旧者里世界、归途旅人「旧日渡口·末班车」等处都会挂
     * {@link MobEffects#INVISIBILITY}，加上这一条后里世界中的玩家不会再被锁成目标。</p>
     */
    private static boolean isEligibleTarget(ServerPlayer agent47, @Nullable ServerPlayer target) {
        if (target == null || target == agent47) {
            return false;
        }
        if (target.level() != agent47.level()) {
            return false;
        }
        if (!GameUtils.isPlayerAliveAndSurvival(target)) {
            return false;
        }
        if (isInvincibleTarget(target) || isInvisibleTarget(target)) {
            return false;
        }
        return true;
    }

    /** 目标是否处于无敌状态（药水效果判定）。 */
    private static boolean isInvincibleTarget(@Nullable ServerPlayer target) {
        return target != null && target.hasEffect(ModEffects.INVINCIBLE);
    }

    /** 目标是否隐身（药水效果判定，含怀旧者 / 归途旅人里世界带来的隐身）。 */
    private static boolean isInvisibleTarget(@Nullable ServerPlayer target) {
        return target != null && (target.hasEffect(MobEffects.INVISIBILITY) || target.isInvisible());
    }

    /**
     * 软优先条件（只影响挑选顺序，不取消资格）：
     * 目标身上没有护盾、不在任何里世界里、也不处在任何领域中。
     *
     * <p>里世界统一走 {@link ModEffects#isInBackworldOrWraithDimension}（怀旧者 / 归途旅人 /
     * 布袋鬼里世界与未现形冤魂维度）；领域统一走 {@link ModEffects#isInAnyDomain}，
     * 覆盖领域标记药水效果 {@link ModEffects#DOMAIN_MARK} 与各领域管理器的实际成员判定；
     * 护盾取 {@link SREArmorPlayerComponent#getAllArmorCount()}（普通护盾 + 未到期限时护盾）。</p>
     */
    private static boolean isPreferredTarget(ServerPlayer target) {
        if (ModEffects.isInBackworldOrWraithDimension(target) || ModEffects.isInAnyDomain(target)) {
            return false;
        }
        SREArmorPlayerComponent armor = SREArmorPlayerComponent.KEY.get(target);
        return armor == null || armor.getAllArmorCount() <= 0;
    }

    public static boolean useStunSkill(RoleSkill.RoleSkillContext ctx) {
        ServerPlayer agent47 = ctx.player();
        if (agent47.isSpectator() || !GameUtils.isGameStarted || !isAgent47(agent47)
                || !GameUtils.isPlayerAliveAndSurvival(agent47)) {
            return false;
        }
        ServerPlayer target = resolveAimTarget(agent47, ctx.target());
        if (target == null) {
            agent47.displayClientMessage(
                    Component.translatable("message.noellesroles.agent47.no_target")
                            .withStyle(ChatFormatting.RED),
                    true);
            return false;
        }
        if (!isFacingBack(agent47, target)) {
            agent47.displayClientMessage(
                    Component.translatable("message.noellesroles.agent47.not_behind_target")
                            .withStyle(ChatFormatting.RED),
                    true);
            return false;
        }

        target.addEffect(new MobEffectInstance(ModEffects.MOVE_BANED, STUN_DURATION_TICKS, 0, false, false, true));
        target.addEffect(new MobEffectInstance(ModEffects.TURN_BANED, STUN_DURATION_TICKS, 0, false, false, true));
        target.addEffect(new MobEffectInstance(ModEffects.USED_BANED, STUN_DURATION_TICKS, 0, false, false, true));
        // 击晕期间同时禁言（语音）与禁止聊天栏：发送的文字聊天不会被任何人看到
        target.addEffect(new MobEffectInstance(ModEffects.VOICE_SILENCE, STUN_DURATION_TICKS, 0, false, false, true));
        target.addEffect(new MobEffectInstance(ModEffects.CHAT_BAN, STUN_DURATION_TICKS, 0, false, false, true));
        target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, STUN_DURATION_TICKS, 0, false, false, true));
        STUNNED_UNTIL.put(target.getUUID(), agent47.serverLevel().getGameTime() + STUN_DURATION_TICKS);

        agent47.serverLevel().playSound(null, target.getX(), target.getEyeY(), target.getZ(),
                SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.PLAYERS, 0.9F, 0.7F);
        target.displayClientMessage(
                Component.translatable("message.noellesroles.agent47.stunned_victim")
                        .withStyle(ChatFormatting.RED),
                true);
        agent47.displayClientMessage(
                Component.translatable("message.noellesroles.agent47.stun_success", target.getName())
                        .withStyle(ChatFormatting.GREEN),
                true);
        return true;
    }

    public static boolean useStealSkill(RoleSkill.RoleSkillContext ctx) {
        ServerPlayer agent47 = ctx.player();
        if (agent47.isSpectator() || !GameUtils.isGameStarted || !isAgent47(agent47)
                || !GameUtils.isPlayerAliveAndSurvival(agent47)) {
            return false;
        }
        Agent47RoleData data = data(agent47);
        if (data == null) {
            return false;
        }
        ServerPlayer target = resolveAimTarget(agent47, ctx.target());
        if (target == null) {
            agent47.displayClientMessage(
                    Component.translatable("message.noellesroles.agent47.no_target")
                            .withStyle(ChatFormatting.RED),
                    true);
            return false;
        }
        if (!isStunned(target)) {
            agent47.displayClientMessage(
                    Component.translatable("message.noellesroles.agent47.target_not_stunned")
                            .withStyle(ChatFormatting.RED),
                    true);
            return false;
        }

        swapSkins(agent47, target);
        ItemStack stolenItem = stealRandomShopEntry(agent47, data, target);

        agent47.serverLevel().playSound(null, agent47.getX(), agent47.getEyeY(), agent47.getZ(),
                SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.PLAYERS, 0.8F, 1.1F);

        if (stolenItem != null && !stolenItem.isEmpty()) {
            agent47.displayClientMessage(
                    Component.translatable("message.noellesroles.agent47.steal_success_with_item",
                            target.getName(), stolenItem.getHoverName())
                            .withStyle(ChatFormatting.GOLD),
                    true);
        } else {
            agent47.displayClientMessage(
                    Component.translatable("message.noellesroles.agent47.steal_skin_only",
                            target.getName())
                            .withStyle(ChatFormatting.AQUA),
                    true);
        }
        return true;
    }

    public static InteractionResultHolder<ItemStack> useIntel(Player player, ItemStack stack) {
        if (!(player instanceof ServerPlayer agent47)) {
            return InteractionResultHolder.fail(stack);
        }
        if (!GameUtils.isGameStarted || !isAgent47(agent47) || !GameUtils.isPlayerAliveAndSurvival(agent47)) {
            agent47.displayClientMessage(
                    Component.translatable("message.noellesroles.agent47.not_agent47")
                            .withStyle(ChatFormatting.RED),
                    true);
            return InteractionResultHolder.fail(stack);
        }
        Agent47RoleData data = data(agent47);
        if (data == null || data.hiddenTargets.isEmpty()) {
            agent47.displayClientMessage(
                    Component.translatable("message.noellesroles.agent47.no_hidden_target")
                            .withStyle(ChatFormatting.YELLOW),
                    true);
            return InteractionResultHolder.fail(stack);
        }

        UUID revealedId = revealRandomHiddenTarget(agent47);
        if (revealedId == null) {
            return InteractionResultHolder.fail(stack);
        }

        if (!agent47.isCreative()) {
            stack.shrink(1);
        }
        agent47.serverLevel().playSound(null, agent47.getX(), agent47.getEyeY(), agent47.getZ(),
                SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.9F, 1.0F);

        ServerPlayer revealedPlayer = agent47.serverLevel().getServer().getPlayerList().getPlayer(revealedId);
        Component targetName = revealedPlayer != null ? revealedPlayer.getName() : Component.literal(revealedId.toString());
        agent47.displayClientMessage(
                Component.translatable("message.noellesroles.agent47.intel_revealed", targetName)
                        .withStyle(ChatFormatting.GOLD),
                true);
        return InteractionResultHolder.consume(stack);
    }

    /**
     * 随机把一个隐藏目标转为明确目标。
     *
     * <p>情报道具与「领袖招募代号47为追随者」共用这一份逻辑，避免两处逻辑走偏。</p>
     *
     * @param agent47 代号47玩家
     * @return 被揭示的目标 UUID；没有隐藏目标（或没有代号47数据）时返回 {@code null}
     */
    @Nullable
    public static UUID revealRandomHiddenTarget(ServerPlayer agent47) {
        Agent47RoleData data = data(agent47);
        if (data == null || data.hiddenTargets.isEmpty()) {
            return null;
        }
        int pickIndex = agent47.getRandom().nextInt(data.hiddenTargets.size());
        UUID revealedId = data.hiddenTargets.remove(pickIndex);
        if (!data.explicitTargets.contains(revealedId)) {
            data.explicitTargets.add(revealedId);
        }
        data.sync();
        return revealedId;
    }

    @Nullable
    private static ServerPlayer resolveAimTarget(ServerPlayer agent47, @Nullable UUID hintedTarget) {
        if (hintedTarget != null) {
            ServerPlayer candidate = agent47.serverLevel().getServer().getPlayerList().getPlayer(hintedTarget);
            if (candidate != null && candidate != agent47 && candidate.level() == agent47.level()
                    && GameUtils.isPlayerAliveAndSurvival(candidate)
                    && candidate.distanceTo(agent47) <= SKILL_RANGE
                    && agent47.hasLineOfSight(candidate)) {
                return candidate;
            }
        }
        HitResult hit = ProjectileUtil.getHitResultOnViewVector(agent47,
                entity -> entity instanceof ServerPlayer sp
                        && sp != agent47
                        && GameUtils.isPlayerAliveAndSurvival(sp),
                SKILL_RANGE);
        if (hit instanceof EntityHitResult ehr && ehr.getEntity() instanceof ServerPlayer target) {
            return target;
        }
        return null;
    }

    private static boolean isFacingBack(ServerPlayer attacker, ServerPlayer target) {
        Vec3 toAttacker = new Vec3(attacker.getX() - target.getX(), 0.0D, attacker.getZ() - target.getZ());
        if (toAttacker.lengthSqr() < 1.0E-4D) {
            return true;
        }
        Vec3 targetLook = Vec3.directionFromRotation(0.0F, target.getYRot());
        Vec3 horizontalLook = new Vec3(targetLook.x, 0.0D, targetLook.z);
        if (horizontalLook.lengthSqr() < 1.0E-4D) {
            return false;
        }
        return horizontalLook.normalize().dot(toAttacker.normalize()) < 0.0D;
    }

    private static boolean isStunned(ServerPlayer target) {
        Long until = STUNNED_UNTIL.get(target.getUUID());
        if (until == null || until <= target.serverLevel().getGameTime()) {
            return false;
        }
        return target.hasEffect(ModEffects.MOVE_BANED);
    }

    private static void swapSkins(ServerPlayer first, ServerPlayer second) {
        MorphAppearance firstAppearance = MorphApi.getAppearance(first);
        MorphAppearance secondAppearance = MorphApi.getAppearance(second);
        applyAppearance(first, second, secondAppearance);
        applyAppearance(second, first, firstAppearance);
    }

    private static void applyAppearance(ServerPlayer receiver, ServerPlayer sourceOwner,
            MorphAppearance sourceAppearance) {
        if (sourceAppearance.isNone()) {
            MorphApi.morphToPlayer(receiver, sourceOwner.getUUID());
        } else if (sourceAppearance.isPlayer() && sourceAppearance.targetPlayer() != null) {
            MorphApi.morphToPlayer(receiver, sourceAppearance.targetPlayer());
        } else if (sourceAppearance.isTexture() && sourceAppearance.texture() != null) {
            MorphApi.morphToTexture(receiver, sourceAppearance.texture(), sourceAppearance.slim());
        }
    }

    @Nullable
    private static ItemStack stealRandomShopEntry(ServerPlayer agent47, Agent47RoleData data, ServerPlayer target) {
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(agent47.level());
        SRERole sourceRole = game.getRole(target);
        if (sourceRole == null) {
            return null;
        }
        if (ModRoles.MAGICIAN_ID.equals(sourceRole.identifier())) {
            sourceRole = MagicianDisguiseHelper.resolveDisguisedRole(target);
        }
        if (sourceRole == null) {
            return null;
        }

        List<ShopEntry> rawEntries = getStaticEntriesForRole(sourceRole);
        if (rawEntries.isEmpty()) {
            return null;
        }

        Set<Item> ownedItems = new HashSet<>();
        for (ShopEntry existing : ShopContent.getShopEntries(ModRoles.AGENT47, agent47)) {
            if (existing != null && !existing.stack().isEmpty()) {
                ownedItems.add(existing.stack().getItem());
            }
        }

        List<Integer> validIndices = new ArrayList<>();
        for (int i = 0; i < rawEntries.size(); i++) {
            ShopEntry entry = rawEntries.get(i);
            if (!isCopyableShopEntry(sourceRole, entry)) {
                continue;
            }
            if (ownedItems.contains(entry.stack().getItem())) {
                continue;
            }
            validIndices.add(i);
        }
        if (validIndices.isEmpty()) {
            return null;
        }

        int chosenIndex = validIndices.get(agent47.getRandom().nextInt(validIndices.size()));
        data.stolenShopEntries.add(new Agent47RoleData.StolenShopRef(sourceRole.identifier(), chosenIndex));
        data.sync();
        return rawEntries.get(chosenIndex).stack().copy();
    }

    private static List<ShopEntry> getStaticEntriesForRole(SRERole role) {
        if (Boolean.TRUE.equals(SHOP_BUILDING.get())) {
            return List.of();
        }
        SHOP_BUILDING.set(Boolean.TRUE);
        try {
            List<ShopEntry> entries = ShopContent.getShopEntries(role, null);
            return entries == null ? List.of() : entries;
        } catch (Throwable t) {
            SRE.LOGGER.debug("Agent47 skipped reading shop entries for {}", role.identifier(), t);
            return List.of();
        } finally {
            SHOP_BUILDING.set(Boolean.FALSE);
        }
    }

    /**
     * 判断商店条目是否可以安全复制：
     * 排除一切依赖目标职业 RoleData 的条目，以及所有非标准通用疯狂模式。
     */
    private static boolean isCopyableShopEntry(SRERole sourceRole, @Nullable ShopEntry entry) {
        if (entry == null || entry.stack() == null || entry.stack().isEmpty()) {
            return false;
        }
        Class<?> entryClass = entry.getClass();
        boolean standardEntry = entryClass == ShopEntry.class
                || entryClass == KillerKnifeShopEntry.class
                || entryClass == DiscountShopEntry.class
                || entryClass.getEnclosingClass() == ShopContent.class;
        if (!standardEntry) {
            return false;
        }
        if (entry.stack().is(TMMItems.PSYCHO_MODE)) {
            return entryClass.getEnclosingClass() == ShopContent.class && !usesRoleSpecificPsycho(sourceRole);
        }
        return true;
    }

    private static boolean usesRoleSpecificPsycho(SRERole role) {
        Class<?> roleClass = role.getClass();
        return isOverriddenOnRole(roleClass, "onPsychoStart", Player.class, SREPlayerPsychoComponent.class)
                || isOverriddenOnRole(roleClass, "onPsychoOver", Player.class, SREPlayerPsychoComponent.class)
                || isOverriddenOnRole(roleClass, "onPsychoGiveItem", Player.class, SREPlayerPsychoComponent.class)
                || isOverriddenOnRole(roleClass, "getPsychoSupportedWeapons", Player.class)
                || isOverriddenOnRole(roleClass, "isPsychoSupportedWeapon", Player.class, ItemStack.class);
    }

    private static boolean isOverriddenOnRole(Class<?> roleClass, String methodName, Class<?>... paramTypes) {
        try {
            Method m = roleClass.getMethod(methodName, paramTypes);
            return m.getDeclaringClass() != SRERole.class;
        } catch (NoSuchMethodException e) {
            return false;
        }
    }

    @Override
    public List<ShopEntry> getShopEntries(@Nullable Player player) {
        List<ShopEntry> entries = new ArrayList<>();
        entries.add(new ShopEntry(TMMItems.SNIPER_RIFLE.getDefaultInstance(), 350, ShopEntry.Type.WEAPON));
        entries.add(new ShopEntry(TMMItems.MAGNUM_BULLET.getDefaultInstance(), 50, ShopEntry.Type.WEAPON));
        entries.add(new ShopEntry(TMMItems.LOCKPICK.getDefaultInstance(), 50, ShopEntry.Type.TOOL));
        entries.add(new ShopEntry(ModItems.INTEL.getDefaultInstance(), 150, ShopEntry.Type.TOOL));

        if (player == null || Boolean.TRUE.equals(SHOP_BUILDING.get())) {
            return entries;
        }
        Agent47RoleData data = data(player);
        if (data == null || data.stolenShopEntries.isEmpty()) {
            return entries;
        }

        SHOP_BUILDING.set(Boolean.TRUE);
        try {
            for (Agent47RoleData.StolenShopRef ref : data.stolenShopEntries) {
                SRERole sourceRole = TMMRoles.ROLES.get(ref.roleId());
                if (sourceRole == null) {
                    continue;
                }
                List<ShopEntry> roleEntries = ShopContent.getShopEntries(sourceRole, null);
                if (roleEntries == null || ref.entryIndex() < 0 || ref.entryIndex() >= roleEntries.size()) {
                    continue;
                }
                ShopEntry original = roleEntries.get(ref.entryIndex());
                if (isCopyableShopEntry(sourceRole, original)) {
                    entries.add(new SafeCopiedShopEntry(original));
                }
            }
        } catch (Throwable t) {
            SRE.LOGGER.debug("Agent47 failed to append stolen shop entries", t);
        } finally {
            SHOP_BUILDING.set(Boolean.FALSE);
        }
        return entries;
    }

    private static boolean isSleepingOnBed(Player player) {
        return player.isSleeping() && !SleepingBagManager.isLying(player);
    }

    @Override
    public WinStatus checkWin(ServerPlayer player, WinStatus winStatus) {
        if (!isAgent47(player) || !GameUtils.isPlayerAliveAndSurvival(player)) {
            return WinStatus.NOT_MODIFY;
        }
        Agent47RoleData data = data(player);
        if (data != null && data.hasMetKillGoal() && isSleepingOnBed(player)) {
            return WinStatus.CUSTOM;
        }
        return WinStatus.NOT_MODIFY;
    }

    @Override
    public boolean didPlayerWin(ServerPlayer player, boolean original, WinStatus status) {
        if (!isAgent47(player)) {
            return original;
        }
        Agent47RoleData data = data(player);
        if (data == null || !data.hasMetKillGoal()) {
            return original;
        }
        var roundEnd = SREGameRoundEndComponent.KEY.get(player.level());
        return original || (status == WinStatus.CUSTOM && roundEnd != null
                && identifier().getPath().equals(roundEnd.CustomWinnerID));
    }

    private static final class SafeCopiedShopEntry extends ShopEntry {
        private final ShopEntry delegate;

        private SafeCopiedShopEntry(@NotNull ShopEntry delegate) {
            super(delegate.stack() == null ? ItemStack.EMPTY : delegate.stack().copy(),
                    delegate.price(), delegate.type(), delegate.currency(), delegate.weight());
            this.delegate = delegate;
            if (delegate.getFailedMessage() != null) {
                setFailedMessage(delegate.getFailedMessage());
            }
        }

        @Override
        public boolean canDisplay(@NotNull Player player) {
            try {
                return delegate.canDisplay(player);
            } catch (Throwable t) {
                return false;
            }
        }

        @Override
        public boolean canBuy(@NotNull Player player) {
            if (!super.canBuy(player)) {
                return false;
            }
            try {
                return delegate.canBuy(player);
            } catch (Throwable t) {
                return false;
            }
        }

        @Override
        public boolean onBuy(@NotNull Player player) {
            try {
                return delegate.onBuy(player);
            } catch (Throwable t) {
                return false;
            }
        }
    }
}
