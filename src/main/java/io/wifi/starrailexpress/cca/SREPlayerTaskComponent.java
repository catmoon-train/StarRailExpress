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

package io.wifi.starrailexpress.cca;
import io.wifi.utils.SreI18n;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.content.block.ToiletBlock;
import io.wifi.starrailexpress.content.block.entity.SeatEntity;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.modifier.TaskModifiers;
import io.wifi.starrailexpress.network.original.TaskCompletePayload;
import io.wifi.starrailexpress.util.BlockTypeChecker;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.LecternMenu;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.role_data.neutral.RavenRoleData;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.ModifierEffects;
import org.agmas.noellesroles.game.modifier.NRModifiers;
import org.agmas.noellesroles.role.TraitorAndModifiers;
import org.agmas.noellesroles.client.scene.SceneTaskManager;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;

import java.util.*;
import java.util.function.Function;

import static io.wifi.starrailexpress.SRE.isSkyVisible;
import static io.wifi.starrailexpress.SRE.isSkyVisibleAdjacent;

public class SREPlayerTaskComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    public static final ComponentKey<SREPlayerTaskComponent> KEY = ComponentRegistry.getOrCreate(SRE.id("task"),
            SREPlayerTaskComponent.class);
    private final Player player;
    public final Map<Task, TrainTask> tasks = new HashMap<>();
    public final Map<Task, Integer> timesGotten = new HashMap<>();
    public int nextTaskTimer = 0;
    public int taskStreak = 0; // 连续完成任务计数
    public int currentTaskAge = 0; // 当前任务已存在的时间（ticks）
    public float moodWhenTaskAssigned = 1f; // 任务分配时的情绪值
    public boolean parallelTaskGenerated = false; // 是否已生成并列任务
    public final Set<Task> parallelTaskTypes = new HashSet<>(); // 记录哪些任务是并列任务
    public SREPlayerMoodComponent playerMoodComponent;

    public SREPlayerTaskComponent(Player player) {
        this.player = player;
    }

    @Override
    public Player getPlayer() {
        return this.player;
    }

    public void sync() {
        KEY.sync(this.player);
    }

    @Override
    public boolean shouldSyncWith(ServerPlayer player) {
        return player == this.player
                || pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SplitPersonalityComponent
                        .isMergedPartnerViewingMain(this.player, player);
    }

    /** 防止重复注册场景任务回调。 */
    private static volatile boolean sceneCallbackRegistered = false;

    @Override
    public void init() {
        if (playerMoodComponent == null) {
            playerMoodComponent = SREPlayerMoodComponent.KEY.get(player);
        }
        this.tasks.clear();
        this.timesGotten.clear();
        this.taskStreak = 0;
        this.currentTaskAge = 0;
        this.moodWhenTaskAssigned = 1f;
        this.parallelTaskGenerated = false;
        this.parallelTaskTypes.clear();
        this.nextTaskTimer = GameConstants.TIME_TO_FIRST_TASK;
        SceneTaskManager.clear(this.player);
        this.sync();

        // 注册场景任务完成回调（全局仅注册一次）
        if (!sceneCallbackRegistered) {
            sceneCallbackRegistered = true;
            SceneTaskManager.registerCompletionCallback((sp, sceneType) -> {
                // 将 SceneTaskManager.Type 映射到 Task 枚举，触发对应 SceneTriggeredTask 完成
                Task taskType = switch (sceneType) {
                    case LIGHT_STOVE -> Task.LIGHT_STOVE;
                    case CLEAN_DUST -> Task.CLEAN_DUST;
                    case TRANSPORT -> Task.TRANSPORT;
                    case PRAY -> Task.PRAY;
                    case PRUNE_BUSH -> Task.PRUNE_BUSH;
                    case HARVEST_CROP -> Task.HARVEST_CROP;
                    default -> null;
                };
                if (taskType != null) {
                    SREPlayerTaskComponent comp = KEY.get(sp);
                    if (comp != null && comp.tasks.get(taskType) instanceof SceneTriggeredTask stt) {
                        stt.setFulfilled(true);
                        comp.sync();
                    }
                }
            });
        }
    }

    @Override
    public void clear() {
        this.init();
    }

    @Override
    public void clientTick() {
        if (playerMoodComponent == null) {
            playerMoodComponent = SREPlayerMoodComponent.KEY.get(player);
        }
        if (!SREGameWorldComponent.KEY.get(this.player.level()).isRunning() || !SREClient.isPlayerAliveAndInSurvival())
            return;
    }

    @Override
    public void serverTick() {
        if (playerMoodComponent == null) {
            playerMoodComponent = SREPlayerMoodComponent.KEY.get(player);
        }
        SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(this.player.level());
        if (!gameWorldComponent.isRunning() || !GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(this.player))
            return;
        // 狂躁症被移除后，乱码任务不应继续占用任务栏：按厨师跳过任务的方式刷新掉，只换任务不发奖励
        if (this.tasks.containsKey(Task.MANIC) && !isManicPlayer()) {
            skipManicTask();
        }
        boolean shouldSync = false;
        // 原 FIELD ordinal=0 / AFTER 位于自减的首次 GETFIELD 后；保留先读取、再 hook、再写回的顺序。
        int previousNextTaskTimer = this.nextTaskTimer;
        io.wifi.starrailexpress.event.GameplayExtensionEvents.BEFORE_TASK_TIMER_DECREMENT.invoker().accept(this);
        this.nextTaskTimer = previousNextTaskTimer - 1;
        boolean noTaskRefreshCooldown = TaskModifiers.hasNoTaskRefreshCooldown(this.player);
        if (noTaskRefreshCooldown && this.nextTaskTimer > 1) {
            this.nextTaskTimer = 1;
            shouldSync = true;
        }
        if (this.nextTaskTimer <= 0) {
            // 小游戏任务轮换模式：刷满 2~3 个普通任务后，本次刷新槽位替换为派发一个小游戏任务

            boolean minigameDispatched = false;
            SREPlayerMinigameTaskComponent minigameComponent = null;
            boolean rotationActive = false;
            ServerPlayer serverPlayer = this.player instanceof ServerPlayer sp0 ? sp0 : null;
            SRERole playerRole = gameWorldComponent.getRole(this.player);
            boolean independentMinigameTiming = playerRole != null && playerRole.hasIndependentMinigameTiming();
            boolean parallelMinigame = SREConfig.instance().minigameTaskParallelMode;
            if (this.player instanceof ServerPlayer sp
                    && sp.level() instanceof ServerLevel serverLevel
                    && SREPlayerMinigameTaskComponent.isRotationModeActive(serverLevel)) {
                rotationActive = true;
                minigameComponent = SREPlayerMinigameTaskComponent.KEY.get(sp);
                // 「小游戏任务独立计算」职业豁免：小游戏任务走独立计时派发
                // （见 SREPlayerMinigameTaskComponent），普通任务刷新槽位不参与轮换替换
                if (!independentMinigameTiming && (parallelMinigame || this.tasks.isEmpty())) {
                    if (minigameComponent.shouldReplaceNormalTask(sp)) {
                        // 并列模式：无论当前有无普通任务，均可派发小游戏任务
                        // 原模式：仅在无普通任务时才替换
                        minigameDispatched = minigameComponent.dispatchRotationTask(sp, serverLevel);
                    }
                }
            }

            Task normalTaskType = null;
            if ((!minigameDispatched || parallelMinigame)
                    && !gameWorldComponent.getGameMode().suppressMoodTasks()) {
                TrainTask task = this.generateTask();
                if (task != null) {
                    normalTaskType = task.getType();
                    this.tasks.put(task.getType(), task);
                    this.onTaskAssigned(task.getType());
                    // 任务出现时通过字幕报幕通知玩家（TOP 模式，兼容 broadcast）
                    if (this.player instanceof ServerPlayer sp) {
                        SRERole role = gameWorldComponent.getRole(sp);
                        if (role != null && role.getMoodType() != SRERole.MoodType.NONE) {
                            Component taskTitle = getTaskDisplayComponent(task);
                            Component taskSub = Component.translatable("subtitle.task.new");
                            net.exmo.sre.subtitle.SubtitleCommand.sendToPlayerTop(sp, taskTitle, taskSub, 75, false);
                            // 轮换模式：普通任务刷新计数（供轮换到小游戏任务判断）
                        }
                        if (minigameComponent != null) {
                            minigameComponent.onNormalTaskGenerated(sp);
                        }
                        // 较难的小游戏任务（2048/点灯/华容道/扫雷）照常派发，
                        // 但额外再刷新一个普通任务，让玩家可以选做普通任务跳过它
                        if (isHardMinigameTask(task)) {
                            assignSkippableNormalTask(sp);
                        }
                    }
                }
            }
            // 轮换模式派发的较难小游戏任务（待办系统）：同样要给玩家一个可用来跳过的普通任务
            if (minigameDispatched && minigameComponent != null
                    && minigameComponent.isPendingMinigameSkippable()) {
                if (normalTaskType != null) {
                    // 本次刷新已派发普通任务：把它标记为「可跳过该小游戏」的那一个
                    minigameComponent.markPendingMinigameSkippable(normalTaskType);
                } else {
                    Task existingNormalTask = findNormalTaskType();
                    if (existingNormalTask != null) {
                        // 任务栏里已有普通任务：直接标记它
                        minigameComponent.markPendingMinigameSkippable(existingNormalTask);
                    } else if (serverPlayer != null) {
                        // 还没有普通任务：额外再刷新一个供玩家跳过小游戏
                        assignSkippableNormalTask(serverPlayer);
                    }
                }
            }
            // 使用动态任务冷却：根据游戏已过时间调整
            SREGameTimeComponent gameTimeComponent = SREGameTimeComponent.KEY.get(this.player.level());
            long gameElapsedTicks = Math.max(0, gameTimeComponent.getResetTime() - gameTimeComponent.getTime());
            int minCooldown = GameConstants.getDynamicMinTaskCooldown(gameElapsedTicks);
            int maxCooldown = GameConstants.getDynamicMaxTaskCooldown(gameElapsedTicks);
            this.nextTaskTimer = (int) (this.player.getRandom().nextFloat()
                    * (maxCooldown - minCooldown)
                    + minCooldown);
            boolean forceIndependent = gameWorldComponent.getGameMode() != null
                    && gameWorldComponent.getGameMode().usesIndependentMinigameTasks();
            boolean onlyMinigameActive = SREPlayerMinigameTaskComponent.isOnlyMinigameTaskModeActive(this.player.level());
            boolean moodMinigameActive = !forceIndependent
                    && (onlyMinigameActive
                            || (SREPlayerMinigameTaskComponent.isMoodMinigameModeActive(this.player.level())
                                    && !independentMinigameTiming));
            // 小游戏并入 Mood 任务后，不再触发旧轮换/并列模式的 0.7f 加速或 1.15f 减速
            if (!moodMinigameActive) {
                // 小游戏任务未启用或者并列小游戏任务模式时，正常任务刷新加快 30%
                if (parallelMinigame
                        || !AreasWorldComponent.KEY.get(this.player.level()).areasSettings.minigameQuestEnabled) {
                    this.nextTaskTimer = (int) (this.nextTaskTimer * 0.7f);
                }
                // 轮换模式：非并列小游戏任务模式则全局任务刷新速率减缓 15%
                // （「小游戏任务独立计算」职业豁免：小游戏任务独立计时，普通任务刷新不减速）
                if (rotationActive && !parallelMinigame && !independentMinigameTiming) {
                    this.nextTaskTimer = (int) (this.nextTaskTimer * GameConstants.MINIGAME_ROTATION_REFRESH_SLOWDOWN);
                }
            }
            this.nextTaskTimer = TaskModifiers.adjustTaskRefreshCooldown(this.player, Math.max(this.nextTaskTimer, 2));
            if (!noTaskRefreshCooldown || minigameDispatched || normalTaskType != null
                    || previousNextTaskTimer != this.nextTaskTimer) {
                shouldSync = true;
            }
        }

        // 并列任务机制：任务超时且情绪下降30%以上时，生成一个并列任务
        if (!this.tasks.isEmpty() && !this.parallelTaskGenerated) {
            this.currentTaskAge++;
            if (this.currentTaskAge >= GameConstants.PARALLEL_TASK_THRESHOLD) {
                float currentMood = (playerMoodComponent != null) ? playerMoodComponent.getMood() : 1f;
                float moodDrop = this.moodWhenTaskAssigned - currentMood;
                if (moodDrop >= GameConstants.PARALLEL_TASK_MOOD_DROP) {
                    TrainTask parallelTask = this.generateParallelTask();
                    if (parallelTask != null) {
                        this.tasks.put(parallelTask.getType(), parallelTask);
                        this.parallelTaskTypes.add(parallelTask.getType());
                        this.timesGotten.putIfAbsent(parallelTask.getType(), 1);
                        this.timesGotten.put(parallelTask.getType(),
                                this.timesGotten.get(parallelTask.getType()) + 1);
                        this.parallelTaskGenerated = true;
                        // 并列任务也通过字幕报幕通知（TOP 模式）
                        if (this.player instanceof ServerPlayer sp) {
                            SRERole role = gameWorldComponent.getRole(sp);
                            if (role != null && role.getMoodType() != SRERole.MoodType.NONE) {
                                Component taskTitle = getTaskDisplayComponent(parallelTask);
                                Component taskSub = Component.translatable("subtitle.task.parallel");
                                net.exmo.sre.subtitle.SubtitleCommand.sendToPlayerTop(sp, taskTitle, taskSub, 75,
                                        false);
                            }
                        }
                        shouldSync = true;
                    }
                }
            }
        }

        ArrayList<TrainTask> removals = new ArrayList<>();
        for (TrainTask task : this.tasks.values()) {
            task.tick(this.player);
            if (task.isFulfilled(this.player)) {
                removals.add(task);
                // 并列任务完成时给予完整奖励（不再减少）
                float moodGain = GameConstants.MOOD_GAIN;
                // 并列任务完成时额外奖励情绪加成（玩家做出了选择）
                if (this.parallelTaskGenerated) {
                    moodGain += GameConstants.PARALLEL_TASK_COMPLETION_BONUS;
                }
                this.playerMoodComponent.addMood(moodGain);
                if (this.player instanceof ServerPlayer tempPlayer)
                    ServerPlayNetworking.send(tempPlayer, new TaskCompletePayload());
                shouldSync = true;
            }
        }
        // 并列任务机制：完成其中一个任务时，另一个任务自动消失
        ArrayList<TrainTask> dismissed = new ArrayList<>();
        if (!removals.isEmpty() && this.parallelTaskGenerated) {
            for (TrainTask task : this.tasks.values()) {
                if (!removals.contains(task)) {
                    dismissed.add(task);
                }
            }
        }
        for (TrainTask task : removals) {
            this.tasks.remove(task.getType());
            this.parallelTaskTypes.remove(task.getType());
            // 较难的小游戏任务可以被普通任务跳过：
            // 玩家完成了那个普通任务即视为跳过该待办小游戏任务
            if (task.getType() != Task.MINIGAME && this.player instanceof ServerPlayer sp) {
                SREPlayerMinigameTaskComponent.KEY.get(sp).skipPendingMinigameTaskIfSkippable(task.getType());
            }
            // 更新计分板上的任务计数
            if (this.player instanceof ServerPlayer) {
                // 调用角色的任务完成方法（完整奖励，并列任务不再减少奖励）
                io.wifi.starrailexpress.api.RoleMethodDispatcher.callOnFinishQuest(this.player, task.getName(),
                        this.taskStreak, false);
            }
            this.taskStreak++; // 完成奖励发放后增加连击计数（并列任务也增加连击）
            // 小游戏任务已与 Mood 任务解耦，改由 SREPlayerMinigameTaskComponent 独立计时刷新
            // 大胃王：完成进食任务时额外恢复理智并给金币
            if (task.getType() == Task.EAT && this.player instanceof ServerPlayer sp) {
                ModifierEffects.onBigEaterTaskComplete(sp);
            }
            // 触发附近任务完成联动（狂躁症、渡鸦等）
            if (this.player instanceof ServerPlayer sp) {
                // 网警：完成普通任务获得游戏代币
                org.agmas.noellesroles.role_data.vigilante.NetCopRoleData.grantTokenOnNormalTask(sp);
                io.wifi.starrailexpress.game.modes.doors.SREDoorGameMode.onSurvivorTaskCompleted(sp);
                notifyNearbyTaskComplete(sp);
            }
        }
        // 移除被消失的并列任务（不给予奖励）
        for (TrainTask task : dismissed) {
            this.tasks.remove(task.getType());
            this.parallelTaskTypes.remove(task.getType());
            clearSceneTask(task.getType());
            // 较难的小游戏任务被「跳过」时只会走到这里：仅移除任务，
            // 不发放任何小游戏奖励（代币、额外金币、心情等价完成等
            // 只在 completeMinigameTask / onMinigameBlockCompleted 中发放）。
            shouldSync = true;
        }
        // 所有任务完成后重置并列任务追踪
        if (this.tasks.isEmpty()) {
            this.currentTaskAge = 0;
            this.parallelTaskGenerated = false;
            this.parallelTaskTypes.clear();
        }
        // 当情绪过低时重置连击计数
        if (playerMoodComponent != null && playerMoodComponent.isLowerThanDepressed()) {
            this.taskStreak = 0;
        }
        if (shouldSync)
            this.sync();
    }

    /**
     * 小游戏顶替 Mood 任务时：回同等 SAN，并走 Mood 完成管线
     * （{@link io.wifi.starrailexpress.api.RoleMethodDispatcher#callOnFinishQuest}、连击、附近联动）。
     */
    public void applyMoodEquivalentCompletion(ServerPlayer sp, String quest) {
        if (this.playerMoodComponent == null) {
            this.playerMoodComponent = SREPlayerMoodComponent.KEY.get(this.player);
        }
        if (this.playerMoodComponent != null) {
            this.playerMoodComponent.addMood(GameConstants.MOOD_GAIN);
        }
        ServerPlayNetworking.send(sp, new TaskCompletePayload());
        io.wifi.starrailexpress.api.RoleMethodDispatcher.callOnFinishQuest(sp, quest, this.taskStreak, false);
        this.taskStreak++;
        io.wifi.starrailexpress.game.modes.doors.SREDoorGameMode.onSurvivorTaskCompleted(sp);
        notifyNearbyTaskComplete(sp);
        this.sync();
    }

    public boolean completeMinigameTask(ServerPlayer sp, BlockPos pos, int tokenReward, String blockMinigameId) {
        if (sp == null || !(this.tasks.get(Task.MINIGAME) instanceof MinigameTask mt)) {
            return false;
        }
        String targetId = mt.getMinigameId();
        if (targetId != null && !targetId.isEmpty() && !targetId.equals(blockMinigameId)) {
            return false;
        }
        if (this.playerMoodComponent == null) {
            this.playerMoodComponent = SREPlayerMoodComponent.KEY.get(this.player);
        }
        float moodGain = GameConstants.MOOD_GAIN;
        if (this.parallelTaskGenerated) {
            moodGain += GameConstants.PARALLEL_TASK_COMPLETION_BONUS;
        }
        if (this.playerMoodComponent != null) {
            this.playerMoodComponent.addMood(moodGain);
        }
        ServerPlayNetworking.send(sp, new TaskCompletePayload());
        this.tasks.remove(Task.MINIGAME);
        this.parallelTaskTypes.remove(Task.MINIGAME);
        if (this.parallelTaskGenerated && !this.tasks.isEmpty()) {
            ArrayList<Task> dismissedTypes = new ArrayList<>(this.tasks.keySet());
            for (Task leftoverType : dismissedTypes) {
                this.tasks.remove(leftoverType);
                this.parallelTaskTypes.remove(leftoverType);
                clearSceneTask(leftoverType);
            }
        }
        io.wifi.starrailexpress.api.RoleMethodDispatcher.callOnFinishQuest(sp, "minigame", this.taskStreak, false);
        this.taskStreak++;
        if (this.tasks.isEmpty()) {
            this.currentTaskAge = 0;
            this.parallelTaskGenerated = false;
            this.parallelTaskTypes.clear();
        }
        notifyNearbyTaskComplete(sp);
        this.sync();
        applyMinigameMoodRewards(sp, pos, tokenReward, blockMinigameId);
        return true;
    }

    public static void grantMinigameMoodExtraCoins(ServerPlayer sp) {
        if (sp == null) {
            return;
        }
        int extraCoins = SREPlayerMinigameTaskComponent.getMinigameMoodExtraCoins(sp.level());
        if (extraCoins <= 0) {
            return;
        }
        if (org.agmas.noellesroles.game.roles.killer.clone_doctor.CloneDoctorRole.isCivilianCopy(sp)) {
            return;
        }
        if (!(sp.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(serverLevel);
        SRERole role = gameWorld.getRole(sp);
        if (role == null) {
            return;
        }
        var gameMode = gameWorld.getGameMode();
        boolean grantDefaultMoney = gameMode == null || gameMode.shouldGrantDefaultQuestMoneyOnFinish();
        if (grantDefaultMoney && (role.isInnocent() || role.isNeutrals())) {
            SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(sp);
            if (shop != null) {
                org.agmas.noellesroles.game.economy.MoneyFlow.recordIncome(sp,
                        org.agmas.noellesroles.game.economy.MoneyFlow.IncomeType.TASK,
                        extraCoins);
                shop.addToBalance(extraCoins);
            }
        }
    }

    public static void applyMinigameMoodRewards(ServerPlayer sp, BlockPos pos, int tokenReward,
            String blockMinigameId) {
        if (sp == null) {
            return;
        }
        grantMinigameMoodExtraCoins(sp);
        SREPlayerMinigameTaskComponent mgComp = SREPlayerMinigameTaskComponent.KEY.get(sp);
        if (mgComp != null) {
            mgComp.lastCompletedMinigameId = blockMinigameId;
            mgComp.addTokens(tokenReward);
        }
        org.agmas.noellesroles.role_data.vigilante.NetCopRoleData.restoreSanityAfterMinigame(sp);
        org.agmas.noellesroles.role_data.vigilante.NetCopRoleData.grantBonusTokenAfterMinigame(sp);
        io.wifi.starrailexpress.progression.ProgressionDataManager.onMinigameTaskComplete(sp, blockMinigameId);
        io.wifi.starrailexpress.event.GameplayExtensionEvents.MINIGAME_COMPLETED.invoker()
                .accept(sp, pos, tokenReward, blockMinigameId);
    }

    public static Component getTaskDisplayComponent(TrainTask task) {
        if (task instanceof MinigameTask mt) {
            String mgId = mt.getMinigameId();
            var targetMg = (mgId != null && !mgId.isEmpty())
                    ? io.wifi.starrailexpress.content.minigame.QuestMinigames.get(mgId)
                    : null;
            if (targetMg != null) {
                return Component.translatable("task.minigame", targetMg.displayName());
            }
            return Component.translatable("task.minigame_any");
        }
        if (task.getType() == Task.CUSTOM) {
            return Component.literal(task.getName());
        }
        return Component.translatable("task." + task.getName());
    }

    public boolean completeManicTask() {
        TrainTask task = this.tasks.get(Task.MANIC);
        if (task == null || !(this.player instanceof ServerPlayer sp))
            return false;
        if (this.playerMoodComponent == null) {
            this.playerMoodComponent = SREPlayerMoodComponent.KEY.get(this.player);
        }
        float moodGain = GameConstants.MOOD_GAIN;
        if (this.parallelTaskGenerated) {
            moodGain += GameConstants.PARALLEL_TASK_COMPLETION_BONUS;
        }
        if (this.playerMoodComponent != null) {
            this.playerMoodComponent.addMood(moodGain);
        }
        ServerPlayNetworking.send(sp, new TaskCompletePayload());
        this.tasks.remove(Task.MANIC);
        this.parallelTaskTypes.remove(Task.MANIC);
        io.wifi.starrailexpress.api.RoleMethodDispatcher.callOnFinishQuest(this.player, task.getName(),
                this.taskStreak, false);
        this.taskStreak++;
        if (this.tasks.isEmpty()) {
            this.currentTaskAge = 0;
            this.parallelTaskGenerated = false;
            this.parallelTaskTypes.clear();
        }
        notifyNearbyTaskComplete(sp);
        this.sync();
        return true;
    }

    /**
     * 跳过狂躁症乱码任务：与厨师「烹饪好的菜肴」的跳过任务一致，
     * 只清空并重新生成任务，绝不发放任务完成奖励。
     */
    private void skipManicTask() {
        if (!(this.player instanceof ServerPlayer sp)) {
            return;
        }
        this.tasks.clear();
        this.parallelTaskTypes.clear();
        this.parallelTaskGenerated = false;
        this.currentTaskAge = 0;
        SceneTaskManager.clear(sp);
        TrainTask task = this.generateTask();
        if (task != null) {
            this.tasks.put(task.getType(), task);
            this.timesGotten.putIfAbsent(task.getType(), 1);
            this.timesGotten.put(task.getType(), this.timesGotten.get(task.getType()) + 1);
            if (this.playerMoodComponent != null) {
                this.moodWhenTaskAssigned = this.playerMoodComponent.getMood();
            }
        }
        TraitorAndModifiers.MANIC_TASK_COMPLETERS.remove(sp.getUUID());
        this.sync();
    }

    private static void notifyNearbyTaskComplete(ServerPlayer completingPlayer) {
        var worldModifiers = WorldModifierComponent.KEY.get(completingPlayer.level());
        if (worldModifiers != null) {
            for (Player nearby : completingPlayer.level().players()) {
                if (nearby != completingPlayer && nearby.distanceTo(completingPlayer) <= 11.0
                        && nearby instanceof ServerPlayer nearbySp
                        && GameUtils.isPlayerAliveAndSurvival(nearbySp)
                        && worldModifiers.isModifier(nearbySp.getUUID(), TraitorAndModifiers.MANIC)) {
                    ModifierEffects.onNearbyTaskComplete(nearbySp, completingPlayer);
                }
            }
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(completingPlayer.level());
        if (gameWorld != null) {
            for (Player nearby : completingPlayer.level().players()) {
                if (nearby != completingPlayer
                        && nearby.distanceToSqr(completingPlayer) <= RavenRoleData.CHARGE_RADIUS
                                * RavenRoleData.CHARGE_RADIUS
                        && nearby instanceof ServerPlayer nearbySp
                        && GameUtils.isPlayerAliveAndSurvival(nearbySp)
                        && gameWorld.isRole(nearbySp, ModRoles.RAVEN)) {
                    var ravenData = io.wifi.starrailexpress.api.data.RoleData.getNullable(RavenRoleData.class,
                            nearbySp);
                    if (ravenData != null) {
                        ravenData.onNearbyTaskComplete();
                    }
                }
            }
        }
    }

    /**
     * 获取当前地图禁用的任务列表
     */
    private Set<String> getDisabledTasks() {
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(this.player.level());
        if (areas != null && areas.areasSettings != null && areas.areasSettings.disabledTasks != null) {
            return Set.copyOf(areas.areasSettings.disabledTasks);
        }
        return Set.of();
    }

    /**
     * 获取当前地图启用的场景任务列表
     */
    private Set<String> getEnabledSceneTasks() {
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(this.player.level());
        if (areas != null) {
            return areas.getEnabledSceneTasks();
        }
        return Set.of();
    }

    public @Nullable TrainTask generateTask() {
        if (!this.tasks.isEmpty())
            return null;

        // 检查玩家是否拥有狂躁症修饰符
        if (isManicPlayer()) {
            // 狂躁症玩家直接获得乱码任务
            return new ManicTask();
        }

        return generateTaskInternal();
    }

    /**
     * 生成并列任务：当原始任务超时且情绪下降时生成
     * 不会生成与已有任务相同类型的任务
     */
    public @Nullable TrainTask generateParallelTask() {
        // 检查玩家是否拥有狂躁症修饰符
        if (isManicPlayer()) {
            // 狂躁症玩家直接获得乱码任务
            return new ManicTask();
        }
        return generateTaskInternal();
    }

    /**
     * 检查玩家是否拥有狂躁症修饰符
     */
    private boolean isManicPlayer() {
        if (this.player instanceof ServerPlayer sp && this.player.level().isClientSide == false) {
            WorldModifierComponent modifiers = WorldModifierComponent.KEY.get(this.player.level());
            if (modifiers != null && modifiers.isModifier(sp.getUUID(), TraitorAndModifiers.MANIC)) {
                return true;
            }
        }
        return false;
    }

    public @Nullable TrainTask generateTaskInternal() {
        return generateTaskInternal(true);
    }

    /**
     * 生成任务。
     * <p>
     * {@code allowMinigame} 为 false 时只生成普通任务（用于给「较难的小游戏任务」
     * 追加一个可供玩家跳过的普通任务，见 {@link #assignSkippableNormalTask}）。
     *
     * @param allowMinigame 是否允许把小游戏任务纳入候选池。
     */
    private @Nullable TrainTask generateTaskInternal(boolean allowMinigame) {
        if (allowMinigame
                && this.player instanceof ServerPlayer sp
                && sp.level() instanceof ServerLevel sl
                && SREPlayerMinigameTaskComponent.isOnlyMinigameTaskModeActive(sl)) {
            AreasWorldComponent areas = AreasWorldComponent.KEY.maybeGet(sl).orElse(null);
            var gameMode = SREGameWorldComponent.KEY.get(sl).getGameMode();
            boolean modeIndependent = gameMode != null && gameMode.usesIndependentMinigameTasks();
            if (areas != null && !areas.availableMinigameIds.isEmpty() && !modeIndependent) {
                if (this.tasks.containsKey(Task.MINIGAME)) {
                    return null;
                }
                Set<String> disabledTasks = getDisabledTasks();
                SRERole role = SREGameWorldComponent.KEY.get(sl).getRole(this.player);
                if (disabledTasks.contains(Task.MINIGAME.name())
                        || (role != null && !role.canRefreshTask(this.player, Task.MINIGAME))) {
                    return null;
                }
                return createTaskInstance(Task.MINIGAME);
            }
        }
        HashMap<Task, Float> map = new HashMap<>();
        float total = 0f;
        // 获取当前情绪状态用于动态权重调整
        float currentMood = (playerMoodComponent != null) ? playerMoodComponent.getMood() : 1f;
        // 获取当前地图禁用的任务
        Set<String> disabledTasks = getDisabledTasks();
        // 获取职业用于任务刷新控制（SRERole.canRefreshTask）
        SREGameWorldComponent taskGameWorld = SREGameWorldComponent.KEY.get(this.player.level());
        boolean isDoorMode = taskGameWorld != null
                && taskGameWorld.getGameMode() instanceof io.wifi.starrailexpress.game.modes.doors.SREDoorGameMode;
        io.wifi.starrailexpress.api.SRERole role = taskGameWorld.getRole(this.player);
        WorldModifierComponent modifiers = (!this.player.level().isClientSide && this.player instanceof ServerPlayer)
                ? WorldModifierComponent.KEY.get(this.player.level())
                : null;
        UUID playerUuid = this.player.getUUID();
        // 遍历非场景任务
        for (Task task : Task.getAvailableTasksList()) {
            if (this.tasks.containsKey(task))
                continue;
            if (isDoorMode && task == Task.OUTSIDE)
                continue;
            // 检查任务是否被当前地图禁用
            if (disabledTasks.contains(task.name()))
                continue;
            // 检查任务是否被职业禁止刷新
            if (role != null && !role.canRefreshTask(this.player, task))
                continue;
            float weight = 1f / this.timesGotten.getOrDefault(task, 1);
            if (isDoorMode && (task == Task.EXERCISE || task == Task.EAT || task == Task.DRINK)) {
                weight *= 2.0f;
            }
            // 情绪驱动的任务权重调整（基于任务种类）
            weight = applyMoodWeight(weight, task.category, currentMood);
            weight = applyModifierWeight(weight, task, modifiers, playerUuid);
            map.put(task, weight);
            total += weight;
        }
        // 遍历启用的场景任务
        Set<String> enabledSceneTasks = getEnabledSceneTasks();
        if (!enabledSceneTasks.isEmpty() && !isDoorMode) {
            for (Task task : Task.getSceneTasksList()) {
                if (this.tasks.containsKey(task))
                    continue;
                // 只有在地图启用列表中的场景任务才可选
                if (!enabledSceneTasks.contains(task.name()))
                    continue;
                // 检查任务是否被职业禁止刷新
                if (role != null && !role.canRefreshTask(this.player, task))
                    continue;
                float weight = 1f / this.timesGotten.getOrDefault(task, 1);
                weight = applyMoodWeight(weight, task.category, currentMood);
                map.put(task, weight);
                total += weight;
            }
        }

        // 小游戏并入 Mood 任务候选池
        if (allowMinigame
                && this.player instanceof ServerPlayer sp
                && sp.level() instanceof ServerLevel sl
                && SREPlayerMinigameTaskComponent.isMoodMinigameModeActive(sl)
                && !this.tasks.containsKey(Task.MINIGAME)
                && !disabledTasks.contains(Task.MINIGAME.name())) {
            AreasWorldComponent areas = AreasWorldComponent.KEY.maybeGet(sl).orElse(null);
            var gameMode = SREGameWorldComponent.KEY.get(sl).getGameMode();
            boolean modeIndependent = gameMode != null && gameMode.usesIndependentMinigameTasks();
            boolean roleAllowed = role == null
                    || (role.canRefreshTask(this.player, Task.MINIGAME) && !role.hasIndependentMinigameTiming());
            if (areas != null && !areas.availableMinigameIds.isEmpty() && !modeIndependent && roleAllowed) {
                float weight = 1f / this.timesGotten.getOrDefault(Task.MINIGAME, 1);
                weight = applyMoodWeight(weight, Task.MINIGAME.category, currentMood);
                map.put(Task.MINIGAME, weight);
                total += weight;
            }
        }

        if (total <= 0)
            return null;

        float random = this.player.getRandom().nextFloat() * total;
        var entries = new ArrayList<>(map.entrySet());
        Collections.shuffle(entries);
        for (Map.Entry<Task, Float> entry : entries) {
            random -= entry.getValue();
            if (random <= 0) {
                return createTaskInstance(entry.getKey());
            }
        }
        return null;
    }

    /**
     * 判断任务是否为「较难」的小游戏任务（2048 / 点灯 / 华容道 / 扫雷）。
     * 这类小游戏任务单独作为任务刷新时，会额外再刷新一个普通任务，
     * 让玩家可以选做普通任务来跳过这个小游戏任务。
     */
    public static boolean isHardMinigameTask(@Nullable TrainTask task) {
        if (task instanceof MinigameTask mt) {
            return io.wifi.starrailexpress.content.minigame.QuestMinigames.isHard(mt.getMinigameId());
        }
        return false;
    }

    /**
     * 为「较难的小游戏任务」追加一个普通任务（并列任务）。
     * <p>
     * 小游戏任务（2048 / 点灯 / 华容道 / 扫雷）本身照常派发，
     * 但玩家同时会多出一个普通任务：完成这个普通任务即可跳过该小游戏任务。
     * <ul>
     *   <li>小游戏任务在任务栏里时：按并列任务规则，完成普通任务会让小游戏任务自动消失；</li>
     *   <li>小游戏任务是待办派发时：完成该普通任务会清掉这条待办小游戏任务。</li>
     * </ul>
     *
     * @return 是否成功追加
     */
    private boolean assignSkippableNormalTask(ServerPlayer sp) {
        TrainTask normalTask = generateTaskInternal(false);
        if (normalTask == null || this.tasks.containsKey(normalTask.getType())) {
            return false;
        }
        this.tasks.put(normalTask.getType(), normalTask);
        this.parallelTaskTypes.add(normalTask.getType());
        this.onTaskAssigned(normalTask.getType());
        // 标记为并列任务：完成其中任意一个，另一个自动消失（普通任务即「跳过小游戏」）
        this.parallelTaskGenerated = true;
        // 待办系统里的小游戏任务：记录「该普通任务可以跳过它」
        SREPlayerMinigameTaskComponent mgComp = SREPlayerMinigameTaskComponent.KEY.get(sp);
        if (mgComp != null && mgComp.isPendingMinigameSkippable()) {
            mgComp.markPendingMinigameSkippable(normalTask.getType());
        }
        return true;
    }

    /** 任务栏中已存在的普通任务类型（没有则返回 null）。 */
    private @Nullable Task findNormalTaskType() {
        for (Task type : this.tasks.keySet()) {
            if (type != Task.MINIGAME && type != Task.CUSTOM && type != Task.MANIC) {
                return type;
            }
        }
        return null;
    }

    /** 根据情绪状态调整任务权重。 */
    private static float applyMoodWeight(float weight, Task.TaskCategory category, float currentMood) {
        if (currentMood < GameConstants.MID_MOOD_THRESHOLD) {
            // 情绪低落时：安抚性任务权重翻倍，活跃性任务权重降低
            if (category == Task.TaskCategory.SOOTHING) {
                weight *= 2f;
            }
            if (category == Task.TaskCategory.ACTIVE) {
                weight *= 0.5f;
            }
        } else if (currentMood > GameConstants.ANGRY_MOOD_THRESHOLD) {
            // 情绪亢奋时：活跃性任务权重提升，静态任务权重降低
            if (category == Task.TaskCategory.ACTIVE) {
                weight *= 1.5f;
            }
            if (category == Task.TaskCategory.STATIC || category == Task.TaskCategory.SOOTHING) {
                weight *= 0.5f;
            }
        }
        return weight;
    }

    /** 根据玩家拥有的修饰符调整特定任务刷新权重（+75%）。 */
    private static float applyModifierWeight(float weight, Task task, @Nullable WorldModifierComponent modifiers,
            UUID uuid) {
        if (modifiers == null) {
            return weight;
        }
        return switch (task) {
            case EAT -> modifiers.isModifier(uuid, TraitorAndModifiers.STARVING) ? weight * 1.75f : weight;
            case DRINK -> modifiers.isModifier(uuid, TraitorAndModifiers.PARCHED) ? weight * 1.75f : weight;
            case TOILET -> modifiers.isModifier(uuid, TraitorAndModifiers.NATURE_CALLS) ? weight * 1.75f : weight;
            case EXERCISE -> modifiers.isModifier(uuid, TraitorAndModifiers.SWEATING) ? weight * 1.75f : weight;
            case MEDITATE -> modifiers.isModifier(uuid, TraitorAndModifiers.DEEP_THOUGHT) ? weight * 1.75f : weight;
            case SLEEP -> (modifiers.isModifier(uuid, TraitorAndModifiers.SLEEPY)
                    || modifiers.isModifier(uuid, NRModifiers.DREAMER)) ? weight * 1.75f : weight;
            default -> weight;
        };
    }

    /**
     * 任务分配后的统一元数据初始化。自动分配与管理指令共用，
     * 保证并列任务判定与后续任务抽取权重的行为一致。
     */
    public void onTaskAssigned(Task taskType) {
        if (playerMoodComponent == null) {
            playerMoodComponent = SREPlayerMoodComponent.KEY.get(player);
        }
        this.timesGotten.putIfAbsent(taskType, 1);
        this.timesGotten.put(taskType, this.timesGotten.get(taskType) + 1);
        this.moodWhenTaskAssigned = (playerMoodComponent != null) ? playerMoodComponent.getMood() : 1f;
        this.currentTaskAge = 0;
        this.parallelTaskGenerated = false;
    }

    private @Nullable TrainTask createTaskInstance(Task taskType) {
        if (taskType == Task.MINIGAME) {
            if (this.player instanceof ServerPlayer sp && sp.level() instanceof ServerLevel sl) {
                SREPlayerMinigameTaskComponent mgComp = SREPlayerMinigameTaskComponent.KEY.maybeGet(sp).orElse(null);
                String lastId = mgComp != null ? mgComp.lastCompletedMinigameId : null;
                String pickedId = SREPlayerMinigameTaskComponent.pickNearestMinigameId(sp, sl, lastId);
                if (pickedId == null || pickedId.isEmpty()) {
                    return null;
                }
                return new MinigameTask(pickedId);
            }
            return null;
        }
        float speedMultiplier = 1.0f;
        if (this.player != null && !this.player.level().isClientSide) {
            SREGameWorldComponent gwc = SREGameWorldComponent.KEY.maybeGet(this.player.level()).orElse(null);
            if (gwc != null && gwc.getGameMode() instanceof io.wifi.starrailexpress.game.modes.doors.SREDoorGameMode) {
                speedMultiplier = io.wifi.starrailexpress.game.modes.doors.SREDoorGameMode.MOOD_TASK_SPEED_MULTIPLIER;
            }
        }
        TrainTask task = createFreshTask(taskType, speedMultiplier);
        if (task instanceof SceneTriggeredTask && this.player instanceof ServerPlayer sp) {
            SceneTaskManager.Type sceneType = sceneTypeOf(taskType);
            if (sceneType != null) {
                SceneTaskManager.assign(sp, sceneType);
            }
        }
        return task;
    }

    /**
     * 用默认计时/次数创建全新任务实例。
     * 不要用 {@link Task#setFunction} 配合空 NBT 创建任务：那样会把 timer 读成 0，
     * 任务会在下一 tick 被 isFulfilled() 判定为已完成。
     */
    public static @Nullable TrainTask createFreshTask(Task taskType) {
        return createFreshTask(taskType, 1.0f);
    }

    public static @Nullable TrainTask createFreshTask(Task taskType, float speedMultiplier) {
        return switch (taskType) {
            case SLEEP -> new SleepTask(io.wifi.starrailexpress.game.modes.doors.SREDoorGameMode.scaleMoodTaskDuration(GameConstants.SLEEP_TASK_DURATION, speedMultiplier));
            case OUTSIDE -> new OutsideTask(io.wifi.starrailexpress.game.modes.doors.SREDoorGameMode.scaleMoodTaskDuration(GameConstants.OUTSIDE_TASK_DURATION, speedMultiplier));
            case RAED_BOOK -> new ReadBookTask(io.wifi.starrailexpress.game.modes.doors.SREDoorGameMode.scaleMoodTaskDuration(GameConstants.READ_BOOK_TASK_DURATION, speedMultiplier));
            case EAT -> new EatTask();
            case DRINK -> new DrinkTask();
            case EXERCISE -> new ExerciseTask(io.wifi.starrailexpress.game.modes.doors.SREDoorGameMode.scaleMoodTaskDuration(GameConstants.EXERCISE_TASK_DURATION, speedMultiplier));
            case MEDITATE -> new MeditateTask(io.wifi.starrailexpress.game.modes.doors.SREDoorGameMode.scaleMoodTaskDuration(GameConstants.MEDITATE_TASK_DURATION, speedMultiplier));
            case BATHE -> new BatheTask(io.wifi.starrailexpress.game.modes.doors.SREDoorGameMode.scaleMoodTaskDuration(GameConstants.BATHE_TASK_DURATION, speedMultiplier));
            case NOTE_BLOCK -> new NoteBlockTask(io.wifi.starrailexpress.game.modes.doors.SREDoorGameMode.scaleMoodTaskDuration(GameConstants.NOTE_BLOCK_TASK_CLICK_COUNTS, speedMultiplier));
            case TOILET -> new ToiletTask(io.wifi.starrailexpress.game.modes.doors.SREDoorGameMode.scaleMoodTaskDuration(GameConstants.TOILET_TASK_DURATION, speedMultiplier));
            case CHAIR -> new ChairTask(io.wifi.starrailexpress.game.modes.doors.SREDoorGameMode.scaleMoodTaskDuration(GameConstants.CHAIR_TASK_DURATION, speedMultiplier));
            case BREATHE -> new BreatheTask(io.wifi.starrailexpress.game.modes.doors.SREDoorGameMode.scaleMoodTaskDuration(GameConstants.BREATHE_TASK_DURATION, speedMultiplier));
            case BE_ALONE -> new BeAloneTask(io.wifi.starrailexpress.game.modes.doors.SREDoorGameMode.scaleMoodTaskDuration(GameConstants.BE_ALONE_TASK_DURATION, speedMultiplier));
            case LIGHT_STOVE -> new SceneTriggeredTask("light_stove");
            case CLEAN_DUST -> new SceneTriggeredTask("clean_dust");
            case TRANSPORT -> new SceneTriggeredTask("transport");
            case PRAY -> new SceneTriggeredTask("pray");
            case PRUNE_BUSH -> new SceneTriggeredTask("prune_bush");
            case HARVEST_CROP -> new SceneTriggeredTask("harvest_crop");
            case MANIC -> new ManicTask();
            case MINIGAME -> new MinigameTask("");
            case BREW_TEA -> new SceneTriggeredTask("brew_tea");
            case DYE_CLOTH -> new SceneTriggeredTask("dye_cloth");
            case WRITE_SCROLL -> new SceneTriggeredTask("write_scroll");
            case DRAW_WELL_WATER -> new SceneTriggeredTask("draw_well_water");
            case STRIKE_GONG -> new SceneTriggeredTask("strike_gong");
            default -> null;
        };
    }

    public boolean hasActiveTask(Task taskType) {
        TrainTask task = this.tasks.get(taskType);
        return task != null && !task.isFulfilled(this.player);
    }

    public boolean completeSceneTriggeredTask(Task taskType) {
        if (this.tasks.get(taskType) instanceof SceneTriggeredTask stt && !stt.isFulfilled(this.player)) {
            stt.setFulfilled(true);
            this.sync();
            return true;
        }
        return false;
    }

    public static @Nullable SceneTaskManager.Type sceneTypeOf(Task taskType) {
        return switch (taskType) {
            case LIGHT_STOVE -> SceneTaskManager.Type.LIGHT_STOVE;
            case CLEAN_DUST -> SceneTaskManager.Type.CLEAN_DUST;
            case TRANSPORT -> SceneTaskManager.Type.TRANSPORT;
            case PRAY -> SceneTaskManager.Type.PRAY;
            case PRUNE_BUSH -> SceneTaskManager.Type.PRUNE_BUSH;
            case HARVEST_CROP -> SceneTaskManager.Type.HARVEST_CROP;
            default -> null;
        };
    }

    private void clearSceneTask(Task taskType) {
        SceneTaskManager.Type sceneType = sceneTypeOf(taskType);
        if (sceneType != null) {
            SceneTaskManager.clear(this.player, sceneType);
        }
    }

    public void eatFood() {
        if (this.tasks.get(Task.EAT) instanceof EatTask eatTask)
            eatTask.fulfilled = true;
    }

    public void playNoteBlock() {
        if (this.tasks.get(Task.NOTE_BLOCK) instanceof NoteBlockTask noteBlockTask)
            noteBlockTask.trigger();
    }

    public void drinkCocktail() {
        if (this.tasks.get(Task.DRINK) instanceof DrinkTask drinkTask)
            drinkTask.fulfilled = true;
    }

    @Override
    public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.@NotNull Provider registryLookup) {
        ListTag tasks = new ListTag();
        for (TrainTask task : this.tasks.values())
            tasks.add(task.toNbt());
        tag.put("tasks", tasks);
        tag.putInt("taskStreak", this.taskStreak);
    }

    @Override
    public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }

    @Override
    public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }

    @Override
    public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.@NotNull Provider registryLookup) {
        this.tasks.clear();
        if (tag.contains("tasks", Tag.TAG_LIST)) {
            for (Tag element : tag.getList("tasks", Tag.TAG_COMPOUND)) {
                if (element instanceof CompoundTag compound && compound.contains("type")) {
                    int type = compound.getInt("type");
                    if (type < 0 || type >= Task.values().length)
                        continue;
                    Task typeEnum = Task.values()[type];
                    this.tasks.put(typeEnum, typeEnum.setFunction.apply(compound));
                }
            }
        }
        this.taskStreak = tag.contains("taskStreak", Tag.TAG_INT) ? tag.getInt("taskStreak") : 0;
    }

    public enum Task {
        // ───────── 非场景任务 ─────────
        SLEEP(nbt -> new SleepTask(nbt.getInt("timer")), TaskCategory.SOOTHING),
        OUTSIDE(nbt -> new OutsideTask(nbt.getInt("timer")), TaskCategory.ACTIVE),
        RAED_BOOK(nbt -> new ReadBookTask(nbt.getInt("timer")), TaskCategory.STATIC),
        EAT(nbt -> new EatTask(), TaskCategory.ACTIVE),
        DRINK(nbt -> new DrinkTask(), TaskCategory.ACTIVE),
        EXERCISE(nbt -> new ExerciseTask(nbt.getInt("timer")), TaskCategory.ACTIVE),
        MEDITATE(nbt -> new MeditateTask(nbt.getInt("timer")), TaskCategory.SOOTHING),
        BATHE(nbt -> new BatheTask(nbt.getInt("timer")), TaskCategory.STATIC),
        TOILET(nbt -> new ToiletTask(nbt.getInt("timer")), TaskCategory.STATIC),
        CHAIR(nbt -> new ChairTask(nbt.getInt("timer")), TaskCategory.SOOTHING),
        NOTE_BLOCK(nbt -> new NoteBlockTask(nbt.getInt("timer")), TaskCategory.ACTIVE),
        BE_ALONE(nbt -> new BeAloneTask(nbt.getInt("timer")), TaskCategory.STATIC), // 一个人静静

        // ───────── 场景任务 ─────────
        BREATHE(nbt -> new BreatheTask(nbt.getInt("timer")), TaskCategory.ACTIVE), // 呼吸新鲜空气
        LIGHT_STOVE(nbt -> new SceneTriggeredTask("light_stove"), TaskCategory.SOOTHING), // 取暖
        CLEAN_DUST(nbt -> new SceneTriggeredTask("clean_dust"), TaskCategory.ACTIVE), // 清扫灰尘
        TRANSPORT(nbt -> new SceneTriggeredTask("transport"), TaskCategory.ACTIVE), // 运送物资
        PRAY(nbt -> new SceneTriggeredTask("pray"), TaskCategory.SOOTHING), // 祷告
        PRUNE_BUSH(nbt -> new SceneTriggeredTask("prune_bush"), TaskCategory.ACTIVE), // 修剪灌木
        HARVEST_CROP(nbt -> new SceneTriggeredTask("harvest_crop"), TaskCategory.ACTIVE), // 活动筋骨

        // ───────── 不可刷新任务 ─────────
        CUSTOM(nbt -> new CustomTask(nbt.getString("customName"), nbt.getString("customId")),
                TaskCategory.NON_REFRESHABLE),
        MANIC(nbt -> new ManicTask(), TaskCategory.NON_REFRESHABLE),
        MINIGAME(nbt -> new MinigameTask(nbt.getString("minigameId")), TaskCategory.ACTIVE),
        BREW_TEA(nbt -> new SceneTriggeredTask("brew_tea"), TaskCategory.SOOTHING),
        DYE_CLOTH(nbt -> new SceneTriggeredTask("dye_cloth"), TaskCategory.ACTIVE),
        WRITE_SCROLL(nbt -> new SceneTriggeredTask("write_scroll"), TaskCategory.STATIC),
        DRAW_WELL_WATER(nbt -> new SceneTriggeredTask("draw_well_water"), TaskCategory.ACTIVE),
        STRIKE_GONG(nbt -> new SceneTriggeredTask("strike_gong"), TaskCategory.ACTIVE);

        /**
         * 任务种类：用于任务生成时的权重调整。
         * 安抚性任务 —— 情绪低落时权重翻倍
         * 活跃性任务 —— 情绪亢奋时权重提升，情绪低落时降低
         * 静态任务 —— 情绪亢奋时权重降低
         * 不可刷新任务 —— 不参与随机任务池（如狂躁症任务、自定义任务）
         */
        public enum TaskCategory {
            SOOTHING, // 安抚性
            ACTIVE, // 活跃性
            STATIC, // 静态
            NON_REFRESHABLE // 不可刷新
        }

        /**
         * 场景任务标记：
         * 非场景任务 —— 在所有地图中都会出现。
         * 场景任务 —— 只有在地图配置中设置了才会出现。
         * 任务种类为不可刷新的任务始终视为场景任务。
         */
        public boolean isSceneTask() {
            if (this.category == TaskCategory.NON_REFRESHABLE)
                return true;
            return switch (this) {
                case BREATHE, LIGHT_STOVE, CLEAN_DUST, TRANSPORT, PRAY, PRUNE_BUSH, HARVEST_CROP, MINIGAME,
                        BREW_TEA, DYE_CLOTH, WRITE_SCROLL, DRAW_WELL_WATER, STRIKE_GONG -> true;
                default -> false;
            };
        }

        /** 获取任务种类。 */
        public final @NotNull Function<CompoundTag, TrainTask> setFunction;
        public final TaskCategory category;

        Task(@NotNull Function<CompoundTag, TrainTask> function, TaskCategory category) {
            this.setFunction = function;
            this.category = category;
        }

        /** 非场景任务列表（在所有地图中都可刷出的任务）。 */
        private static final List<Task> availableTasksList = List.of(
                SLEEP, RAED_BOOK, EAT, DRINK, EXERCISE, MEDITATE, BATHE,
                CHAIR, NOTE_BLOCK, TOILET, BE_ALONE);

        public static List<Task> getAvailableTasksList() {
            return availableTasksList;
        }

        /** 场景任务列表（仅在地图启用时才能刷出）。 */
        private static final List<Task> sceneTasksList = List.of(
                BREATHE, LIGHT_STOVE, CLEAN_DUST, TRANSPORT, PRAY, PRUNE_BUSH, HARVEST_CROP,
                BREW_TEA, DYE_CLOTH, WRITE_SCROLL, DRAW_WELL_WATER, STRIKE_GONG);

        public static List<Task> getSceneTasksList() {
            return sceneTasksList;
        }
    }

    public static class SleepTask implements TrainTask {
        private int timer;

        public SleepTask(int time) {
            this.timer = time;
        }

        @Override
        public void tick(@NotNull Player player) {
            if (player.isSleeping() && this.timer > 0)
                this.timer--;
        }

        @Override
        public boolean isFulfilled(@NotNull Player player) {
            return this.timer <= 0;
        }

        @Override
        public String getName() {
            return "sleep";
        }

        @Override
        public Task getType() {
            return Task.SLEEP;
        }

        @Override
        public CompoundTag toNbt() {
            CompoundTag nbt = new CompoundTag();
            nbt.putInt("type", Task.SLEEP.ordinal());
            nbt.putInt("timer", this.timer);
            return nbt;
        }
    }

    /**
     * 一个人静静任务类（非场景任务）
     * 玩家周围4格内不能有其他玩家持续6秒， Y轴只检查3格
     */
    public static class BeAloneTask implements TrainTask {
        private int timer;

        public BeAloneTask(int time) {
            this.timer = time;
        }

        @Override
        public void tick(@NotNull Player player) {
            if (this.timer > 0) {
                double radius = 4.0;
                net.minecraft.world.phys.AABB box = player.getBoundingBox().inflate(radius, 3.0, radius);
                boolean someoneNear = player.level().getEntitiesOfClass(Player.class, box,
                        other -> other != player && other.isAlive() && !other.isSpectator()).size() > 0;
                if (!someoneNear) {
                    this.timer--;
                }
            }
        }

        @Override
        public boolean isFulfilled(@NotNull Player player) {
            return this.timer <= 0;
        }

        @Override
        public String getName() {
            return "be_alone";
        }

        @Override
        public Task getType() {
            return Task.BE_ALONE;
        }

        @Override
        public CompoundTag toNbt() {
            CompoundTag nbt = new CompoundTag();
            nbt.putInt("type", Task.BE_ALONE.ordinal());
            nbt.putInt("timer", this.timer);
            return nbt;
        }
    }

    public static class OutsideTask implements TrainTask {
        private int timer;

        public OutsideTask(int time) {
            this.timer = time + 6;
        }

        @Override
        public void tick(@NotNull Player player) {
            if (isSkyVisibleAdjacent(player) && this.timer > 0)
                this.timer--;
        }

        @Override
        public boolean isFulfilled(@NotNull Player player) {
            return this.timer <= 0;
        }

        @Override
        public String getName() {
            return "outside";
        }

        @Override
        public Task getType() {
            return Task.OUTSIDE;
        }

        @Override
        public CompoundTag toNbt() {
            CompoundTag nbt = new CompoundTag();
            nbt.putInt("type", Task.OUTSIDE.ordinal());
            nbt.putInt("timer", this.timer);
            return nbt;
        }
    }

    public static class ReadBookTask implements TrainTask {
        private int timer;

        public ReadBookTask(int time) {
            this.timer = time;
        }

        public void setTimer(int time) {
            this.timer = time;
        }

        @Override
        public void tick(@NotNull Player player) {
            if (player.containerMenu instanceof LecternMenu && this.timer > 0) {
                this.timer--;
            }
        }

        @Override
        public boolean isFulfilled(@NotNull Player player) {
            return this.timer <= 0;
        }

        @Override
        public String getName() {
            return "read_book";
        }

        @Override
        public Task getType() {
            return Task.RAED_BOOK;
        }

        @Override
        public CompoundTag toNbt() {
            CompoundTag nbt = new CompoundTag();
            nbt.putInt("type", Task.RAED_BOOK.ordinal());
            nbt.putInt("timer", this.timer);
            return nbt;
        }
    }

    public static class EatTask implements TrainTask {
        public boolean fulfilled = false;

        @Override
        public boolean isFulfilled(@NotNull Player player) {
            return this.fulfilled;
        }

        @Override
        public String getName() {
            return "eat";
        }

        @Override
        public Task getType() {
            return Task.EAT;
        }

        @Override
        public CompoundTag toNbt() {
            CompoundTag nbt = new CompoundTag();
            nbt.putInt("type", Task.EAT.ordinal());
            return nbt;
        }
    }

    public static class DrinkTask implements TrainTask {
        public boolean fulfilled = false;

        @Override
        public boolean isFulfilled(@NotNull Player player) {
            return this.fulfilled;
        }

        @Override
        public String getName() {
            return "drink";
        }

        @Override
        public Task getType() {
            return Task.DRINK;
        }

        @Override
        public CompoundTag toNbt() {
            CompoundTag nbt = new CompoundTag();
            nbt.putInt("type", Task.DRINK.ordinal());
            return nbt;
        }
    }

    public static class ExerciseTask implements TrainTask {
        public int timer;

        public ExerciseTask(int time) {
            this.timer = time;
        }

        @Override
        public void tick(@NotNull Player player) {
            // 玩家在锻炼方块上完成锻炼任务（兼容旧版黑色混凝土、跑步机方块与多方块跑步机）
            if (this.timer > 0 && isExerciseTreadmillSurface(player)) {
                this.timer--;
            }
        }

        private static boolean isExerciseTreadmillSurface(@NotNull Player player) {
            var level = player.level();
            var feetPos = player.blockPosition();
            var belowState = level.getBlockState(feetPos.below());
            if (belowState.is(Blocks.BLACK_CONCRETE)
                    || belowState.is(org.agmas.noellesroles.init.ModSceneBlocks.TREADMILL_BLOCK)
                    || belowState.is(org.agmas.noellesroles.init.ModSceneBlocks.TREADMILL)) {
                return true;
            }
            var feetState = level.getBlockState(feetPos);
            return feetState.is(org.agmas.noellesroles.init.ModSceneBlocks.TREADMILL);
        }

        @Override
        public boolean isFulfilled(@NotNull Player player) {
            return this.timer <= 0;
        }

        @Override
        public String getName() {
            return "exercise";
        }

        @Override
        public Task getType() {
            return Task.EXERCISE;
        }

        @Override
        public CompoundTag toNbt() {
            CompoundTag nbt = new CompoundTag();
            nbt.putInt("type", Task.EXERCISE.ordinal());
            nbt.putInt("timer", this.timer);
            return nbt;
        }
    }

    /**
     * 冥想任务类
     * 玩家需要保持静止并蹲下来完成冥想
     */
    public static class MeditateTask implements TrainTask {
        private int timer;

        public MeditateTask(int time) {
            this.timer = time;
        }

        @Override
        public void tick(@NotNull Player player) {
            // 玩家必须蹲下且保持静止才能完成冥想任务
            if (player.isCrouching() && player.getDeltaMovement().lengthSqr() < 0.01 && this.timer > 0) {
                this.timer--;
            }
        }

        @Override
        public boolean isFulfilled(@NotNull Player player) {
            return this.timer <= 0;
        }

        @Override
        public String getName() {
            return "meditate";
        }

        @Override
        public Task getType() {
            return Task.MEDITATE;
        }

        @Override
        public CompoundTag toNbt() {
            CompoundTag nbt = new CompoundTag();
            nbt.putInt("type", Task.MEDITATE.ordinal());
            nbt.putInt("timer", this.timer);
            return nbt;
        }
    }

    /**
     * 音符盒任务类
     * 玩家需要站在水中或雨中完成洗澡
     */
    public static class NoteBlockTask implements TrainTask {
        private int timer;

        public NoteBlockTask(int time) {
            this.timer = time;
        }

        public void trigger() {
            if (this.timer > 0)
                this.timer--;
        }

        @Override
        public void tick(@NotNull Player player) {
        }

        @Override
        public boolean isFulfilled(@NotNull Player player) {
            return this.timer <= 0;
        }

        @Override
        public String getName() {
            return "note_block";
        }

        @Override
        public Task getType() {
            return Task.NOTE_BLOCK;
        }

        @Override
        public CompoundTag toNbt() {
            CompoundTag nbt = new CompoundTag();
            nbt.putInt("type", Task.NOTE_BLOCK.ordinal());
            nbt.putInt("timer", this.timer);
            return nbt;
        }
    }

    /**
     * 座椅休息任务类
     * 玩家需要在座椅（包括马桶）上坐着完成
     */
    public static class ChairTask implements TrainTask {
        private int timer;

        public ChairTask(int time) {
            this.timer = time;
        }

        @Override
        public void tick(@NotNull Player player) {
            if (this.timer > 0) {
                var vehicleE = player.getVehicle();
                if (vehicleE != null) {
                    if (isSeat(vehicleE)) {
                        this.timer--;
                    }
                }
            }
        }

        private static boolean isSeat(Entity vehicleE) {
            return BlockTypeChecker.isSeatEntity(vehicleE);
        }

        @Override
        public boolean isFulfilled(@NotNull Player player) {
            return this.timer <= 0;
        }

        @Override
        public String getName() {
            return "chair";
        }

        @Override
        public Task getType() {
            return Task.CHAIR;
        }

        @Override
        public CompoundTag toNbt() {
            CompoundTag nbt = new CompoundTag();
            nbt.putInt("type", Task.CHAIR.ordinal());
            nbt.putInt("timer", this.timer);
            return nbt;
        }
    }

    /**
     * 厕所任务类
     * 玩家需要在马桶上坐着完成
     */
    public static class ToiletTask implements TrainTask {
        private int timer;

        public ToiletTask(int time) {
            this.timer = time;
        }

        @Override
        public void tick(@NotNull Player player) {
            if (this.timer > 0) {
                var vehicleE = player.getVehicle();
                if (vehicleE != null) {
                    if (vehicleE instanceof SeatEntity entity) {
                        var seatPos = entity.getSeatPos();
                        if (seatPos != null) {
                            BlockState seatBlockState = player.level().getBlockState(seatPos);
                            if (seatBlockState.getBlock() instanceof ToiletBlock) {
                                this.timer--;
                            }
                        }
                    }
                }
            }
        }

        @Override
        public boolean isFulfilled(@NotNull Player player) {
            return this.timer <= 0;
        }

        @Override
        public String getName() {
            return "toilet";
        }

        @Override
        public Task getType() {
            return Task.TOILET;
        }

        @Override
        public CompoundTag toNbt() {
            CompoundTag nbt = new CompoundTag();
            nbt.putInt("type", Task.TOILET.ordinal());
            nbt.putInt("timer", this.timer);
            return nbt;
        }
    }

    /**
     * 洗澡任务类
     * 玩家需要站在水中或雨中完成洗澡
     */
    public static class BatheTask implements TrainTask {
        private int timer;

        public BatheTask(int time) {
            this.timer = time;
        }

        @Override
        public void tick(@NotNull Player player) {
            // 检查玩家是否在水中或头顶4格内有洒水器(SPRINKLERS)
            if (player.isInWater() && this.timer > 0) {
                this.timer--;
            } else {
                // 检查头顶4格范围内是否有洒水器
                boolean hasSprinklers = GameUtils.isUnderSprinklers(player);
                if (hasSprinklers && this.timer > 0) {
                    this.timer--;
                }
            }
        }

        @Override
        public boolean isFulfilled(@NotNull Player player) {
            return this.timer <= 0;
        }

        @Override
        public String getName() {
            return "bathe";
        }

        @Override
        public Task getType() {
            return Task.BATHE;
        }

        @Override
        public CompoundTag toNbt() {
            CompoundTag nbt = new CompoundTag();
            nbt.putInt("type", Task.BATHE.ordinal());
            nbt.putInt("timer", this.timer);
            return nbt;
        }
    }

    /**
     * 呼吸任务类
     * 玩家需要站在天空下呼吸新鲜空气
     */
    public static class BreatheTask implements TrainTask {
        private int timer;

        public BreatheTask(int time) {
            this.timer = time;
        }

        @Override
        public void tick(@NotNull Player player) {
            // 检查玩家头顶是否能看到天空
            if (isSkyVisible(player) && this.timer > 0) {
                this.timer--;
            }
        }

        @Override
        public boolean isFulfilled(@NotNull Player player) {
            return this.timer <= 0;
        }

        @Override
        public String getName() {
            return "breathe";
        }

        @Override
        public Task getType() {
            return Task.BREATHE;
        }

        @Override
        public CompoundTag toNbt() {
            CompoundTag nbt = new CompoundTag();
            nbt.putInt("type", Task.BREATHE.ordinal());
            nbt.putInt("timer", this.timer);
            return nbt;
        }
    }

    /**
     * 场景触发任务：通过 SceneTaskManager 回调触发完成。
     * 任务本身不自行检测完成条件，而是等待外部调用 setFulfilled()。
     * 为避免枚举自引用，Task 类型通过名称字符串在运行时解析。
     */
    public static class SceneTriggeredTask implements TrainTask {
        private final String name;
        private boolean fulfilled;

        /** @param name 任务名称（与 Task 枚举名小写对应，如 "light_stove"） */
        public SceneTriggeredTask(String name) {
            this.name = name;
            this.fulfilled = false;
        }

        public void setFulfilled(boolean fulfilled) {
            this.fulfilled = fulfilled;
        }

        @Override
        public boolean isFulfilled(@NotNull Player player) {
            return this.fulfilled;
        }

        @Override
        public String getName() {
            return name;
        }

        @Override
        public Task getType() {
            return Task.valueOf(name.toUpperCase());
        }

        @Override
        public CompoundTag toNbt() {
            CompoundTag nbt = new CompoundTag();
            nbt.putInt("type", Task.valueOf(name.toUpperCase()).ordinal());
            nbt.putString("name", name);
            nbt.putBoolean("fulfilled", fulfilled);
            return nbt;
        }
    }

    /**
     * 自定义任务类
     * 用于实体交互方块创建的自定义任务
     */
    public static class CustomTask implements TrainTask {
        private final String customName;
        private final String customId;
        private boolean fulfilled = false;

        public CustomTask(String customName, String customId) {
            this.customName = customName != null ? customName : SreI18n.tr("sre.auto.e1faab64d7a7");
            this.customId = customId != null ? customId : "custom_" + System.currentTimeMillis();
        }

        @Override
        public boolean isFulfilled(@NotNull Player player) {
            return this.fulfilled;
        }

        public void setFulfilled(boolean fulfilled) {
            this.fulfilled = fulfilled;
        }

        @Override
        public String getName() {
            return this.customName;
        }

        public String getCustomTaskId() {
            return this.customId;
        }

        @Override
        public Task getType() {
            return Task.CUSTOM;
        }

        @Override
        public CompoundTag toNbt() {
            CompoundTag nbt = new CompoundTag();
            nbt.putInt("type", Task.CUSTOM.ordinal());
            nbt.putString("customName", this.customName);
            nbt.putString("customId", this.customId);
            nbt.putBoolean("fulfilled", this.fulfilled);
            return nbt;
        }
    }

    /**
     * 乱码任务类
     * 狂躁症玩家专属任务，永远无法完成
     */
    public static class ManicTask implements TrainTask {
        @Override
        public boolean isFulfilled(Player player) {
            // 乱码任务永远无法完成
            return false;
        }

        @Override
        public String getName() {
            // 使用语言文件中的翻译键，系统会查找并渲染翻译值
            return "task.manic.name";
        }

        @Override
        public Task getType() {
            return Task.MANIC;
        }

        @Override
        public CompoundTag toNbt() {
            CompoundTag nbt = new CompoundTag();
            nbt.putInt("type", Task.MANIC.ordinal());
            return nbt;
        }
    }

    public static class MinigameTask implements TrainTask {
        private final String minigameId;
        private boolean fulfilled = false;

        public MinigameTask(String minigameId) {
            this.minigameId = minigameId != null ? minigameId : "";
        }

        public String getMinigameId() {
            return this.minigameId;
        }

        public void setFulfilled(boolean fulfilled) {
            this.fulfilled = fulfilled;
        }

        @Override
        public boolean isFulfilled(@NotNull Player player) {
            return this.fulfilled;
        }

        @Override
        public String getName() {
            return "minigame";
        }

        @Override
        public Task getType() {
            return Task.MINIGAME;
        }

        @Override
        public CompoundTag toNbt() {
            CompoundTag nbt = new CompoundTag();
            nbt.putInt("type", Task.MINIGAME.ordinal());
            nbt.putString("minigameId", this.minigameId);
            nbt.putBoolean("fulfilled", this.fulfilled);
            return nbt;
        }
    }

    public interface TrainTask {
        public boolean finishByOther = false;

        default void tick(@NotNull Player player) {
        }

        boolean isFulfilled(Player player);

        String getName();

        default String getCustomTaskId() {
            return null;
        }

        Task getType();

        CompoundTag toNbt();
    }

}
