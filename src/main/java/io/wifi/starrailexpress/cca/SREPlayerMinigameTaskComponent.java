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

import io.wifi.starrailexpress.progression.ProgressionDataManager;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.AreasSettings;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.content.block_entity.MinigameQuestBlockEntity;
import io.wifi.starrailexpress.content.minigame.QuestMinigame;
import io.wifi.starrailexpress.content.minigame.QuestMinigames;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.modifier.TaskModifiers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SplitPersonalityComponent;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 小游戏任务 / 游戏代币组件（当局制，每局清零）。
 * <p>
 * 小游戏任务与 Mood 任务<b>解耦</b>：本组件每 {@link SREConfig#minigameTaskIntervalSeconds} 秒
 * 独立派发一个「小游戏任务」，待办数上限为 1（不积压）。玩家可前往地图中<b>指定</b>小游戏任务点方块
 * 完成小游戏来兑现该任务并获得游戏代币；每个任务点完成后对该玩家进入复用冷却
 * （{@link SREConfig#minigameBlockCooldownSeconds} 秒），冷却到期后可再次使用，
 * 冷却到期时间记录在 {@link #blockCooldownUntil} 中。
 * 组件随 CCA 自动同步到本人客户端，因此金色标记与 HUD 无需额外网络包。
 * <p>
 * 刷新任务时会随机选取地图中实际存在的小游戏类型（{@link #targetMinigameId}），
 * 玩家必须前往<b>对应类型</b>的小游戏任务点方块才能完成该任务。
 */
public class SREPlayerMinigameTaskComponent implements RoleComponent, ServerTickingComponent {
    public static final ComponentKey<SREPlayerMinigameTaskComponent> KEY = ComponentRegistry.getOrCreate(
            SRE.id("minigame_task"), SREPlayerMinigameTaskComponent.class);

    public static final Set<ResourceLocation> MINIGAME_ONLY_EXCLUDED_ROLE_IDS = Set.of(
            ResourceLocation.fromNamespaceAndPath("noellesroles", "poisoner"),
            ResourceLocation.fromNamespaceAndPath("noellesroles", "bartender"),
            ResourceLocation.fromNamespaceAndPath("noellesroles", "chef"),
            ResourceLocation.fromNamespaceAndPath("noellesroles", "waiter"),
            ResourceLocation.fromNamespaceAndPath("noellesroles", "cake_maker"),
            ResourceLocation.fromNamespaceAndPath("noellesroles", "mushroom_scholar"),
            ResourceLocation.fromNamespaceAndPath("noellesroles", "reasoner"),
            ResourceLocation.fromNamespaceAndPath("bouns", "writer"));

    public static final Set<ResourceLocation> MINIGAME_ONLY_EXCLUDED_MODIFIER_IDS = Set.of(
            ResourceLocation.fromNamespaceAndPath("noellesroles", "big_eater"),
            ResourceLocation.fromNamespaceAndPath("noellesroles", "starving"),
            ResourceLocation.fromNamespaceAndPath("noellesroles", "parched"),
            ResourceLocation.fromNamespaceAndPath("noellesroles", "nature_calls"),
            ResourceLocation.fromNamespaceAndPath("noellesroles", "sweating"),
            ResourceLocation.fromNamespaceAndPath("noellesroles", "deep_thought"),
            ResourceLocation.fromNamespaceAndPath("noellesroles", "sleepy"),
            ResourceLocation.fromNamespaceAndPath("noellesroles", "gluttony"),
            ResourceLocation.fromNamespaceAndPath("noellesroles", "instant_eat"),
            ResourceLocation.fromNamespaceAndPath("noellesroles", "vegetarian"));

    private final Player player;

    /** 当局游戏代币。 */
    public int tokens = 0;
    /** 小游戏任务独立刷新倒计时（tick），归零时派发一个小游戏任务。 */
    public int minigameTaskTimer = 0;
    /** 已派发但尚未兑现的小游戏任务数。 */
    public int pendingMinigameTasks = 0;
    /** 当前指派的小游戏目标类型 ID（null 或空字符串表示任意）。只有同类型任务点才能完成任务。 */
    public String targetMinigameId = null;
    public String sabotageMinigameId = null;
    /** 本局各小游戏任务点对该玩家的复用冷却到期游戏刻（key 为 {@link BlockPos#asLong()}）。 */
    public final Map<Long, Long> blockCooldownUntil = new HashMap<>();

    /** 轮换模式：自上次小游戏任务派发以来刷新的普通 Mood 任务数。 */
    public int normalTasksSinceMinigame = 0;
    /** 轮换模式：再刷新多少个普通任务后轮换到小游戏任务（2~3 随机，0 表示未初始化）。 */
    public int nextMinigameAfter = 0;
    /** 本局最近一次完成的小游戏 ID，仅用于降低连续抽中同类型的概率。 */
    public transient String lastCompletedMinigameId = null;
    /**
     * 当前待办的小游戏任务是否可以被普通任务跳过。
     * <p>
     * 较难的小游戏（2048 / 点灯 / 华容道 / 扫雷）单独作为任务刷新时，
     * 会额外再刷新一个普通任务：玩家完成该普通任务即可跳过这个小游戏任务。
     */
    public boolean pendingMinigameSkippable = false;
    /**
     * 能够跳过当前待办小游戏任务的普通任务类型（null 表示还没有指定）。
     * 只有这一个普通任务被完成时，才会跳过该待办小游戏任务。
     */
    public transient SREPlayerTaskComponent.Task skippableByTaskType = null;

    public SREPlayerMinigameTaskComponent(Player player) {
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
    public void init() {
        this.tokens = 0;
        this.minigameTaskTimer = SREConfig.instance().minigameTaskIntervalSeconds * 20;
        this.pendingMinigameTasks = 0;
        this.targetMinigameId = null;
        this.sabotageMinigameId = null;
        this.blockCooldownUntil.clear();
        this.normalTasksSinceMinigame = 0;
        this.nextMinigameAfter = 0;
        this.lastCompletedMinigameId = null;
        this.pendingMinigameSkippable = false;
        this.skippableByTaskType = null;
        this.sync();
    }

    @Override
    public void clear() {
        init();
    }

    public int getTokens() {
        return this.tokens;
    }

    public int getPendingMinigameTasks() {
        return this.pendingMinigameTasks;
    }

    public boolean hasPendingTask() {
        return this.pendingMinigameTasks > 0;
    }

    /** 获取当前指派的目标小游戏（HUD 显示用），可能为 null。 */
    public QuestMinigame getTargetMinigame() {
        if (this.targetMinigameId == null || this.targetMinigameId.isEmpty())
            return null;
        return QuestMinigames.get(this.targetMinigameId);
    }

    public boolean hasSabotageTask() {
        return this.sabotageMinigameId != null && !this.sabotageMinigameId.isEmpty();
    }

    public QuestMinigame getSabotageMinigame() {
        if (!hasSabotageTask())
            return null;
        return QuestMinigames.get(this.sabotageMinigameId);
    }

    /** 该任务点当前是否对本玩家处于复用冷却中（冷却未到期）。 */
    public boolean isBlockUsed(BlockPos pos) {
        long until = this.blockCooldownUntil.getOrDefault(pos.asLong(), 0L);
        return this.player.level().getGameTime() < until;
    }

    /**
     * 本玩家使用该任务点后开始复用冷却（{@link SREConfig#minigameBlockCooldownSeconds} 秒）。
     * 冷却期间该点对本玩家不可再次使用、且不显示金色任务透视（各玩家独立）。
     * <p>
     * 注意：冷却只在「小游戏真正完成并结算成功」后开始（见
     * {@link #startBlockCooldownFor(ServerPlayer, BlockPos)}）。若在打开任务点时就进入冷却，
     * 玩家中途关闭小游戏界面（任务未完成）时任务点会被锁死，再也无法重新打开界面。
     */
    public void startBlockCooldown(BlockPos pos) {
        long cooldownTicks = (long) SREConfig.instance().minigameBlockCooldownSeconds * 20;
        this.blockCooldownUntil.put(pos.asLong(), this.player.level().getGameTime() + cooldownTicks);
        this.sync();
    }

    /**
     * 为玩家开始任务点复用冷却（小游戏完成后调用）。
     * 双人格场景下本体与宿主本体可能不是同一个玩家，两边都写入冷却，
     * 保证 {@link #isBlockUsed(BlockPos)} 在任意视角下都能正确判定。
     */
    public static void startBlockCooldownFor(ServerPlayer sp, BlockPos pos) {
        if (sp == null || pos == null) {
            return;
        }
        KEY.get(sp).startBlockCooldown(pos);
        Player effective = resolveEffectivePlayer(sp.level(), sp);
        if (effective != null && effective != sp) {
            KEY.get(effective).startBlockCooldown(pos);
        }
    }

    public void addTokens(int amount) {
        setTokens(this.tokens + amount);
    }

    public void setTokens(int amount) {
        if (this.tokens != amount) {
            this.tokens = amount;
            this.sync();
        }
    }

    /**
     * 独立计时派发小游戏任务（与 Mood 任务解耦）：
     * 仅在游戏运行中、玩家存活生存、且地图开启小游戏任务时计时，
     * 倒计时归零且当前无待办时派发一个（待办上限 1）。
     * 刷新时从地图实际存在的小游戏种类中随机选取一个作为目标类型。
     */
    @Override
    public void serverTick() {
        if (!(this.player instanceof ServerPlayer sp) || !(sp.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        if (!SREGameWorldComponent.KEY.get(serverLevel).isRunning()
                || !GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(sp)
                || !AreasWorldComponent.KEY.get(serverLevel).areasSettings.minigameQuestEnabled) {
            clearSabotageTaskIfPresent();
            return;
        }
        refreshSabotageTask(serverLevel, sp);
        // 轮换模式下小游戏任务并入 Mood 任务轮换派发（见 SREPlayerTaskComponent），不再独立计时；
        // 「小游戏任务独立计算」职业豁免：不参与轮换，保持独立计时派发
        SRERole role = SREGameWorldComponent.KEY.get(serverLevel).getRole(sp);
        var gameMode = SREGameWorldComponent.KEY.get(serverLevel).getGameMode();
        boolean forceIndependent = gameMode != null && gameMode.usesIndependentMinigameTasks();
        boolean onlyMinigame = isOnlyMinigameTaskModeActive(serverLevel);
        if (!forceIndependent && (onlyMinigame
                || ((isRotationModeActive(serverLevel) || isMoodMinigameModeActive(serverLevel))
                        && !(role != null && role.hasIndependentMinigameTiming())))) {
            this.minigameTaskTimer = SREConfig.instance().minigameTaskIntervalSeconds * 20;
            return;
        }
        boolean noMinigameCooldown = TaskModifiers.hasNoTaskRefreshCooldown(sp);
        if (noMinigameCooldown && this.minigameTaskTimer > 1) {
            this.minigameTaskTimer = 1;
        }
        this.minigameTaskTimer--;
        if (this.minigameTaskTimer <= 0) {
            if (this.pendingMinigameTasks < 1) {
                dispatchMinigameTask(sp, serverLevel);
            }
            float multiplier = gameMode != null ? gameMode.getMinigameTaskIntervalMultiplier() : 1f;
            int baseCooldown = Math.max(2,
                    (int) (SREConfig.instance().minigameTaskIntervalSeconds * 20 * multiplier));
            this.minigameTaskTimer = TaskModifiers.adjustTaskRefreshCooldown(sp, baseCooldown);
        }
    }

    /** 就近优先抽取一个小游戏 ID（优先未冷却的最近类型，全部冷却时兜底从地图可用池随机抽取）。 */
    public static @Nullable String pickNearestMinigameId(ServerPlayer sp, ServerLevel serverLevel,
            @Nullable String lastMinigameId) {
        if (sp == null || serverLevel == null) {
            return null;
        }
        SREPlayerMinigameTaskComponent mgComp = KEY.maybeGet(sp).orElse(null);
        BlockPos playerPos = sp.blockPosition();
        Map<String, Double> minDistSqById = new HashMap<>();
        // 破坏任务（sabotage）专用的小游戏一律不进入普通小游戏任务候选：
        // 既取地图扫描记录的 sabotageMinigameIds，也取当前世界里破坏任务触发点实际用的小游戏，
        // 避免普通小游戏任务抽到破坏任务的小游戏（玩家被要求「去玩小游戏」，结果那其实是破坏任务）。
        AreasWorldComponent areas = AreasWorldComponent.KEY.maybeGet(serverLevel).orElse(null);
        Set<String> sabotageIds = new HashSet<>();
        if (areas != null) {
            sabotageIds.addAll(areas.sabotageMinigameIds);
        }

        if (GameUtils.taskBlocks != null && !GameUtils.taskBlocks.isEmpty()) {
            // 先收集本图破坏任务触发点实际使用的小游戏，避免边遍历边判断时漏掉后面才遇到的 ID
            for (Map.Entry<BlockPos, Integer> entry : GameUtils.taskBlocks.entrySet()) {
                int type = entry.getValue();
                if (type != 14 && type != 15) {
                    continue;
                }
                BlockPos sabotagePos = entry.getKey();
                if (!serverLevel.isLoaded(sabotagePos)) {
                    continue;
                }
                if (serverLevel.getBlockEntity(sabotagePos) instanceof MinigameQuestBlockEntity sabotageBe
                        && sabotageBe.isSabotageTrigger()) {
                    String sabotageMgId = sabotageBe.getMinigameId();
                    if (sabotageMgId != null && !sabotageMgId.isEmpty()) {
                        sabotageIds.add(sabotageMgId);
                    }
                }
            }
            for (Map.Entry<BlockPos, Integer> entry : GameUtils.taskBlocks.entrySet()) {
                int type = entry.getValue();
                if (type != 14 && type != 15) {
                    continue;
                }
                BlockPos pos = entry.getKey();
                if (!serverLevel.isLoaded(pos)) {
                    continue;
                }
                if (mgComp != null && mgComp.isBlockUsed(pos)) {
                    continue;
                }
                if (!(serverLevel.getBlockEntity(pos) instanceof MinigameQuestBlockEntity questBe)
                        || questBe.isSabotageTrigger()) {
                    continue;
                }
                String mgId = questBe.getMinigameId();
                if (mgId == null || mgId.isEmpty() || QuestMinigames.get(mgId) == null) {
                    continue;
                }
                // 该小游戏已被本图的破坏任务占用：不作为普通小游戏任务候选
                if (sabotageIds.contains(mgId)) {
                    continue;
                }
                double distSq = pos.distSqr(playerPos);
                minDistSqById.merge(mgId, distSq, Math::min);
            }
        }

        if (!minDistSqById.isEmpty()) {
            List<Map.Entry<String, Double>> sorted = new ArrayList<>(minDistSqById.entrySet());
            sorted.sort(Map.Entry.comparingByValue());
            double maxAllowedDist = Math.sqrt(sorted.get(0).getValue()) + 24.0;
            List<Map.Entry<String, Double>> candidates = new ArrayList<>();
            for (int i = 0; i < sorted.size(); i++) {
                Map.Entry<String, Double> e = sorted.get(i);
                if (i < 3 || Math.sqrt(e.getValue()) <= maxAllowedDist) {
                    candidates.add(e);
                }
            }
            double totalWeight = 0.0;
            double[] weights = new double[candidates.size()];
            for (int i = 0; i < candidates.size(); i++) {
                Map.Entry<String, Double> e = candidates.get(i);
                double w = 1.0 / Math.pow(Math.sqrt(e.getValue()) + 4.0, 2);
                if (candidates.size() > 1 && lastMinigameId != null && lastMinigameId.equals(e.getKey())) {
                    w *= 0.35;
                }
                weights[i] = w;
                totalWeight += w;
            }
            if (totalWeight > 0.0) {
                double roll = sp.getRandom().nextDouble() * totalWeight;
                for (int i = 0; i < candidates.size(); i++) {
                    roll -= weights[i];
                    if (roll <= 0.0) {
                        return candidates.get(i).getKey();
                    }
                }
                return candidates.get(candidates.size() - 1).getKey();
            }
        }

        // 兜底：从地图可用小游戏池随机抽取，但破坏任务专用的小游戏仍然排除在外
        if (areas != null && !areas.availableMinigameIds.isEmpty()) {
            List<String> ids = new ArrayList<>();
            for (String id : areas.availableMinigameIds) {
                if (id != null && !id.isEmpty() && !sabotageIds.contains(id)) {
                    ids.add(id);
                }
            }
            if (!ids.isEmpty()) {
                return ids.get(sp.getRandom().nextInt(ids.size()));
            }
        }
        return null;
    }

    /** 从地图中存在的小游戏种类中就近优先选取一个派发为待办任务，成功返回 true。 */
    private boolean dispatchMinigameTask(ServerPlayer sp, ServerLevel serverLevel) {
        String picked = pickNearestMinigameId(sp, serverLevel, this.lastCompletedMinigameId);
        if (picked != null && !picked.isEmpty()) {
            this.pendingMinigameTasks++;
            this.targetMinigameId = picked;
            this.pendingMinigameSkippable = false;
            this.skippableByTaskType = null;
            this.sync();
            return true;
        }
        // 兜底：没有可用小游戏种类则不指派特定种类
        this.targetMinigameId = null;
        this.pendingMinigameSkippable = false;
        this.skippableByTaskType = null;
        return false;
    }

    // ───────────────────────── 双端安全公共查询 API ─────────────────────────

    public static int getMinigameTokenReward(@Nullable Level level) {
        if (level != null) {
            AreasWorldComponent areas = AreasWorldComponent.KEY.maybeGet(level).orElse(null);
            if (areas != null && areas.areasSettings != null && areas.areasSettings.minigameTaskTokenReward >= 0) {
                return areas.areasSettings.minigameTaskTokenReward;
            }
        }
        return Math.max(0, SREConfig.instance().minigameTaskTokenReward);
    }

    public static int getMinigameMoodExtraCoins(@Nullable Level level) {
        if (level != null) {
            AreasWorldComponent areas = AreasWorldComponent.KEY.maybeGet(level).orElse(null);
            if (areas != null && areas.areasSettings != null && areas.areasSettings.minigameMoodExtraCoins >= 0) {
                return areas.areasSettings.minigameMoodExtraCoins;
            }
        }
        return Math.max(0, SREConfig.instance().minigameMoodExtraCoins);
    }

    public static boolean isOnlyMinigameTaskModeActive(@Nullable AreasSettings settings) {
        return settings != null
                && settings.minigameQuestEnabled
                && (SREConfig.instance().minigameOnlyTasks || settings.minigameOnlyTasks);
    }

    public static boolean isOnlyMinigameTaskModeActive(@Nullable Level level) {
        if (level == null) {
            return false;
        }
        AreasWorldComponent areas = AreasWorldComponent.KEY.maybeGet(level).orElse(null);
        return areas != null && isOnlyMinigameTaskModeActive(areas.areasSettings);
    }

    public static boolean isRoleExcludedInMinigameOnlyMode(@Nullable ResourceLocation roleId) {
        return roleId != null && MINIGAME_ONLY_EXCLUDED_ROLE_IDS.contains(roleId);
    }

    public static boolean isModifierExcludedInMinigameOnlyMode(@Nullable ResourceLocation modifierId) {
        return modifierId != null && MINIGAME_ONLY_EXCLUDED_MODIFIER_IDS.contains(modifierId);
    }

    public static boolean isMoodMinigameModeActive(Level level) {
        if (level == null) {
            return false;
        }
        AreasWorldComponent areas = AreasWorldComponent.KEY.maybeGet(level).orElse(null);
        return areas != null && areas.areasSettings != null
                && areas.areasSettings.minigameQuestEnabled
                && (areas.areasSettings.minigameInMoodTasks || isOnlyMinigameTaskModeActive(areas.areasSettings));
    }

    public static @Nullable Player resolveEffectivePlayer(Level level, Player player) {
        if (player == null) {
            return null;
        }
        SplitPersonalityComponent spc = SplitPersonalityComponent.KEY.maybeGet(player).orElse(null);
        if (spc != null && spc.isMerged() && spc.isSecondPersonality() && spc.getMainPersonality() != null) {
            Level lookupLevel = level != null ? level : player.level();
            if (lookupLevel != null) {
                Player main = lookupLevel.getPlayerByUUID(spc.getMainPersonality());
                if (main != null) {
                    return main;
                }
            }
        }
        return player;
    }

    public static @Nullable String getActiveMinigameTargetId(Level level, Player player) {
        Player effective = resolveEffectivePlayer(level, player);
        if (effective == null) {
            return null;
        }
        SREPlayerTaskComponent taskComp = SREPlayerTaskComponent.KEY.maybeGet(effective).orElse(null);
        if (taskComp != null
                && taskComp.tasks.get(SREPlayerTaskComponent.Task.MINIGAME) instanceof SREPlayerTaskComponent.MinigameTask mt) {
            String id = mt.getMinigameId();
            return (id == null || id.isEmpty()) ? null : id;
        }
        SREPlayerMinigameTaskComponent mgComp = KEY.maybeGet(effective).orElse(null);
        if (mgComp != null && mgComp.hasPendingTask()) {
            String id = mgComp.targetMinigameId;
            return (id == null || id.isEmpty()) ? null : id;
        }
        return null;
    }

    public static boolean hasActiveMinigameTask(Level level, Player player) {
        Player effective = resolveEffectivePlayer(level, player);
        if (effective == null) {
            return false;
        }
        SREPlayerTaskComponent taskComp = SREPlayerTaskComponent.KEY.maybeGet(effective).orElse(null);
        if (taskComp != null
                && taskComp.tasks.get(SREPlayerTaskComponent.Task.MINIGAME) instanceof SREPlayerTaskComponent.MinigameTask) {
            return true;
        }
        SREPlayerMinigameTaskComponent mgComp = KEY.maybeGet(effective).orElse(null);
        return mgComp != null && mgComp.hasPendingTask();
    }

    public static boolean hasMatchingMinigameTask(Level level, BlockPos pos, Player player,
            MinigameQuestBlockEntity questBe) {
        if (level == null || pos == null || player == null || questBe == null || questBe.isSabotageTrigger()) {
            return false;
        }
        String blockMgId = questBe.getMinigameId();
        if (blockMgId == null || blockMgId.isEmpty()) {
            return false;
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.maybeGet(level).orElse(null);
        if (gameWorld == null || !gameWorld.isRunning()) {
            return false;
        }
        Player effective = resolveEffectivePlayer(level, player);
        if (effective == null || effective.isSpectator() || effective.isCreative()) {
            return false;
        }
        if (!hasActiveMinigameTask(level, effective)) {
            return false;
        }
        String targetId = getActiveMinigameTargetId(level, effective);
        SREPlayerMinigameTaskComponent mgComp = KEY.maybeGet(effective).orElse(null);
        if (mgComp != null && mgComp.isBlockUsed(pos)) {
            // 冷却期内默认不可复用该点；但若地图上已不存在其它可用的（未冷却）同类型任务点，
            // 则放行当前点，避免玩家因冷却彻底无法打开任何任务点界面（死锁）。
            // 放行判定只在服务端执行：服务端才是能否打开界面的权威方，
            // 客户端仍按冷却隐藏金色标记，避免与服务端表现不一致。
            if (level.isClientSide() || !hasOtherUsableMinigameBlock(level, pos, effective, targetId)) {
                return false;
            }
        }
        return targetId == null || targetId.isEmpty() || targetId.equals(blockMgId);
    }

    /**
     * 判断地图上除 {@code self} 之外，是否还存在可供该玩家使用的普通小游戏任务点。
     * <p>
     * 「可用」= 未处于该玩家的复用冷却中、非破坏任务触发点、已配置小游戏类型，
     * 且（{@code targetId} 为空表示任意类型时不限类型，否则类型需与目标一致）。
     */
    private static boolean hasOtherUsableMinigameBlock(Level level, BlockPos self, Player player,
            @Nullable String targetId) {
        Map<BlockPos, Integer> taskBlocks = GameUtils.taskBlocks;
        if (taskBlocks == null || taskBlocks.isEmpty()) {
            return false;
        }
        ServerLevel serverLevel = level instanceof ServerLevel sl ? sl : null;
        SREPlayerMinigameTaskComponent mgComp = KEY.maybeGet(player).orElse(null);
        for (Map.Entry<BlockPos, Integer> entry : taskBlocks.entrySet()) {
            BlockPos pos = entry.getKey();
            int type = entry.getValue();
            if (type != 14 && type != 15) {
                continue;
            }
            if (pos.equals(self)) {
                continue;
            }
            if (serverLevel != null && !serverLevel.isLoaded(pos)) {
                continue;
            }
            if (mgComp != null && mgComp.isBlockUsed(pos)) {
                continue;
            }
            if (!(level.getBlockEntity(pos) instanceof MinigameQuestBlockEntity questBe)
                    || questBe.isSabotageTrigger()) {
                continue;
            }
            String mgId = questBe.getMinigameId();
            if (mgId == null || mgId.isEmpty()) {
                continue;
            }
            if (targetId != null && !targetId.isEmpty() && !targetId.equals(mgId)) {
                continue;
            }
            return true;
        }
        return false;
    }

    public static boolean canTriggerSabotage(Level level, BlockPos pos, Player player,
            MinigameQuestBlockEntity questBe) {
        if (level == null || pos == null || player == null || questBe == null || !questBe.isSabotageTrigger()) {
            return false;
        }
        String blockMgId = questBe.getMinigameId();
        if (blockMgId == null || blockMgId.isEmpty() || questBe.isSabotageOnCooldown(level.getGameTime())) {
            return false;
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.maybeGet(level).orElse(null);
        if (gameWorld == null || !gameWorld.isRunning()) {
            return false;
        }
        Player effective = resolveEffectivePlayer(level, player);
        if (effective == null || effective.isSpectator() || effective.isCreative()) {
            return false;
        }
        SRERole role = gameWorld.getRole(effective);
        return role != null && (role.isKiller() || role.canUseSabotage());
    }

    public static boolean shouldShowMinigameBlock(Level level, BlockPos pos, Player player,
            MinigameQuestBlockEntity questBe) {
        if (level == null || pos == null || player == null || questBe == null) {
            return false;
        }
        if (questBe.isSabotageTrigger()) {
            return canTriggerSabotage(level, pos, player, questBe);
        }
        return hasMatchingMinigameTask(level, pos, player, questBe);
    }

    // ───────────────────────── 轮换模式（与 Mood 任务相互替换刷新） ─────────────────────────

    /** 轮换模式是否生效：未并入 Mood 任务且配置开启且当前地图启用小游戏任务。 */
    public static boolean isRotationModeActive(ServerLevel serverLevel) {
        if (isMoodMinigameModeActive(serverLevel)) {
            return false;
        }
        return SREConfig.instance().minigameTaskRotationMode
                && AreasWorldComponent.KEY.get(serverLevel).areasSettings.minigameQuestEnabled;
    }

    /** 轮换模式：普通 Mood 任务刷新一个后计数。 */
    public void onNormalTaskGenerated(ServerPlayer sp) {
        rollNextMinigameAfterIfNeeded(sp);
        if (pendingMinigameTasks <= 0)
            this.normalTasksSinceMinigame++;
    }

    /** 轮换模式：本次刷新槽位是否应替换为小游戏任务（刷满 2~3 个普通任务且无待办时）。 */
    public boolean shouldReplaceNormalTask(ServerPlayer sp) {
        rollNextMinigameAfterIfNeeded(sp);
        return this.pendingMinigameTasks < 1 && this.normalTasksSinceMinigame >= this.nextMinigameAfter;
    }

    /**
     * 轮换模式：在普通任务的刷新槽位上派发小游戏任务，成功后重置轮换计数。
     * <p>
     * 若抽到的是「较难」的小游戏（2048 / 点灯 / 华容道 / 扫雷），
     * 该待办会被标记为「可被普通任务跳过」（见 {@link #skipPendingMinigameTaskIfSkippable}），
     * 调用方需额外给玩家刷新一个普通任务。
     */
    public boolean dispatchRotationTask(ServerPlayer sp, ServerLevel serverLevel) {
        if (!dispatchMinigameTask(sp, serverLevel)) {
            return false;
        }
        this.pendingMinigameSkippable = QuestMinigames.isHard(this.targetMinigameId);
        this.skippableByTaskType = null;
        this.normalTasksSinceMinigame = 0;
        this.nextMinigameAfter = rollNextMinigameAfter(sp);
        return true;
    }

    /** 当前待办的小游戏任务是否可以被普通任务跳过。 */
    public boolean isPendingMinigameSkippable() {
        return this.pendingMinigameSkippable && this.pendingMinigameTasks > 0;
    }

    /**
     * 标记当前待办的「较难」小游戏任务可被指定类型的普通任务跳过。
     *
     * @param taskType 能够跳过它的那个普通任务的类型
     */
    public void markPendingMinigameSkippable(@Nullable SREPlayerTaskComponent.Task taskType) {
        if (!isPendingMinigameSkippable()) {
            return;
        }
        this.skippableByTaskType = taskType;
    }

    /**
     * 玩家完成了普通任务：若是指定的那一个，则跳过当前待办的「较难」小游戏任务。
     * <p>
     * 仅对待办中、被标记为「可跳过」且与完成的任务类型一致时生效，
     * 其余情况不做任何处理。
     *
     * @param completedTaskType 刚完成的普通任务类型
     */
    public void skipPendingMinigameTaskIfSkippable(@Nullable SREPlayerTaskComponent.Task completedTaskType) {
        if (!isPendingMinigameSkippable()) {
            return;
        }
        if (this.skippableByTaskType == null || this.skippableByTaskType != completedTaskType) {
            return;
        }
        this.pendingMinigameTasks--;
        this.targetMinigameId = null;
        this.pendingMinigameSkippable = false;
        this.skippableByTaskType = null;
        this.sync();
    }

    private void rollNextMinigameAfterIfNeeded(ServerPlayer sp) {
        if (this.nextMinigameAfter <= 0) {
            this.nextMinigameAfter = rollNextMinigameAfter(sp);
        }
    }

    private static int rollNextMinigameAfter(ServerPlayer sp) {
        int min = io.wifi.starrailexpress.game.GameConstants.MINIGAME_ROTATION_MIN_NORMAL_TASKS;
        int max = io.wifi.starrailexpress.game.GameConstants.MINIGAME_ROTATION_MAX_NORMAL_TASKS;
        return min + sp.getRandom().nextInt(Math.max(1, max - min + 1));
    }

    private void refreshSabotageTask(ServerLevel serverLevel, ServerPlayer sp) {
        var areas = AreasWorldComponent.KEY.get(serverLevel);
        var role = SREGameWorldComponent.KEY.get(serverLevel).getRole(sp);
        boolean canUseSabotage = role != null && (role.isKiller() || role.canUseSabotage());
        if (!canUseSabotage || areas.sabotageMinigameIds.isEmpty()) {
            clearSabotageTaskIfPresent();
            return;
        }
        List<String> ids = getAvailableSabotageMinigameIds(serverLevel, areas.sabotageMinigameIds);
        if (ids.isEmpty()) {
            clearSabotageTaskIfPresent();
            return;
        }
        if (hasSabotageTask() && ids.contains(this.sabotageMinigameId)) {
            return;
        }
        this.sabotageMinigameId = ids.get(sp.getRandom().nextInt(ids.size()));
        this.sync();
    }

    private List<String> getAvailableSabotageMinigameIds(ServerLevel serverLevel, Set<String> configuredIds) {
        HashSet<String> ids = new HashSet<>();
        if (GameUtils.taskBlocks == null || GameUtils.taskBlocks.isEmpty()) {
            return new ArrayList<>(ids);
        }
        long now = serverLevel.getGameTime();
        for (Map.Entry<BlockPos, Integer> entry : GameUtils.taskBlocks.entrySet()) {
            int type = entry.getValue();
            if (type != 14 && type != 15) {
                continue;
            }
            if (!(serverLevel.getBlockEntity(entry.getKey()) instanceof MinigameQuestBlockEntity questBe)
                    || !questBe.isSabotageTrigger()
                    || questBe.isSabotageOnCooldown(now)) {
                continue;
            }
            String minigameId = questBe.getMinigameId();
            if (minigameId != null && !minigameId.isEmpty() && configuredIds.contains(minigameId)) {
                ids.add(minigameId);
            }
        }
        return new ArrayList<>(ids);
    }

    private void clearSabotageTaskIfPresent() {
        if (this.sabotageMinigameId != null) {
            this.sabotageMinigameId = null;
            this.sync();
        }
    }

    /**
     * 完成某个小游戏方块时调用：若玩家有待办小游戏任务则兑现一个任务并发放代币。
     * 复用冷却在小游戏真正完成并结算成功后才开始（见 {@link #startBlockCooldownFor(ServerPlayer, BlockPos)}），
     * 此处不再处理。
     * <p>
     * 仅当该任务点的 minigameId 与 {@link #targetMinigameId} 匹配（或 targetMinigameId
     * 为空/任意）时才发放奖励。
     *
     * @param sp              玩家
     * @param pos             任务点位置
     * @param reward          基础奖励
     * @param blockMinigameId 该任务点方块的 minigameId
     * @return 是否发放了奖励
     */
    public boolean onMinigameBlockCompleted(ServerPlayer sp, BlockPos pos, int reward, String blockMinigameId) {
        if (this.pendingMinigameTasks <= 0) {
            return false;
        }
        // 校验小游戏类型匹配：若有指定目标，必须匹配
        if (this.targetMinigameId != null && !this.targetMinigameId.isEmpty()
                && !this.targetMinigameId.equals(blockMinigameId)) {
            return false;
        }
        this.pendingMinigameTasks--;
        this.targetMinigameId = null; // 完成后清除目标，等待下次刷新
        this.pendingMinigameSkippable = false;
        this.skippableByTaskType = null;
        this.lastCompletedMinigameId = blockMinigameId;
        addTokens(reward);
        // 暴民模式：按阵营发放金币，跳过轮换金币以免叠算
        if (sp.level() instanceof ServerLevel serverLevel
                && SREGameWorldComponent.KEY.get(serverLevel).getGameMode()
                        instanceof io.wifi.starrailexpress.game.modes.funny.mob.SREMobRiotGameMode) {
            SRERole completedRole = SREGameWorldComponent.KEY.get(serverLevel).getRole(sp);
            int coins = completedRole != null && completedRole.isInnocent()
                    ? io.wifi.starrailexpress.game.modes.funny.mob.SREMobRiotGameMode.INNOCENT_MINIGAME_GOLD
                    : io.wifi.starrailexpress.game.modes.funny.mob.SREMobRiotGameMode.KILLER_MINIGAME_GOLD;
            SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(sp);
            if (shop != null) {
                shop.addToBalance(coins);
            }
        } else if (sp.level() instanceof ServerLevel serverLevel && isRotationModeActive(serverLevel)) {
            // 轮换模式：完成小游戏任务额外获得金币奖励
            SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(sp);
            if (shop != null) {
                shop.addToBalance(SREConfig.instance().minigameRotationCoinBonus);
            }
        }
        // 网警：完成小游戏任务额外恢复 30% 理智，并额外获得游戏代币
        org.agmas.noellesroles.role_data.vigilante.NetCopRoleData.restoreSanityAfterMinigame(sp);
        org.agmas.noellesroles.role_data.vigilante.NetCopRoleData.grantBonusTokenAfterMinigame(sp);
        if (sp.level() instanceof ServerLevel completedLevel) {
            var completedMode = SREGameWorldComponent.KEY.get(completedLevel).getGameMode();
            if (completedMode != null && completedMode.minigameReplacesMoodTasks()) {
                String quest = (blockMinigameId != null && !blockMinigameId.isEmpty())
                        ? blockMinigameId
                        : "minigame";
                SREPlayerTaskComponent.KEY.get(sp).applyMoodEquivalentCompletion(sp, quest);
            }
        }
        ProgressionDataManager.onMinigameTaskComplete(sp, blockMinigameId);
        this.sync();
        io.wifi.starrailexpress.event.GameplayExtensionEvents.MINIGAME_COMPLETED.invoker()
                .accept(sp, pos, reward, blockMinigameId);
        return true;
    }

    @Override
    public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putInt("Tokens", this.tokens);
        tag.putInt("Pending", this.pendingMinigameTasks);
        if (this.targetMinigameId != null) {
            tag.putString("TargetMinigameId", this.targetMinigameId);
        }
        if (this.sabotageMinigameId != null) {
            tag.putString("SabotageMinigameId", this.sabotageMinigameId);
        }
        long[] keys = new long[this.blockCooldownUntil.size()];
        long[] until = new long[this.blockCooldownUntil.size()];
        int i = 0;
        for (Map.Entry<Long, Long> e : this.blockCooldownUntil.entrySet()) {
            keys[i] = e.getKey();
            until[i] = e.getValue();
            i++;
        }
        tag.putLongArray("CdKeys", keys);
        tag.putLongArray("CdUntil", until);
    }

    @Override
    public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.tokens = tag.getInt("Tokens");
        this.pendingMinigameTasks = tag.getInt("Pending");
        this.targetMinigameId = tag.contains("TargetMinigameId") ? tag.getString("TargetMinigameId") : null;
        if (this.targetMinigameId != null && this.targetMinigameId.isEmpty()) {
            this.targetMinigameId = null;
        }
        this.sabotageMinigameId = tag.contains("SabotageMinigameId") ? tag.getString("SabotageMinigameId") : null;
        if (this.sabotageMinigameId != null && this.sabotageMinigameId.isEmpty()) {
            this.sabotageMinigameId = null;
        }
        this.blockCooldownUntil.clear();
        long[] keys = tag.getLongArray("CdKeys");
        long[] until = tag.getLongArray("CdUntil");
        int n = Math.min(keys.length, until.length);
        for (int i = 0; i < n; i++) {
            this.blockCooldownUntil.put(keys[i], until[i]);
        }
    }

    @Override
    public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        // 当局制，无需持久化
    }

    @Override
    public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        // 当局制，无需持久化
    }
}
