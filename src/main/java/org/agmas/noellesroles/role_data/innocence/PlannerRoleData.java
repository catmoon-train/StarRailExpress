package org.agmas.noellesroles.role_data.innocence;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.cca.SREPlayerTaskComponent;
import io.wifi.starrailexpress.cca.SREPlayerTaskComponent.Task;
import io.wifi.starrailexpress.cca.SREPlayerTaskComponent.TrainTask;
import io.wifi.starrailexpress.event.GameplayExtensionEvents;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.modes.doors.SREDoorGameMode;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.client.scene.SceneTaskManager;
import org.agmas.noellesroles.game.economy.MoneyFlow;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.MoneyUtils;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 规划大师职业数据：预知自己的下一个任务、推荐任务与任务刷新。
 *
 * <p>
 * 被动「预知」：随时知道自身下一个任务的种类与刷新时间（显示在规划大师 HUD，与统一技能 HUD 结合）。
 * 真正的任务由本类在任务组件抽取任务的那一刻直接写入，因此预知结果与实际结果始终一致。
 * </p>
 *
 * <p>
 * 技能「推荐任务」：花 25 金币给准星 32 格内、视线可及的玩家额外添加一项任务
 * （不会与目标已有任务重复；准星下没有人时推荐给自己）。
 * 推荐任务与目标原有任务互为并列任务：完成其中任意一个都算作完成本次任务并进入正常的
 * 心情与金币结算，另一个自动消失；若完成的是推荐任务，平民阵营额外获得 15 金币并额外回复
 * 25% 理智，其它阵营额外获得 5 金币。
 * </p>
 *
 * <p>
 * 专属道具「任务单」：花 75 金币购买，右键 5 格内指针指向的玩家刷新其全部任务
 * （普通任务与并列任务都会刷新），对着空气右键刷新自己的任务；刷新不等于完成任务。
 * </p>
 */
public class PlannerRoleData extends SimpleRoleData {

    /** 推荐任务的金币消耗。 */
    public static final int RECOMMEND_COST = 25;
    /** 推荐任务技能冷却（秒）。 */
    public static final int RECOMMEND_COOLDOWN_SECONDS = 35;
    /** 推荐任务的最远作用距离（格）。 */
    public static final double RECOMMEND_RANGE = 32.0D;
    /** 任务单的作用距离（格）。 */
    public static final double TASK_SHEET_RANGE = 5.0D;
    /** 任务单售价。 */
    public static final int TASK_SHEET_PRICE = 75;
    /** 平民阵营完成推荐任务的额外金币。 */
    public static final int INNOCENT_BONUS_COINS = 15;
    /** 其它阵营完成推荐任务的额外金币。 */
    public static final int OTHER_BONUS_COINS = 5;
    /** 平民阵营完成推荐任务额外回复的理智比例（占理智上限）。 */
    public static final float INNOCENT_BONUS_MOOD_RATIO = 0.25F;

    /** 预知的下一个任务种类（{@link Task} 序数；-1 表示暂无）。 */
    public int previewTaskType = -1;
    /** 距离下一次任务刷新的剩余 tick（约每秒同步一次，供 HUD 显示）。 */
    public int previewRemainingTicks;

    /** HUD 倒计时同步计时器。 */
    private int syncTimer;

    /** 推荐给其它玩家的任务：目标 UUID → 推荐记录（只在服务端保存）。 */
    private final Map<UUID, Recommendation> recommendations = new HashMap<>();

    /** 一条推荐任务记录。 */
    public record Recommendation(Task taskType, String questName) {
    }

    private static boolean eventsRegistered;

    public PlannerRoleData(RoleDataContext context) {
        super(context);
    }

    @Override
    public boolean shouldSyncWith(ServerPlayer player) {
        return player == this.player;
    }

    // ------------------------------------------------------------------
    // 预知下一个任务
    // ------------------------------------------------------------------

    /**
     * 候选任务池：与任务组件一致地按地图 / 职业过滤，并排除玩家已经拥有的任务。
     */
    public static List<Task> candidateTasks(Player owner, SREPlayerTaskComponent taskComp) {
        List<Task> candidates = new ArrayList<>();
        if (owner == null || taskComp == null || owner.level() == null) {
            return candidates;
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.maybeGet(owner.level()).orElse(null);
        AreasWorldComponent areas = AreasWorldComponent.KEY.maybeGet(owner.level()).orElse(null);
        Set<String> disabled = (areas != null && areas.areasSettings != null
                && areas.areasSettings.disabledTasks != null)
                        ? Set.copyOf(areas.areasSettings.disabledTasks)
                        : Set.of();
        SRERole role = gameWorld != null ? gameWorld.getRole(owner) : null;
        boolean doorMode = gameWorld != null && gameWorld.getGameMode() instanceof SREDoorGameMode;
        for (Task task : Task.getAvailableTasksList()) {
            if (taskComp.tasks.containsKey(task)) {
                continue;
            }
            if (doorMode && task == Task.OUTSIDE) {
                continue;
            }
            if (disabled.contains(task.name())) {
                continue;
            }
            if (role != null && !role.canRefreshTask(owner, task)) {
                continue;
            }
            candidates.add(task);
        }
        return candidates;
    }

    /** 重新预知下一个任务。 */
    public void rollPreview(ServerPlayer owner, SREPlayerTaskComponent taskComp) {
        List<Task> candidates = candidateTasks(owner, taskComp);
        int ordinal = candidates.isEmpty()
                ? -1
                : candidates.get(owner.getRandom().nextInt(candidates.size())).ordinal();
        if (ordinal != previewTaskType) {
            previewTaskType = ordinal;
            sync();
        }
    }

    /** 取出可用的预知任务；预览为空或已经失效时重新预测。 */
    public @Nullable Task resolvePreview(ServerPlayer owner, SREPlayerTaskComponent taskComp) {
        Task[] values = Task.values();
        if (previewTaskType < 0 || previewTaskType >= values.length
                || !candidateTasks(owner, taskComp).contains(values[previewTaskType])) {
            rollPreview(owner, taskComp);
        }
        if (previewTaskType < 0 || previewTaskType >= values.length) {
            return null;
        }
        return values[previewTaskType];
    }

    // ------------------------------------------------------------------
    // 推荐任务
    // ------------------------------------------------------------------

    /**
     * 给目标玩家额外添加一项推荐任务，并记下奖励归属。
     *
     * <p>推荐任务与目标原有的任务互为并列任务（沿用任务组件的并列任务标记）：
     * 完成其中任意一个都会算作完成本次任务（进入正常的心情与金币结算），另一个自动消失。</p>
     */
    public boolean recommendTo(ServerPlayer owner, ServerPlayer target) {
        SREPlayerTaskComponent taskComp = SREPlayerTaskComponent.KEY.maybeGet(target).orElse(null);
        if (taskComp == null) {
            return false;
        }
        List<Task> candidates = candidateTasks(target, taskComp);
        if (candidates.isEmpty()) {
            return false;
        }
        Task chosen = candidates.get(owner.getRandom().nextInt(candidates.size()));
        TrainTask task = SREPlayerTaskComponent.createFreshTask(chosen);
        if (task == null) {
            return false;
        }
        // 标记为并列任务：完成推荐任务或目标原有任务中的任意一个，都算作完成本次任务，
        // 另一个会自动消失（见 SREPlayerTaskComponent 的并列任务结算）。
        taskComp.tasks.put(chosen, task);
        taskComp.parallelTaskTypes.add(chosen);
        taskComp.parallelTaskGenerated = true;
        taskComp.timesGotten.merge(chosen, 1, Integer::sum);
        taskComp.sync();
        recommendations.put(target.getUUID(), new Recommendation(chosen, task.getName()));
        net.exmo.sre.subtitle.SubtitleCommand.sendToPlayerTop(target,
                SREPlayerTaskComponent.getTaskDisplayComponent(task),
                Component.translatable("message.noellesroles.planner.recommend_subtitle"), 75, false);
        target.displayClientMessage(
                Component.translatable("message.noellesroles.planner.recommended", owner.getName()), true);
        return true;
    }

    /**
     * 推荐任务完成时，在本次任务结算上补发额外金币：平民阵营 15 金币并额外回复理智，
     * 其它阵营 5 金币。
     *
     * <p>推荐任务与目标原有任务互为并列任务：正常的心情与金币结算（含角色自身的任务奖励）
     * 由任务组件统一发放，这里只补上规划大师承诺的额外金币与额外理智。</p>
     */
    private static void onQuestFinished(Player player, String quest, int streak, boolean parallel) {
        if (player == null || quest == null) {
            return;
        }
        for (Player candidate : player.level().players()) {
            if (!(candidate instanceof ServerPlayer planner)) {
                continue;
            }
            PlannerRoleData data = RoleData.getNullable(PlannerRoleData.class, planner);
            if (data == null) {
                continue;
            }
            Recommendation rec = data.recommendations.get(player.getUUID());
            if (rec == null || !quest.equals(rec.questName())) {
                continue;
            }
            data.recommendations.remove(player.getUUID());
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.maybeGet(player.level()).orElse(null);
            SRERole role = gameWorld != null ? gameWorld.getRole(player) : null;
            boolean innocent = role != null && role.isInnocent();
            int coins = innocent ? INNOCENT_BONUS_COINS : OTHER_BONUS_COINS;
            MoneyFlow.recordIncome(player, MoneyFlow.IncomeType.TASK, coins);
            MoneyUtils.addToBalance(player, coins);
            if (player instanceof ServerPlayer serverPlayer) {
                if (innocent) {
                    // 平民阵营额外回复理智（其它阵营没有这项加成）。
                    SREPlayerMoodComponent mood = SREPlayerMoodComponent.KEY.maybeGet(serverPlayer).orElse(null);
                    if (mood != null) {
                        mood.addMood(mood.getMoodMax() * INNOCENT_BONUS_MOOD_RATIO);
                    }
                    serverPlayer.displayClientMessage(
                            Component.translatable("message.noellesroles.planner.recommend_done", coins), true);
                } else {
                    serverPlayer.displayClientMessage(
                            Component.translatable("message.noellesroles.planner.recommend_done_other", coins), true);
                }
            }
            return;
        }
    }

    /** 清理已经不再存在的推荐记录（任务被刷新 / 玩家退场）。 */
    private void pruneRecommendations(ServerPlayer owner) {
        if (recommendations.isEmpty()) {
            return;
        }
        Iterator<Map.Entry<UUID, Recommendation>> iterator = recommendations.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, Recommendation> entry = iterator.next();
            Player target = owner.level().getPlayerByUUID(entry.getKey());
            if (target == null || !GameUtils.isPlayerAliveAndSurvival(target)) {
                iterator.remove();
                continue;
            }
            SREPlayerTaskComponent taskComp = SREPlayerTaskComponent.KEY.maybeGet(target).orElse(null);
            if (taskComp == null || !taskComp.tasks.containsKey(entry.getValue().taskType())) {
                iterator.remove();
            }
        }
    }

    // ------------------------------------------------------------------
    // 任务刷新（任务单）
    // ------------------------------------------------------------------

    /**
     * 刷新目标玩家的全部任务：普通任务与并列任务一起换成新任务。
     * 刷新不等于完成任务，不会发放任何完成奖励。
     *
     * @return 是否确实刷新（目标没有任何任务时返回 false）
     */
    public static boolean refreshTasks(ServerPlayer target) {
        SREPlayerTaskComponent taskComp = SREPlayerTaskComponent.KEY.maybeGet(target).orElse(null);
        if (taskComp == null || taskComp.tasks.isEmpty()) {
            return false;
        }
        boolean hadParallel = taskComp.parallelTaskGenerated;
        taskComp.tasks.clear();
        taskComp.parallelTaskTypes.clear();
        taskComp.parallelTaskGenerated = false;
        taskComp.currentTaskAge = 0;
        SceneTaskManager.clear(target);
        TrainTask next = taskComp.generateTask();
        if (next != null) {
            taskComp.tasks.put(next.getType(), next);
            taskComp.timesGotten.merge(next.getType(), 1, Integer::sum);
            SREPlayerMoodComponent mood = SREPlayerMoodComponent.KEY.maybeGet(target).orElse(null);
            if (mood != null) {
                taskComp.moodWhenTaskAssigned = mood.getMood();
            }
        }
        if (hadParallel) {
            TrainTask parallel = taskComp.generateParallelTask();
            if (parallel != null && !taskComp.tasks.containsKey(parallel.getType())) {
                taskComp.tasks.put(parallel.getType(), parallel);
                taskComp.parallelTaskTypes.add(parallel.getType());
                taskComp.parallelTaskGenerated = true;
                taskComp.timesGotten.merge(parallel.getType(), 1, Integer::sum);
            }
        }
        taskComp.sync();
        if (next != null) {
            net.exmo.sre.subtitle.SubtitleCommand.sendToPlayerTop(target,
                    SREPlayerTaskComponent.getTaskDisplayComponent(next),
                    Component.translatable("subtitle.task.new"), 75, false);
        }
        return true;
    }

    // ------------------------------------------------------------------
    // 事件
    // ------------------------------------------------------------------

    /**
     * 在任务组件倒计时即将归零（本 tick 就要抽取新任务）的那一刻写入预知任务，
     * 让任务栏保持非空，任务组件便不会再自行抽一次，保证预知结果与实际结果一致。
     */
    private static void onBeforeTaskTimerDecrement(SREPlayerTaskComponent component) {
        Player p = component.getPlayer();
        if (!(p instanceof ServerPlayer serverPlayer)) {
            return;
        }
        if (component.nextTaskTimer != 1 || !component.tasks.isEmpty()) {
            return;
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.maybeGet(serverPlayer.level()).orElse(null);
        if (gameWorld == null || !gameWorld.isRunning()
                || !gameWorld.isRole(serverPlayer, ModRoles.PLANNER)
                || !GameUtils.isPlayerAliveAndSurvival(serverPlayer)) {
            return;
        }
        // 该模式本就不派发心情任务时不干预，交给任务组件原逻辑。
        if (gameWorld.getGameMode() != null && gameWorld.getGameMode().suppressMoodTasks()) {
            return;
        }
        PlannerRoleData data = RoleData.getNullable(PlannerRoleData.class, serverPlayer);
        if (data == null) {
            return;
        }
        Task preview = data.resolvePreview(serverPlayer, component);
        if (preview == null) {
            return;
        }
        TrainTask fresh = SREPlayerTaskComponent.createFreshTask(preview);
        if (fresh == null) {
            return;
        }
        component.tasks.put(preview, fresh);
        component.timesGotten.merge(preview, 1, Integer::sum);
        component.onTaskAssigned(preview);
        net.exmo.sre.subtitle.SubtitleCommand.sendToPlayerTop(serverPlayer,
                SREPlayerTaskComponent.getTaskDisplayComponent(fresh),
                Component.translatable("subtitle.task.new"), 75, false);
        component.sync();
        // 立刻为下一次刷新重新预知。
        data.previewTaskType = -1;
        data.rollPreview(serverPlayer, component);
    }

    /** 注册规划大师的事件监听（预知任务写入与推荐任务奖励）。 */
    public static void registerEvents() {
        if (eventsRegistered) {
            return;
        }
        eventsRegistered = true;
        GameplayExtensionEvents.BEFORE_TASK_TIMER_DECREMENT.register(PlannerRoleData::onBeforeTaskTimerDecrement);
        GameplayExtensionEvents.AFTER_QUEST.register(PlannerRoleData::onQuestFinished);
    }

    // ------------------------------------------------------------------
    // tick 与同步
    // ------------------------------------------------------------------

    @Override
    public void serverTick() {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.maybeGet(serverPlayer.level()).orElse(null);
        if (gameWorld == null || !gameWorld.isRunning()
                || !gameWorld.isRole(serverPlayer, ModRoles.PLANNER)
                || !GameUtils.isPlayerAliveAndSurvival(serverPlayer)) {
            return;
        }
        SREPlayerTaskComponent taskComp = SREPlayerTaskComponent.KEY.maybeGet(serverPlayer).orElse(null);
        if (taskComp == null) {
            return;
        }
        // 维持预知任务的有效性。
        if (previewTaskType < 0) {
            rollPreview(serverPlayer, taskComp);
        }
        if (++syncTimer >= 20) {
            syncTimer = 0;
            int remaining = Math.max(0, taskComp.nextTaskTimer);
            if (remaining != previewRemainingTicks) {
                previewRemainingTicks = remaining;
                sync();
            }
            pruneRecommendations(serverPlayer);
        }
    }

    @Override
    public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putInt("previewTaskType", previewTaskType);
        tag.putInt("previewRemainingTicks", previewRemainingTicks);
    }

    @Override
    public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        previewTaskType = tag.getInt("previewTaskType");
        previewRemainingTicks = tag.getInt("previewRemainingTicks");
    }

    /** 当前预知的任务种类（客户端 HUD 使用，越界或未预知时返回 {@code null}）。 */
    public static @Nullable Task previewTaskOf(PlannerRoleData data) {
        if (data == null) {
            return null;
        }
        Task[] values = Task.values();
        if (data.previewTaskType < 0 || data.previewTaskType >= values.length) {
            return null;
        }
        return values[data.previewTaskType];
    }

    /** 供外部展示：把预知任务映射成翻译用名称。 */
    public static @Nullable String previewQuestName(PlannerRoleData data) {
        Task task = previewTaskOf(data);
        if (task == null) {
            return null;
        }
        TrainTask fresh = SREPlayerTaskComponent.createFreshTask(task);
        return fresh != null ? fresh.getName() : null;
    }
}
