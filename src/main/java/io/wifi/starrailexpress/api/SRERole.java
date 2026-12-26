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

package io.wifi.starrailexpress.api;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.AreasSettingUtils.MapSpecialFeatures;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.cca.SREPlayerTaskComponent;
import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen;
import io.wifi.starrailexpress.client.gui.screen.ingame.RoleInventoryScreenExtension;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.content.gui.PlayerBodyEntityContainer;
import io.wifi.starrailexpress.game.data.MapStatusBarType;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.util.ShopEntry;
import io.wifi.starrailexpress.util.TrueFalseResult;
import io.wifi.utils.RandomSelector;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.agmas.harpymodloader.SREDisableManager;
import org.agmas.harpymodloader.events.ModdedRoleAssigned;
import org.agmas.harpymodloader.modded_murder.PlayerRoleWeightManager;
import org.agmas.harpymodloader.modifiers.SREModifier;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.config.SpawnInfoConfig.SpawnInfo;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.ComponentKey;
//只要Color别的都不要
import java.awt.Color;
import java.util.*;
import java.util.function.*;

// 禁止AI直接修改，如需修改请询问用户许可。
// 请先阅读根目录的 AGENT.md 获取项目架构。
public abstract class SRERole extends SREAbstractInfoClass {
    /**
     * 「无法在命令方块事件中出现的职业」自动补上的标签，用于职业介绍页的标签与筛选。
     * 显示名走翻译键 {@code screen.roleintroduce.flag.command_block_exclusive}。
     */
    public static final String COMMAND_BLOCK_EVENT_EXCLUSIVE_FLAG = "command_block_exclusive";

    protected ResourceLocation identifier;
    protected boolean canSetSpawnInfoInConfig = true;
    /** 是否参与低概率补偿（见 {@link LowChanceCompensation}），默认全部职业开启。 */
    protected boolean lowChanceCompensation = true;
    /**
     * 低概率补偿的内部状态：最近一次拿到补偿的局序号（{@link Integer#MIN_VALUE} = 从未发放）。
     * 一个职业只有这一个 int，不额外占用堆对象；服务器重启 / 停服时由
     * {@link LowChanceCompensation#resetAll()} 重置。
     */
    private int lowChanceGrantedRound = Integer.MIN_VALUE;
    protected boolean canSeeCoin = true;
    protected boolean canSeeBodyItems = false;
    protected boolean canGetBodyItems = false;
    protected boolean canBeRandomed = true;
    protected boolean canSeeBodyDeathReason = false;
    protected boolean canSeeBodyRoleInfo = false;
    protected boolean canUseInstinct = false;
    protected boolean instinctNightVision = false;
    protected boolean canIgnoreBlackout = false;
    protected boolean canBePoisoned = true;
    protected boolean canUseSkillWhileSpectator = false;
    protected boolean mafiaTeam = false;
    // --- 通用能力标识 ---
    protected boolean environmentalImmunity = false; // 免疫环境致死（窒息、冰冻、干渴等）
    protected boolean canKillWithBowAndCrossbow = false; // 能用弓/弩和箭杀人
    protected boolean cannotKnifeLeftClick = false; // 无法用刀左键击退人
    protected boolean canKillWithTrident = false; // 能用三叉戟（忠诚/激流）杀人
    protected boolean canUseSpVanillaWeapon = false; // 能用特殊原版武器（Dream 铁斧/钻石剑/重锤）削减他人虚拟血量
    protected boolean canBeXiaonao = false;
    protected boolean canXiaonao = false;
    /** 是否为「无法在命令方块事件中出现的职业」。 */
    protected boolean cannotAppearInCommandBlockEvent = false;
    protected Function<RoleDataContext, RoleData> roleDataFunc = null;

    public final HashSet<SREModifier> boundModifiers = new HashSet<>();
    // ---------- 初始金币数 ----------
    protected int initialCoinCount = -1; // -1 = 不修改
    // ---------- 与结束游戏相关 ----------
    protected boolean canIncreaseSurvivingInnocents = false;
    protected boolean canIncreaseSurvivingKillers = false;
    /** 不计入其它职业胜利结算：该职业存活时不参与其它职业的「只剩自己」类胜利判定。 */
    protected boolean notCountedInOtherRoleVictory = false;
    /**
     * 选角界面上的「展示替身」职业：非 null 时，该职业在职业轮选 / 志愿海选 / 志愿模式 / 各类轮抽与暗牌自选
     * 等选角界面上完全按这个职业展示（名字、颜色、阵营、简介、悬停提示都取替身职业的）。
     * 只影响展示，职业池、阵营名额、互斥绑定与胜负判定一律仍用本职业。
     */
    protected SRERole displayAliasRole = null;

    /**
     * 获取职业数据。用于替代CCA。
     * 
     * @return
     */
    public Function<RoleDataContext, RoleData> getRoleDataFunc() {
        return this.roleDataFunc;
    }

    @Override
    public SRERole setAddedVersion(String versionName) {
        super.setAddedVersion(versionName);
        return this;
    }

    /**
     * 职业数据。用于替代CCA。
     * 
     * @return
     */
    public SRERole setRoleData(Function<RoleDataContext, RoleData> newFunc) {
        this.roleDataFunc = newFunc;
        return this;
    }

    /**
     * 击杀获得额外金币。
     */
    protected int killCoin = 0;

    // ---------- 杀人获得金币 ----------
    // 在SRERole初始化时初始化
    protected boolean canEarnKillerCoinAwardsFromKills;

    // --- 任务奖励追踪（per-player） ---
    private static final Map<UUID, Map<ResourceLocation, Integer>> taskRewardCounts = new HashMap<>();
    private static final Map<UUID, Set<ResourceLocation>> taskRewardTriggered = new HashMap<>();

    public static void resetStatic() {
        taskRewardCounts.clear();
        taskRewardTriggered.clear();
        for (SRERole r : TMMRoles.ROLES.values()) {
            r.resetVariables();
        }
    }

    /**
     * 重置常量
     */
    public void resetVariables() {
    }

    /** 获取玩家对指定角色的已完成任务数 */
    private static int getTaskCount(UUID playerUuid, ResourceLocation roleId) {
        return taskRewardCounts.getOrDefault(playerUuid, Map.of()).getOrDefault(roleId, 0);
    }

    /** 检查是否已触发过奖励 */
    private static boolean hasTaskRewardTriggered(UUID playerUuid, ResourceLocation roleId, int triggerIdx) {
        var set = taskRewardTriggered.getOrDefault(playerUuid, Set.of());
        return set.contains(
                ResourceLocation.fromNamespaceAndPath(roleId.getNamespace(), roleId.getPath() + "_" + triggerIdx));
    }

    /** 标记奖励已触发 */
    private static void markTaskRewardTriggered(UUID playerUuid, ResourceLocation roleId, int triggerIdx) {
        taskRewardTriggered.computeIfAbsent(playerUuid, k -> new HashSet<>())
                .add(ResourceLocation.fromNamespaceAndPath(roleId.getNamespace(), roleId.getPath() + "_" + triggerIdx));
    }

    /** 清除玩家的任务奖励追踪数据 */
    public static void clearTaskRewardTracking(UUID playerUuid) {
        taskRewardCounts.remove(playerUuid);
        taskRewardTriggered.remove(playerUuid);
    }

    @NotNull
    protected InstinctType toggledOffInstinctType = InstinctType.DEFAULT;
    @NotNull
    protected InstinctType toggledOnInstinctType = InstinctType.DEFAULT;
    @NotNull
    protected InstinctType toggledOffBeSeenInstinctType = InstinctType.DEFAULT;
    @NotNull
    protected InstinctType toggledOnBeSeenInstinctType = InstinctType.DEFAULT;
    /**
     * -1
     * 表示不设置。将不会调整普通刷新最大数量。与canSetSpawnInfoInConfig设置为false不同的是，此不会覆盖SpawnInfo。而canSetSpawnInfoInConfig将会覆盖SpawnInfo来达到配置项起作用。
     */
    public int defaultMaxCount = 1;
    public SpawnInfo spawnInfo = new SpawnInfo();
    /**
     * 1 / 10000
     */
    public int defaultEnableChance = -1;
    public int defaultEnableNeedPlayerCount = -1;
    public int defaultEnableMaxPlayerCount = -1;
    protected MapSpecialFeatures specialMapRole = MapSpecialFeatures.ALL;
    protected BiPredicate<String, AreasSettings> canSpawnInMapPredicate = null;

    /**
     * 本职业的专属随机事件（每局开局掷一次的启用骰、本局状态与「强制下一局」）。
     * <p>
     * 机制与状态语义全部在 {@link RoleRoundEvent} 内，这里只持有它；声明入口是
     * {@link #setEventEnableChance(BiConsumer, int)}，查询入口是
     * {@link #isEventEnabled()}。
     */
    protected final RoleRoundEvent roundEvent = new RoleRoundEvent(this);

    protected boolean specialVigilante = false;
    protected boolean refreshableSpecialVigilante = false;
    protected int refreshableSpecialVigilanteChance = -1;
    protected int occupiedRoleCount = 1;
    /**
     * 小游戏任务独立计算：true 时该职业的小游戏任务不并入轮换派发，始终独立计时刷新（见 SREPlayerMinigameTaskComponent）。
     */
    protected boolean independentMinigameTiming = false;
    public BiConsumer<ServerPlayer, SREGameWorldComponent> serverTickEvent = null;
    public BiConsumer<Player, SREGameWorldComponent> clientTickEvent = null;

    public ArrayList<SRERole> occupationRoles = new ArrayList<>();
    public HashSet<SRERole> occupationedRoles = new HashSet<>();
    public HashSet<SRERole> opposingRoles = new HashSet<>();

    /**
     * 删除关联职业
     * 
     * @param role
     * @return
     */
    public SRERole clearOccupationRole() {
        for (var i : occupationRoles) {
            removeOccupationRole(i);
        }
        return this;
    }

    /**
     * 删除关联职业
     * 
     * @param role
     * @return
     */
    public SRERole removeOccupationRole(SRERole... role) {
        for (var i : role) {
            this.occupationRoles.remove(i);
            i.occupationedRoles.remove(this);
        }
        return this;
    }

    public boolean isOccupationRole(SRERole... role) {
        for (var i : role) {
            if (!this.occupationRoles.contains(i))
                return false;
        }
        return true;
    }

    /**
     * 添加关联职业
     * 
     * @param role
     * @return
     */
    public SRERole addOccupationRoleOnce(SRERole... role) {
        for (var i : role) {
            this.occupationRoles.add(i);
            i.occupationedRoles.add(this);
        }
        // 去重。
        occupationRoles = new ArrayList<>(new LinkedHashSet<>(occupationRoles));
        return this;
    }

    /**
     * 添加关联职业
     * 
     * @param role
     * @return
     */
    public SRERole addOccupationRole(SRERole... role) {
        for (var i : role) {
            this.occupationRoles.add(i);
            i.occupationedRoles.add(this);
        }
        return this;
    }

    /**
     * 添加与此相关的职业。互相添加。用于职业介绍。
     * 
     * @return
     */
    public SRERole addBothRelatedRole(SRERole... role) {
        for (var i : role) {
            if (i != null) {
                this.relatedRoles.add(i);
                i.addRelatedRole(this);
            }
        }
        return this;
    }

    /**
     * 添加与此相关的职业。用于职业介绍。
     * 
     * @return
     */
    public SRERole addRelatedRole(SRERole... role) {
        for (var i : role) {
            if (i != null)
                this.relatedRoles.add(i);
        }
        return this;
    }

    /**
     * 删除与此相关的职业。用于职业介绍。
     * 
     * @return
     */
    public SRERole removeRelatedRole(SRERole... role) {
        for (var i : role) {
            if (i != null)
                this.relatedRoles.remove(i);
        }
        return this;
    }

    /**
     * 添加与此相关的修饰符，并且给修饰符添加此。用于职业介绍。
     * 
     * @return
     */
    public SRERole addBothRelatedModifier(SREModifier... modifier) {
        for (var i : modifier) {
            if (i != null) {
                this.relatedModifiers.add(i);
                i.addRelatedRole(this);
            }
        }
        return this;
    }

    /**
     * 添加与此相关的修饰符。用于职业介绍。
     * 
     * @return
     */
    public SRERole addRelatedModifier(SREModifier... modifier) {
        for (var i : modifier) {
            if (i != null)
                this.relatedModifiers.add(i);
        }
        return this;
    }

    /**
     * 删除与此相关的修饰符。用于职业介绍。
     * 
     * @return
     */
    public SRERole removeRelatedModifier(SREModifier... role) {
        for (var i : role) {
            if (i != null)
                this.relatedModifiers.remove(i);
        }
        return this;
    }

    /**
     * 添加显示FLAG
     */
    public SRERole addFlag(String... flag) {
        for (var i : flag) {
            this.flags.add(i);
        }
        return this;
    }

    /**
     * 是否为指定flag
     * 
     * @param flags
     * @return
     */
    public boolean isFlag(String... flags) {
        for (var f : flags) {
            if (!this.flags.contains(f))
                return false;
        }
        return true;

    }

    /**
     * 是否为指定flag
     * 
     * @param flags
     * @return
     */
    public boolean isFlag(Set<String> flags) {
        return this.flags.containsAll(flags);
    }

    /**
     * 是否为指定flag，带inner.的标签。
     * 
     * @param flags
     * @return
     */
    public boolean isFlagWithInner(Set<String> flags) {
        var test = new HashSet<>(flags);
        if (test.contains("inner.enable")) {
            test.remove("inner.enable");
            if (SREDisableManager.isRoleDisabled(this))
                return false;
        }
        if (test.contains("inner.disable")) {
            test.remove("inner.disable");
            if (!SREDisableManager.isRoleDisabled(this))
                return false;
        }
        Optional<String> versionTag = test.stream().filter((t) -> t.startsWith("inner.version.")).findFirst();
        if (versionTag.isPresent()) {
            String judgeVersion = versionTag.get();
            String version = judgeVersion.substring("inner.version.".length());
            if (this.addedVersion.equals(version)) {
                test.remove(judgeVersion);
            } else {
                return false;
            }
        }
        return this.flags.containsAll(test);
    }

    /**
     * 删除显示FLAG
     */
    public SRERole removeFlag(String... flag) {
        for (var i : flag) {
            this.flags.remove(i);
        }
        return this;
    }

    public SRERole setClientGameTickEvent(BiConsumer<Player, SREGameWorldComponent> event) {
        this.clientTickEvent = event;
        return this;
    };

    public int getMoodColor() {
        if (moodColor != null)
            return moodColor.getRGB();
        if (moodType == MoodType.FAKE) {
            return Color.red.getRGB();
        }
        if (moodType == MoodType.REAL) {
            return Color.green.getRGB();
        } else
            return Color.PINK.getRGB();
    }

    /**
     * canSetSpawnInfoInConfig为true将会覆盖SpawnInfo来达到配置项起作用。
     */
    public SRERole setCanSetSpawnInfoInConfig(boolean flag) {
        this.canSetSpawnInfoInConfig = flag;
        return this;
    }

    public boolean canSetSpawnInfoInConfig() {
        return this.canSetSpawnInfoInConfig;
    }

    /**
     * 是否启用「低概率补偿」。
     *
     * <p>
     * 开启时：本职业在{@code spawnInfo.enableChance} 摇中（本局真的启用）后，参与本阵营池内加权抽签的
     * 权重会按概率高低被放大 —— 概率越小权重越高，且发放后按概率大小冷却若干局，避免连续多局拿到补偿。
     * 详见 {@link LowChanceCompensation}。默认所有职业开启。
     */
    public boolean isLowChanceCompensationEnabled() {
        return this.lowChanceCompensation;
    }

    /** 关闭（或重新开启）本职业的低概率补偿。 */
    public SRERole setLowChanceCompensation(boolean enabled) {
        this.lowChanceCompensation = enabled;
        return this;
    }

    /**
     * 低概率补偿的内部状态：该职业最近一次拿到补偿的局序号（{@link Integer#MIN_VALUE} 表示从未发放）。
     *
     * <p>
     * 只由 {@link LowChanceCompensation} 读写；直接放在职业对象上而不是放进集合，是为了让这份记录
     * 不占用任何额外的集合 / 包装对象内存。
     */
    int lowChanceGrantedRound() {
        return this.lowChanceGrantedRound;
    }

    /** 写入最近一次拿到低概率补偿的局序号，仅供 {@link LowChanceCompensation} 使用。 */
    void setLowChanceGrantedRound(int round) {
        this.lowChanceGrantedRound = round;
    }

    /**
     * 是否可以在指定地图被随机
     * 
     * @param world
     * @return
     */
    public boolean canBeRandomed(@Nullable Level world) {
        if (world == null) {
            return this.canBeRandomed();
        }
        AreasWorldComponent cca = AreasWorldComponent.KEY.get(world);
        if (!canSpawnInMap(cca.mapName, cca.areasSettings)) {
            return false;
        }
        return this.canBeRandomed();
    }

    public boolean canBeRandomed() {
        if (SREDisableManager.isRoleDisabled(this))
            return false;
        return this.canBeRandomed;
    }

    public boolean canBeRandomedDefination() {
        return this.canBeRandomed;
    }

    /**
     * 是否可以出现在其他角色（例如赌徒）的随机池
     * 
     * @return
     */
    public SRERole setCanBeRandomedByOtherRoles(boolean flag) {
        this.canBeRandomed = flag;
        return this;
    }

    /**
     * <b>杀手团队（判定层）</b>，权威实现见 {@link RoleTeam#isKillerTeam(SRERole)}：
     * 杀手阵营 + 杀手方中立 + 隐藏身份为杀手团队（含杀手阵营）的职业。
     * <p>
     * 用于频道、死亡报幕、透视 / 本能、同伙可见性等「被当作杀手对待」的判定。
     * <b>胜利结算 / 存活统计 / 小脑判定请用 {@link #isActualKillerTeam()}</b>。
     */
    public boolean isKillerTeam() {
        return RoleTeam.isKillerTeam(this);
    }

    /**
     * <b>杀手团队（真实层）</b>：杀手阵营 + 杀手方中立，<b>忽略</b>隐藏身份
     * （{@link #setHiddenTeam(RoleTeam.Team)}）。
     * <p>
     * 小脑（误杀）判定这类「必须按真实阵营结算」的地方要用这个：
     * 隐藏成杀手阵营的平民（魔术师）在真实阵营上仍然是平民。
     */
    public boolean isActualKillerTeam() {
        return RoleTeam.isKillerTeamReal(this);
    }

    /** {@link #isKillerTeam()} 的兼容别名。 */
    public boolean isJudgedAsKillerTeam() {
        return isKillerTeam();
    }

    /** <b>真正的杀手</b>：{@link RoleTeam#KILLER} 阵营，不含隐藏身份为杀手阵营的职业。 */
    public boolean isKiller() {
        return RoleTeam.isKiller(this);
    }

    /**
     * <b>好人团队（判定层）</b>，权威实现见 {@link RoleTeam#isInnocentTeam(SRERole)}：
     * 乘客阵营 + 警长阵营 + 好人方中立 + 隐藏身份为好人团队（含乘客 / 警长 / 好人方中立）的职业。
     */
    public boolean isInnocentTeam() {
        return RoleTeam.isInnocentTeam(this);
    }

    /** <b>好人团队（真实层）</b>：乘客阵营 + 警长阵营 + 好人方中立，<b>忽略</b>隐藏身份。 */
    public boolean isActualInnocentTeam() {
        return RoleTeam.isInnocentTeamReal(this);
    }

    /** <b>中立团队（判定层）</b>：隐藏身份为中立团队时命中，否则回退真实中立判定。 */
    public boolean isNeutralTeam() {
        return RoleTeam.isNeutralTeam(this);
    }

    /** <b>中立团队（真实层）</b>：忽略隐藏身份。 */
    public boolean isActualNeutralTeam() {
        return RoleTeam.NEUTRAL.matches(this);
    }

    public boolean isMafiaTeam() {
        return mafiaTeam;
    }

    public SRERole setMafiaTeam(boolean flag) {
        this.mafiaTeam = flag;
        return this;
    }

    public boolean canIgnoreBlackout(Player player) {
        return canIgnoreBlackout;
    }

    public SRERole setCanIgnoreBlackout(Boolean bl) {
        this.canIgnoreBlackout = bl;
        return this;
    }

    /**
     * 该职业是否可以被中毒（默认 true）。
     * 设为 false 后，该职业无法被施加中毒效果，已中毒状态也会被 serverTick 清除。
     */
    public boolean canBePoisoned() {
        return canBePoisoned;
    }

    public SRERole setCanBePoisoned(boolean flag) {
        this.canBePoisoned = flag;
        return this;
    }

    // ───────────────────────── 任务刷新控制 / Task Refresh Control
    // ─────────────────────────

    /** 该职业不可刷出的任务类型（黑名单）。 */
    protected final Set<SREPlayerTaskComponent.Task> unrefreshableTasks = new HashSet<>();
    /** 该职业仅可刷出的任务类型（白名单，为空表示不限制）。 */
    protected final Set<SREPlayerTaskComponent.Task> onlyRefreshableTasks = new HashSet<>();
    protected Predicate<Set<MapSpecialFeatures>> specialMapRolesPredicate = null;

    /** 指定该职业不可刷出的任务类型（链式，可多次调用叠加）。 */
    public SRERole addUnrefreshableTasks(SREPlayerTaskComponent.Task... tasks) {
        this.unrefreshableTasks.addAll(Arrays.asList(tasks));
        return this;
    }

    /** 移除黑名单中的任务类型。 */
    public SRERole removeUnrefreshableTasks(SREPlayerTaskComponent.Task... tasks) {
        Arrays.asList(tasks).forEach(this.unrefreshableTasks::remove);
        return this;
    }

    /** 指定该职业仅可刷出的任务类型（白名单，链式，可多次调用叠加；白名单为空时不限制）。 */
    public SRERole addOnlyRefreshableTasks(SREPlayerTaskComponent.Task... tasks) {
        this.onlyRefreshableTasks.addAll(Arrays.asList(tasks));
        return this;
    }

    /** 移除白名单中的任务类型。 */
    public SRERole removeOnlyRefreshableTasks(SREPlayerTaskComponent.Task... tasks) {
        Arrays.asList(tasks).forEach(this.onlyRefreshableTasks::remove);
        return this;
    }

    /** 获取黑名单（只读）。 */
    public Set<SREPlayerTaskComponent.Task> getUnrefreshableTasks() {
        return Collections.unmodifiableSet(this.unrefreshableTasks);
    }

    /** 获取白名单（只读）。 */
    public Set<SREPlayerTaskComponent.Task> getOnlyRefreshableTasks() {
        return Collections.unmodifiableSet(this.onlyRefreshableTasks);
    }

    /**
     * 判断该职业玩家能否刷出指定任务。任务生成时对随机池中的每个候选任务调用。
     * 默认实现：白名单非空时只允许白名单内的任务，其余按黑名单排除；可重写实现动态逻辑。
     */
    public boolean canRefreshTask(Player player, SREPlayerTaskComponent.Task taskType) {
        if (!this.onlyRefreshableTasks.isEmpty() && !this.onlyRefreshableTasks.contains(taskType)) {
            return false;
        }
        return !this.unrefreshableTasks.contains(taskType);
    }

    public SRERole setCanSeeBodyItems(boolean flag) {
        canSeeBodyItems = flag;
        return this;
    }

    public SRERole setCanGetBodyItems(boolean flag) {
        canGetBodyItems = flag;
        canSeeBodyItems = flag;
        return this;
    }

    public boolean canGetBodyItems(Player player) {
        return canGetBodyItems;
    }

    public boolean canSeeBodyItems(Player player, PlayerBodyEntity body) {
        return canSeeBodyItems;
    }

    public boolean canSeeBodyRoleInfo(Player player) {
        return canSeeBodyRoleInfo;
    }

    public SRERole setCanSeeBodyRoleInfo(boolean bl) {
        this.canSeeBodyRoleInfo = bl;
        return this;
    }

    public boolean canSeeBodyDeathReason(Player player) {
        return canSeeBodyDeathReason;
    }

    public SRERole setCanSeeBodyDeathReason(boolean bl) {
        this.canSeeBodyDeathReason = bl;
        return this;
    }

    public SRERole setServerGameTickEvent(BiConsumer<ServerPlayer, SREGameWorldComponent> event) {
        this.serverTickEvent = event;
        return this;
    };

    public void autoGameTickEvent(Player player, SREGameWorldComponent gameWorldComponent) {
        if (player instanceof ServerPlayer sl) {
            this.serverGameTickEvent(sl, gameWorldComponent);
        } else {
            this.clientGameTickEvent(player, gameWorldComponent);
        }
    }

    public void clientGameTickEvent(Player player, SREGameWorldComponent gameWorldComponent) {
        if (clientTickEvent != null)
            clientTickEvent.accept(player, gameWorldComponent);
        clientTick(player);
    }

    public void serverGameTickEvent(ServerPlayer player, SREGameWorldComponent gameWorldComponent) {
        if (serverTickEvent != null)
            serverTickEvent.accept(player, gameWorldComponent);
        serverTick(player);
    }

    public int getOccupiedRoleCount() {
        return this.occupiedRoleCount;
    }

    public MapSpecialFeatures getSpecialMapRole() {
        return this.specialMapRole;
    }

    public SRERole setSpecialMapRole(MapSpecialFeatures specialMapRole) {
        this.specialMapRole = specialMapRole == null ? MapSpecialFeatures.ALL : specialMapRole;
        return this;
    }

    /**
     * 是否在指定 SpecialMapRoleMap 启用
     * 
     * @param predicate
     * @return
     */
    public SRERole setSpecialMapRolesCondition(Predicate<Set<MapSpecialFeatures>> predicate) {
        this.specialMapRolesPredicate = predicate;
        return this;
    }

    /**
     * <b>通用判定：本职业是否带有「地图特色」生成限制</b>（只在特定地图/地图特性才会生成的职业）。
     * <p>
     * 三类限制任一命中即算特色职业：
     * <ul>
     * <li>{@link #specialMapRole}：单一地图特性（如邱雨村 / 水下 / 实验室）</li>
     * <li>{@link #specialMapRolesPredicate}：多个地图特性的组合条件</li>
     * <li>{@link #setCanSpawnInMap} 写入的自定义生成条件</li>
     * </ul>
     * 供「只取通用职业」的场景使用（例如魔术师伪装候选池），判定口径与
     * {@link #canSpawnInMap(String, AreasSettings)} 保持一致。
     */
    public boolean hasMapSpawnRestriction() {
        return (specialMapRole != null && !MapSpecialFeatures.ALL.equals(specialMapRole))
                || specialMapRolesPredicate != null
                || canSpawnInMapPredicate != null;
    }

    /**
     * <b>通用判定：本职业是否带有绑定生成关系</b>。
     * <p>
     * 双向判定：{@link #occupationRoles}（本职业会带上这些职业一起生成，如毒师→医生）与
     * {@link #occupationedRoles}（这些职业会带上本职业一起生成）任一非空即为绑定职业。
     * 绑定关系是成对出现的生成约束，脱离另一半单独存在会破坏配对语义。
     */
    public boolean hasOccupationRoleRelation() {
        return !occupationRoles.isEmpty() || !occupationedRoles.isEmpty();
    }

    /**
     * 小游戏任务独立计算：设置该职业的小游戏任务是否不并入轮换派发，
     * 始终按独立计时刷新（不受轮换模式普通任务数量限制，见 SREPlayerMinigameTaskComponent）。
     */
    public SRERole setIndependentMinigameTiming(boolean independentMinigameTiming) {
        this.independentMinigameTiming = independentMinigameTiming;
        return this;
    }

    /** 该职业的小游戏任务是否为独立计算（独立计时派发，不参与轮换）。默认 false。 */
    public boolean hasIndependentMinigameTiming() {
        return this.independentMinigameTiming;
    }

    public boolean isSpecialVigilante() {
        return this.specialVigilante && this.isVigilanteTeam();
    }

    public SRERole setSpecialVigilante(boolean specialVigilante) {
        this.specialVigilante = specialVigilante;
        return this;
    }

    public SRERole setSpecialPolice(boolean specialVigilante) {
        return setSpecialVigilante(specialVigilante);
    }

    /**
     * 是否可以刷新第二个
     * 
     * @return
     */
    public boolean canRefreshableSpecialVigilante() {
        return this.isSpecialVigilante() && this.refreshableSpecialVigilante;
    }

    /**
     * 刷新第二个的概率
     * 
     * @return
     */
    public int getRefreshableSpecialVigilanteChance() {
        return this.refreshableSpecialVigilanteChance;
    }

    /**
     * 设置是否可以刷新第二个和概率
     * 
     * @return
     */
    public SRERole setRefreshableSpecialVigilante(int chance, boolean refreshable) {
        this.refreshableSpecialVigilanteChance = chance;
        this.refreshableSpecialVigilante = refreshable;
        return this;
    }

    /**
     * 删除互斥职业
     * 
     * @param role
     * @return
     */
    public SRERole removeOpposingRole(SRERole... role) {
        for (var r : role) {
            this.opposingRoles.remove(r);
        }
        return this;
    }

    /**
     * 设置本职业为「无法在命令方块事件中出现的职业」。
     *
     * <p>命令方块事件局不会刷新这类职业（判定见 {@code CommandBlockRules#isEventBanned}）；
     * 同时自动补上标签 {@link #COMMAND_BLOCK_EVENT_EXCLUSIVE_FLAG}，并在职业介绍
     * 「关联内容 → 对立职业」里自动列出命令方块事件本体。</p>
     *
     * @param flag 是否为无法在命令方块事件中出现的职业
     * @return this
     */
    public SRERole setCannotAppearInCommandBlockEvent(boolean flag) {
        this.cannotAppearInCommandBlockEvent = flag;
        if (flag) {
            this.addFlag(COMMAND_BLOCK_EVENT_EXCLUSIVE_FLAG);
        } else {
            this.removeFlag(COMMAND_BLOCK_EVENT_EXCLUSIVE_FLAG);
        }
        return this;
    }

    /** 是否为「无法在命令方块事件中出现的职业」。 */
    public boolean isCannotAppearInCommandBlockEvent() {
        return this.cannotAppearInCommandBlockEvent;
    }

    /**
     * 获取互斥职业，用于职业介绍「关联内容 → 对立职业」。
     *
     * <p>被标记为「无法在命令方块事件中出现的职业」时，自动把命令方块事件本体列入其中；
     * 只影响介绍展示，不写回 {@link #opposingRoles}，避免影响开局互斥刷新的判定。</p>
     */
    public Set<SRERole> getOpposingRoles() {
        Set<SRERole> result = new HashSet<>(this.opposingRoles);
        if (this.cannotAppearInCommandBlockEvent && ModRoles.COMMAND_BLOCK != null) {
            result.add(ModRoles.COMMAND_BLOCK);
        }
        return result;
    }

    /**
     * 添加双向互斥职业。互斥职业可能导致平民阵营角色数量增加。
     * 
     * @param role
     * @return
     */
    public SRERole addTwoWayOpposingRole(SRERole... role) {
        for (var r : role) {
            this.addOpposingRole(role);
            r.addOpposingRole(this);
        }
        return this;
    }

    /**
     * 添加单向互斥职业。互斥职业可能导致平民阵营角色数量增加。
     * 
     * @param role
     * @return
     */
    public SRERole addOpposingRole(SRERole... role) {
        for (var r : role) {
            this.opposingRoles.add(r);
        }
        return this;
    }

    /**
     * 设置单向互斥职业
     * 
     * @param roles
     * @return
     */
    public SRERole setOpposingRoles(List<SRERole> roles) {
        this.opposingRoles.clear();
        this.opposingRoles.addAll(roles);
        return this;
    }

    public SRERole setOccupiedRoleCount(int occupiedRoleCount) {
        this.occupiedRoleCount = occupiedRoleCount;
        return this;
    }

    public SRERole setInstinctNightVision(boolean flag) {
        this.instinctNightVision = flag;
        return this;
    }

    public SRERole setCanUseInstinct(boolean flag) {
        this.canUseInstinct = flag;
        return this;
    }

    public SRERole setCanUseInstinctAndNightVision(boolean canUseInstinct) {
        this.canUseInstinct = canUseInstinct;
        this.instinctNightVision = canUseInstinct;
        return this;
    }

    public boolean haveInstinctNightVision() {
        return this.instinctNightVision;
    }

    public boolean haveInstinctNightVision(Player player) {
        return haveInstinctNightVision();
    }

    public boolean canUseInstinct() {
        return this.canUseInstinct;
    }

    public boolean canUseInstinct(Player player) {
        return canUseInstinct();
    }

    public SRERole setColor(int color) {
        this.color = color;
        return this;
    }

    public SRERole setIdentifier(ResourceLocation identifier) {
        this.identifier = identifier;
        return this;
    }

    public SRERole setInnocent(boolean innocent) {
        isInnocent = innocent;
        return this;
    }

    public SRERole setCanUseKiller(boolean canUseKiller) {
        this.canUseKiller = canUseKiller;
        return this;
    }

    public SRERole setMoodType(MoodType moodType) {
        this.moodType = moodType;
        return this;
    }

    /**
     * 设置该职业的心情值上限（默认 1.0）。
     * <p>
     * 供开发者在职业定义中使用，例如：{@code new MyRole(...).setMaxMood(1.5f)}，使该职业拥有更高的
     * 心情值上限。该值只影响夹取上限，不影响心情消耗/恢复等既有逻辑。
     */
    public SRERole setMaxMood(float maxMood) {
        // 保险：职业定义的心情上限不小于 0
        this.maxMood = Math.max(0f, maxMood);
        return this;
    }

    /** 获取该职业定义的心情值上限（默认 1.0）。 */
    public float getMaxMood() {
        return this.maxMood;
    }

    /**
     * 通用方法：设置指定玩家的心情值上限（覆盖其职业默认上限）。
     * <p>
     * 传入负数可清除覆盖，恢复职业默认上限。实际存储于
     * {@link SREPlayerMoodComponent#setMoodMax(float)}。
     */
    public static void setPlayerMoodMax(Player player, float maxMood) {
        if (player == null) {
            return;
        }
        SREPlayerMoodComponent.KEY.get(player).setMoodMax(maxMood);
    }

    /** 通用方法：获取指定玩家当前的心情值上限。 */
    public static float getPlayerMoodMax(Player player) {
        if (player == null) {
            return 1.0f;
        }
        return SREPlayerMoodComponent.KEY.get(player).getMoodMax();
    }

    public ToIntFunction<Player> getMaxSprintTimeSupplier() {
        return this.customSprintTimeGetter;
    }

    public SRERole setMaxSprintTime(ToIntFunction<Player> func) {
        this.customSprintTimeGetter = func;
        return this;
    }

    public SRERole setMaxSprintTime(int maxSprintTime) {
        this.maxSprintTime = maxSprintTime;
        return this;
    }

    public SRERole setCanSeeTime(boolean canSeeTime) {
        this.canSeeTime = canSeeTime;
        return this;
    }

    protected int color;
    protected boolean isInnocent;
    protected boolean canUseKiller;
    protected MoodType moodType;
    /** 该职业的心情值上限（默认 1.0）。仅对心情类型为 REAL 的职业有意义。 */
    protected float maxMood = 1.0f;

    public boolean isAutoReset() {
        return autoReset;
    }

    public SRERole setAutoReset(boolean autoReset) {
        this.autoReset = autoReset;
        return this;
    }

    protected boolean isNeutrals = false;
    protected boolean autoReset = true;
    protected boolean ableToPickUpRevolver;
    protected boolean isNeutralForKiller = false;
    protected boolean isNeutralForInnocent = false;
    /**
     * 隐藏身份团队（判定层）：该职业在「阵营判定」中按此团队对待（频道、报幕、透视 / 本能、同伙可见性等），
     * 但真实阵营（{@link #isInnocent()}、胜利结算、存活人数统计）保持不变。
     * <p>
     * 具体生效方式见 {@link RoleTeam}：{@link #isKillerTeam()} / {@link #isInnocentTeam()} 等团队判定会优先
     * 读取这里（隐藏成杀手团队就只算杀手团队，不再算自己真实团队）。
     * <p>
     * 典型用途：魔术师真实属于平民阵营，但为了让他在杀手队伍中隐藏身份，所有判定都按杀手团队处理。
     * 用法：{@code setHiddenTeam(RoleTeam.Team.KILLER)}。
     */
    protected @Nullable RoleTeam.Team hiddenTeam = null;
    /** 是否为「事件中立」职业：其登场由局内随机事件决定的中立（如假史蒂夫、紫怪）。 */
    protected boolean isEventNeutral = false;
    /** 是否为「特殊中立」职业：不属于偏好 / 杀手方 / 事件 / 独立胜利，单独归类展示的中立。 */
    protected boolean isSpecialNeutral = false;
    protected boolean canSeeTeammateKillerRole = true;
    protected boolean canUseSabotage = false;
    protected boolean canJumpManhole = false;
    protected boolean canAcrossFog = false;
    /**
     * 是否启用「墙壁攀爬」能力（童子军那套攀爬逻辑，实现在 noellesroles 的 {@code ScoutRole}）。
     *
     * <p>
     * 默认判定只看这个开关；子类可以覆写 {@link #canClimbWalls(Player)}，
     * 按玩家状态 / 当前地图做动态判断（例如冒险家只在 PEAK 爬山图上能攀爬）。
     *
     * <p>
     * 攀爬的运行状态挂在 Player 自己身上（和体力条一样），**不需要**额外绑定 RoleData；
     * 只有「动作姿态」技能才需要（noellesroles 的 {@code ClimbPoseRoleData}）。
     */
    protected boolean canClimbWalls = false;

    /**
     * 是否可取用 / 取下他人手铐（巡警队之外的补充渠道）。默认关闭；
     * 子类（如黑警、程序员）可覆写 {@link #canUncuffOthers(Player)} 或开启本开关。
     */
    protected boolean canUncuffOthers = false;

    public boolean isNeutrals() {
        return this.isNeutrals;
    }

    public boolean isVigilanteTeam() {
        return isVigilanteTeam;
    }

    /**
     * 杀手方中立的<b>原始标记</b>（中立细分的前提之一，供 {@link RoleTeam#NEUTRAL_KILLER} 使用）。
     * <p>
     * 要判断「是否属于杀手方中立」请用权威入口 {@link RoleTeam#isNeutralForKiller(SRERole)}
     * （它会同时考虑 {@link #setHiddenTeam(RoleTeam.Team)}），不要直接读这个字段。
     */
    public boolean isNeutralForKiller() {
        return this.isNeutralForKiller;
    }

    public boolean getNeutralForKiller() {
        return this.isNeutralForKiller;
    }

    public boolean isNeutralForInnocent() {
        return this.isNeutralForInnocent;
    }

    // ---------- 隐藏身份阵营 / Hidden identity team ----------

    /**
     * 隐藏自己的身份为某个<b>团队</b>（判定层）。只分三个团队：
     * {@link RoleTeam.Team#INNOCENT 好人团队}、{@link RoleTeam.Team#KILLER 杀手团队}、
     * {@link RoleTeam.Team#NEUTRAL 中立团队}；不区分团队内部的具体阵营。
     * <p>
     * 设置后，该职业在「阵营判定」中按该团队对待，例如：
     * <ul>
     * <li>{@link RoleTeam.Team#KILLER}：{@link RoleTeam#isKillerTeam(SRERole)} 为 true——
     * 加入指挥官频道、收到葬仪死亡报幕、被杀手透视时显示为杀手红框、出现在杀手同伙列表等，
     * 同时不再计入自己真实的好人 / 中立团队；</li>
     * <li>{@link RoleTeam.Team#INNOCENT}：{@link RoleTeam#isInnocentTeam(SRERole)} 为 true，
     * {@link RoleTeam#isInnocentCampJudged(SRERole)} 也为 true，不再算真实的杀手 / 中立团队；</li>
     * <li>{@link RoleTeam.Team#NEUTRAL}：{@link RoleTeam#isNeutralTeam(SRERole)} 为 true，
     * 不再算真实的好人 / 杀手团队；其中立细分（偏好 / 杀手方 / 特殊 / 事件 / 独立胜利）
     * 仍按真实阵营细分判定。</li>
     * </ul>
     * <p>
     * <b>真实阵营不变</b>：{@link #isInnocent()}、存活人数统计（{@link #canIncreaseSurvivingInnocents()}）、
     * 小脑（误杀）判定（{@link #isActualKillerTeam()}）仍然按职业本身的阵营计算。
     * <p>
     * <b>不参与胜利结算</b>：胜利与否只看真实阵营——
     * <ul>
     * <li>伪装成某团队时，该团队获胜<b>不会</b>判定该职业胜利（{@link #winWithKiller()} /
     * {@link #winWithInnocent()} 都不读取 {@code hiddenTeam}）；</li>
     * <li>真实阵营获胜时才判定该职业胜利。</li>
     * </ul>
     * 例如魔术师隐藏为杀手团队，但杀手获胜时不算魔术师胜利，只有好人阵营获胜才算。
     * <p>
     * 示例（魔术师）：
     * 
     * <pre>{@code
     * new NormalRole(id, color, true, false, ...).setHiddenTeam(RoleTeam.Team.KILLER)
     * }</pre>
     *
     * @param team 要隐藏成的团队，{@code null} 表示取消隐藏
     * @return this
     */
    public SRERole setHiddenTeam(@Nullable RoleTeam.Team team) {
        this.hiddenTeam = team;
        return this;
    }

    /** 隐藏身份团队；没有隐藏任何身份时返回 {@code null}。 */
    public @Nullable RoleTeam.Team getHiddenTeam() {
        return this.hiddenTeam;
    }

    /** 是否设置了「隐藏身份团队」。 */
    public boolean hasHiddenTeam() {
        return this.hiddenTeam != null;
    }

    /** 是否把身份隐藏成了 {@code team} 团队。 */
    public boolean isHidingAsTeam(@Nullable RoleTeam.Team team) {
        return team != null && this.hiddenTeam == team;
    }

    /** 是否把身份隐藏成了杀手团队。 */
    public boolean isHidingAsKillerTeam() {
        return this.hiddenTeam == RoleTeam.Team.KILLER;
    }

    /** 是否把身份隐藏成了好人团队。 */
    public boolean isHidingAsInnocentTeam() {
        return this.hiddenTeam == RoleTeam.Team.INNOCENT;
    }

    /** 是否把身份隐藏成了中立团队。 */
    public boolean isHidingAsNeutralTeam() {
        return this.hiddenTeam == RoleTeam.Team.NEUTRAL;
    }

    /**
     * 判定层：该职业在阵营判定中是否按 {@code team} 阵营对待（隐藏身份优先）。
     * <p>团队级口径请用 {@link RoleTeam#matchesJudged(SRERole)} 或
     * {@link #isKillerTeam()} / {@link #isInnocentTeam()} / {@link RoleTeam#isNeutralTeam(SRERole)}。
     */
    public boolean isJudgedAsCamp(@Nullable RoleTeam team) {
        return team != null && team.matchesJudged(this);
    }

    /** 判定层：该职业在阵营判定中是否按 {@code team} 团队对待（隐藏身份优先）。 */
    public boolean isJudgedAsTeam(@Nullable RoleTeam.Team team) {
        return team != null && RoleTeam.Team.of(this) == team;
    }

    public boolean canSeeTeammateKillerRole() {
        return this.canSeeTeammateKillerRole;
    }

    public SRERole setCanSeeTeammateKillerRole(boolean canSeeKiller) {
        this.canSeeTeammateKillerRole = canSeeKiller;
        return this;
    }

    public boolean canUseSabotage() {
        return this.canUseSabotage;
    }

    public SRERole setCanUseSabotage(boolean v) {
        this.canUseSabotage = v;
        return this;
    }

    public boolean canJumpManhole() {
        return this.canJumpManhole;
    }

    public SRERole setCanJumpManhole(boolean v) {
        this.canJumpManhole = v;
        return this;
    }

    public boolean canAcrossFog() {
        return this.canAcrossFog;
    }

    public SRERole setCanAcrossFog(boolean v) {
        this.canAcrossFog = v;
        return this;
    }

    public SRERole setNeutralForKiller(boolean forKiller) {
        this.isNeutralForKiller = forKiller;
        this.isNeutrals = true;
        return this;
    }

    /**
     * 随好人胜利的中立：该中立职业在好人（乘客）阵营胜利时一同获胜。
     * 与 {@link #setNeutralForKiller(boolean)} 相对，这里对齐的是无辜/好人阵营。
     */
    public SRERole setNeutralForInnocent(boolean forInnocent) {
        this.isNeutralForInnocent = forInnocent;
        this.isNeutrals = true;
        return this;
    }

    // ---------- 中立细分标记（供阵营枚举 RoleTeam 与 U 键介绍分类使用） ----------

    /** 是否为「事件中立」职业：其登场由局内随机事件决定的中立（如假史蒂夫、紫怪）。 */
    public boolean isEventNeutral() {
        return this.isEventNeutral;
    }

    /**
     * 标记该中立职业为「事件中立」。顺带把该职业归入中立阵营。
     *
     * @param flag 是否为事件中立
     * @return this
     */
    public SRERole setEventNeutral(boolean flag) {
        this.isEventNeutral = flag;
        if (flag) {
            this.isNeutrals = true;
        }
        return this;
    }

    /** 是否为「特殊中立」职业：不属于偏好 / 杀手方 / 事件 / 独立胜利的特殊中立（如放贷人、雇佣兵）。 */
    public boolean isSpecialNeutral() {
        return this.isSpecialNeutral;
    }

    /**
     * 标记该中立职业为「特殊中立」。顺带把该职业归入中立阵营。
     *
     * @param flag 是否为特殊中立
     * @return this
     */
    public SRERole setSpecialNeutral(boolean flag) {
        this.isSpecialNeutral = flag;
        if (flag) {
            this.isNeutrals = true;
        }
        return this;
    }

    /**
     * 是否为「中立阵营」（泛中立）：既不是好人阵营、也没有杀手能力，且带有任意中立标记。
     * 这是各中立细分（偏好 / 杀手方 / 事件 / 特殊 / 独立胜利）共同的修饰前提。
     *
     * @return 是否属于中立阵营
     */
    public boolean isNeutralTeamBase() {
        return !this.isInnocent() && !this.canUseKiller()
                && (this.isNeutrals() || this.isNeutralForInnocent() || this.isNeutralForKiller());
    }

    /**
     * 是否为「独立胜利中立」职业：属于中立阵营，但既不是偏好中立（好人方）、也不是杀手方中立、
     * 更不是事件中立或特殊中立时，自动归纳为独立胜利中立。
     *
     * @return 是否为独立胜利中立
     */
    public boolean isIndependentWinNeutral() {
        return this.isNeutralTeamBase()
                && !this.isNeutralForInnocent()
                && !this.isNeutralForKiller()
                && !this.isEventNeutral()
                && !this.isSpecialNeutral();
    }

    public SRERole setNeutrals(boolean neutrals) {
        this.isNeutrals = neutrals;
        return this;
    }

    public SRERole setVigilanteTeam(boolean vigilanteTeam) {
        isVigilanteTeam = vigilanteTeam;
        return this;
    }

    public boolean isCanSeeCoin() {
        return canSeeCoin;
    }

    public boolean isAbleToPickUpRevolver() {
        return ableToPickUpRevolver;
    }

    public SRERole setAbleToPickUpRevolver(boolean ableToPickUpRevolver) {
        this.ableToPickUpRevolver = ableToPickUpRevolver;
        return this;
    }

    public ComponentKey<? extends RoleComponent> getComponentKey() {
        return componentKey;
    }

    public SRERole setComponentKey(ComponentKey<? extends RoleComponent> componentKey) {
        this.componentKey = componentKey;
        return this;
    }

    protected boolean isVigilanteTeam;

    public int getColor() {
        return color;
    }

    public boolean isCanUseKiller() {
        return canUseKiller;
    }

    public boolean isCanSeeTime() {
        return canSeeTime;
    }

    public SRERole setAddChild(Consumer<LimitedInventoryScreen> addChild) {
        this.addChild = addChild;
        return this;
    }

    public void addChild(LimitedInventoryScreen screen) {
        if (addChild != null) {
            addChild.accept(screen);
        }
    }

    public boolean allowDeath(Player victim, @Nullable Player killer, ResourceLocation deathReason, boolean spawnBody) {
        return true;
    }

    public boolean afterShieldAllowDeath(Player victim, @Nullable Player killer, ResourceLocation deathReason,
            boolean spawnBody) {
        return true;
    }

    /**
     * 在玩家变旁观前触发。
     * 
     * @param victim
     * @param spawnBody
     * @param killer
     * @param deathReason
     * @param forceDeath
     */
    public void onDeath(Player victim, boolean spawnBody, @Nullable Player killer, ResourceLocation deathReason,
            boolean forceDeath) {
        return;
    }

    public void onDeathWithBody(Player victim, boolean spawnBody, @Nullable Player killer, ResourceLocation deathReason,
            PlayerBodyEntity playerBodyEntity) {
        return;
    }

    public void onKill(Player victim, boolean spawnBody, @Nullable Player killer, ResourceLocation deathReason) {
        return;
    }

    public void onPsychoStart(Player player, SREPlayerPsychoComponent psychoComponent) {
        return;
    }

    public void onPsychoOver(Player player, SREPlayerPsychoComponent psychoComponent) {
        return;
    }

    /**
     * 通用任务奖励系统
     */
    protected void giveGeneralTaskAwards(Player player, String quest) {
        if (taskRewardCount > 0 && !taskRewardItems.isEmpty()) {
            UUID uuid = player.getUUID();
            int count = getTaskCount(uuid, identifier) + 1;
            taskRewardCounts.computeIfAbsent(uuid, k -> new HashMap<>()).put(identifier, count);
            if (taskRewardMaxTriggers < 0) {
                // 不限次数：每完成 taskRewardCount 个任务发放一次
                if (count >= taskRewardCount) {
                    giveTaskRewardItems(player);
                    // 重置计数以支持多次
                    taskRewardCounts.computeIfAbsent(uuid, k -> new HashMap<>()).put(identifier, 0);
                }
            } else {
                // 检查已触发次数
                int triggered = 0;
                for (int i = 1; i <= taskRewardMaxTriggers; i++) {
                    if (hasTaskRewardTriggered(uuid, identifier, i))
                        triggered++;
                }
                if (count >= taskRewardCount && triggered < taskRewardMaxTriggers) {
                    int nextTrigger = triggered + 1;
                    markTaskRewardTriggered(uuid, identifier, nextTrigger);
                    giveTaskRewardItems(player);
                    // 重置计数以支持多次
                    taskRewardCounts.computeIfAbsent(uuid, k -> new HashMap<>()).put(identifier, 0);
                }
            }
        }
    }

    /**
     * 完成任务时触发
     * 
     * @param player
     * @param quest
     */
    public void onFinishQuest(Player player, String quest) {
        giveGeneralTaskAwards(player, quest);
    }

    /** 向玩家发放任务奖励物品并（在非静默时）弹出提示 */
    private void giveTaskRewardItems(Player player) {
        for (ItemStack item : taskRewardItems) {
            player.addItem(item.copy());
        }
        if (!taskRewardSilent && player instanceof ServerPlayer sp) {
            sp.displayClientMessage(
                    net.minecraft.network.chat.Component.translatable(
                            taskRewardMessageKey)
                            .withStyle(net.minecraft.ChatFormatting.GOLD),
                    true);
        }
    }

    /**
     * 当玩家尝试获取物品时触发。该回调先于以下检查执行：{@code cantPickupItem}、捡起枪支逻辑以及物品栏已满的检测。
     * <p>
     * 根据返回值决定后续行为：
     * <ul>
     * <li><b>{@link InteractionResult#PASS}</b> — 使用默认逻辑，继续正常的物品拾取流程。</li>
     * <li><b>{@link TrueFalseResult#FALSE}</b> — 禁止捡起物品</li>
     * <li><b>{@link TrueFalseResult#TRUE}</b> — 允许捡起物品
     * </ul>
     *
     * @param player 尝试获取物品的玩家，不可为 {@code null}
     * @param item   被尝试获取的物品对象
     * @return 行为控制结果，推荐在不需要特殊处理时返回 {@link TrueFalseResult#PASS}
     */
    public TrueFalseResult onPickUpItem(Player player, ItemStack item) {
        return TrueFalseResult.PASS;
    }

    // public boolean onPickupItem(Player player, Item item) {
    // return true;
    // }

    public void serverTick(ServerPlayer player) {
    }

    public void clientTick(Player player) {
    }

    /**
     * 客户端+服务端 当右键实体时触发
     * 
     * @param player
     * @param victim
     * @return
     */
    public InteractionResult rightClickEntity(Player player, Entity victim) {
        return InteractionResult.PASS;
    }

    /**
     * 左键时发生
     * 
     * @param player
     * @param victim
     * @return 返回InteractionResult.CONSUME取消原有逻辑。返回其余将继续。
     */
    public InteractionResult leftClickEntity(Player player, Entity victim) {
        return InteractionResult.PASS;
    }

    @Nullable
    public List<ShopEntry> getShopEntries(@Nullable Player player) {
        return getShopEntries();
    }

    @Nullable
    public List<ShopEntry> getShopEntries() {
        return null;
    }

    /**
     * 在使用枪时触发。
     * 
     * @return 返回true继续执行，返回false不允许使用枪。
     */
    public boolean onUseGun(Player player) {
        return true;
    }

    /**
     * 在使用德林加手枪时触发。
     * 
     * @return 返回true继续执行，返回false不允许使用枪。
     */
    public boolean onUseDerringer(Player player) {
        return true;
    }

    /**
     * 在使用枪枪中人时触发。
     * 
     * @return 返回true继续执行，返回false终止。
     */
    public boolean onGunHit(Player killer, Player victim) {
        return true;
    }

    /**
     * 在使用刀时触发。
     * 
     * @return 返回true继续执行，返回false不允许使用刀。
     */
    public boolean onUseKnife(Player player) {
        return true;
    }

    /**
     * 在使用刀刀中人时触发。在onUseKnife后。
     * 
     * @return 返回true继续执行，返回false不执行。
     */
    public boolean onUseKnifeHit(Player player, Player target) {
        return true;
    }

    /**
     * 初始物品。在HarpyModLoader中使用
     */
    public List<ItemStack> getDefaultItems() {
        return List.of();
    }

    /**
     * 初始化时调用。
     * 顺序：
     * <ul>
     * <li>{@link SREAbilityPlayerComponent#init}</li>
     * <li>{@link RoleComponent#init}</li>
     * <li>{@link RoleData#init}</li>
     * <li>{@link SRERole#onInit}</li>
     * <li>{@link ModdedRoleAssigned#assignModdedRole}</li>
     * </ul>
     */
    public void onInit(MinecraftServer server, ServerPlayer serverPlayer) {
        // 临时能力职业切换不是新的一局，不能重置一次性任务奖励。
        if (!org.agmas.noellesroles.game.roles.killer.clone_doctor.CloneDoctorSessionManager.isTransitioning(serverPlayer)) {
            clearTaskRewardTracking(serverPlayer.getUUID());
        }
    }

    /**
     * 清除时调用
     */
    public void onRemove(ServerPlayer player) {
    }

    /**
     * 当赋予modifier时调用，如果需要操作modifiers列表可以直接操纵，不需要同步，也不需要调用WorldModifierComponent的sync
     * 
     * @param player
     * @param modifiers
     */
    public void onAssignedModifiers(ServerPlayer player, Set<SREModifier> modifiers) {
    };

    public static SREAbilityPlayerComponent getAbilityComponent(Player player) {
        return SREAbilityPlayerComponent.KEY.get(player);
    }

    /**
     * 玩家按下技能键时触发（服务端）
     * 
     * @param player
     * @return 是否成功触发，返回true取消后续逻辑。
     */
    public boolean onAbilityUse(ServerPlayer player) {
        return false;
    }

    /**
     * 在使用物品时触发（从AFK组件）
     */
    public InteractionResultHolder<ItemStack> onItemUse(Player player, Level world, InteractionHand hand) {
        return InteractionResultHolder.pass(ItemStack.EMPTY);
    }

    /**
     * 在与方块交互时触发（从AFK组件）
     */
    public InteractionResult onUseBlock(Player player, Level world, InteractionHand hand, BlockHitResult hitResult) {
        return InteractionResult.PASS;
    }

    protected ComponentKey<? extends RoleComponent> componentKey;
    protected int maxSprintTime;
    protected ToIntFunction<Player> customSprintTimeGetter = null;
    protected boolean canSeeTime;
    protected boolean isOtherModeRole = false;

    public Consumer<LimitedInventoryScreen> getAddChild() {
        return addChild;
    }

    protected Consumer<LimitedInventoryScreen> addChild;
    protected boolean canAutoAddMoney = false;
    protected boolean canAutoAddMiniGameToken = false;
    protected boolean bodyKillerVisibility = false;
    public ArrayList<String> defaultSpawnMaps = new ArrayList<>();
    protected boolean bodyNameVisibility = false;
    protected Color moodColor = null;
    /** 自定义心情旗帜资源路径；留空时按阵营使用通用旗帜。 */
    protected String customMoodFlag = "";

    /**
     * 设置是否允许看到尸体的名字
     * 
     * @param flag
     * @return
     */
    public SRERole setCanSeeBodyName(boolean flag) {
        this.bodyNameVisibility = flag;
        return this;
    }

    /**
     * 设置是否允许看到尸体的杀手
     * 
     * @param flag
     * @return
     */
    public SRERole setCanSeeBodyKiller(boolean flag) {
        this.bodyKillerVisibility = flag;
        return this;
    }

    /**
     * @param identifier    the mod id and name of the role
     * @param color         the role announcement color
     * @param isInnocent    whether the gun drops when a person with this role is
     *                      shot and is considered a civilian to the win conditions
     * @param canUseKiller  can see and use the killer features
     * @param moodType      the mood type a role has
     * @param maxSprintTime the maximum sprint time in ticks
     * @param canSeeTime    if the role can see the game timer
     */
    public SRERole(ResourceLocation identifier, int color, boolean isInnocent, boolean canUseKiller, MoodType moodType,
            int maxSprintTime, boolean canSeeTime) {
        this.identifier = identifier;
        this.color = color;
        this.isInnocent = isInnocent;
        this.ableToPickUpRevolver = isInnocent;
        this.canUseKiller = canUseKiller;
        this.moodType = moodType;
        this.maxSprintTime = maxSprintTime;
        this.canSeeTime = canSeeTime;
        this.canUseInstinct = this.canUseKiller;
        this.instinctNightVision = this.canUseInstinct;
        this.canEarnKillerCoinAwardsFromKills = this.canUseKiller && !this.isInnocent && !this.isNeutrals;
        this.canBeXiaonao = this.canUseKiller || !this.isInnocent || this.isNeutrals;
        this.canXiaonao = this.canUseKiller || !this.isInnocent || this.isNeutrals;
        this.canIncreaseSurvivingInnocents = isInnocent();
        this.canIncreaseSurvivingKillers = isKiller();
    }

    public SRERole setCanAutoAddMoney(boolean bl) {
        this.canAutoAddMoney = bl;
        return this;
    }

    public SRERole setCanHavePassiveIncome(boolean bl) {
        this.canAutoAddMoney = bl;
        return this;
    }

    public SRERole setPassiveIncome(boolean bl) {
        this.canAutoAddMoney = bl;
        return this;
    }

    /**
     * 设置是否拥有被动游戏币收入：开启后该职业会随时间自然获得游戏币（MiniGameToken）。
     *
     * @param bl
     * @return
     */
    public SRERole setCanAutoAddMiniGameToken(boolean bl) {
        this.canAutoAddMiniGameToken = bl;
        return this;
    }

    public SRERole addChild(Consumer<LimitedInventoryScreen> addChild) {
        this.addChild = addChild;
        return this;
    }

    // ---------- 背包界面（LimitedInventoryScreen）扩展 ----------
    // 客户端通过 setInventoryScreenExtensionFactory 注册"扩展工厂"；
    // LimitedInventoryScreen 每次打开背包都会调用 createInventoryScreenExtension() 创建
    // 新的扩展实例（避免状态跨次打开固定；需要跨次保留的状态请使用 static）。
    // 扩展实例的方法仅由客户端（LimitedInventoryScreen）调用；创建时也会先判断运行环境。
    protected Supplier<RoleInventoryScreenExtension> inventoryScreenExtensionFactory = null;

    /** 注册背包界面扩展工厂（客户端）。每次打开背包都会创建新的扩展实例。 */
    public SRERole setInventoryScreenExtensionFactory(Supplier<RoleInventoryScreenExtension> factory) {
        this.inventoryScreenExtensionFactory = factory;
        return this;
    }

    /** 背包界面打开时由 {@code LimitedInventoryScreen} 调用，创建新的扩展实例（无扩展返回 null）。 */
    public RoleInventoryScreenExtension createInventoryScreenExtension() {
        if (!isClientEnvironment()) {
            return null;
        }
        if (inventoryScreenExtensionFactory == null) {
            return null;
        }
        return inventoryScreenExtensionFactory.get();
    }

    /** 判断当前运行环境是否为客户端（仅客户端才允许执行客户端钩子）。 */
    private static boolean isClientEnvironment() {
        return FabricLoader.getInstance().getEnvironmentType().equals(EnvType.CLIENT);
    }

    @Override
    public ResourceLocation identifier() {
        return identifier;
    }

    @Override
    public int color() {
        return color;
    }

    public boolean isInnocent() {
        return isInnocent;
    }

    public boolean canUseKiller() {
        return canUseKiller;
    }

    public MoodType getMoodType() {
        return moodType;
    }

    public int getMaxSprintTime(Player player) {
        if (player.hasEffect(ModEffects.NO_STAMINA)) {
            return 0;
        }
        if (player.hasEffect(ModEffects.INFINITE_STAMINA)) {
            return Integer.MAX_VALUE;
        }
        if (this.customSprintTimeGetter != null) {
            return this.customSprintTimeGetter.applyAsInt(player);
        }
        return maxSprintTime;
    }

    public int getMaxSprintTime() {
        return maxSprintTime;
    }

    public boolean canSeeTime() {
        return canSeeTime;
    }

    public boolean canPickUpRevolver() {
        return this.ableToPickUpRevolver;
    }

    /** 静态开关：该职业是否配置了墙壁攀爬能力 */
    public boolean canClimbWalls() {
        return this.canClimbWalls;
    }

    /**
     * 该玩家此刻能否使用墙壁攀爬。
     * <p>
     * 默认返回静态开关；需要按玩家状态 / 地图判断的职业覆写这个方法。
     *
     * @param player 目标玩家（判断地图时可用 player.level()）
     */
    public boolean canClimbWalls(Player player) {
        return canClimbWalls();
    }

    /** 开启 / 关闭该职业的墙壁攀爬能力 */
    public SRERole setCanClimbWalls(boolean able) {
        this.canClimbWalls = able;
        return this;
    }

    /** 静态开关：该职业是否可取下他人手铐 */
    public boolean canUncuffOthers() {
        return this.canUncuffOthers;
    }

    /**
     * 该玩家此刻能否取下他人手铐。
     * <p>
     * 默认返回静态开关；需要按玩家状态判断的职业覆写本方法（例如程序员）。
     *
     * @param player 目标玩家
     */
    public boolean canUncuffOthers(Player player) {
        return canUncuffOthers();
    }

    /** 开启 / 关闭该职业取下他人手铐的能力 */
    public SRERole setCanUncuffOthers(boolean able) {
        this.canUncuffOthers = able;
        return this;
    }

    /**
     * 是否可取用手铐（通用判定）：警长阵营，或该职业开启了取用手铐能力
     * （{@link #canUncuffOthers(Player)} 返回 {@code true}）时允许。
     */
    public boolean canTakeOffHandcuffs(Player player) {
        return isVigilanteTeam() || canUncuffOthers(player);
    }

    public SRERole setCanSeeCoin(boolean able) {
        this.canSeeCoin = able;
        return this;
    }

    public boolean canSeeCoin() {
        return this.canSeeCoin;
    }

    public SRERole setCanUseSkillWhileSpectator(boolean able) {
        this.canUseSkillWhileSpectator = able;
        return this;
    }

    public boolean canUseSkillWhileSpectator() {
        return this.canUseSkillWhileSpectator;
    }

    public SRERole setCanPickUpRevolver(boolean able) {
        this.ableToPickUpRevolver = able;
        return this;
    }

    public boolean canAutoAddMoney() {
        return this.canAutoAddMoney;
    }

    /** 是否拥有被动游戏币收入（自然增长游戏币）。 */
    public boolean canAutoAddMiniGameToken() {
        return this.canAutoAddMiniGameToken;
    }

    /**
     * 获取一局里最大可出现此职业数量。-1表示不变。
     * 
     * @param gameWorldComponent
     * @param serverLevel
     * @param players
     * @return
     */
    public int getRoundMaxCount(ServerLevel serverLevel, SREGameWorldComponent gameWorldComponent,
            List<ServerPlayer> players, String mapName, AreasSettings settings) {
        if (spawnInfo.maxSpawn == -1)
            return -1;
        if (!canSpawnInMap(mapName, settings)) {
            return 0;
        }
        // 优先使用 spawnInfo（来自用户配置），若未设置则跳过
        int minPlayer = this.spawnInfo.minEnabledPlayer;
        if (minPlayer >= 0) {
            int playerCount = players.size();
            if (playerCount < minPlayer) {
                return 0;
            }
        }
        int maxPlayer = this.spawnInfo.maxEnabledPlayer;
        if (maxPlayer >= 0) {
            int playerCount = players.size();
            if (playerCount > maxPlayer) {
                return 0;
            }
        }
        int chance = this.spawnInfo.enableChance;
        if (chance >= 0) {
            if (!RandomSelector.tryChance(chance, 10000)) {
                return 0;
            }
        }
        if (!this.spawnInfo.map.isEmpty()) {
            if (!this.spawnInfo.map.contains(mapName)) {
                return 0;
            }
        }
        return this.spawnInfo.maxSpawn;
    }

    /**
     * -1
     * 表示不设置。将不会调整普通刷新最大数量。与canSetSpawnInfoInConfig设置为false不同的是，此不会覆盖SpawnInfo。而canSetSpawnInfoInConfig将会覆盖SpawnInfo来达到配置项起作用。
     */
    public SRERole setDefaultMax(int count) {
        defaultMaxCount = count;
        this.spawnInfo.maxSpawn = count;
        return this;
    };

    public SRERole addDefaultSpawnMaps(String... maps) {
        return this.setDefaultSpawnMaps(maps);
    };

    public SRERole setDefaultSpawnMaps(String... maps) {
        for (String s : maps) {
            this.defaultSpawnMaps.add(s);
        }
        this.spawnInfo.addMaps(maps);
        return this;
    };

    /**
     * 当超过这么多人不再刷新此职业。
     * @param count
     * @return
     */
    public SRERole setDefaultEnableMaxPlayerCount(int count) {
        defaultEnableMaxPlayerCount = count;
        this.spawnInfo.maxEnabledPlayer = count;
        return this;
    };

    /**
     * 需要至少这么多人才启用这个职业
     * @param count
     * @return
     */
    public SRERole setDefaultEnableNeededPlayerCount(int count) {
        defaultEnableNeedPlayerCount = count;
        this.spawnInfo.minEnabledPlayer = count;
        return this;
    };

    /**
     * 修饰符普通玩家不可视
     * 隐藏修饰符
     * 
     * @return
     */
    public SRERole setHiddenForRoleRotation(boolean flag) {
        if (flag)
            this.addFlag("inner.role_rotation.hidden");
        else
            this.removeFlag("inner.role_rotation.hidden");
        return this;
    }

    public SRERole setSpawnInfo(Function<SpawnInfo, SpawnInfo> func) {
        this.spawnInfo = func.apply(this.spawnInfo);
        return this;
    }

    public SRERole setSpawnInfo(SpawnInfo spinfo) {
        this.spawnInfo = spinfo;
        return this;
    }

    /**
     * 启用概率
     * 1 = 1/10000
     * 
     * @param chance
     * @return
     */
    public SRERole setDefaultEnableChance(int chance) {
        defaultEnableChance = chance;
        this.spawnInfo.enableChance = chance;
        return this;
    };

    /**
     * 为本职业声明一个「每局开局掷一次」的专属随机事件：掷骰回调（带结果）+ 局末回调 + 固定概率。
     * <p>
     * 机制的完整说明（判定顺序、维度通用、跨局状态）见 {@link RoleRoundEvent}。声明后本职业会进入
     * {@link TMMRoles} 的事件职业列表（职业被注销时自动移出），每局正式开局与局末分别由
     * {@link #rollAllEventEnableChances} / {@link #resetAllEventEnableStates} 统一处理。
     * <p>
     * 两个回调各司其职，互不影响：
     * <ul>
     * <li>{@code resultHandler}——<b>每次</b>掷骰后调用，没掷中也会收到 {@code (level, false)}，
     * 需要处理「启用失败」时用它；</li>
     * <li>{@code roundEndHandler}——<b>只在本局掷中过时</b>于局末调用，用于收尾（与开场一一对应）；
     * 它先于状态清空执行，回调里 {@link #isEventEnabled()} 仍反映本局结果。</li>
     * </ul>
     * 其他写法：概率读配置见 {@link #setEventEnableChance(BiConsumer, Consumer, IntSupplier)}；
     * 只关心掷中见 {@link #setEventEnableChance(Consumer, Consumer, int)}；只要查询见
     * {@link #setEventEnableChance(int)}。
     *
     * @param resultHandler   掷骰回调（带结果），每次掷骰都会调用；可为 null，也可改用只关心掷中的重载
     * @param roundEndHandler 局末回调，只在本局掷中过时调用；可为 null
     * @param chance          万分比概率，例如 6000 表示 60%；超出 0–10000 会被裁剪
     * @return this，便于链式调用
     */
    public SRERole setEventEnableChance(BiConsumer<ServerLevel, Boolean> resultHandler,
            Consumer<ServerLevel> roundEndHandler, int chance) {
        roundEvent.setChance(resultHandler, roundEndHandler, chance);
        return this;
    }

    /**
     * 同上，但概率在每次掷骰时动态读取，适合直接绑定配置项。
     *
     * @param resultHandler   掷骰回调（带结果），可为 null
     * @param roundEndHandler 局末回调，只在本局掷中过时调用；可为 null
     * @param chanceSupplier  万分比概率供应器；读取值超出 0–10000 会被裁剪
     * @return this，便于链式调用
     * @throws NullPointerException {@code chanceSupplier} 为 null 时抛出
     */
    public SRERole setEventEnableChance(BiConsumer<ServerLevel, Boolean> resultHandler,
            Consumer<ServerLevel> roundEndHandler, IntSupplier chanceSupplier) {
        roundEvent.setChance(resultHandler, roundEndHandler, chanceSupplier);
        return this;
    }

    /**
     * 同上，但掷骰回调只在本局掷中时触发，不需要关心「启用失败」。
     *
     * @param enabledHandler  掷骰回调，只在本局掷中时调用；为 null 表示不注册掷骰回调
     *                        （字面量 null 需显式转型，只挂局末回调更推荐
     *                        {@link #setRoundEventEndHandler(Consumer)}）
     * @param roundEndHandler 局末回调，只在本局掷中过时调用；可为 null
     * @param chance          万分比概率，超出 0–10000 会被裁剪
     * @return this，便于链式调用
     */
    public SRERole setEventEnableChance(Consumer<ServerLevel> enabledHandler,
            Consumer<ServerLevel> roundEndHandler, int chance) {
        roundEvent.setChance(enabledHandler, roundEndHandler, chance);
        return this;
    }

    /**
     * 同上，但概率在每次掷骰时动态读取。
     *
     * @param enabledHandler  掷骰回调，只在本局掷中时调用；可为 null
     * @param roundEndHandler 局末回调，只在本局掷中过时调用；可为 null
     * @param chanceSupplier  万分比概率供应器；读取值超出 0–10000 会被裁剪
     * @return this，便于链式调用
     * @throws NullPointerException {@code chanceSupplier} 为 null 时抛出
     */
    public SRERole setEventEnableChance(Consumer<ServerLevel> enabledHandler,
            Consumer<ServerLevel> roundEndHandler, IntSupplier chanceSupplier) {
        roundEvent.setChance(enabledHandler, roundEndHandler, chanceSupplier);
        return this;
    }

    /**
     * 只注册掷骰回调（带结果），不要局末回调。
     * <p>
     * 注意：局末<b>不再</b>回调（旧行为里局末也会收到一次 {@code false}，现已拆分到局末回调）。
     *
     * @param resultHandler 掷骰回调，每次掷骰都会调用，可为 null
     * @param chance        万分比概率，超出 0–10000 会被裁剪
     * @return this，便于链式调用
     */
    public SRERole setEventEnableChance(BiConsumer<ServerLevel, Boolean> resultHandler, int chance) {
        roundEvent.setChance(resultHandler, chance);
        return this;
    }

    /**
     * 同上，但概率在每次掷骰时动态读取，适合直接绑定配置项。
     *
     * @param resultHandler  掷骰回调（带结果），每次掷骰都会调用；可为 null
     * @param chanceSupplier 万分比概率供应器；读取值超出 0–10000 会被裁剪
     * @return this，便于链式调用
     * @throws NullPointerException {@code chanceSupplier} 为 null 时抛出
     */
    public SRERole setEventEnableChance(BiConsumer<ServerLevel, Boolean> resultHandler,
            IntSupplier chanceSupplier) {
        roundEvent.setChance(resultHandler, chanceSupplier);
        return this;
    }

    /**
     * 只注册掷骰回调、且只在本局掷中时触发，不要局末回调。
     *
     * @param enabledHandler 掷骰回调，只在本局掷中时调用
     * @param chance         万分比概率，超出 0–10000 会被裁剪
     * @return this，便于链式调用
     */
    public SRERole setEventEnableChance(@NotNull Consumer<ServerLevel> enabledHandler, int chance) {
        roundEvent.setChance(Objects.requireNonNull(enabledHandler, "enabledHandler"), chance);
        return this;
    }

    /**
     * 同上，但概率在每次掷骰时动态读取。
     *
     * @param enabledHandler 掷骰回调，只在本局掷中时调用
     * @param chanceSupplier 万分比概率供应器；读取值超出 0–10000 会被裁剪
     * @return this，便于链式调用
     * @throws NullPointerException {@code chanceSupplier} 为 null 时抛出
     */
    public SRERole setEventEnableChance(@NotNull Consumer<ServerLevel> enabledHandler,
            IntSupplier chanceSupplier) {
        roundEvent.setChance(Objects.requireNonNull(enabledHandler, "enabledHandler"), chanceSupplier);
        return this;
    }

    /**
     * 只声明事件、不注册回调：本局是否启用通过 {@link #isEventEnabled()} 按需查询。
     * <p>
     * 适合「满足条件时才触发」型事件（见 {@code BounsRoles.PURPLE_MONSTER}），
     * 调用方不必再自己维护一份启用状态。
     *
     * @param chance 万分比概率，超出 0–10000 会被裁剪
     * @return this，便于链式调用
     */
    public SRERole setEventEnableChance(int chance) {
        roundEvent.setChance((BiConsumer<ServerLevel, Boolean>) null, chance);
        return this;
    }

    /**
     * 只声明事件、不注册回调，且概率每次掷骰动态读取（适合直接绑定配置项）。
     * <p>
     * 与 {@link #setEventEnableChance(int)} 的区别只在概率来源；本局是否启用同样用
     * {@link #isEventEnabled()} 查询。
     *
     * @param chanceSupplier 万分比概率供应器；读取值超出 0–10000 会被裁剪
     * @return this，便于链式调用
     * @throws NullPointerException {@code chanceSupplier} 为 null 时抛出
     */
    public SRERole setEventEnableChance(@NotNull IntSupplier chanceSupplier) {
        roundEvent.setChance(Objects.requireNonNull(chanceSupplier, "chanceSupplier"));
        return this;
    }

    /**
     * 单独注册局末回调：只在本局掷中过时调用，且先于状态清空执行
     * （回调里 {@link #isEventEnabled()} 仍反映本局结果）。
     * <p>
     * 不改变已声明的掷骰回调与概率，因此可以链在任意 {@link #setEventEnableChance} 之后，包括
     * {@link #setEventEnableChance(int)} /
     * {@link #setEventEnableChance(IntSupplier)} 这类纯查询式声明；
     * 已注册的局末回调也不会被后续的 {@code setEventEnableChance} 覆盖。三参重载里的局末回调
     * 参数与它是同一件事，二选一即可。
     *
     * @param roundEndHandler 局末回调，只在本局掷中过时调用；不能为 null
     * @return this，便于链式调用
     * @throws NullPointerException {@code roundEndHandler} 为 null 时抛出
     */
    public SRERole setRoundEventEndHandler(@NotNull Consumer<ServerLevel> roundEndHandler) {
        roundEvent.setRoundEndHandler(Objects.requireNonNull(roundEndHandler, "roundEndHandler"));
        return this;
    }

    /**
     * 本职业是否声明过专属随机事件，即是否会参与每局开局的掷骰。
     *
     * @return 调用过 {@link #setEventEnableChance(BiConsumer, int)} 时为 true
     */
    public boolean hasRoundEvent() {
        return roundEvent.hasChance();
    }

    /**
     * 掷出所有声明过专属随机事件职业的本局启用状态。
     * <p>
     * 由
     * {@link io.wifi.starrailexpress.register.SREEventRegister#registerEventHandlers()}
     * 注册的监听器
     * 在每局正式开局时调用一次，只遍历 {@link TMMRoles} 维护的事件职业列表：
     * 未声明事件的职业完全不参与，也不会有任何回调；已注销的职业自然不在列表里。
     * <p>
     * 事件状态是维度通用的（同一职业在所有维度共用一份），{@code level} 只影响地图限制判定与回调入参：
     * 传 null 时以主世界为准，服务器尚未就绪时直接跳过。
     *
     * @param level 本局所在的服务端世界，可为 null（默认主世界）
     */
    public static void rollAllEventEnableChances(@Nullable ServerLevel level) {
        ServerLevel target = resolveEventLevel(level);
        if (target == null) {
            return;
        }
        TMMRoles.forEachEventRole(role -> role.roundEvent.roll(target));
    }

    /**
     * 清空所有事件职业本局的启用状态，并以 {@code (level, false)} 回调它们。
     * <p>
     * 由
     * {@link io.wifi.starrailexpress.register.SREEventRegister#registerEventHandlers()}
     * 注册的监听器
     * 在每局结束时调用一次。等待生效的「强制下一局」请求不受影响，仍然会在下一次开局掷骰时生效。
     *
     * @param level 本局所在的服务端世界，可为 null（默认主世界）
     */
    public static void resetAllEventEnableStates(@Nullable ServerLevel level) {
        ServerLevel target = resolveEventLevel(level);
        if (target == null) {
            return;
        }
        TMMRoles.forEachEventRole(role -> role.roundEvent.reset(target));
    }

    /**
     * 解析事件判定使用的世界：优先用调用方给的世界，其次主世界；服务器未就绪时返回 null。
     *
     * @param level 调用方手上的世界，可为 null
     * @return 用于地图限制判定与回调的世界
     */
    private static @Nullable ServerLevel resolveEventLevel(@Nullable ServerLevel level) {
        if (level != null) {
            return level;
        }
        MinecraftServer server = SRE.SERVER;
        return server == null ? null : server.overworld();
    }

    /**
     * 本职业的事件是否通过了本局开局的掷骰。
     * <p>
     * 状态维度通用，不需要世界参数。
     *
     * @return 本局该职业的专属事件是否启用
     * @see RoleRoundEvent#isEnabled()
     */
    public boolean isEventEnabled() {
        return roundEvent.isEnabled();
    }

    /**
     * 强制本职业的事件在下一局必定掷中（管理员命令用，见 {@code /sre:fake_steve next}）。
     *
     * @return 本次是否成功排队；本职业未声明事件或已有等待中的请求时返回 false
     * @see RoleRoundEvent#forceNextRound()
     */
    public boolean forceEventEnableNextRound() {
        return roundEvent.forceNextRound();
    }

    /**
     * 本局是否由「强制下一局」请求掷中，用于区分命令强开与自然掷中
     * （例如日志文案与 {@code ActivationSource}）。
     *
     * @return 本局该职业的事件是否由命令强制启用
     * @see RoleRoundEvent#wasForcedByCommand()
     */
    public boolean wasEventForceEnabled() {
        return roundEvent.wasForcedByCommand();
    }

    /**
     * 是否有「强制下一局」的请求在等待下一次开局。
     *
     * @return 是否已排队但尚未生效
     * @see RoleRoundEvent#isForcePending()
     */
    public boolean isEventForcePending() {
        return roundEvent.isForcePending();
    }

    /**
     * 本职业的地图限制是否允许其专属事件在本局发生。
     * <p>
     * 供 {@link RoleRoundEvent#roll} 在掷骰前调用；地图信息缺失时，只有完全不限制地图的职业算通过。
     *
     * @param level 本局所在的服务端世界
     * @return 本职业的地图限制是否通过
     */
    boolean isEventMapAllowed(ServerLevel level) {
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(level);
        if (areas == null || areas.mapName == null || areas.areasSettings == null) {
            return false;
        }
        return canSpawnInMap(areas.mapName, areas.areasSettings);
    }

    /**
     * 给予疯魔物品
     * 
     * @return 是否成功给予。给予失败将不会启动疯魔
     */
    public boolean onPsychoGiveItem(Player player, SREPlayerPsychoComponent srePlayerPsychoComponent) {
        List<Item> weapons = getPsychoSupportedWeapons(player);
        if (weapons.isEmpty() || weapons.get(0) == null) {
            return false;
        }
        return RoleUtils.insertStackInFreeSlot(player, new ItemStack(weapons.get(0)));
    }

    /**
     * 返回该职业在 Psycho 模式中可以持有并切换的武器，按优先级排序。
     * <p>
     * Psycho 开始时会优先装备背包中已有的兼容武器；全部不存在时，
     * {@link #onPsychoGiveItem(Player, SREPlayerPsychoComponent)} 默认发放列表中的第一件。
     * 旧职业仍可只覆写 {@link #getPsychoItem()}。
     */
    public List<Item> getPsychoSupportedWeapons(Player player) {
        Item weapon = getPsychoItem();
        return weapon == null ? List.of() : List.of(weapon);
    }

    /** 判断物品是否是该职业的 Psycho 兼容武器。 */
    public boolean isPsychoSupportedWeapon(Player player, ItemStack stack) {
        return !stack.isEmpty() && getPsychoSupportedWeapons(player).stream()
                .filter(Objects::nonNull)
                .anyMatch(stack::is);
    }

    /**
     * Psycho 结束时是否回收本次新发放的兼容武器。
     * 默认回收（球棒等临时武器）；潜行者等职业武器应保留。
     */
    public boolean shouldClearGrantedPsychoWeapon(Player player, Item weapon) {
        return true;
    }

    /**
     * 获取旧版单一疯魔物品。
     * 
     * @return 默认 Psycho 武器；多武器职业请覆写 {@link #getPsychoSupportedWeapons(Player)}
     */
    public Item getPsychoItem() {
        return TMMItems.BAT;
    };

    /**
     * 获取普通状态下的皮肤
     * 
     * @return 返回皮肤地址。如果不改变皮肤则返回null
     */
    public ResourceLocation getNormalSkin(Player player, boolean isSlim) {
        return null;
    };

    /**
     * 获取疯魔皮肤
     * 
     * @return
     */
    public ResourceLocation getPsychoSkin(Player player, boolean isSlim) {
        String suffix = isSlim ? "_thin" : "";
        ResourceLocation texture = SRE.watheId("textures/entity/psycho" + suffix + ".png");
        return texture;
    }

    /**
     * -1: Unknown - 1: Innocent - 2: Neturals but not for killer - 3: Neturals for
     * killer - 4: Killer - 5: Vigilante
     * 
     * @return
     */
    public int getRoleType() {
        return PlayerRoleWeightManager.getRoleType(this);
    }

    /**
     * 自定义职业生成条件
     * 
     * @param condition
     * @return
     */
    public SRERole setCanSpawnInMap(BiPredicate<String, AreasSettings> condition) {
        this.canSpawnInMapPredicate = condition;
        return this;
    }

    public boolean canSpawnInMap(String mapId, AreasSettings areasSettings) {
        if (io.wifi.starrailexpress.cca.SREPlayerMinigameTaskComponent.isOnlyMinigameTaskModeActive(areasSettings)
                && io.wifi.starrailexpress.cca.SREPlayerMinigameTaskComponent
                        .isRoleExcludedInMinigameOnlyMode(this.identifier)) {
            return false;
        }
        if (canSpawnInMapPredicate != null && !canSpawnInMapPredicate.test(mapId, areasSettings)) {
            return false;
        }
        var features = getMapFeatures(mapId, areasSettings);
        return matchesSpecialMapFeatures(features);
    }

    /**
     * <b>通用判定：本职业的地图特色生成限制是否成立</b>。
     * <p>
     * 同时校验 {@link #specialMapRole}（单一地图特性）与
     * {@link #specialMapRolesPredicate}（多个地图特性的组合条件）；两者都没有声明时不做限制（返回 true）。
     * 判定口径与 {@link #canSpawnInMap(String, AreasSettings)} 一致（后者额外叠加
     * {@link #setCanSpawnInMap} 写入的自定义地图条件）。
     *
     * @param features 地图特性集合（null 视为空集合）
     * @return 是否满足本职业的地图特色限制
     */
    public boolean matchesSpecialMapFeatures(Set<MapSpecialFeatures> features) {
        Set<MapSpecialFeatures> safe = features == null ? Set.of() : features;
        if (specialMapRole != null && !MapSpecialFeatures.ALL.equals(specialMapRole)
                && !safe.contains(specialMapRole)) {
            return false;
        }
        return specialMapRolesPredicate == null || specialMapRolesPredicate.test(safe);
    }

    /**
     * <b>通用判定：本职业是否应展示在指定地图特色分类下</b>（如「特警地图」「大图」）。
     * <p>
     * 仅用于地图介绍页的职业列举：把地图特性收敛成只含 {@code feature} 一个元素的集合后再做
     * {@link #matchesSpecialMapFeatures} 判定；本身没有声明任何地图特色限制的职业返回 false
     * （通用职业不属于任何特色分类）。
     *
     * @param feature 地图特色分类
     * @return 是否属于该特色分类
     */
    public boolean isSpecialMapCategoryRole(MapSpecialFeatures feature) {
        if (feature == null) {
            return false;
        }
        boolean restricted = (specialMapRole != null && !MapSpecialFeatures.ALL.equals(specialMapRole))
                || specialMapRolesPredicate != null;
        return restricted && matchesSpecialMapFeatures(Set.of(feature));
    }

    public static Set<MapSpecialFeatures> getMapFeatures(String id, AreasSettings settings) {
        Set<MapSpecialFeatures> result = new HashSet<>();
        NoellesRolesConfig config = NoellesRolesConfig.instance();
        if (config.airRolesMaps != null && config.airRolesMaps.contains(id)) {
            result.add(MapSpecialFeatures.FLY);
        }
        if (config.trapRolesMaps != null && config.trapRolesMaps.contains(id)) {
            result.add(MapSpecialFeatures.TRAP);
        }
        if (config.horseRolesMaps != null && config.horseRolesMaps.contains(id)) {
            result.add(MapSpecialFeatures.HORSE);
        }
        if (config.underwaterRolesMaps != null && config.underwaterRolesMaps.contains(id)) {
            result.add(MapSpecialFeatures.UNDERWATER);
        }
        if (config.maChenXuMaps != null && config.maChenXuMaps.contains(id)) {
            result.add(MapSpecialFeatures.QIYUCUN);
        }
        if (config.labRolesMaps != null && config.labRolesMaps.contains(id)) {
            result.add(MapSpecialFeatures.LAB);
        }
        if (config.peakRolesMaps != null && config.peakRolesMaps.contains(id)) {
            result.add(MapSpecialFeatures.PEAK);
        }
        if (config.siegeRolesMaps != null && config.siegeRolesMaps.contains(id)) {
            result.add(MapSpecialFeatures.SIEGE);
        }
        // 特警地图：只包含特警（大图特性 BIGMAP 由地图自身在 customMapFeatures 里声明，不再由本配置决定）
        if (config.swastMaps != null && config.swastMaps.contains(id)) {
            result.add(MapSpecialFeatures.SWAST);
        }
        if (settings.canJump) {
            result.add(MapSpecialFeatures.CAN_JUMP);
        }
        if (settings.mapStatusBar != null && settings.mapStatusBar != MapStatusBarType.NONE) {
            result.add(MapSpecialFeatures.MAP_STATUS_BAR);
        }
        if (settings.meetingEnabled) {
            result.add(MapSpecialFeatures.MEETING);
            if (settings.meetingVoteEnabled || settings.emergencyMeetingVoteEnabled == TrueFalseResult.TRUE) {
                result.add(MapSpecialFeatures.MEETING_VOTE);
            }
        }
        if (settings.minigameQuestEnabled) {
            result.add(MapSpecialFeatures.MINIGAME_QUEST);
        }
        // 打开圣诞节活动开关的地图自带「圣诞地图」特性标签（与小游戏任务地图同理，无需手动勾选）
        if (settings.christmasEventEnabled) {
            result.add(MapSpecialFeatures.CHRISTMAS);
        }
        if (settings.customMapFeatures != null)
            result.addAll(settings.customMapFeatures);
        return result;
    }

    public boolean canSeeBodyName() {
        return this.bodyNameVisibility;
    };

    public boolean canSeeBodyKiller() {
        return this.bodyKillerVisibility;
    };

    /**
     * 是否是"其它模式"的职业（用于U键职业介绍页面的模式筛选）
     * 其他模式包括：游客、职业待定、超级亡命徒、土块、寻找者等
     * 
     * @return 是否为其他模式职业
     */
    public boolean isOtherModeRole() {
        return this.isOtherModeRole;
    }

    /**
     * 设置是否为"其它模式"的职业
     * 
     * @param isOtherModeRole 是否为其他模式职业
     * @return this
     */
    public SRERole setOtherModeRole(boolean isOtherModeRole) {
        this.isOtherModeRole = isOtherModeRole;
        this.addFlag("inner.other_gamemode");
        return this;
    }

    /**
     * 标记此职业「仅生成在以下模式」的职业（可填多个模式路径或完整 ID）。
     *
     * <p>只做标记与判断，不改变实际刷出逻辑；U 键介绍据此自动生成分类并索引到模式页。
     */
    @Override
    public SRERole setExclusiveModes(String... modes) {
        super.setExclusiveModes(modes);
        return this;
    }

    /** 追加一个「仅生成在以下模式」标记。 */
    @Override
    public SRERole addExclusiveMode(String mode) {
        super.addExclusiveMode(mode);
        return this;
    }

    /**
     * 玩家关闭尸体获取容器时触发
     * 
     * @param player       玩家
     * @param corpseEntity 尸体实体
     * @param container    尸体物品容器
     */
    public void onClosedPlayerBodyChest(Player player, PlayerBodyEntity corpseEntity,
            PlayerBodyEntityContainer container) {
    }

    /**
     * 玩家在容器左键时触发
     * 
     * @param slotId
     * @param button
     * @param clickType
     * @param player
     * @param slots
     * @param rows
     * @param container
     * @return 返回 true 默认逻辑，返回 false 阻止。
     */
    public boolean canGetBodyContent(int slotId, int button, ClickType clickType, Player player,
            PlayerBodyEntityContainer container, int rows, NonNullList<Slot> slots) {
        return canGetBodyItems(player);
    }

    /**
     * 玩家打开玩家尸体容器时触发
     * 
     * @param player
     */
    public void startOpenPlayerBody(Player player) {
    }

    /**
     * 玩家关闭玩家尸体容器时触发
     * 
     * @param player
     */
    public void stopOpenPlayerBody(Player player) {
    }

    /**
     * 打开玩家尸体时可否带走物品
     * 
     * @param player
     * @param container
     * @param slot
     * @param stack
     */
    public boolean canTakePlayerBodyItem(Player player, Container container, int slot, ItemStack stack) {
        return canGetBodyItems(player);
    }

    /**
     * 玩家在打开玩家尸体的时候quickMoveStack时触发。
     * 
     * @param player
     * @param index
     * @return
     */
    public boolean playerBodyQuickMoveStack(Player player, int index) {
        return true;
    }

    /**
     * 当玩家尝试丢弃物品时触发。该回调在物品真正被移除前执行，可用于拦截或自定义丢弃行为。
     * <p>
     * 根据返回值决定后续处理：
     * <ul>
     * <li><b>{@link InteractionResult#PASS}</b> — 使用默认逻辑，正常执行物品丢弃。</li>
     * <li><b>{@link InteractionResult#CONSUME}</b> — 取消本次丢弃行为</li>
     * <li><b>{@link InteractionResult#SUCCESS}</b> — 正常物品丢弃行为</li>
     * <li><b>{@link InteractionResult#FAIL}</b> — 取消本次丢弃行为</li>
     * </ul>
     *
     * @param player 尝试丢弃物品的玩家，不可为 {@code null}
     * @param item   准备丢弃的物品堆
     * @return 控制丢弃行为的交互结果，默认可返回 {@link InteractionResult#PASS}
     */
    public InteractionResult onDropItem(Player player, ItemStack item) {
        return InteractionResult.PASS;
    }

    @Override
    public Component getName() {
        String translationKey = "announcement.star.role." + this.identifier().getPath();
        // if (!Language.getInstance().has(translationKey)) {
        // return Component.translatable("info.screen.role.name.error", translationKey);
        // }
        return Component.translatable(translationKey);
    }

    @Override
    public Component getDescription() {
        var id = this.identifier();
        String path = "info.screen.roleid." + id.getPath();
        if (!Language.getInstance().has(path)) {
            return Component.translatable("info.screen.role.desc.error", path);
        }
        return Component.translatable(path);
    }

    @Override
    public boolean hasSimpleDescription() {
        var id = this.identifier();
        String path = "info.screen.roleid." + id.getPath() + ".simple";
        if (!Language.getInstance().has(path)) {
            return false;
        }
        return true;
    }

    public Component getSimpleDescription() {
        var id = this.identifier();
        String path = "info.screen.roleid." + id.getPath() + ".simple";
        if (!Language.getInstance().has(path) || Language.getInstance().getOrDefault(path, "").isEmpty()) {
            return getDescription();
        }
        return Component.translatable(path);
    }

    public boolean hasOccupationRole() {
        return !this.occupationRoles.isEmpty();
    }

    public boolean hasOccupationedRole() {
        return !this.occupationedRoles.isEmpty();
    }

    public ArrayList<SRERole> getoccupationRoles() {
        return new ArrayList<>(this.occupationRoles);
    }

    public Component getGoal() {
        return Component.translatable("announcement.star.goals." + this.identifier().getPath());
    }

    public SRERole setMoodColor(Color color) {
        this.moodColor = color;
        return this;
    }

    public SRERole setMoodColor(Function<SRERole, Color> func) {
        this.moodColor = func.apply(this);
        return this;
    }

    /**
     * 自定义心情旗帜：让该职业在局内 HUD 与 U 键职业介绍页使用指定路径的旗帜，
     * 而不是按阵营分派的通用旗帜。
     *
     * <p>路径可写成图集 sprite id（如 {@code mypack:hud/mood_hero}）或完整纹理路径
     * （如 {@code mypack:textures/gui/sprites/hud/mood_hero.png}）；资源包按相同路径提供
     * {@code assets/<命名空间>/textures/gui/sprites/<路径>.png} 即可。传入 {@code null} 或空串清除覆盖。
     *
     * @param path 旗帜资源路径，留空表示使用默认的按阵营旗帜
     * @return 当前职业，便于链式调用
     */
    public SRERole setCustomMoodFlag(String path) {
        this.customMoodFlag = path == null ? "" : path.trim();
        return this;
    }

    /** 该职业自定义的心情旗帜路径；空串表示沿用按阵营分派的通用旗帜。 */
    public String getCustomMoodFlag() {
        return customMoodFlag;
    }

    public InstinctType getToggledOffInstinctType() {
        return toggledOffInstinctType;
    }

    public InstinctType getToggledOffBeSeenInstinctType() {
        return toggledOffBeSeenInstinctType;
    }

    public InstinctType getToggledOnInstinctType() {
        return toggledOnInstinctType;
    }

    public InstinctType getToggledOnBeSeenInstinctType() {
        return toggledOnBeSeenInstinctType;
    }

    /**
     * 设置该职业不启用直觉时看别人的高亮类型
     * 
     * @param type 默认 {@link InstinctType#DEFAULT} 自动判断
     * @return
     */
    public SRERole setToggledOffInstinctType(@NotNull InstinctType type) {
        this.toggledOffInstinctType = type;
        return this;
    }

    /**
     * 设置该职业启用直觉时看别人的高亮类型
     * 
     * @param type 默认 {@link InstinctType#DEFAULT} 自动判断
     * @return
     */
    public SRERole setToggledOnInstinctType(@NotNull InstinctType type) {
        this.toggledOnInstinctType = type;
        return this;
    }

    /**
     * 设置看别人的高亮
     * 
     * @param off 关闭直觉时
     * @param on  开启直觉时
     * @return
     */
    public SRERole setInstinctType(@NotNull InstinctType off, @NotNull InstinctType on) {
        this.toggledOffInstinctType = off;
        this.toggledOnInstinctType = on;
        return this;
    }

    /**
     * 设置看别人的高亮
     * 
     * @param type
     * @return
     */
    public SRERole setAllInstinctType(@NotNull InstinctType type) {
        this.toggledOffInstinctType = type;
        this.toggledOnInstinctType = type;
        return this;
    }

    /**
     * 设置被别人看的高亮
     * 
     * @param type
     * @return
     */
    public SRERole setAllBeSeenInstinctType(@NotNull InstinctType type) {
        this.toggledOffBeSeenInstinctType = type;
        this.toggledOnBeSeenInstinctType = type;
        return this;
    }

    /**
     * 设置被别人看的高亮
     * 
     * @param off 别人关闭直觉时
     * @param on  别人开启直觉时
     * @return
     */
    public SRERole setBeSeenInstinctType(@NotNull InstinctType off, @NotNull InstinctType on) {
        this.toggledOffBeSeenInstinctType = off;
        this.toggledOnBeSeenInstinctType = on;
        return this;
    }

    /**
     * 设置别人不启用直觉时看该职业的高亮类型
     * 
     * @param type 默认 {@link InstinctType#DEFAULT} 自动判断
     * @return
     */
    public SRERole setToggledOffBeSeenInstinctType(@NotNull InstinctType type) {
        this.toggledOffBeSeenInstinctType = type;
        return this;
    }

    /**
     * 设置别人不启用直觉时看该职业的高亮类型
     * 
     * @param type 默认 {@link InstinctType#DEFAULT} 自动判断
     * @return
     */
    public SRERole setToggledOnBeSeenInstinctType(@NotNull InstinctType type) {
        this.toggledOnBeSeenInstinctType = type;
        return this;
    }

    // ---------- 通用能力标识 ----------

    /** 设置该职业是否免疫环境致死（窒息、冰冻、干渴、饥饿、溺水等） */
    public SRERole setEnvironmentalImmunity(boolean immune) {
        this.environmentalImmunity = immune;
        return this;
    }

    public boolean hasEnvironmentalImmunity() {
        return environmentalImmunity;
    }

    /** 设置该职业是否能用弓/弩和箭杀人 */
    public SRERole setCanKillWithBowAndCrossbow(boolean can) {
        this.canKillWithBowAndCrossbow = can;
        return this;
    }

    public boolean canKillWithBowAndCrossbow() {
        return canKillWithBowAndCrossbow;
    }

    /** 设置该职业是否无法用刀左键击退/攻击人 */
    public SRERole setCannotKnifeLeftClick(boolean cannot) {
        this.cannotKnifeLeftClick = cannot;
        return this;
    }

    public boolean cannotKnifeLeftClick() {
        return cannotKnifeLeftClick;
    }

    /** 设置该职业是否能用三叉戟（忠诚/激流）杀人 */
    public SRERole setCanKillWithTrident(boolean can) {
        this.canKillWithTrident = can;
        return this;
    }

    public boolean canKillWithTrident() {
        return canKillWithTrident;
    }

    /** 设置该职业是否能用特殊原版武器（Dream 铁斧/钻石剑/重锤）削减他人虚拟血量 */
    public SRERole setCanUseSpVanillaWeapon(boolean can) {
        this.canUseSpVanillaWeapon = can;
        return this;
    }

    public boolean canUseSpVanillaWeapon() {
        return canUseSpVanillaWeapon;
    }

    // ---------- 任务奖励（完成 N 个任务给予物品，一局最多触发 M 次，物品可设置多个） ----------
    protected int taskRewardCount = 0; // 需要完成的任务数
    protected final List<ItemStack> taskRewardItems = new ArrayList<>(); // 奖励物品（可多个）
    protected int taskRewardMaxTriggers = 1; // 一局最多触发次数
    protected String taskRewardMessageKey = "message.sre.task_reward_received"; // 奖励提示翻译键
    protected boolean taskRewardSilent = false; // 触发时不向玩家弹提示（如每任务给物品的厨师）

    /**
     * 完成几个任务给予什么物品、一局触发几次（物品可以设置多个）。
     *
     * @param taskCount   需要完成的任务数
     * @param maxTriggers 一局最多触发次数；传 {@code -1} 表示不限次数（每达到 taskCount 就发放一次）
     * @param items       给予的物品（可多个）
     */
    public SRERole setTaskReward(int taskCount, int maxTriggers, ItemStack... items) {
        this.taskRewardCount = taskCount;
        this.taskRewardMaxTriggers = maxTriggers;
        this.taskRewardItems.clear();
        for (ItemStack item : items) {
            if (item != null && !item.isEmpty())
                this.taskRewardItems.add(item.copy());
        }
        return this;
    }

    /** 设置任务奖励触发时向玩家展示的提示翻译键 */
    public SRERole setTaskRewardMessage(String translationKey) {
        this.taskRewardMessageKey = translationKey;
        return this;
    }

    /** 设置任务奖励触发时是否静默（不弹提示，用于每任务给物品等高频触发场景） */
    public SRERole setTaskRewardSilent(boolean silent) {
        this.taskRewardSilent = silent;
        return this;
    }

    public int getTaskRewardCount() {
        return taskRewardCount;
    }

    public List<ItemStack> getTaskRewardItems() {
        return Collections.unmodifiableList(taskRewardItems);
    }

    public int getTaskRewardMaxTriggers() {
        return taskRewardMaxTriggers;
    }

    /** 玩家本局是否已至少触发过一次任务奖励 */
    public boolean hasReceivedTaskReward(UUID playerUuid) {
        for (int i = 1; i <= taskRewardMaxTriggers; i++) {
            if (hasTaskRewardTriggered(playerUuid, identifier, i))
                return true;
        }
        return false;
    }

    // ---------- 杀手同伙可见性机制（能否被其它职业的 screen 看到杀手同伙） ----------
    protected boolean killerTeammateVisibilityOverride = false; // 是否启用该机制
    protected boolean canBeSeenAsKillerTeammate = true; // 能否被看到杀手同伙

    /**
     * 杀手同伙可见性机制。
     *
     * @param enabled   是否启用该机制
     * @param canBeSeen true = 会被其它职业的 screen 看到杀手同伙（如魔术师）；
     *                  false = 不会被看到杀手同伙（如迷失杀手）
     */
    public SRERole setKillerTeammateScreenVisibility(boolean enabled, boolean canBeSeen) {
        this.killerTeammateVisibilityOverride = enabled;
        this.canBeSeenAsKillerTeammate = canBeSeen;
        return this;
    }

    public boolean hasKillerTeammateVisibilityOverride() {
        return killerTeammateVisibilityOverride;
    }

    public boolean canBeSeenAsKillerTeammate() {
        return canBeSeenAsKillerTeammate;
    }

    // ---------- 被靠近查看时隐藏身份与杀手同伙 ----------
    protected boolean hideRoleInfoWhenSeen = false;

    /** 别人靠近查看该职业时，不显示其杀手同伙与职业身份信息（如迷失杀手） */
    public SRERole setHideRoleInfoWhenSeen(boolean hide) {
        this.hideRoleInfoWhenSeen = hide;
        return this;
    }

    public boolean isHideRoleInfoWhenSeen() {
        return hideRoleInfoWhenSeen;
    }

    // ---------- 不具有金币系统 ----------
    protected boolean noCoinSystem = false;

    /** 该职业不拥有金币，金币数始终为 0 */
    public SRERole setNoCoinSystem(boolean noCoin) {
        this.noCoinSystem = noCoin;
        return this;
    }

    public boolean hasNoCoinSystem() {
        return noCoinSystem;
    }

    // ---------- 免疫摔落致死 ----------
    protected boolean fallDamageImmune = false;

    /** 该职业不会因高度限制 / 摔落伤害而死 */
    public SRERole setFallDamageImmune(boolean immune) {
        this.fallDamageImmune = immune;
        return this;
    }

    public boolean isFallDamageImmune() {
        return fallDamageImmune;
    }

    // ---------- 摔落致死高度覆盖 ----------
    /** 该职业专属的摔落致死高度（格）；null = 跟随地图的 fallToDeathHeight 设置 */
    protected Integer fallToDeathHeightOverride = null;

    /**
     * 设置该职业专属的摔落致死高度：摔落距离达到该值即判死。
     * 优先级高于地图的 {@code fallToDeathHeight}；传 {@code null} 恢复跟随地图设置。
     * 「是否会被摔死」本身仍由 {@link #isFallDamageImmune()} 与 {@link #onFallOnGround} 决定。
     */
    public SRERole setFallToDeathHeightOverride(Integer height) {
        this.fallToDeathHeightOverride = height;
        return this;
    }

    /** 获取该职业专属的摔落致死高度；{@code null} = 跟随地图设置。 */
    public Integer getFallToDeathHeightOverride() {
        return fallToDeathHeightOverride;
    }

    // ---------- 免疫黑暗死亡（地图配置：在黑暗中待多少秒会死亡） ----------
    protected boolean darknessImmune = false;

    /** 该职业免疫地图配置中设置的「在黑暗中待多少秒会死亡」机制 */
    public SRERole setDarknessImmune(boolean immune) {
        this.darknessImmune = immune;
        return this;
    }

    public boolean isDarknessImmune() {
        return darknessImmune;
    }

    /** 该职业杀人后是否可以获得基础金币奖励 */
    public SRERole setCanEarnKillerCoinAwardsFromKills(boolean cannot) {
        this.canEarnKillerCoinAwardsFromKills = cannot;
        return this;
    }

    public boolean canEarnKillerCoinAwardsFromKills() {
        return canEarnKillerCoinAwardsFromKills;
    }

    /**
     * 设置该职业击杀玩家获得的金币数（默认 0 = 无此奖励）。
     * 杀手会在此基础上获得更多金币。
     * 在击杀事件中调用 {@link #grantKillCoin(ServerPlayer)} 发放。
     */
    public SRERole setKillExtraCoinAwards(int coin) {
        this.killCoin = coin;
        return this;
    }

    public int getKillCoinExtraAwards() {
        return killCoin;
    }

    /**
     * 击杀玩家时调用，发放该职业配置的击杀金币（{@link #getKillCoinExtraAwards()}）。
     * <p>
     * 杀手会在杀手奖励基础上额外发放金币。
     */
    public void grantKillCoin(Player killer) {
        if (killCoin > 0) {
            // 金币账本：职业击杀额外金币（击杀玩家收入）
            org.agmas.noellesroles.game.economy.MoneyFlow.recordIncome(killer,
                    org.agmas.noellesroles.game.economy.MoneyFlow.IncomeType.KILL, killCoin);
            SREPlayerShopComponent.KEY.get(killer).addToBalance(killCoin);
        }
    }

    /** 设置该职业的初始金币数（-1 = 不覆盖默认值） */
    public SRERole setInitialCoinCount(int coins) {
        this.initialCoinCount = coins;
        return this;
    }

    public int getInitialCoinCount() {
        return initialCoinCount;
    }

    public enum MoodType {
        NONE, REAL, FAKE
    }

    public void onDrink(Player p, ItemStack item) {
    }

    public void onEat(Player p, ItemStack item) {
    }

    /**
     * 小脑（误杀）豁免：该职业作为「受害者」时，队友误杀它是否跳过小脑惩罚。
     * <p>
     * {@code true} = 豁免（击杀者不受罚，杀手 / 中立默认如此）；
     * {@code false} = 不豁免，击杀者会因误杀平民而亡（平民默认如此）。
     * 判定入口见 {@code XiaoNaoHandler}。
     */
    public boolean canBeXiaonao(Player victim, Player killer, ResourceLocation deathReason) {
        return canBeXiaonao;
    }

    /**
     * 小脑（误杀）豁免：该职业作为「击杀者」误杀同阵营时的处理。
     * <p>
     * {@code true} = 豁免（不会因误杀队友而亡）；{@code false} = 不豁免（会因误杀平民而亡）。
     */
    public boolean canXiaonao(Player victim, Player killer, ResourceLocation deathReason) {
        return canXiaonao;
    }

    /** 设置误杀同阵营时是否豁免小脑惩罚（见 {@link #canXiaonao}）。 */
    public SRERole setCanXiaonao(boolean flag) {
        canXiaonao = flag;
        return this;
    }

    /** 设置被队友误杀时是否豁免小脑惩罚（见 {@link #canBeXiaonao}）。 */
    public SRERole setCanBeXiaonao(boolean flag) {
        canBeXiaonao = flag;
        return this;
    }

    /**
     * 杀手阵营获胜时该职业是否一同获胜。
     * <p>
     * <b>只看真实阵营</b>：刻意使用 {@link #isActualKillerTeam()} 而不是判定层的
     * {@link #isKillerTeam()} / {@link #isJudgedAsKillerTeam()}，
     * 所以隐藏身份为杀手阵营的职业（魔术师）在杀手获胜时<b>不算</b>胜利。
     */
    public boolean winWithKiller() {
        return this.isActualKillerTeam();
    }

    /**
     * 好人（乘客）阵营获胜时该职业是否一同获胜。
     * <p>
     * <b>只看真实阵营</b>：隐藏身份团队（{@link #setHiddenTeam(RoleTeam.Team)}）不参与判断。
     */
    public boolean winWithInnocent() {
        return this.isNeutralForInnocent() || this.isInnocent();
    }

    public SRERole setCanIncreaseSurvivingInnocents(boolean flag) {
        this.canIncreaseSurvivingInnocents = flag;
        return this;
    }

    public SRERole setCanIncreaseSurvivingKillers(boolean flag) {
        this.canIncreaseSurvivingKillers = flag;
        return this;
    }

    public boolean canIncreaseSurvivingInnocents() {
        return this.canIncreaseSurvivingInnocents;
    }

    public boolean canIncreaseSurvivingKillers() {
        return this.canIncreaseSurvivingKillers;
    }

    /**
     * 该职业是否「不计入其它职业胜利结算」。
     *
     * <p>开启后，其它职业判定独立胜利 / 只剩自己等条件时不统计该职业的存活，
     * 即其它职业无需击杀该职业即可完成结算；该职业自身的胜利判定不受影响。
     */
    public boolean isNotCountedInOtherRoleVictory() {
        return this.notCountedInOtherRoleVictory;
    }

    /**
     * 查询具体玩家当前是否应从其它独立中立职业的胜利判断中排除。
     * 角色可重写此方法以支持按状态动态排除。
     */
    public boolean isExcludedFromOtherRoleVictory(Player player) {
        return this.notCountedInOtherRoleVictory;
    }

    /**
     * 标记该职业「不计入其它职业胜利结算」。
     *
     * @param flag 是否不计入其它职业胜利结算
     * @return this
     */
    public SRERole setNotCountedInOtherRoleVictory(boolean flag) {
        this.notCountedInOtherRoleVictory = flag;
        return this;
    }

    /**
     * 声明该职业在选角界面上要完全按哪个职业展示（展示替身）。
     *
     * <p>
     * 适用于「开局先以另一个职业身份潜伏」的特殊职业，例如迷航者：抽到迷航者的玩家开局是带「迷途」修饰符的
     * 船长，所以它在选角界面上必须与一名普通船长无异，不能出现自己的职业名，也不能显示成「随机 / 隐藏职业」。
     *
     * <p>
     * <b>只影响展示</b>：职业池构成、杀手 / 平民 / 中立名额、互斥与绑定生成、阵营卡判定、轮选调整阶段的职业取舍
     * 与胜负结算仍然使用本职业本身。选角界面的构建与渲染统一通过
     * {@link io.wifi.starrailexpress.api.RoleDisplayDisguise#display(SRERole)} 取展示职业。
     *
     * @param alias 展示替身职业（传 {@code null} 或自身表示不设替身）
     * @return this
     */
    public SRERole setDisplayAliasRole(SRERole alias) {
        this.displayAliasRole = alias == this ? null : alias;
        return this;
    }

    /** 取展示替身职业；未设置时返回 {@code null}。 */
    public SRERole getDisplayAliasRole() {
        return this.displayAliasRole;
    }

    /**
     * 查询玩家当前职业是否标记了「不计入其它职业胜利结算」，供胜负结算统一调用。
     *
     * @param player 玩家
     * @return 是否不计入
     */
    public static boolean isVictoryCountExcluded(Player player) {
        return VictoryExclusionApi.isExcluded(player);
    }

    public boolean isHiddenForRoleRotation() {
        return this.isFlag("inner.role_rotation.hidden");
    }

    /**
     * 玩家摔落到地面时触发（服务端，且仅对存活、非创造 / 旁观的玩家生效）。
     * <p>
     * 返回值优先级高于 {@link #isFallDamageImmune()}：即使本职业免疫摔落致死，这里返回
     * {@link TrueFalseResult#TRUE} 仍会判死。
     * <p>
     * 根据返回值决定后续行为：
     * <ul>
     * <li><b>{@link TrueFalseResult#TRUE}</b> — 判定为摔死（{@code fall_damage} 死因）</li>
     * <li><b>{@link TrueFalseResult#FALSE}</b> — 判定不摔死，并连同原版落地伤害一起取消</li>
     * <li><b>{@link TrueFalseResult#PASS}</b> — 不做判断，交给
     * {@link #isFallDamageImmune()} 与地图的
     * {@code fallToDeathHeight} 设置</li>
     * </ul>
     *
     * @param player     落地的玩家，不可为 {@code null}
     * @param y          落地时的 y 坐标
     * @param onGround   是否已经落地；当前唯一调用点位于落地分支内，恒为 {@code true}
     * @param blockState 落地所踩方块的状态
     * @param blockPos   落地所踩方块的位置
     * @return 本职业的摔落裁决
     */
    public TrueFalseResult onFallOnGround(ServerPlayer player, double y, boolean onGround, BlockState blockState,
            BlockPos blockPos) {
        return TrueFalseResult.PASS;
    }

    /**
     * 是否会被摔死：合并 {@link #onFallOnGround} 与 {@link #isFallDamageImmune()} 后的最终裁决。
     * <p>
     * 判定顺序为 {@link #onFallOnGround}（返回 {@code TRUE} / {@code FALSE} 即直接采纳）→
     * {@link #isFallDamageImmune()}（免疫时不判死）→ {@link TrueFalseResult#PASS}（交给地图设置）。
     * 判定逻辑固定在本方法内，所以是 {@code final}：要改判定请覆写 {@link #onFallOnGround}
     * 或调用 {@link #setFallDamageImmune(boolean)}。
     *
     * @param player     落地的玩家，不可为 {@code null}
     * @param y          落地时的 y 坐标
     * @param onGround   是否已经落地；当前唯一调用点位于落地分支内，恒为 {@code true}
     * @param blockState 落地所踩方块的状态
     * @param blockPos   落地所踩方块的位置
     * @return 最终摔落裁决：
     *         <ul>
     *         <li><b>{@link TrueFalseResult#TRUE}</b> — 判定为摔死（{@code fall_damage}
     *         死因）</li>
     *         <li><b>{@link TrueFalseResult#FALSE}</b> — 判定不摔死，并连同原版落地伤害一起取消</li>
     *         <li><b>{@link TrueFalseResult#PASS}</b> — 走地图设置判断</li>
     *         </ul>
     */
    public final TrueFalseResult allowFallToDeathInner(ServerPlayer player, double y, boolean onGround,
            BlockState blockState,
            BlockPos blockPos) {
        var result = onFallOnGround(player, y, onGround, blockState, blockPos);
        if (result != null && result.isTrue())
            return TrueFalseResult.TRUE;
        if (result != null && result.isFalse())
            return TrueFalseResult.FALSE;
        if (isFallDamageImmune())
            return TrueFalseResult.FALSE;
        return TrueFalseResult.PASS;
    }

    public HashSet<SREModifier> getBoundModifiers() {
        return this.boundModifiers;
    }

    public void removeBoundModifier(SREModifier m) {
        this.boundModifiers.remove(m);
        m.boundRoles.remove(this);
    }

    public void addBoundModifier(SREModifier m) {
        this.boundModifiers.add(m);
        m.boundRoles.add(this);
    }
}
