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

package io.wifi.starrailexpress.customrole;

import com.google.gson.annotations.SerializedName;
import java.util.ArrayList;
import java.util.List;

/**
 * 单个自定义职业的完整配置数据模型
 */
public class CustomRoleData {
    // ============ 职业基础定义 ============
    @SerializedName("englishId")
    public String englishId = "";

    /** 来源标记（如 {@code world} 或 {@code datapack:<pack>/<path>}）。 */
    @SerializedName("sourcePack")
    public String sourcePack = "";

    @SerializedName("displayName")
    public String displayName = "";

    @SerializedName("goals")
    public String goals = "";

    /** 详细介绍：U 键介绍页「详细介绍」页签展示的正文（支持 {@code \n} 换行）。 */
    @SerializedName("description")
    public String description = "";

    /**
     * 简单介绍：U 键介绍页简介（「简单介绍」栏）与多数速览场景展示的文本（支持 {@code \n} 换行）。
     * 留空时自动使用 {@link #description}（详细介绍）的文本。
     */
    @SerializedName("simpleDescription")
    public String simpleDescription = "";

    /** 故事：U 键介绍页「小故事」页签展示的背景故事（支持 {@code \n} 换行）。 */
    @SerializedName("story")
    public String story = "";

    /**
     * 自定义标签（可多个）。
     *
     * <p>
     * 加载时逐条挂到运行时职业的 flags 上（{@code FlagUtils.applyCustomFlags}），介绍页的分类筛选
     * 就能按这些标签过滤；{@code inner.*} 前缀的标签仍然具备其语义（禁用、其它模式专用等）。
     * 没有对应翻译的标签显示成「大写下划线转空格」的原文。
     */
    @SerializedName("tags")
    public List<String> tags = new ArrayList<>();

    @SerializedName("initialEffects")
    public List<EffectEntry> initialEffects = new ArrayList<>();

    @SerializedName("colorR")
    public int colorR = 255;
    @SerializedName("colorG")
    public int colorG = 255;
    @SerializedName("colorB")
    public int colorB = 255;

    @SerializedName("isInnocent")
    public boolean isInnocent = true;

    @SerializedName("canUseKiller")
    public boolean canUseKiller = false;

    @SerializedName("moodType")
    public String moodType = "REAL";

    /** 自定义心情旗帜资源路径，留空时按阵营使用通用旗帜；对应 {@code SRERole#setCustomMoodFlag}。 */
    @SerializedName("customMoodFlag")
    public String customMoodFlag = "";

    /**
     * 是否为「测试中职业」：标记后 U 键职业介绍页会在职业名左侧显示红色「(测试中职业)」，
     * 并自动挂上「测试中职业」标签；对应 {@code TestRoleHelper#markAsTestRole}。
     */
    @SerializedName("testRole")
    public boolean testRole = false;

    /** 隐藏阵营：空串表示使用真实阵营；否则为 INNOCENT / KILLER / NEUTRAL，对应 {@code SRERole#setHiddenTeam}。 */
    @SerializedName("hiddenTeam")
    public String hiddenTeam = "";

    /** 该职业不参与其它职业胜利条件的存活人数计数；对应 {@code SRERole#setNotCountedInOtherRoleVictory}。 */
    @SerializedName("notCountedInOtherRoleVictory")
    public boolean notCountedInOtherRoleVictory = false;

    /** 该职业的心情值(san)上限，默认 1.0；对应 {@code SRERole#setMaxMood}。 */
    @SerializedName("moodMax")
    public float moodMax = 1.0f;

    @SerializedName("sprintMultiplier")
    public double sprintMultiplier = 1.0;

    @SerializedName("infiniteSprint")
    public boolean infiniteSprint = false;

    @SerializedName("canSeeTime")
    public boolean canSeeTime = false;

    // ============ 职业高级定义 ============
    @SerializedName("canSeeCoin")
    public boolean canSeeCoin = true;

    @SerializedName("canUseInstinct")
    public boolean canUseInstinct = false;

    @SerializedName("ableToPickUpRevolver")
    public Boolean ableToPickUpRevolver = null;

    @SerializedName("setNeutrals")
    public Boolean setNeutrals = null;

    @SerializedName("setNeutralForKiller")
    public Boolean setNeutralForKiller = null;

    @SerializedName("setVigilanteTeam")
    public Boolean setVigilanteTeam = null;

    @SerializedName("canSeeTeammateKiller")
    public Boolean canSeeTeammateKiller = null;

    @SerializedName("occupiedRoleCount")
    public int occupiedRoleCount = 1;

    @SerializedName("maxCount")
    public int maxCount = 1;

    @SerializedName("canAutoAddMoney")
    public Boolean canAutoAddMoney = null;

    /** 是否拥有被动游戏币收入（自然增长游戏币），对应 {@code SRERole#setCanAutoAddMiniGameToken}。 */
    @SerializedName("canAutoAddMiniGameToken")
    public Boolean canAutoAddMiniGameToken = null;

    /** 是否可攀爬（爬墙），对应 {@code SRERole#setCanClimbWalls}。 */
    @SerializedName("canClimbWalls")
    public Boolean canClimbWalls = null;

    /** 可取用手铐（取下他人手铐），对应 {@code SRERole#setCanUncuffOthers}。 */
    @SerializedName("canUncuffOthers")
    public Boolean canUncuffOthers = null;

    @SerializedName("canBeRandomedByOtherRoles")
    public boolean canBeRandomedByOtherRoles = true;

    @SerializedName("canIgnoreBlackout")
    public Boolean canIgnoreBlackout = null;

    @SerializedName("canSeeBodyItems")
    public Boolean canSeeBodyItems = null;

    @SerializedName("canSeeBodyRoleInfo")
    public Boolean canSeeBodyRoleInfo = null;

    @SerializedName("canSeeBodyDeathReason")
    public Boolean canSeeBodyDeathReason = null;

    @SerializedName("canSeeBodyKiller")
    public Boolean canSeeBodyKiller = null;

    // ============ 职业通用属性补全（原 srerole 暴露、工具此前缺失） ============
    @SerializedName("neutralForInnocent")
    public Boolean neutralForInnocent = null;

    /**
     * 是否为「特殊中立」：既不属于偏好中立、也不是杀手方中立 / 事件中立的中立归类。
     * 默认 false（与角色默认的「未标记特殊中立」一致）。
     */
    @SerializedName("specialNeutral")
    public Boolean specialNeutral = false;

    @SerializedName("canSeeBodyName")
    public Boolean canSeeBodyName = null;

    @SerializedName("canUseSkillWhileSpectator")
    public Boolean canUseSkillWhileSpectator = null;

    @SerializedName("mafiaTeam")
    public Boolean mafiaTeam = null;

    @SerializedName("canBePoisoned")
    public Boolean canBePoisoned = null;

    @SerializedName("hiddenForRoleRotation")
    public Boolean hiddenForRoleRotation = null;

    /**
     * 选角界面「展示替身」：填一个职业的名称或 id（只能填一个）。
     * 本职业在职业轮选 / 志愿海选 / 志愿模式 / 轮抽与暗牌自选等选角界面上会完全按该职业展示
     * （名字、颜色、阵营、简介都取替身职业的）；只影响展示，职业池、名额、互斥与胜负判定仍按本职业。
     */
    @SerializedName("displayAliasRole")
    public String displayAliasRole = "";

    @SerializedName("specialMapRole")
    public String specialMapRole = "ALL";

    @SerializedName("specialVigilante")
    public Boolean specialVigilante = null;

    @SerializedName("refreshableSpecialVigilante")
    public Boolean refreshableSpecialVigilante = null;

    @SerializedName("refreshableSpecialVigilanteChance")
    public int refreshableSpecialVigilanteChance = 0;

    @SerializedName("canJumpManhole")
    public Boolean canJumpManhole = null;

    @SerializedName("canAcrossFog")
    public Boolean canAcrossFog = null;

    @SerializedName("canUseSabotage")
    public Boolean canUseSabotage = null;

    @SerializedName("defaultEnableMaxPlayerCount")
    public int defaultEnableMaxPlayerCount = -1;

    // ============ 独立胜利选项 (仅中立 && !setNeutralForKiller 时可用) ============
    @SerializedName("enableCustomWin")
    public boolean enableCustomWin = false;

    @SerializedName("customWinTitle")
    public String customWinTitle = "";

    @SerializedName("customWinSubtitle")
    public String customWinSubtitle = "";

    @SerializedName("customWinSurviveToLast")
    public boolean customWinSurviveToLast = false;

    /**
     * 「存活到最后」独立胜利的细分模式（取代旧的布尔开关 {@link #customWinSurviveToLast}）：
     * <ul>
     * <li>{@code ""}（空）= 关闭</li>
     * <li>{@code INNOCENT} = 存活到最后顶替平民获胜：平民获胜 / 时间耗尽时，改判为本职业独立胜利；不影响杀手获胜</li>
     * <li>{@code KILLER} = 存活到最后顶替杀手获胜：杀手获胜时，改判为本职业独立胜利；不影响平民获胜</li>
     * <li>{@code BOTH} = 存活到最后顶替双方获胜：平民获胜 / 时间耗尽 / 杀手获胜时，均改判为本职业独立胜利</li>
     * </ul>
     * 为空时会回退到旧字段（{@code customWinSurviveToLast == true} 等价于 {@code BOTH}）。
     * 该条件不会「拖延 / 阻止」游戏正常结束。
     */
    @SerializedName("customWinSurviveToLastMode")
    public String customWinSurviveToLastMode = "";

    @SerializedName("customWinLastAlive")
    public boolean customWinLastAlive = false;

    @SerializedName("customWinLastWithRoles")
    public List<String> customWinLastWithRoles = new ArrayList<>();

    /**
     * 「只剩自己和指定职业时获胜」中指定职业是否需要存活。默认 {@code true}（需要存活，原行为）。
     * 设为 {@code false} 时指定职业无需存活——指定职业全灭、场上只剩自己时也能取得该独立胜利。
     */
    @SerializedName("customWinLastWithRolesNeedAlive")
    public boolean customWinLastWithRolesNeedAlive = true;

    @SerializedName("customWinTagSleep")
    public String customWinTagSleep = "";

    @SerializedName("customWinHeldItem")
    public String customWinHeldItem = "";

    // ============ 跟随获胜（任何职业均可配置，不要求中立 / 独立胜利中立） ============
    /** 是否启用跟随获胜。启用后结算时按跟随条件与跟随目标改判个人胜负。 */
    @SerializedName("enableFollowWin")
    public boolean enableFollowWin = false;

    /**
     * 跟随条件：
     * <ul>
     * <li>{@code UNCONDITIONAL} 无条件跟随（默认）</li>
     * <li>{@code SURVIVE_TO_END} 存活到最后：结算时该职业玩家必须存活，否则失败</li>
     * <li>{@code NEAR_FACTION} 在该阵营玩家周围：周围 6 格内需有该阵营的存活玩家（黑白同款条件）</li>
     * </ul>
     */
    @SerializedName("followWinCondition")
    public String followWinCondition = "UNCONDITIONAL";

    /**
     * 跟随阵营：
     * <ul>
     * <li>{@code NONE} 不设置（默认）</li>
     * <li>{@code FINAL_EXCL_NEUTRAL} 最终结算阵营（不含中立）：平民获胜 / 时间耗尽 / 杀手获胜</li>
     * <li>{@code FINAL_INCL_NEUTRAL} 最终结算阵营（含中立）：任何职业胜利，只要还活着就算胜利</li>
     * <li>{@code INNOCENT_ONLY} 仅平民：仅跟随平民获胜和时间耗尽获胜</li>
     * <li>{@code KILLER_ONLY} 仅杀手：仅跟随杀手获胜</li>
     * </ul>
     */
    @SerializedName("followWinFaction")
    public String followWinFaction = "NONE";

    /** 跟随特定职业：填职业 id（支持 {@code 命名空间:路径} 或仅路径），该职业获胜则跟随获胜。为空不启用。 */
    @SerializedName("followWinRoleId")
    public String followWinRoleId = "";

    /** 跟随带特定修饰符的玩家获胜：填修饰符 id，带有该修饰符的玩家获胜则跟随获胜。为空不启用。 */
    @SerializedName("followWinModifierId")
    public String followWinModifierId = "";

    // ============ 职业能力选项 ============
    @SerializedName("initialItems")
    public List<InitialItemEntry> initialItems = new ArrayList<>();

    // --- 旧版直觉系统（已废弃，保留向下兼容；优先使用 instinctModes） ---
    @SerializedName("instinctSameColorFrame")
    public boolean instinctSameColorFrame = false;

    @SerializedName("instinctMaxRange")
    public String instinctMaxRange = "*";

    @SerializedName("instinctBeSeenMaxRange")
    public String instinctBeSeenMaxRange = "*"; // 旧版：被别人透视（beSeen）的最大距离（格数），"*" 表示无限

    @SerializedName("instinctUnlimitedTeammate")
    public boolean instinctUnlimitedTeammate = false;

    @SerializedName("instinctNightVision")
    public Boolean instinctNightVision = null;

    // --- 新版直觉系统：支持多种模式切换 ---
    // 每个模式包含「看别人」和「被别人看」两套配置，外加范围和队友限制
    @SerializedName("instinctModes")
    public List<InstinctModeData> instinctModes = new ArrayList<>();

    @SerializedName("enableAbility")
    public boolean enableAbility = false;

    @SerializedName("abilitySkillCommands")
    public List<String> abilitySkillCommands = new ArrayList<>();

    @SerializedName("abilityCooldownSeconds")
    public int abilityCooldownSeconds = 30;

    @SerializedName("abilityInitialCooldownSeconds")
    public int abilityInitialCooldownSeconds = 0;

    @SerializedName("abilityDelayedCommands")
    public List<String> abilityDelayedCommands = new ArrayList<>();

    @SerializedName("abilityDelaySeconds")
    public int abilityDelaySeconds = 0;

    // ============ 游戏结束自动执行指令 ============
    @SerializedName("gameEndCommands")
    public List<String> gameEndCommands = new ArrayList<>();

    // ============ 生命周期 / 事件触发指令 ============
    @SerializedName("onStartCommands")
    public List<String> onStartCommands = new ArrayList<>();

    @SerializedName("onKillCommands")
    public List<String> onKillCommands = new ArrayList<>();

    @SerializedName("onDeathCommands")
    public List<String> onDeathCommands = new ArrayList<>();

    @SerializedName("onTaskFinishCommands")
    public List<String> onTaskFinishCommands = new ArrayList<>();

    @SerializedName("passiveTickInterval")
    public int passiveTickInterval = 0;

    @SerializedName("passiveTickCommands")
    public List<String> passiveTickCommands = new ArrayList<>();

    @SerializedName("enableRightClickPlayer")
    public boolean enableRightClickPlayer = false;

    @SerializedName("rightClickPlayerCooldownTicks")
    public int rightClickPlayerCooldownTicks = 100;

    @SerializedName("rightClickPlayerMaxRange")
    public double rightClickPlayerMaxRange = 4.0D;

    @SerializedName("rightClickPlayerCommands")
    public List<String> rightClickPlayerCommands = new ArrayList<>();

    // ============ 击杀 / 尸体 / 属性与额外虚拟血量 ============
    @SerializedName("killHealMood")
    public float killHealMood = 0.0F;

    @SerializedName("killResetSkillCooldown")
    public boolean killResetSkillCooldown = false;

    @SerializedName("killReduceCooldownSeconds")
    public int killReduceCooldownSeconds = 0;

    @SerializedName("vaporizeKilledBody")
    public boolean vaporizeKilledBody = false;

    @SerializedName("vaporizeOwnBodyOnDeath")
    public boolean vaporizeOwnBodyOnDeath = false;

    @SerializedName("canGetBodyItems")
    public Boolean canGetBodyItems = null;

    @SerializedName("playerScale")
    public double playerScale = 1.0D;

    @SerializedName("movementSpeedMultiplier")
    public double movementSpeedMultiplier = 1.0D;

    @SerializedName("jumpStrengthMultiplier")
    public double jumpStrengthMultiplier = 1.0D;

    @SerializedName("bonusVirtualMaxHealth")
    public int bonusVirtualMaxHealth = 0;

    // ============ 单技能附加消耗与限制（会向有效技能列表同步） ============
    @SerializedName("abilityCostCoins")
    public int abilityCostCoins = 0;

    @SerializedName("abilityCostMood")
    public float abilityCostMood = 0.0F;

    @SerializedName("abilityMaxUsesPerRound")
    public int abilityMaxUsesPerRound = -1;

    @SerializedName("abilityCastSound")
    public String abilityCastSound = "";

    @SerializedName("abilityFunctionId")
    public String abilityFunctionId = "";

    @SerializedName("abilityDelayedFunctionId")
    public String abilityDelayedFunctionId = "";

    @SerializedName("abilityRequireTarget")
    public boolean abilityRequireTarget = false;

    @SerializedName("abilityMaxTargetRange")
    public double abilityMaxTargetRange = 12.0D;

    @SerializedName("abilityRequireSneak")
    public boolean abilityRequireSneak = false;

    @SerializedName("abilityToggleable")
    public boolean abilityToggleable = false;

    @SerializedName("abilityToggleOffCommands")
    public List<String> abilityToggleOffCommands = new ArrayList<>();

    @SerializedName("abilityToggleOffFunctionId")
    public String abilityToggleOffFunctionId = "";

    @SerializedName("abilityAnnounceCast")
    public boolean abilityAnnounceCast = false;

    @SerializedName("abilityCastParticle")
    public String abilityCastParticle = "";

    @SerializedName("abilityCastParticleCount")
    public int abilityCastParticleCount = 16;

    @SerializedName("abilityGrantTimedArmorLayers")
    public int abilityGrantTimedArmorLayers = 0;

    @SerializedName("abilityGrantTimedArmorSeconds")
    public int abilityGrantTimedArmorSeconds = 0;

    @SerializedName("abilityOpenGui")
    public String abilityOpenGui = "";
    @SerializedName("abilityConditions")
    public Conditions abilityConditions = new Conditions();
    @SerializedName("abilityRewards")
    public Rewards abilityRewards = new Rewards();
    @SerializedName("abilityCostTokens")
    public int abilityCostTokens;
    @SerializedName("abilityCostItem")
    public String abilityCostItem = "";
    @SerializedName("abilityCostItemCount")
    public int abilityCostItemCount = 1;
    @SerializedName("eventModules")
    public List<EventModuleData> eventModules = new ArrayList<>();

    // ============ 数据包 .mcfunction 直接绑定（支持 1.21.1 $ 宏变量） ============
    @SerializedName("onStartFunction")
    public String onStartFunction = "";

    @SerializedName("onKillFunction")
    public String onKillFunction = "";

    @SerializedName("onDeathFunction")
    public String onDeathFunction = "";

    @SerializedName("onTaskFinishFunction")
    public String onTaskFinishFunction = "";

    @SerializedName("passiveTickFunction")
    public String passiveTickFunction = "";

    @SerializedName("rightClickPlayerFunction")
    public String rightClickPlayerFunction = "";

    @SerializedName("leftClickPlayerFunction")
    public String leftClickPlayerFunction = "";

    @SerializedName("onPsychoStartFunction")
    public String onPsychoStartFunction = "";

    @SerializedName("onPsychoOverFunction")
    public String onPsychoOverFunction = "";

    @SerializedName("onShieldBrokenFunction")
    public String onShieldBrokenFunction = "";

    @SerializedName("onDeathPreventedFunction")
    public String onDeathPreventedFunction = "";

    @SerializedName("gameEndFunction")
    public String gameEndFunction = "";

    // ============ 护盾、免死图腾、疯狂与破盾钩子 ============
    @SerializedName("initialArmor")
    public int initialArmor = 0;

    @SerializedName("initialArmorBartenderVisible")
    public boolean initialArmorBartenderVisible = true;

    @SerializedName("initialTimedArmor")
    public int initialTimedArmor = 0;

    @SerializedName("initialTimedArmorSeconds")
    public int initialTimedArmorSeconds = 0;

    @SerializedName("preventDeathCharges")
    public int preventDeathCharges = 0;

    @SerializedName("preventDeathTimedArmorSeconds")
    public int preventDeathTimedArmorSeconds = 3;

    @SerializedName("preventDeathSound")
    public String preventDeathSound = "minecraft:item.totem.use";

    @SerializedName("onDeathPreventedCommands")
    public List<String> onDeathPreventedCommands = new ArrayList<>();

    @SerializedName("onShieldBrokenCommands")
    public List<String> onShieldBrokenCommands = new ArrayList<>();

    @SerializedName("onPsychoStartCommands")
    public List<String> onPsychoStartCommands = new ArrayList<>();

    @SerializedName("onPsychoOverCommands")
    public List<String> onPsychoOverCommands = new ArrayList<>();

    // ============ 武器限制、命中钩子、左键交互、拾取过滤与回合事件 ============
    @SerializedName("canUseGun")
    public Boolean canUseGun = null;

    @SerializedName("canUseDerringer")
    public Boolean canUseDerringer = null;

    @SerializedName("canUseKnife")
    public Boolean canUseKnife = null;

    @SerializedName("cannotAppearInCommandBlockEvent")
    public Boolean cannotAppearInCommandBlockEvent = null;

    @SerializedName("onGunHitCommands")
    public List<String> onGunHitCommands = new ArrayList<>();

    @SerializedName("onGunHitFunction")
    public String onGunHitFunction = "";

    @SerializedName("onKnifeHitCommands")
    public List<String> onKnifeHitCommands = new ArrayList<>();

    @SerializedName("onKnifeHitFunction")
    public String onKnifeHitFunction = "";

    @SerializedName("enableLeftClickPlayer")
    public boolean enableLeftClickPlayer = false;

    @SerializedName("leftClickPlayerCancelAttack")
    public boolean leftClickPlayerCancelAttack = true;

    @SerializedName("leftClickPlayerCooldownTicks")
    public int leftClickPlayerCooldownTicks = 40;

    @SerializedName("leftClickPlayerCommands")
    public List<String> leftClickPlayerCommands = new ArrayList<>();

    @SerializedName("pickupWhitelistOnly")
    public boolean pickupWhitelistOnly = false;

    @SerializedName("pickupWhitelistItems")
    public List<String> pickupWhitelistItems = new ArrayList<>();

    @SerializedName("pickupBlacklistItems")
    public List<String> pickupBlacklistItems = new ArrayList<>();

    /**
     * 可拾取左轮分支的附加限制：自身物品栏中持有下列任意物品时，禁止拾取左轮（枪械）。
     * 条目格式与拾取黑名单一致：自定义物品短 id、{@code namespace:path} 或仅物品路径。
     */
    @SerializedName("revolverPickupBlockItems")
    public List<String> revolverPickupBlockItems = new ArrayList<>();

    @SerializedName("roundEventChance")
    public int roundEventChance = 0;

    @SerializedName("roundEventStartCommands")
    public List<String> roundEventStartCommands = new ArrayList<>();

    @SerializedName("roundEventStartFunction")
    public String roundEventStartFunction = "";

    @SerializedName("roundEventEndCommands")
    public List<String> roundEventEndCommands = new ArrayList<>();

    @SerializedName("roundEventEndFunction")
    public String roundEventEndFunction = "";

    // ============ 多被动模块（RolePassive 注册） ============
    @SerializedName("passiveModules")
    public List<PassiveModuleData> passiveModules = new ArrayList<>();

    // ============ 职业技能名称与切换 ============
    @SerializedName("abilityName")
    public String abilityName = ""; // 技能名称（HUD 显示在冷却上方）

    @SerializedName("enableSkillSwitch")
    public boolean enableSkillSwitch = false; // 是否启用切换技能（多技能模块）

    @SerializedName("skillModules")
    public List<SkillData> skillModules = new ArrayList<>(); // 切换技能模块列表（技能1、技能2…）

    // ============ 生成选项 ============
    @SerializedName("twoWayOpposingJobs")
    public List<String> twoWayOpposingJobs = new ArrayList<>();

    @SerializedName("opposingJobs")
    public List<String> opposingJobs = new ArrayList<>();

    /**
     * 互斥修饰符（修饰符 id，可填多个）：拥有本职业的玩家不会获得这些修饰符。
     *
     * <p>
     * 与修饰符侧的职业排除（{@code SREModifier#cannotBeAppliedTo}）是同一套机制：
     * 加载时把本职业写进每个列出的修饰符的 {@code cannotBeAppliedTo}，因此开局随机分配、
     * 强制修饰符（{@code ForcedModifierPlanner}）、换职业清理（{@code RoleUtils#isModifierApplicable}）
     * 全都自动生效，与内置写法（如鬼祟与魔术师互斥）口径一致。
     *
     * <p>
     * 内置修饰符与自定义修饰符都可以填（完整 id 优先，也接受只写路径）。
     */
    @SerializedName("opposingModifiers")
    public List<String> opposingModifiers = new ArrayList<>();

    @SerializedName("bindWithRoles")
    public List<String> bindWithRoles = new ArrayList<>();

    @SerializedName("mapRestrictedTo")
    public List<String> mapRestrictedTo = new ArrayList<>();

    /**
     * 组合地图特性条件：{@code MapSpecialFeatures} 名称列表（如 {@code UNDERWATER,LAB}）。
     *
     * <p>
     * 与 {@link #specialMapRolesMatchAll} 配合决定「全部满足」还是「任一满足」，为空表示不限制。
     * 对应代码里的 {@code SRERole#setSpecialMapRolesCondition}。
     */
    @SerializedName("specialMapRoles")
    public List<String> specialMapRoles = new ArrayList<>();

    /** 组合地图特性的匹配方式：{@code true} = 全部满足（AND），{@code false} = 任一满足（OR）。 */
    @SerializedName("specialMapRolesMatchAll")
    public boolean specialMapRolesMatchAll = true;

    /**
     * 自定义生成条件：每条形如 {@code 字段 运算符 值}（如 {@code snow = true}、
     * {@code features contains LAB}），条件之间以逗号分隔。
     *
     * <p>
     * 对应代码里的 {@code SRERole#setCanSpawnInMap}，支持的字段见
     * {@link CustomRoleSpawnCondition}；为空表示不限制。
     */
    @SerializedName("canSpawnInMapConditions")
    public List<String> canSpawnInMapConditions = new ArrayList<>();

    /** 自定义生成条件的匹配方式：{@code true} = 全部满足（AND），{@code false} = 任一满足（OR）。 */
    @SerializedName("canSpawnInMapMatchAll")
    public boolean canSpawnInMapMatchAll = true;

    // ==================== 相关职业 / 相关修饰符（介绍页展示） ====================
    /** 双向相关职业（职业 id），对应 {@code SRERole#addBothRelatedRole}。 */
    @SerializedName("bothRelatedRoles")
    public List<String> bothRelatedRoles = new ArrayList<>();
    /** 单向相关职业（职业 id），对应 {@code SRERole#addRelatedRole}。 */
    @SerializedName("relatedRoles")
    public List<String> relatedRoles = new ArrayList<>();
    /** 移除相关职业（职业 id），对应 {@code SRERole#removeRelatedRole}。 */
    @SerializedName("removeRelatedRoles")
    public List<String> removeRelatedRoles = new ArrayList<>();
    /** 双向相关修饰符（修饰符 id），对应 {@code SRERole#addBothRelatedModifier}。 */
    @SerializedName("bothRelatedModifiers")
    public List<String> bothRelatedModifiers = new ArrayList<>();
    /** 单向相关修饰符（修饰符 id），对应 {@code SRERole#addRelatedModifier}。 */
    @SerializedName("relatedModifiers")
    public List<String> relatedModifiers = new ArrayList<>();
    /** 移除相关修饰符（修饰符 id），对应 {@code SRERole#removeRelatedModifier}。 */
    @SerializedName("removeRelatedModifiers")
    public List<String> removeRelatedModifiers = new ArrayList<>();

    // ==================== 关联（绑定生成）职业的移除 ====================
    /** 移除关联（绑定生成）职业（职业 id），对应 {@code SRERole#removeOccupationRole}。 */
    @SerializedName("removeOccupationRoles")
    public List<String> removeOccupationRoles = new ArrayList<>();
    /** 清空关联（绑定生成）职业，对应 {@code SRERole#clearOccupationRole}；在 bindWithRoles 之前生效。 */
    @SerializedName("clearOccupationRoles")
    public boolean clearOccupationRoles = false;

    // ==================== 任务刷新黑 / 白名单 ====================
    /** 任务刷新黑名单（任务枚举名，如 {@code CLEAN_DUST}），对应 {@code SRERole#addUnrefreshableTasks}。 */
    @SerializedName("unrefreshableTasks")
    public List<String> unrefreshableTasks = new ArrayList<>();
    /** 任务刷新白名单（任务枚举名），对应 {@code SRERole#addOnlyRefreshableTasks}。 */
    @SerializedName("onlyRefreshableTasks")
    public List<String> onlyRefreshableTasks = new ArrayList<>();

    // ==================== 杂项开关（null = 不设置） ====================
    /** 小游戏任务独立计时，对应 {@code SRERole#setIndependentMinigameTiming}。 */
    @SerializedName("independentMinigameTiming")
    public Boolean independentMinigameTiming = null;
    /** 被透视时隐藏职业信息，对应 {@code SRERole#setHideRoleInfoWhenSeen}。 */
    @SerializedName("hideRoleInfoWhenSeen")
    public Boolean hideRoleInfoWhenSeen = null;
    /** 能否"小脑"别人，对应 {@code SRERole#setCanXiaonao}。 */
    @SerializedName("canXiaonao")
    public Boolean canXiaonao = null;
    /** 能否被别人"小脑"，对应 {@code SRERole#setCanBeXiaonao}。 */
    @SerializedName("canBeXiaonao")
    public Boolean canBeXiaonao = null;
    /** 结算时计入"存活好人"计数，对应 {@code SRERole#setCanIncreaseSurvivingInnocents}。 */
    @SerializedName("canIncreaseSurvivingInnocents")
    public Boolean canIncreaseSurvivingInnocents = null;
    /** 结算时计入"存活杀手"计数，对应 {@code SRERole#setCanIncreaseSurvivingKillers}。 */
    @SerializedName("canIncreaseSurvivingKillers")
    public Boolean canIncreaseSurvivingKillers = null;

    @SerializedName("enableChance")
    public int enableChance = 100;

    @SerializedName("useRareChance")
    public boolean useRareChance = false;

    @SerializedName("enableRareChance")
    public int enableRareChance = 100;

    /**
     * 是否启用低概率补偿：刷新概率越低的职业，在被概率摇中后参与同阵营抽签的权重越高。
     *
     * <p>{@code null} = 不设置（跟随 {@code SRERole} 默认值：开启）。
     */
    @SerializedName("lowChanceCompensation")
    public Boolean lowChanceCompensation = null;

    @SerializedName("enableNeededPlayerCount")
    public int enableNeededPlayerCount = -1;

    // ============ 商店选项 ============
    @SerializedName("shopEntries")
    public List<ShopEntryData> shopEntries = new ArrayList<>();

    // ============ 任务奖励（完成 N 个任务给物品，可不限次数） ============
    @SerializedName("taskRewardCount")
    public int taskRewardCount = 0; // 0 = 关闭

    @SerializedName("taskRewardMaxTriggers")
    public int taskRewardMaxTriggers = 1; // 一局最多触发次数

    @SerializedName("taskRewardUnlimited")
    public boolean taskRewardUnlimited = false; // true = 不限次数（传 -1）

    @SerializedName("taskRewardMessage")
    public String taskRewardMessage = ""; // 奖励提示翻译键，为空用默认

    @SerializedName("taskRewardSilent")
    public boolean taskRewardSilent = false; // 静默发放（不弹提示）

    @SerializedName("taskRewardItems")
    public List<InitialItemEntry> taskRewardItems = new ArrayList<>();

    // ============ 免疫类 ============
    @SerializedName("fallDamageImmune")
    public Boolean fallDamageImmune = null; // 免疫摔落伤害

    /**
     * 该职业专属的摔落致死高度（格）：摔落距离达到该值即判死；{@code -1} = 跟随地图的
     * {@code fallToDeathHeight} 设置。对应 {@code SRERole#setFallToDeathHeightOverride}。
     */
    @SerializedName("fallToDeathHeight")
    public int fallToDeathHeight = -1;

    @SerializedName("darknessImmune")
    public Boolean darknessImmune = null; // 免疫黑暗死亡

    @SerializedName("environmentalImmune")
    public Boolean environmentalImmune = null; // 免疫环境致死（窒息/冰冻/干渴等）

    // ============ 开局入场提示 ============
    /**
     * 开局入场提示文本：游戏开始时向持有该自定义职业的玩家显示。为空（默认）则不显示任何提示。
     */
    @SerializedName("entranceHint")
    public String entranceHint = "";

    /**
     * 开局入场提示的文本颜色（{@code ChatFormatting} 枚举名，如 {@code YELLOW}/{@code RED}）。
     * 为空或非法时回退为 {@code YELLOW}（与原版入场提示一致）。
     */
    @SerializedName("entranceHintColor")
    public String entranceHintColor = "YELLOW";

    // ============ 经济 / 金币 ============
    @SerializedName("initialCoinCount")
    public int initialCoinCount = -1; // -1 = 不修改

    @SerializedName("noCoinSystem")
    public Boolean noCoinSystem = null; // 无金币系统

    @SerializedName("cannotEarnCoinFromKills")
    public Boolean cannotEarnCoinFromKills = null; // 击杀不获得金币

    @SerializedName("neutralKillCoin")
    public int neutralKillCoin = 0; // 击杀玩家获得的额外金币（0=不给予）

    // ============ 战斗 / 击杀限制 ============
    @SerializedName("canKillWithBowAndCrossbow")
    public Boolean canKillWithBowAndCrossbow = null; // 能用弓/弩杀人

    @SerializedName("canKillWithTrident")
    public Boolean canKillWithTrident = null; // 能用三叉戟杀人

    @SerializedName("cannotKnifeLeftClick")
    public Boolean cannotKnifeLeftClick = null; // 无法用刀左键击退人

    @SerializedName("canUseDreamAxe")
    public Boolean canUseDreamAxe = null; // 能用 Dream 铁斧削减他人虚拟血量

    // ============ 杀手同伙可见性 ============
    @SerializedName("killerTeammateVisibilityEnabled")
    public Boolean killerTeammateVisibilityEnabled = null; // 是否启用该机制

    @SerializedName("canBeSeenAsKillerTeammate")
    public Boolean canBeSeenAsKillerTeammate = null; // 能否被看到杀手同伙

    // ============ 心情颜色覆盖 ============
    @SerializedName("moodColorR")
    public int moodColorR = -1; // -1 = 使用默认

    @SerializedName("moodColorG")
    public int moodColorG = -1;

    @SerializedName("moodColorB")
    public int moodColorB = -1;

    // ============ 内部类 ============

    public static class EffectEntry {
        @SerializedName("effectId")
        public String effectId = "";
        @SerializedName("amplifier")
        public int amplifier = 0; // 0=等级I, 1=等级II...

        public EffectEntry() {}
        public EffectEntry(String id, int amp) { effectId = id; amplifier = amp; }
    }

    public static class InitialItemEntry {
        /** 物品 id：先按自定义列车物品解析，找不到再当原版物品（两种都能填）。 */
        @SerializedName("itemId")
        public String itemId = "";
        @SerializedName("count")
        public int count = 1;
    }

    /**
     * 单个直觉模式的配置数据。
     * 每个模式定义了「看别人」（seeing）和「被别人看」（beSeen）的高亮类型，
     * 分别对应 {@code SRERole.setInstinctType} 和 {@code SRERole.setBeSeenInstinctType}。
     * 类型字符串见 {@link io.wifi.starrailexpress.api.InstinctType#valueOf(String)}，
     * 额外支持 {@code CUSTOM(0xAARRGGBB)} 形式的自定义颜色。
     */
    public static class InstinctModeData {
        /** 直觉关闭时，该职业看别人的高亮类型（如 DEFAULT/NONE/KILLER_INSTINCT/OBSERVER_ROLE_COLOR/TARGET_ROLE_COLOR/CUSTOM(0x...)） */
        @SerializedName("seeingOff")
        public String seeingOff = "DEFAULT";

        /** 直觉开启时，该职业看别人的高亮类型 */
        @SerializedName("seeingOn")
        public String seeingOn = "DEFAULT";

        /** 别人直觉关闭时，看到该职业的高亮类型 */
        @SerializedName("beSeenOff")
        public String beSeenOff = "DEFAULT";

        /** 别人直觉开启时，看到该职业的高亮类型 */
        @SerializedName("beSeenOn")
        public String beSeenOn = "DEFAULT";

        /** 看别人（透视）时的最大距离（格数），"*" 表示无限 */
        @SerializedName("maxRange")
        public String maxRange = "*";

        /** 被别人透视（beSeen）时的最大距离（格数），"*" 表示无限；为 "*" 时回退到 maxRange */
        @SerializedName("beSeenMaxRange")
        public String beSeenMaxRange = "*";

        /** 同阵营队友无视距离限制 */
        @SerializedName("unlimitedTeammate")
        public boolean unlimitedTeammate = false;

        // ==================== 中立同阵营透视（参考教父家族） ====================
        /**
         * 是否启用「同阵营」分类。
         *
         * <p>启用后基础「看别人」（{@link #seeingOff}/{@link #seeingOn}）不再生效，只生效下面的同阵营自定义本能；
         * 「被别人看」（{@link #beSeenOff} 等）与范围设置不受影响。
         */
        @SerializedName("factionEnabled")
        public boolean factionEnabled = false;

        /** 拉入同阵营的职业 id（逗号分隔，支持 {@code 命名空间:路径} 或仅路径）。 */
        @SerializedName("factionRoles")
        public String factionRoles = "";

        /** 拉入同阵营的修饰符 id（逗号分隔）。 */
        @SerializedName("factionModifiers")
        public String factionModifiers = "";

        /** 同阵营玩家无法互相伤害 */
        @SerializedName("factionNoFriendlyFire")
        public boolean factionNoFriendlyFire = false;

        /** 看同阵营玩家不受距离限制（不受「透视范围」约束） */
        @SerializedName("factionUnlimitedRange")
        public boolean factionUnlimitedRange = false;

        /** 仅能看同阵营玩家（非同阵营玩家无法被透视） */
        @SerializedName("factionOnly")
        public boolean factionOnly = false;

        /** 透视同阵营玩家的颜色（直觉关）—— 与「看别人」同款，但不含杀手透视逻辑 */
        @SerializedName("factionSeeingOff")
        public String factionSeeingOff = "DEFAULT";

        /** 透视同阵营玩家的颜色（直觉开） */
        @SerializedName("factionSeeingOn")
        public String factionSeeingOn = "DEFAULT";

        /** 透视非同阵营玩家的颜色（直觉关）—— 与「看别人」同款，包含所有类型 */
        @SerializedName("factionOtherSeeingOff")
        public String factionOtherSeeingOff = "DEFAULT";

        /** 透视非同阵营玩家的颜色（直觉开） */
        @SerializedName("factionOtherSeeingOn")
        public String factionOtherSeeingOn = "DEFAULT";
    }

    public static class ShopEntryData {
        /**
         * 商品类型：
         * <ul>
         * <li>{@code item} 物品（id 先按自定义列车物品解析，找不到再当原版物品；旧配置里的
         * {@code custom_item} 等价于它）</li>
         * <li>{@code psycho} 疯狂模式 / {@code blackout} 停电 / {@code monitor_fail} 监控失灵 /
         * {@code lightup} 开灯 / {@code monitor_recovery} 监控恢复（后两者的行为与钳工商店一致）</li>
         * <li>{@code custom} 自定义（名称+图标+指令）</li>
         * <li>{@code killer_shop} 通用杀手商店：原样展开通用杀手商店的全部商品，无需再填价格/货币/冷却</li>
         * <li>{@code knife} 耐久刀：与通用杀手商店的刀一致（有耐久、购买后降价）</li>
         * </ul>
         */
        @SerializedName("type")
        public String type = "item";

        @SerializedName("itemId")
        public String itemId = "";

        /**
         * 价格。<ul>
         * <li>{@code knife}（耐久刀）下 {@code -1} = 跟随配置里的刀价；</li>
         * <li>其它类型下 {@code 0} 起填，不允许负数。</li>
         * </ul>
         */
        @SerializedName("price")
        public int price = 0;

        /**
         * 该商品的货币类型（参考网警商店）：{@code money} 金币（默认）/ {@code minigame_token} 游戏币。
         * 见 {@code ShopEntry.Currency#fromSerializedName}。
         */
        @SerializedName("currency")
        public String currency = "money";

        /**
         * 购买冷却（秒）：购买成功后给该商品挂的原版物品冷却。
         * <ul>
         * <li>{@code -1} = 使用该商品类型的默认冷却（当前配置值，见
         * {@code CustomRoleLoader#defaultCooldownSeconds}）；</li>
         * <li>对 {@code psycho} / {@code blackout} / {@code monitor_fail} / {@code lightup} /
         * {@code monitor_recovery} 有意义；{@code item} / {@code custom} 下 {@code 0} 表示无冷却。</li>
         * </ul>
         */
        @SerializedName("cooldownSeconds")
        public int cooldownSeconds = 0;

        /**
         * 是否允许重复购买（{@code item} / {@code knife} 专用）：false 时背包/快捷栏里已有该商品就拒绝购买。
         */
        @SerializedName("allowDuplicate")
        public boolean allowDuplicate = true;

        /**
         * 折扣模式：{@code none} 无折扣（默认）/ {@code raise} 每次购买后涨价 /
         * {@code lower} 每次购买后降价。金额见 {@link #discountAmount}。
         */
        @SerializedName("discountMode")
        public String discountMode = "none";

        /**
         * 每次购买后涨价/降价的金额（{@link #discountMode} 非 {@code none} 时生效）。
         * <ul>
         * <li>涨价：单次增量需保证「价格 + 增量」不超出 int 上限；</li>
         * <li>降价：单次增量不超过商品本身价格（商品最低降到 0）。</li>
         * </ul>
         */
        @SerializedName("discountAmount")
        public int discountAmount = 0;

        /**
         * 价格变动次数：购买多少次之后价格不再变动（{@code "*"} = 不受限制，默认）。
         * 仅 {@link #discountMode} 非 {@code none} 时生效。
         */
        @SerializedName("priceChangeCount")
        public String priceChangeCount = "*";

        // 自定义类型专用
        @SerializedName("displayName")
        public String displayName = "";

        @SerializedName("commands")
        public List<String> commands = new ArrayList<>();
    }

    /**
     * 单个技能模块的配置（用于「启用切换技能」时的多技能）。
     * 包含：技能名称、技能执行指令、技能冷却、技能初始冷却、延迟执行秒数、延迟执行指令、游戏结束执行指令。
     */
    public static class SkillData {
        @SerializedName("name")
        public String name = ""; // 技能名称（HUD 显示）

        @SerializedName("commands")
        public List<String> commands = new ArrayList<>(); // 技能执行指令

        @SerializedName("cooldownSeconds")
        public int cooldownSeconds = 30; // 技能冷却（秒）

        @SerializedName("initialCooldownSeconds")
        public int initialCooldownSeconds = 0; // 技能初始冷却（秒）

        @SerializedName("delaySeconds")
        public int delaySeconds = 0; // 延迟执行秒数

        @SerializedName("delayedCommands")
        public List<String> delayedCommands = new ArrayList<>(); // 延迟执行指令

        @SerializedName("gameEndCommands")
        public List<String> gameEndCommands = new ArrayList<>(); // 游戏结束执行指令

        @SerializedName("costCoins")
        public int costCoins = 0;

        @SerializedName("costMood")
        public float costMood = 0.0F;

        @SerializedName("maxUsesPerRound")
        public int maxUsesPerRound = -1;

        @SerializedName("castSound")
        public String castSound = "";

        @SerializedName("functionId")
        public String functionId = "";

        @SerializedName("delayedFunctionId")
        public String delayedFunctionId = "";

        @SerializedName("requireTarget")
        public boolean requireTarget = false;

        @SerializedName("maxTargetRange")
        public double maxTargetRange = 12.0D;

        @SerializedName("requireSneak")
        public boolean requireSneak = false;

        @SerializedName("toggleable")
        public boolean toggleable = false;

        @SerializedName("toggleOffCommands")
        public List<String> toggleOffCommands = new ArrayList<>();

        @SerializedName("toggleOffFunctionId")
        public String toggleOffFunctionId = "";

        @SerializedName("announceCast")
        public boolean announceCast = false;

        @SerializedName("castParticle")
        public String castParticle = "";

        @SerializedName("castParticleCount")
        public int castParticleCount = 16;

        @SerializedName("grantTimedArmorLayers")
        public int grantTimedArmorLayers = 0;

        @SerializedName("grantTimedArmorSeconds")
        public int grantTimedArmorSeconds = 0;

        @SerializedName("openGui")
        public String openGui = "";
        @SerializedName("conditions")
        public Conditions conditions = new Conditions();
        @SerializedName("rewards")
        public Rewards rewards = new Rewards();
        @SerializedName("costTokens")
        public int costTokens;
        @SerializedName("costItem")
        public String costItem = "";
        @SerializedName("costItemCount")
        public int costItemCount = 1;
    }

    public enum Trigger {
        START, TICK, TASK_FINISH, KILL, DEATH, DEATH_PREVENTED, SHIELD_BROKEN,
        PSYCHO_START, PSYCHO_OVER, RIGHT_CLICK, LEFT_CLICK, SKILL_CAST, ITEM_USE
    }

    public static class EventModuleData {
        public String name = "";
        public String event = Trigger.TASK_FINISH.name();
        public int intervalTicks = 20;
        public int every = 1;
        public int chance = 10000;
        public int cooldownTicks;
        public int maxTriggers = -1;
        public Conditions conditions = new Conditions();
        public Rewards rewards = new Rewards();
        public List<String> commands = new ArrayList<>();
        public String functionId = "";

        boolean active() {
            return maxTriggers != 0 && chance > 0 && (rewards.hasAction() || !commands.isEmpty() || !functionId.isEmpty());
        }

        void sanitize() {
            name = nonNull(name);
            event = nonNull(event).toUpperCase(java.util.Locale.ROOT);
            functionId = nonNull(functionId);
            commands = commands == null ? new ArrayList<>() : new ArrayList<>(commands);
            commands.removeIf(s -> s == null || s.isBlank());
            intervalTicks = Math.clamp(intervalTicks, 1, 72000);
            every = Math.clamp(every, 1, 10000);
            chance = Math.clamp(chance, 0, 10000);
            cooldownTicks = Math.clamp(cooldownTicks, 0, 72000);
            maxTriggers = Math.clamp(maxTriggers, -1, 10000);
            conditions = Conditions.clean(conditions);
            rewards = Rewards.clean(rewards);
        }
    }

    /** 技能与事件共用；阈值 -1 表示不限制。 */
    public static class Conditions {
        public int minCoins = -1, minTokens = -1;
        public float minMood = -1, maxMood = -1;
        public int minArmor = -1, maxVirtualHealth = -1;
        public boolean requireSneak, requireSprint, requireGround, requireWater, requirePsycho;
        public String heldItem = "", effectId = "";
        public String usedItemId = "", requireTag = "", forbidTag = "";
        public int nearbyRadius = 6, minNearby = -1, maxNearby = -1;
        public String targetRole = "";
        public boolean requireSight;
        public String task = "", skill = "";

        static Conditions clean(Conditions c) {
            if (c == null) return new Conditions();
            c.minCoins = Math.clamp(c.minCoins, -1, 1000000);
            c.minTokens = Math.clamp(c.minTokens, -1, 1000000);
            c.minMood = moodLimit(c.minMood);
            c.maxMood = moodLimit(c.maxMood);
            c.minArmor = Math.clamp(c.minArmor, -1, 1000);
            c.maxVirtualHealth = Math.clamp(c.maxVirtualHealth, -1, 1000);
            c.nearbyRadius = Math.clamp(c.nearbyRadius, 1, 64);
            c.minNearby = Math.clamp(c.minNearby, -1, 1000);
            c.maxNearby = Math.clamp(c.maxNearby, -1, 1000);
            c.heldItem = nonNull(c.heldItem);
            c.usedItemId = nonNull(c.usedItemId);
            c.requireTag = nonNull(c.requireTag);
            c.forbidTag = nonNull(c.forbidTag);
            c.effectId = nonNull(c.effectId);
            c.targetRole = nonNull(c.targetRole);
            c.task = nonNull(c.task);
            c.skill = nonNull(c.skill);
            return c;
        }

        private static float moodLimit(float value) {
            return Float.isFinite(value) && value >= 0 ? Math.min(value, 100) : -1;
        }
    }

    public static class Rewards {
        public boolean toTarget;
        public int coins, tokens, virtualHealth, armor, timedArmor, timedArmorSeconds, reduceCooldownSeconds;
        public float mood;
        public String itemId = "", effectId = "", removeEffectId = "", message = "";
        public String addTag = "", removeTag = "";
        public int itemCount = 1, effectSeconds = 10, amplifier;
        public boolean extinguish;

        boolean hasAction() {
            return coins > 0 || tokens > 0 || virtualHealth > 0 || mood > 0 || armor > 0 || extinguish
                    || (timedArmor > 0 && timedArmorSeconds > 0) || reduceCooldownSeconds > 0
                    || !nonNull(itemId).isEmpty() || !nonNull(effectId).isEmpty()
                    || !nonNull(addTag).isEmpty() || !nonNull(removeTag).isEmpty()
                    || !nonNull(removeEffectId).isEmpty() || !nonNull(message).isEmpty();
        }

        static Rewards clean(Rewards r) {
            if (r == null) return new Rewards();
            r.coins = Math.clamp(r.coins, 0, 1000000);
            r.tokens = Math.clamp(r.tokens, 0, 1000000);
            r.virtualHealth = Math.clamp(r.virtualHealth, 0, 200);
            r.mood = Float.isFinite(r.mood) ? Math.clamp(r.mood, 0f, 100f) : 0;
            r.armor = Math.clamp(r.armor, 0, 20);
            r.timedArmor = Math.clamp(r.timedArmor, 0, 20);
            r.timedArmorSeconds = Math.clamp(r.timedArmorSeconds, 0, 3600);
            r.reduceCooldownSeconds = Math.clamp(r.reduceCooldownSeconds, 0, 3600);
            r.itemCount = Math.clamp(r.itemCount, 1, 64);
            r.effectSeconds = Math.clamp(r.effectSeconds, 1, 3600);
            r.amplifier = Math.clamp(r.amplifier, 0, 255);
            r.itemId = nonNull(r.itemId);
            r.effectId = nonNull(r.effectId);
            r.removeEffectId = nonNull(r.removeEffectId);
            r.addTag = nonNull(r.addTag);
            r.removeTag = nonNull(r.removeTag);
            r.message = nonNull(r.message);
            return r;
        }
    }

    /**
     * 独立被动触发模块（注册到 {@code RolePassive}）。
     */
    public static class PassiveModuleData {
        @SerializedName("name")
        public String name = "";

        @SerializedName("intervalTicks")
        public int intervalTicks = 20;

        @SerializedName("requireAlive")
        public boolean requireAlive = true;

        @SerializedName("commands")
        public List<String> commands = new ArrayList<>();

        @SerializedName("functionId")
        public String functionId = "";
    }

    private static boolean hasSkillAction(SkillData sd) {
        if (sd == null) return false;
        return !nonNull(sd.openGui).isEmpty() || (sd.rewards != null && sd.rewards.hasAction())
                || (sd.commands != null && sd.commands.stream().anyMatch(s -> s != null && !s.isBlank()))
                || (sd.delayedCommands != null && sd.delayedCommands.stream().anyMatch(s -> s != null && !s.isBlank()))
                || (sd.functionId != null && !sd.functionId.isBlank())
                || (sd.delayedFunctionId != null && !sd.delayedFunctionId.isBlank())
                || sd.grantTimedArmorLayers > 0;
    }

    /**
     * 返回实际生效的技能列表（供 HUD 显示名称与加载器注册使用）。
     * - 启用切换技能：遍历 skillModules，跳过没有任何动作的空模块。
     * - 否则：由旧版单技能字段（ability*）合成一个技能。
     */
    public List<SkillData> getEffectiveSkills() {
        List<SkillData> result = new ArrayList<>();
        if (enableSkillSwitch && skillModules != null && !skillModules.isEmpty()) {
            for (SkillData sd : skillModules) {
                if (!hasSkillAction(sd)) continue;
                result.add(sd);
            }
        } else {
            SkillData sd = new SkillData();
            sd.name = abilityName;
            sd.commands = abilitySkillCommands;
            sd.cooldownSeconds = abilityCooldownSeconds;
            sd.initialCooldownSeconds = abilityInitialCooldownSeconds;
            sd.delaySeconds = abilityDelaySeconds;
            sd.delayedCommands = abilityDelayedCommands;
            sd.costCoins = abilityCostCoins;
            sd.costMood = abilityCostMood;
            sd.maxUsesPerRound = abilityMaxUsesPerRound;
            sd.castSound = abilityCastSound;
            sd.functionId = abilityFunctionId;
            sd.delayedFunctionId = abilityDelayedFunctionId;
            sd.requireTarget = abilityRequireTarget;
            sd.maxTargetRange = abilityMaxTargetRange;
            sd.requireSneak = abilityRequireSneak;
            sd.toggleable = abilityToggleable;
            sd.toggleOffCommands = abilityToggleOffCommands;
            sd.toggleOffFunctionId = abilityToggleOffFunctionId;
            sd.announceCast = abilityAnnounceCast;
            sd.castParticle = abilityCastParticle;
            sd.castParticleCount = abilityCastParticleCount;
            sd.grantTimedArmorLayers = abilityGrantTimedArmorLayers;
            sd.grantTimedArmorSeconds = abilityGrantTimedArmorSeconds;
            sd.openGui = abilityOpenGui;
            sd.conditions = abilityConditions;
            sd.rewards = abilityRewards;
            sd.costTokens = abilityCostTokens;
            sd.costItem = abilityCostItem;
            sd.costItemCount = abilityCostItemCount;
            if (hasSkillAction(sd)) {
                result.add(sd);
            }
        }
        return result;
    }

    /** 数值边界收敛与空字段兜底。 */
    public void sanitize() {
        // 只填写杀手标志时，默认的平民标志会让两个分配池都拒绝该职业。
        if (canUseKiller && !Boolean.TRUE.equals(setVigilanteTeam) && !Boolean.TRUE.equals(setNeutrals)
                && !Boolean.TRUE.equals(setNeutralForKiller) && !Boolean.TRUE.equals(neutralForInnocent)
                && !Boolean.TRUE.equals(specialNeutral)) {
            isInnocent = false;
        }
        englishId = englishId == null ? "" : englishId.trim().toLowerCase(java.util.Locale.ROOT);
        sourcePack = sourcePack == null ? "" : sourcePack.trim();
        displayName = displayName == null ? "" : displayName;
        goals = goals == null ? "" : goals;
        description = description == null ? "" : description;
        simpleDescription = simpleDescription == null ? "" : simpleDescription;
        story = story == null ? "" : story;
        colorR = Math.max(0, Math.min(255, colorR));
        colorG = Math.max(0, Math.min(255, colorG));
        colorB = Math.max(0, Math.min(255, colorB));
        moodType = (moodType == null || moodType.isBlank()) ? "REAL" : moodType.trim().toUpperCase(java.util.Locale.ROOT);
        hiddenTeam = hiddenTeam == null ? "" : hiddenTeam.trim().toUpperCase(java.util.Locale.ROOT);
        customMoodFlag = customMoodFlag == null ? "" : customMoodFlag.trim();
        moodMax = Math.max(0.0F, moodMax);
        playerScale = Math.max(0.4D, Math.min(2.5D, playerScale));
        movementSpeedMultiplier = Math.max(0.2D, Math.min(3.0D, movementSpeedMultiplier));
        jumpStrengthMultiplier = Math.max(0.2D, Math.min(3.0D, jumpStrengthMultiplier));
        bonusVirtualMaxHealth = Math.max(0, Math.min(200, bonusVirtualMaxHealth));
        initialArmor = Math.max(0, Math.min(20, initialArmor));
        initialTimedArmor = Math.max(0, Math.min(20, initialTimedArmor));
        initialTimedArmorSeconds = Math.max(0, initialTimedArmorSeconds);
        preventDeathCharges = Math.max(0, Math.min(99, preventDeathCharges));
        preventDeathTimedArmorSeconds = Math.max(0, Math.min(600, preventDeathTimedArmorSeconds));
        preventDeathSound = preventDeathSound == null ? "" : preventDeathSound.trim();
        leftClickPlayerCooldownTicks = Math.max(0, leftClickPlayerCooldownTicks);
        rightClickPlayerCooldownTicks = Math.max(0, rightClickPlayerCooldownTicks);
        rightClickPlayerMaxRange = Math.max(0.5D, rightClickPlayerMaxRange);
        abilityMaxTargetRange = Math.max(1.0D, abilityMaxTargetRange);
        abilityCastParticleCount = Math.max(1, Math.min(200, abilityCastParticleCount));
        abilityGrantTimedArmorLayers = Math.max(0, Math.min(20, abilityGrantTimedArmorLayers));
        abilityGrantTimedArmorSeconds = Math.max(0, abilityGrantTimedArmorSeconds);
        roundEventChance = Math.max(0, Math.min(10000, roundEventChance));
        initialCoinCount = initialCoinCount < 0 ? -1 : Math.min(1_000_000, initialCoinCount);
        neutralKillCoin = Math.max(0, Math.min(1_000_000, neutralKillCoin));
        tags = tags == null ? new ArrayList<>() : tags;
        initialEffects = initialEffects == null ? new ArrayList<>() : initialEffects;
        initialItems = initialItems == null ? new ArrayList<>() : initialItems;
        opposingModifiers = opposingModifiers == null ? new ArrayList<>() : opposingModifiers;
        instinctModes = instinctModes == null ? new ArrayList<>() : instinctModes;
        abilitySkillCommands = abilitySkillCommands == null ? new ArrayList<>() : abilitySkillCommands;
        abilityDelayedCommands = abilityDelayedCommands == null ? new ArrayList<>() : abilityDelayedCommands;
        abilityToggleOffCommands = abilityToggleOffCommands == null ? new ArrayList<>() : abilityToggleOffCommands;
        gameEndCommands = gameEndCommands == null ? new ArrayList<>() : gameEndCommands;
        onStartCommands = onStartCommands == null ? new ArrayList<>() : onStartCommands;
        onKillCommands = onKillCommands == null ? new ArrayList<>() : onKillCommands;
        onDeathCommands = onDeathCommands == null ? new ArrayList<>() : onDeathCommands;
        onTaskFinishCommands = onTaskFinishCommands == null ? new ArrayList<>() : onTaskFinishCommands;
        passiveTickCommands = passiveTickCommands == null ? new ArrayList<>() : passiveTickCommands;
        rightClickPlayerCommands = rightClickPlayerCommands == null ? new ArrayList<>() : rightClickPlayerCommands;
        onDeathPreventedCommands = onDeathPreventedCommands == null ? new ArrayList<>() : onDeathPreventedCommands;
        onShieldBrokenCommands = onShieldBrokenCommands == null ? new ArrayList<>() : onShieldBrokenCommands;
        onPsychoStartCommands = onPsychoStartCommands == null ? new ArrayList<>() : onPsychoStartCommands;
        onPsychoOverCommands = onPsychoOverCommands == null ? new ArrayList<>() : onPsychoOverCommands;
        onGunHitCommands = onGunHitCommands == null ? new ArrayList<>() : onGunHitCommands;
        onKnifeHitCommands = onKnifeHitCommands == null ? new ArrayList<>() : onKnifeHitCommands;
        leftClickPlayerCommands = leftClickPlayerCommands == null ? new ArrayList<>() : leftClickPlayerCommands;
        pickupWhitelistItems = pickupWhitelistItems == null ? new ArrayList<>() : pickupWhitelistItems;
        pickupBlacklistItems = pickupBlacklistItems == null ? new ArrayList<>() : pickupBlacklistItems;
        revolverPickupBlockItems = revolverPickupBlockItems == null ? new ArrayList<>() : revolverPickupBlockItems;
        revolverPickupBlockItems.removeIf(s -> s == null || s.isBlank());
        for (int i = 0; i < revolverPickupBlockItems.size(); i++) {
            revolverPickupBlockItems.set(i, revolverPickupBlockItems.get(i).trim());
        }
        roundEventStartCommands = roundEventStartCommands == null ? new ArrayList<>() : roundEventStartCommands;
        roundEventEndCommands = roundEventEndCommands == null ? new ArrayList<>() : roundEventEndCommands;
        passiveModules = passiveModules == null ? new ArrayList<>() : passiveModules;
        skillModules = skillModules == null ? new ArrayList<>() : skillModules;
        shopEntries = shopEntries == null ? new ArrayList<>() : shopEntries;
        taskRewardItems = taskRewardItems == null ? new ArrayList<>() : taskRewardItems;
        onStartFunction = nonNull(onStartFunction);
        onKillFunction = nonNull(onKillFunction);
        onDeathFunction = nonNull(onDeathFunction);
        onTaskFinishFunction = nonNull(onTaskFinishFunction);
        passiveTickFunction = nonNull(passiveTickFunction);
        rightClickPlayerFunction = nonNull(rightClickPlayerFunction);
        leftClickPlayerFunction = nonNull(leftClickPlayerFunction);
        onPsychoStartFunction = nonNull(onPsychoStartFunction);
        onPsychoOverFunction = nonNull(onPsychoOverFunction);
        onShieldBrokenFunction = nonNull(onShieldBrokenFunction);
        onDeathPreventedFunction = nonNull(onDeathPreventedFunction);
        onGunHitFunction = nonNull(onGunHitFunction);
        onKnifeHitFunction = nonNull(onKnifeHitFunction);
        roundEventStartFunction = nonNull(roundEventStartFunction);
        roundEventEndFunction = nonNull(roundEventEndFunction);
        gameEndFunction = nonNull(gameEndFunction);
        abilityFunctionId = nonNull(abilityFunctionId);
        abilityDelayedFunctionId = nonNull(abilityDelayedFunctionId);
        abilityToggleOffFunctionId = nonNull(abilityToggleOffFunctionId);
        abilityCastParticle = nonNull(abilityCastParticle);
        abilityCastSound = nonNull(abilityCastSound);
        abilityOpenGui = nonNull(abilityOpenGui);
        abilityConditions = Conditions.clean(abilityConditions);
        abilityRewards = Rewards.clean(abilityRewards);
        abilityCostTokens = Math.clamp(abilityCostTokens, 0, 1000000);
        abilityCostItem = nonNull(abilityCostItem);
        abilityCostItemCount = Math.clamp(abilityCostItemCount, 1, 64);
        abilityMaxUsesPerRound = Math.clamp(abilityMaxUsesPerRound, -1, 10000);
        eventModules = eventModules == null ? new ArrayList<>() : new ArrayList<>(eventModules);
        eventModules.removeIf(java.util.Objects::isNull);
        eventModules.forEach(EventModuleData::sanitize);
        skillModules = new ArrayList<>(skillModules);
        skillModules.removeIf(java.util.Objects::isNull);
        for (SkillData sd : skillModules) {
            sd.openGui = nonNull(sd.openGui);
            sd.conditions = Conditions.clean(sd.conditions);
            sd.rewards = Rewards.clean(sd.rewards);
            sd.costTokens = Math.clamp(sd.costTokens, 0, 1000000);
            sd.costItem = nonNull(sd.costItem);
            sd.costItemCount = Math.clamp(sd.costItemCount, 1, 64);
            sd.maxUsesPerRound = Math.clamp(sd.maxUsesPerRound, -1, 10000);
            sd.name = sd.name == null ? "" : sd.name;
            sd.commands = sd.commands == null ? new ArrayList<>() : sd.commands;
            sd.delayedCommands = sd.delayedCommands == null ? new ArrayList<>() : sd.delayedCommands;
            sd.gameEndCommands = sd.gameEndCommands == null ? new ArrayList<>() : sd.gameEndCommands;
            sd.toggleOffCommands = sd.toggleOffCommands == null ? new ArrayList<>() : sd.toggleOffCommands;
            sd.functionId = nonNull(sd.functionId);
            sd.delayedFunctionId = nonNull(sd.delayedFunctionId);
            sd.toggleOffFunctionId = nonNull(sd.toggleOffFunctionId);
            sd.castParticle = nonNull(sd.castParticle);
            sd.castSound = nonNull(sd.castSound);
            sd.maxTargetRange = Math.max(1.0D, sd.maxTargetRange);
            sd.castParticleCount = Math.max(1, Math.min(200, sd.castParticleCount));
            sd.grantTimedArmorLayers = Math.max(0, Math.min(20, sd.grantTimedArmorLayers));
            sd.grantTimedArmorSeconds = Math.max(0, sd.grantTimedArmorSeconds);
        }
        for (PassiveModuleData pm : passiveModules) {
            if (pm == null) continue;
            pm.name = pm.name == null ? "" : pm.name;
            pm.intervalTicks = Math.max(1, pm.intervalTicks);
            pm.commands = pm.commands == null ? new ArrayList<>() : pm.commands;
            pm.functionId = nonNull(pm.functionId);
        }
    }

    private static String nonNull(String s) {
        return s == null ? "" : s.trim();
    }

    public CustomRoleData copy() {
        try {
            com.google.gson.Gson gson = new com.google.gson.Gson();
            CustomRoleData cloned = gson.fromJson(gson.toJson(this), CustomRoleData.class);
            if (cloned != null) {
                cloned.sanitize();
                return cloned;
            }
        } catch (Exception ignored) {
        }
        CustomRoleData fallback = new CustomRoleData();
        fallback.sanitize();
        return fallback;
    }

    public String getFullIdentifier() {
        return "customrole:" + englishId;
    }
}
