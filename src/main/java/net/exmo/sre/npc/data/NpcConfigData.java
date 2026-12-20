package net.exmo.sre.npc.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.exmo.sre.client.chat.ChatDialogueData;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 通用 NPC 完整配置（同时用于地图 NPC 方块、常驻大厅 NPC 与客户端配置 GUI）。
 */
public class NpcConfigData {
    public static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    public static final List<String> EQUIPMENT_KEYS = List.of("mainhand", "offhand", "head", "chest", "legs", "feet");


    public enum Faction { NONE, CIVILIAN, KILLER, NEUTRAL }
    // 身份与归属
    public String id = "";
    public String name = "NPC";
    public String subtitle = "";
    public String nameColor = "#FFFFFF";
    public boolean showName = true;
    /** 旧配置只有总开关，首次读取时沿用原名牌可见性。 */
    public Boolean showSubtitle;
    public boolean persistentLobby = false;
    public Faction faction = Faction.NONE;

    // 外观与模型
    public String modelType = "minecraft:player";
    public String armStyle = "AUTO"; // AUTO | WIDE | SLIM
    public String skinSource = "";
    public float scale = 1.0f;
    public String pose = "STANDING"; // STANDING | SITTING | CROUCHING | SLEEPING
    public boolean noGravity = false;
    public boolean silent = false;
    public boolean lookAtNearestPlayer = true;
    public Map<String, NpcItemSpec> equipment = new LinkedHashMap<>();

    // 战斗、血量与事件触发
    public boolean killable = false;
    public double maxHealth = 20.0;
    public int respawnDelayTicks = -1;
    public boolean dropEquipmentOnDeath = false;
    public boolean spawnCorpseOnDeath = true;
    public int rewardCoinsOnKill = 0;
    public List<NpcDropEntry> drops = new ArrayList<>();
    public String onSpawnFunction = "";
    public String onSpawnCommand = "";
    public String onInteractFunction = "";
    public String onInteractCommand = "";
    public String onHurtFunction = "";
    public String onHurtCommand = "";
    public String onDeathFunction = "";
    public String onDeathCommand = "";

    // 交互与经济
    public String interactMode = "DIALOGUE"; // NONE | DIALOGUE | MODULE_SERVICE | TRADE | DIALOGUE_AND_TRADE | WITNESS
    /** 手动开启模块终端之前的交互方式；旧配置留空，由已有对话和交易决定关闭后的去向。 */
    public String modeBeforeService = "";
    /** 为空时跟随对话文件；指定后也适用于模块终端等动态对话。 */
    public ChatDialogueData.DialogueStyle dialogueStyle;
    public String dialogueId = "";
    public String tradeTitle = "";
    public List<NpcTradeOffer> trades = new ArrayList<>();

    // 移动与路径
    public String movementMode = "STATIONARY"; // STATIONARY | PATROL_LOOP | PATROL_PINGPONG | PATROL_ONCE | WANDER
    public double moveSpeed = 0.85;
    public double wanderRadius = 5.0;
    public List<NpcWaypoint> waypoints = new ArrayList<>();

    // 拓展补丁与功能模块
    public WitnessPatchConfig witness = new WitnessPatchConfig();
    public FleePatchConfig flee = new FleePatchConfig();
    public ChatterPatchConfig chatter = new ChatterPatchConfig();
    public GuardPatchConfig guard = new GuardPatchConfig();
    public MedicModuleConfig medic = new MedicModuleConfig();
    public InformantModuleConfig informant = new InformantModuleConfig();
    public EscortModuleConfig escort = new EscortModuleConfig();
    public TechnicianModuleConfig technician = new TechnicianModuleConfig();
    public GamblerModuleConfig gambler = new GamblerModuleConfig();
    public CoronerModuleConfig coroner = new CoronerModuleConfig();
    public ConductorModuleConfig conductor = new ConductorModuleConfig();
    public BartenderModuleConfig bartender = new BartenderModuleConfig();
    public BountyModuleConfig bounty = new BountyModuleConfig();
    public SurveillanceModuleConfig surveillance = new SurveillanceModuleConfig();

    /** 同步给客户端 3D 覆盖层渲染器的轻量结构（只含路径点与补丁半径，不泄漏服务端指令/交易）。 */
    public static final class OverlayMeta {
        public String movementMode = "STATIONARY";
        public List<NpcWaypoint> waypoints = new ArrayList<>();
        public boolean witnessEnabled = false;
        public double witnessRadius = 0.0;
        public boolean fleeEnabled = false;
        public double fleeRadius = 0.0;
        public boolean guardEnabled = false;
        public double guardRadius = 0.0;
        public boolean medicAuraEnabled = false;
        public double medicAuraRadius = 0.0;
        public boolean coronerEnabled = false;
        public double coronerRadius = 0.0;
        public boolean surveillanceEnabled = false;
        public double surveillanceRadius = 0.0;
    }

    public static class WitnessPatchConfig {
        public boolean enabled = false;
        public double detectRadius = 14.0;
        public boolean requireLineOfSight = true;
        public int memorySeconds = 120;
        public String cluePrecision = "MEDIUM"; // VAGUE | MEDIUM | EXACT
        public boolean canIdentifyKiller = false;
        public int bribeCoins = 0;
        public boolean fleeOnWitness = true;
        public boolean discoverCorpses = true;
        public boolean alertNearbyGuards = true;
        public String interrogateDialogueId = "";

        public void normalize() {
            if (!Double.isFinite(detectRadius) || detectRadius < 1.0) detectRadius = 14.0;
            if (detectRadius > 64.0) detectRadius = 64.0;
            if (memorySeconds < 5) memorySeconds = 5;
            if (memorySeconds > 3600) memorySeconds = 3600;
            cluePrecision = normalizeEnum(cluePrecision, "MEDIUM", "VAGUE", "MEDIUM", "EXACT");
            if (bribeCoins < 0) bribeCoins = 0;
            interrogateDialogueId = safeTrim(interrogateDialogueId);
        }

        public WitnessPatchConfig copy() {
            WitnessPatchConfig c = new WitnessPatchConfig();
            c.enabled = enabled;
            c.detectRadius = detectRadius;
            c.requireLineOfSight = requireLineOfSight;
            c.memorySeconds = memorySeconds;
            c.cluePrecision = cluePrecision;
            c.canIdentifyKiller = canIdentifyKiller;
            c.bribeCoins = bribeCoins;
            c.fleeOnWitness = fleeOnWitness;
            c.discoverCorpses = discoverCorpses;
            c.alertNearbyGuards = alertNearbyGuards;
            c.interrogateDialogueId = interrogateDialogueId;
            c.normalize();
            return c;
        }
    }

    public static class GuardPatchConfig {
        public boolean enabled = false;
        public String reactMode = "WARN_AND_EXPOSE"; // WARN_ARMED | EXPOSE_KILLER | WARN_AND_EXPOSE | PURSUE_AND_STRIKE
        public double guardRadius = 12.0;
        public int exposeGlowSeconds = 8;
        public int stunSlowSeconds = 4;
        public double strikeDamage = 6.0;
        public String onTriggerFunction = "";
        public String onTriggerCommand = "";

        public void normalize() {
            reactMode = normalizeEnum(reactMode, "WARN_AND_EXPOSE",
                    "WARN_ARMED", "EXPOSE_KILLER", "WARN_AND_EXPOSE", "PURSUE_AND_STRIKE");
            if (!Double.isFinite(guardRadius) || guardRadius < 2.0) guardRadius = 12.0;
            if (guardRadius > 48.0) guardRadius = 48.0;
            if (exposeGlowSeconds < 1) exposeGlowSeconds = 1;
            if (exposeGlowSeconds > 120) exposeGlowSeconds = 120;
            if (stunSlowSeconds < 0) stunSlowSeconds = 0;
            if (stunSlowSeconds > 60) stunSlowSeconds = 60;
            if (!Double.isFinite(strikeDamage) || strikeDamage < 1.0) strikeDamage = 6.0;
            if (strikeDamage > 100.0) strikeDamage = 100.0;
            onTriggerFunction = safeTrim(onTriggerFunction);
            onTriggerCommand = safeTrim(onTriggerCommand);
        }

        public GuardPatchConfig copy() {
            GuardPatchConfig c = new GuardPatchConfig();
            c.enabled = enabled;
            c.reactMode = reactMode;
            c.guardRadius = guardRadius;
            c.exposeGlowSeconds = exposeGlowSeconds;
            c.stunSlowSeconds = stunSlowSeconds;
            c.strikeDamage = strikeDamage;
            c.onTriggerFunction = onTriggerFunction;
            c.onTriggerCommand = onTriggerCommand;
            c.normalize();
            return c;
        }
    }

    public static class FleePatchConfig {
        public boolean enabled = false;
        public String triggerMode = "WITNESS_OR_HURT"; // ALWAYS_PLAYERS | ARMED_PLAYERS | WITNESS_OR_HURT | KILLER_NEARBY
        public double triggerRadius = 8.0;
        public double fleeDistance = 14.0;
        public double fleeSpeedMultiplier = 1.45;
        public int calmDownSeconds = 12;

        public void normalize() {
            triggerMode = normalizeEnum(triggerMode, "WITNESS_OR_HURT",
                    "ALWAYS_PLAYERS", "ARMED_PLAYERS", "WITNESS_OR_HURT", "KILLER_NEARBY");
            if (!Double.isFinite(triggerRadius) || triggerRadius < 1.0) triggerRadius = 8.0;
            if (triggerRadius > 48.0) triggerRadius = 48.0;
            if (!Double.isFinite(fleeDistance) || fleeDistance < 2.0) fleeDistance = 14.0;
            if (fleeDistance > 48.0) fleeDistance = 48.0;
            if (!Double.isFinite(fleeSpeedMultiplier) || fleeSpeedMultiplier < 0.5) fleeSpeedMultiplier = 1.45;
            if (fleeSpeedMultiplier > 3.0) fleeSpeedMultiplier = 3.0;
            if (calmDownSeconds < 1) calmDownSeconds = 1;
            if (calmDownSeconds > 300) calmDownSeconds = 300;
        }

        public FleePatchConfig copy() {
            FleePatchConfig c = new FleePatchConfig();
            c.enabled = enabled;
            c.triggerMode = triggerMode;
            c.triggerRadius = triggerRadius;
            c.fleeDistance = fleeDistance;
            c.fleeSpeedMultiplier = fleeSpeedMultiplier;
            c.calmDownSeconds = calmDownSeconds;
            c.normalize();
            return c;
        }
    }

    public static class ChatterPatchConfig {
        public boolean enabled = false;
        public int intervalTicks = 160;
        public int bubbleDurationTicks = 60;
        public List<String> lines = new ArrayList<>();
        public List<String> witnessPanicLines = new ArrayList<>();

        public void normalize() {
            if (intervalTicks < 20) intervalTicks = 20;
            if (bubbleDurationTicks < 20) bubbleDurationTicks = 20;
            if (bubbleDurationTicks > 200) bubbleDurationTicks = 200;
            lines = cleanStrings(lines);
            witnessPanicLines = cleanStrings(witnessPanicLines);
        }

        public static List<String> parseEditorLines(String text) {
            if (text == null || text.isBlank()) return new ArrayList<>();
            return cleanStrings(List.of(text.split("[;；\\r\\n]")));
        }

        public ChatterPatchConfig copy() {
            ChatterPatchConfig c = new ChatterPatchConfig();
            c.enabled = enabled;
            c.intervalTicks = intervalTicks;
            c.bubbleDurationTicks = bubbleDurationTicks;
            c.lines.addAll(lines);
            c.witnessPanicLines.addAll(witnessPanicLines);
            c.normalize();
            return c;
        }
    }

    public static class MedicModuleConfig {
        public boolean enabled = false;
        public boolean passiveAura = false;
        public double auraRadius = 5.0;
        public int auraIntervalTicks = 100;
        public float auraHealAmount = 2.0f;
        public float auraMoodGain = 0.04f;
        public float auraMaxMoodCap = 0.65f;
        public int treatCostCoins = 65;
        public boolean curePoison = true;
        public float restoreMoodAmount = 0.45f;
        public boolean refillStamina = true;
        public int cooldownSeconds = 45;
        public int shieldCostCoins = 140;
        public int timedShieldSeconds = 35;
        public int maxShieldsPerPlayer = 1;

        public void normalize() {
            if (!Double.isFinite(auraRadius)) auraRadius = 5.0;
            if (auraRadius < 1.5) auraRadius = 1.5;
            if (auraRadius > 32.0) auraRadius = 32.0;
            if (auraIntervalTicks < 20) auraIntervalTicks = 20;
            if (auraIntervalTicks > 1200) auraIntervalTicks = 1200;
            if (!Float.isFinite(auraHealAmount) || auraHealAmount < 0.0f) auraHealAmount = 0.0f;
            if (auraHealAmount > 40.0f) auraHealAmount = 40.0f;
            if (!Float.isFinite(auraMoodGain) || auraMoodGain < 0.0f) auraMoodGain = 0.0f;
            if (auraMoodGain > 1.0f) auraMoodGain = 1.0f;
            if (!Float.isFinite(auraMaxMoodCap)) auraMaxMoodCap = 0.65f;
            if (auraMaxMoodCap < 0.2f) auraMaxMoodCap = 0.2f;
            if (auraMaxMoodCap > 1.0f) auraMaxMoodCap = 1.0f;
            if (treatCostCoins < 0) treatCostCoins = 0;
            if (!Float.isFinite(restoreMoodAmount) || restoreMoodAmount < 0.0f) restoreMoodAmount = 0.0f;
            if (restoreMoodAmount > 1.0f) restoreMoodAmount = 1.0f;
            if (cooldownSeconds < 0) cooldownSeconds = 0;
            if (cooldownSeconds > 600) cooldownSeconds = 600;
            if (shieldCostCoins < 0) shieldCostCoins = 0;
            if (timedShieldSeconds < 0) timedShieldSeconds = 0;
            if (timedShieldSeconds > 600) timedShieldSeconds = 600;
            if (maxShieldsPerPlayer < -1) maxShieldsPerPlayer = -1;
            if (maxShieldsPerPlayer > 10) maxShieldsPerPlayer = 10;
        }

        public MedicModuleConfig copy() {
            MedicModuleConfig c = new MedicModuleConfig();
            c.enabled = enabled;
            c.passiveAura = passiveAura;
            c.auraRadius = auraRadius;
            c.auraIntervalTicks = auraIntervalTicks;
            c.auraHealAmount = auraHealAmount;
            c.auraMoodGain = auraMoodGain;
            c.auraMaxMoodCap = auraMaxMoodCap;
            c.treatCostCoins = treatCostCoins;
            c.curePoison = curePoison;
            c.restoreMoodAmount = restoreMoodAmount;
            c.refillStamina = refillStamina;
            c.cooldownSeconds = cooldownSeconds;
            c.shieldCostCoins = shieldCostCoins;
            c.timedShieldSeconds = timedShieldSeconds;
            c.maxShieldsPerPlayer = maxShieldsPerPlayer;
            c.normalize();
            return c;
        }
    }

    public static class InformantModuleConfig {
        public boolean enabled = false;
        public int intelCostCoins = 60;
        public int cooldownSeconds = 40;
        public int maxPurchasesPerPlayer = 2;
        public double accuracy = 0.85;
        public double scanRadius = 48.0;
        public boolean revealSuspectName = false;
        public boolean allowKillerMisinfo = true;
        public int misinfoCostCoins = 45;
        public boolean allowAliveCensus = true;
        public boolean allowRolePresence = true;
        public boolean allowSuspectRadar = true;
        public boolean allowCorpseLocator = true;

        public void normalize() {
            if (intelCostCoins < 0) intelCostCoins = 0;
            if (cooldownSeconds < 0) cooldownSeconds = 0;
            if (cooldownSeconds > 600) cooldownSeconds = 600;
            if (maxPurchasesPerPlayer < -1) maxPurchasesPerPlayer = -1;
            else if (maxPurchasesPerPlayer == 0) maxPurchasesPerPlayer = 1;
            else if (maxPurchasesPerPlayer > 20) maxPurchasesPerPlayer = 20;
            if (!Double.isFinite(accuracy)) accuracy = 0.85;
            if (accuracy < 0.1) accuracy = 0.1;
            if (accuracy > 1.0) accuracy = 1.0;
            if (!Double.isFinite(scanRadius)) scanRadius = 48.0;
            if (scanRadius < 8.0) scanRadius = 8.0;
            if (scanRadius > 256.0) scanRadius = 256.0;
            if (misinfoCostCoins < 0) misinfoCostCoins = 0;
        }

        public InformantModuleConfig copy() {
            InformantModuleConfig c = new InformantModuleConfig();
            c.enabled = enabled;
            c.intelCostCoins = intelCostCoins;
            c.cooldownSeconds = cooldownSeconds;
            c.maxPurchasesPerPlayer = maxPurchasesPerPlayer;
            c.accuracy = accuracy;
            c.scanRadius = scanRadius;
            c.revealSuspectName = revealSuspectName;
            c.allowKillerMisinfo = allowKillerMisinfo;
            c.misinfoCostCoins = misinfoCostCoins;
            c.allowAliveCensus = allowAliveCensus;
            c.allowRolePresence = allowRolePresence;
            c.allowSuspectRadar = allowSuspectRadar;
            c.allowCorpseLocator = allowCorpseLocator;
            c.normalize();
            return c;
        }
    }

    public static class EscortModuleConfig {
        public boolean enabled = false;
        public int hireCostCoins = 90;
        public int durationSeconds = 45;
        public int restCooldownSeconds = 35;
        public double followDistance = 2.8;
        public double teleportDistance = 22.0;
        public boolean interceptThreats = true;
        public float ownerMoodRegenPerSecond = 0.015f;
        public boolean grantHireShield = false;

        public void normalize() {
            if (hireCostCoins < 0) hireCostCoins = 0;
            if (durationSeconds < 10) durationSeconds = 10;
            if (durationSeconds > 1800) durationSeconds = 1800;
            if (restCooldownSeconds < 0) restCooldownSeconds = 0;
            if (restCooldownSeconds > 600) restCooldownSeconds = 600;
            if (!Double.isFinite(followDistance)) followDistance = 2.8;
            if (followDistance < 1.5) followDistance = 1.5;
            if (followDistance > 10.0) followDistance = 10.0;
            if (!Double.isFinite(teleportDistance)) teleportDistance = 22.0;
            if (teleportDistance < 8.0) teleportDistance = 8.0;
            if (teleportDistance > 64.0) teleportDistance = 64.0;
            if (!Float.isFinite(ownerMoodRegenPerSecond) || ownerMoodRegenPerSecond < 0.0f) ownerMoodRegenPerSecond = 0.0f;
            if (ownerMoodRegenPerSecond > 0.5f) ownerMoodRegenPerSecond = 0.5f;
        }

        public EscortModuleConfig copy() {
            EscortModuleConfig c = new EscortModuleConfig();
            c.enabled = enabled;
            c.hireCostCoins = hireCostCoins;
            c.durationSeconds = durationSeconds;
            c.restCooldownSeconds = restCooldownSeconds;
            c.followDistance = followDistance;
            c.teleportDistance = teleportDistance;
            c.interceptThreats = interceptThreats;
            c.ownerMoodRegenPerSecond = ownerMoodRegenPerSecond;
            c.grantHireShield = grantHireShield;
            c.normalize();
            return c;
        }
    }

    public static class TechnicianModuleConfig {
        public boolean enabled = false;
        public boolean autoRepairBlackout = false;
        public int autoRepairSeconds = 18;
        public int instantRepairCostCoins = 95;
        public int repairCooldownSeconds = 75;
        public boolean offerNightVision = true;
        public int nightVisionCostCoins = 45;
        public int nightVisionSeconds = 25;
        public boolean allowKillerSabotage = true;
        public int sabotageCostCoins = 45;
        public int sabotageSeconds = 60;

        public void normalize() {
            if (autoRepairSeconds < 3) autoRepairSeconds = 3;
            if (autoRepairSeconds > 300) autoRepairSeconds = 300;
            if (instantRepairCostCoins < 0) instantRepairCostCoins = 0;
            if (repairCooldownSeconds < 0) repairCooldownSeconds = 0;
            if (repairCooldownSeconds > 600) repairCooldownSeconds = 600;
            if (nightVisionCostCoins < 0) nightVisionCostCoins = 0;
            if (nightVisionSeconds < 5) nightVisionSeconds = 5;
            if (nightVisionSeconds > 600) nightVisionSeconds = 600;
            if (sabotageCostCoins < 0) sabotageCostCoins = 0;
            if (sabotageSeconds < 10) sabotageSeconds = 10;
            if (sabotageSeconds > 300) sabotageSeconds = 300;
        }

        public TechnicianModuleConfig copy() {
            TechnicianModuleConfig c = new TechnicianModuleConfig();
            c.enabled = enabled;
            c.autoRepairBlackout = autoRepairBlackout;
            c.autoRepairSeconds = autoRepairSeconds;
            c.instantRepairCostCoins = instantRepairCostCoins;
            c.repairCooldownSeconds = repairCooldownSeconds;
            c.offerNightVision = offerNightVision;
            c.nightVisionCostCoins = nightVisionCostCoins;
            c.nightVisionSeconds = nightVisionSeconds;
            c.allowKillerSabotage = allowKillerSabotage;
            c.sabotageCostCoins = sabotageCostCoins;
            c.sabotageSeconds = sabotageSeconds;
            c.normalize();
            return c;
        }
    }

    public static class GamblerModuleConfig {
        public boolean enabled = false;
        public int rollCostCoins = 35;
        public int maxPlaysPerPlayer = 3;
        public int cooldownSeconds = 6;
        public int jackpotCoins = 110;
        public double jackpotChance = 0.12;
        public double itemRewardChance = 0.23;
        public double buffRewardChance = 0.25;
        public boolean enablePrankOnLose = true;
        public List<NpcItemSpec> prizePool = new ArrayList<>();

        public void normalize() {
            if (rollCostCoins < 0) rollCostCoins = 0;
            if (maxPlaysPerPlayer < -1) maxPlaysPerPlayer = -1;
            else if (maxPlaysPerPlayer == 0) maxPlaysPerPlayer = 1;
            else if (maxPlaysPerPlayer > 100) maxPlaysPerPlayer = 100;
            if (cooldownSeconds < 0) cooldownSeconds = 0;
            if (cooldownSeconds > 120) cooldownSeconds = 120;
            if (jackpotCoins < 0) jackpotCoins = 0;
            jackpotChance = clampChance(jackpotChance, 0.12);
            itemRewardChance = clampChance(itemRewardChance, 0.23);
            buffRewardChance = clampChance(buffRewardChance, 0.25);
            double sum = jackpotChance + itemRewardChance + buffRewardChance;
            if (sum > 1.0) {
                jackpotChance /= sum;
                itemRewardChance /= sum;
                buffRewardChance /= sum;
            }
            List<NpcItemSpec> cleaned = new ArrayList<>();
            if (prizePool != null) {
                for (NpcItemSpec spec : prizePool) {
                    if (spec == null) continue;
                    spec.normalize();
                    if (!spec.isEmpty()) cleaned.add(spec);
                }
            }
            prizePool = cleaned;
        }

        private static double clampChance(double val, double def) {
            if (!Double.isFinite(val)) return def;
            if (val < 0.0) return 0.0;
            return Math.min(1.0, val);
        }

        public GamblerModuleConfig copy() {
            GamblerModuleConfig c = new GamblerModuleConfig();
            c.enabled = enabled;
            c.rollCostCoins = rollCostCoins;
            c.maxPlaysPerPlayer = maxPlaysPerPlayer;
            c.cooldownSeconds = cooldownSeconds;
            c.jackpotCoins = jackpotCoins;
            c.jackpotChance = jackpotChance;
            c.itemRewardChance = itemRewardChance;
            c.buffRewardChance = buffRewardChance;
            c.enablePrankOnLose = enablePrankOnLose;
            if (prizePool != null) {
                for (NpcItemSpec spec : prizePool) {
                    if (spec != null) c.prizePool.add(spec.copy());
                }
            }
            c.normalize();
            return c;
        }
    }

    public static class CoronerModuleConfig {
        public boolean enabled = false;
        public double autopsyRadius = 20.0;
        public int autopsyCostCoins = 55;
        public int toxScreenCostCoins = 40;
        public int cooldownSeconds = 35;
        public int maxAutopsiesPerPlayer = 2;
        public boolean allowDetectFakeBody = true;
        public boolean allowKillerTamper = true;
        public int tamperCostCoins = 50;

        public void normalize() {
            if (!Double.isFinite(autopsyRadius)) autopsyRadius = 20.0;
            if (autopsyRadius < 4.0) autopsyRadius = 4.0;
            if (autopsyRadius > 48.0) autopsyRadius = 48.0;
            if (autopsyCostCoins < 0) autopsyCostCoins = 0;
            if (toxScreenCostCoins < 0) toxScreenCostCoins = 0;
            if (cooldownSeconds < 0) cooldownSeconds = 0;
            if (cooldownSeconds > 600) cooldownSeconds = 600;
            if (maxAutopsiesPerPlayer < -1) maxAutopsiesPerPlayer = -1;
            else if (maxAutopsiesPerPlayer == 0) maxAutopsiesPerPlayer = 1;
            else if (maxAutopsiesPerPlayer > 20) maxAutopsiesPerPlayer = 20;
            if (tamperCostCoins < 0) tamperCostCoins = 0;
        }

        public CoronerModuleConfig copy() {
            CoronerModuleConfig c = new CoronerModuleConfig();
            c.enabled = enabled;
            c.autopsyRadius = autopsyRadius;
            c.autopsyCostCoins = autopsyCostCoins;
            c.toxScreenCostCoins = toxScreenCostCoins;
            c.cooldownSeconds = cooldownSeconds;
            c.maxAutopsiesPerPlayer = maxAutopsiesPerPlayer;
            c.allowDetectFakeBody = allowDetectFakeBody;
            c.allowKillerTamper = allowKillerTamper;
            c.tamperCostCoins = tamperCostCoins;
            c.normalize();
            return c;
        }
    }

    public static class ConductorModuleConfig {
        public boolean enabled = false;
        public double doorRadius = 16.0;
        public int doorServiceCostCoins = 50;
        public boolean repairBlastedDoors = true;
        public int doorCooldownSeconds = 45;
        public boolean allowTaskReroll = true;
        public int rerollTaskCostCoins = 35;
        public int maxRerollsPerPlayer = 2;
        public int rerollCooldownSeconds = 30;
        public boolean allowKillerLockdown = true;
        public int lockdownCostCoins = 75;
        public int lockdownSeconds = 20;
        public int lockdownCooldownSeconds = 90;

        public void normalize() {
            if (!Double.isFinite(doorRadius)) doorRadius = 16.0;
            if (doorRadius < 4.0) doorRadius = 4.0;
            if (doorRadius > 36.0) doorRadius = 36.0;
            if (doorServiceCostCoins < 0) doorServiceCostCoins = 0;
            if (doorCooldownSeconds < 0) doorCooldownSeconds = 0;
            if (doorCooldownSeconds > 600) doorCooldownSeconds = 600;
            if (rerollTaskCostCoins < 0) rerollTaskCostCoins = 0;
            if (maxRerollsPerPlayer < -1) maxRerollsPerPlayer = -1;
            else if (maxRerollsPerPlayer == 0) maxRerollsPerPlayer = 1;
            else if (maxRerollsPerPlayer > 20) maxRerollsPerPlayer = 20;
            if (rerollCooldownSeconds < 0) rerollCooldownSeconds = 0;
            if (rerollCooldownSeconds > 600) rerollCooldownSeconds = 600;
            if (lockdownCostCoins < 0) lockdownCostCoins = 0;
            if (lockdownSeconds < 5) lockdownSeconds = 5;
            if (lockdownSeconds > 60) lockdownSeconds = 60;
            if (lockdownCooldownSeconds < 10) lockdownCooldownSeconds = 10;
            if (lockdownCooldownSeconds > 600) lockdownCooldownSeconds = 600;
        }

        public ConductorModuleConfig copy() {
            ConductorModuleConfig c = new ConductorModuleConfig();
            c.enabled = enabled;
            c.doorRadius = doorRadius;
            c.doorServiceCostCoins = doorServiceCostCoins;
            c.repairBlastedDoors = repairBlastedDoors;
            c.doorCooldownSeconds = doorCooldownSeconds;
            c.allowTaskReroll = allowTaskReroll;
            c.rerollTaskCostCoins = rerollTaskCostCoins;
            c.maxRerollsPerPlayer = maxRerollsPerPlayer;
            c.rerollCooldownSeconds = rerollCooldownSeconds;
            c.allowKillerLockdown = allowKillerLockdown;
            c.lockdownCostCoins = lockdownCostCoins;
            c.lockdownSeconds = lockdownSeconds;
            c.lockdownCooldownSeconds = lockdownCooldownSeconds;
            c.normalize();
            return c;
        }
    }

    public static class BartenderModuleConfig {
        public boolean enabled = false;
        public int drinkCostCoins = 40;
        public int maxDrinksPerPlayer = 2;
        public int cooldownSeconds = 35;
        public boolean allowRoundToast = true;
        public int toastCostCoins = 85;
        public double socialRadius = 8.0;
        public int toastCooldownSeconds = 90;
        public boolean allowKillerSpike = true;
        public int spikeCostCoins = 55;

        public void normalize() {
            if (drinkCostCoins < 0) drinkCostCoins = 0;
            if (maxDrinksPerPlayer < -1) maxDrinksPerPlayer = -1;
            else if (maxDrinksPerPlayer == 0) maxDrinksPerPlayer = 1;
            else if (maxDrinksPerPlayer > 10) maxDrinksPerPlayer = 10;
            if (cooldownSeconds < 0) cooldownSeconds = 0;
            if (cooldownSeconds > 600) cooldownSeconds = 600;
            if (toastCostCoins < 0) toastCostCoins = 0;
            if (!Double.isFinite(socialRadius)) socialRadius = 8.0;
            if (socialRadius < 3.0) socialRadius = 3.0;
            if (socialRadius > 24.0) socialRadius = 24.0;
            if (toastCooldownSeconds < 10) toastCooldownSeconds = 10;
            if (toastCooldownSeconds > 600) toastCooldownSeconds = 600;
            if (spikeCostCoins < 0) spikeCostCoins = 0;
        }

        public BartenderModuleConfig copy() {
            BartenderModuleConfig c = new BartenderModuleConfig();
            c.enabled = enabled;
            c.drinkCostCoins = drinkCostCoins;
            c.maxDrinksPerPlayer = maxDrinksPerPlayer;
            c.cooldownSeconds = cooldownSeconds;
            c.allowRoundToast = allowRoundToast;
            c.toastCostCoins = toastCostCoins;
            c.socialRadius = socialRadius;
            c.toastCooldownSeconds = toastCooldownSeconds;
            c.allowKillerSpike = allowKillerSpike;
            c.spikeCostCoins = spikeCostCoins;
            c.normalize();
            return c;
        }
    }

    public static class BountyModuleConfig {
        public boolean enabled = false;
        public int rewardCoins = 65;
        public int bonusMinigameTokens = 1;
        public int maxClaimsPerPlayer = 1;
        public int surviveSeconds = 60;
        public double minTravelDistance = 18.0;
        public boolean allowTaskBounty = true;
        public boolean allowSurviveBounty = true;
        public boolean allowCorpseReportBounty = true;

        public void normalize() {
            if (rewardCoins < 0) rewardCoins = 0;
            if (rewardCoins > 500) rewardCoins = 500;
            if (bonusMinigameTokens < 0) bonusMinigameTokens = 0;
            if (bonusMinigameTokens > 10) bonusMinigameTokens = 10;
            if (maxClaimsPerPlayer < 1) maxClaimsPerPlayer = 1;
            if (maxClaimsPerPlayer > 5) maxClaimsPerPlayer = 5;
            if (surviveSeconds < 20) surviveSeconds = 20;
            if (surviveSeconds > 300) surviveSeconds = 300;
            if (!Double.isFinite(minTravelDistance)) minTravelDistance = 18.0;
            if (minTravelDistance < 6.0) minTravelDistance = 6.0;
            if (minTravelDistance > 64.0) minTravelDistance = 64.0;
        }

        public BountyModuleConfig copy() {
            BountyModuleConfig c = new BountyModuleConfig();
            c.enabled = enabled;
            c.rewardCoins = rewardCoins;
            c.bonusMinigameTokens = bonusMinigameTokens;
            c.maxClaimsPerPlayer = maxClaimsPerPlayer;
            c.surviveSeconds = surviveSeconds;
            c.minTravelDistance = minTravelDistance;
            c.allowTaskBounty = allowTaskBounty;
            c.allowSurviveBounty = allowSurviveBounty;
            c.allowCorpseReportBounty = allowCorpseReportBounty;
            c.normalize();
            return c;
        }
    }

    public static class SurveillanceModuleConfig {
        public boolean enabled = false;
        public double scanRadius = 5.5;
        public int maxLogEntries = 5;
        public boolean metalDetector = true;
        public double detectorGateRadius = 2.6;
        public int detectorCooldownSeconds = 25;
        public int queryCostCoins = 45;
        public int queryCooldownSeconds = 30;
        public boolean allowKillerHack = true;
        public int hackCostCoins = 50;
        public int hackDisableSeconds = 45;

        public void normalize() {
            if (!Double.isFinite(scanRadius)) scanRadius = 5.5;
            if (scanRadius < 2.0) scanRadius = 2.0;
            if (scanRadius > 16.0) scanRadius = 16.0;
            if (maxLogEntries < 2) maxLogEntries = 2;
            if (maxLogEntries > 12) maxLogEntries = 12;
            if (!Double.isFinite(detectorGateRadius)) detectorGateRadius = 2.6;
            if (detectorGateRadius < 1.5) detectorGateRadius = 1.5;
            if (detectorGateRadius > 8.0) detectorGateRadius = 8.0;
            if (detectorCooldownSeconds < 5) detectorCooldownSeconds = 5;
            if (detectorCooldownSeconds > 300) detectorCooldownSeconds = 300;
            if (queryCostCoins < 0) queryCostCoins = 0;
            if (queryCooldownSeconds < 0) queryCooldownSeconds = 0;
            if (queryCooldownSeconds > 600) queryCooldownSeconds = 600;
            if (hackCostCoins < 0) hackCostCoins = 0;
            if (hackDisableSeconds < 10) hackDisableSeconds = 10;
            if (hackDisableSeconds > 300) hackDisableSeconds = 300;
        }

        public SurveillanceModuleConfig copy() {
            SurveillanceModuleConfig c = new SurveillanceModuleConfig();
            c.enabled = enabled;
            c.scanRadius = scanRadius;
            c.maxLogEntries = maxLogEntries;
            c.metalDetector = metalDetector;
            c.detectorGateRadius = detectorGateRadius;
            c.detectorCooldownSeconds = detectorCooldownSeconds;
            c.queryCostCoins = queryCostCoins;
            c.queryCooldownSeconds = queryCooldownSeconds;
            c.allowKillerHack = allowKillerHack;
            c.hackCostCoins = hackCostCoins;
            c.hackDisableSeconds = hackDisableSeconds;
            c.normalize();
            return c;
        }
    }

    public void normalize() {
        if (faction == null) faction = Faction.NONE;
        id = safeTrim(id);
        name = (name == null || name.isBlank()) ? "NPC" : name.trim();
        subtitle = safeTrim(subtitle);
        if (showSubtitle == null) showSubtitle = showName;
        nameColor = normalizeHexColor(nameColor);
        modelType = (modelType == null || modelType.isBlank()) ? "minecraft:player" : modelType.trim();
        armStyle = normalizeEnum(armStyle, "AUTO", "AUTO", "WIDE", "SLIM");
        skinSource = safeTrim(skinSource);
        if (!Float.isFinite(scale) || scale < 0.25f) scale = 1.0f;
        if (scale > 4.0f) scale = 4.0f;
        pose = normalizeEnum(pose, "STANDING", "STANDING", "SITTING", "CROUCHING", "SLEEPING");

        Map<String, NpcItemSpec> normalizedEquip = new LinkedHashMap<>();
        if (equipment != null) {
            for (String key : EQUIPMENT_KEYS) {
                NpcItemSpec spec = equipment.get(key);
                if (spec != null) {
                    spec.normalize();
                    if (!spec.isEmpty()) normalizedEquip.put(key, spec);
                }
            }
        }
        equipment = normalizedEquip;

        if (!Double.isFinite(maxHealth) || maxHealth < 1.0) maxHealth = 20.0;
        if (maxHealth > 1024.0) maxHealth = 1024.0;
        if (respawnDelayTicks < -1) respawnDelayTicks = -1;
        if (rewardCoinsOnKill < 0) rewardCoinsOnKill = 0;

        List<NpcDropEntry> normalizedDrops = new ArrayList<>();
        if (drops != null) {
            for (NpcDropEntry d : drops) {
                if (d == null) continue;
                d.normalize();
                if (!d.item.isEmpty()) normalizedDrops.add(d);
            }
        }
        drops = normalizedDrops;

        onSpawnFunction = safeTrim(onSpawnFunction);
        onSpawnCommand = safeTrim(onSpawnCommand);
        onInteractFunction = safeTrim(onInteractFunction);
        onInteractCommand = safeTrim(onInteractCommand);
        onHurtFunction = safeTrim(onHurtFunction);
        onHurtCommand = safeTrim(onHurtCommand);
        onDeathFunction = safeTrim(onDeathFunction);
        onDeathCommand = safeTrim(onDeathCommand);

        interactMode = normalizeEnum(interactMode, "DIALOGUE",
                "NONE", "DIALOGUE", "MODULE_SERVICE", "TRADE", "DIALOGUE_AND_TRADE", "WITNESS");
        modeBeforeService = "MODULE_SERVICE".equals(interactMode)
                ? normalizeEnum(modeBeforeService, "", "NONE", "DIALOGUE", "TRADE", "DIALOGUE_AND_TRADE", "WITNESS")
                : "";
        dialogueId = safeTrim(dialogueId);
        tradeTitle = safeTrim(tradeTitle);

        List<NpcTradeOffer> normalizedTrades = new ArrayList<>();
        if (trades != null) {
            for (NpcTradeOffer offer : trades) {
                if (offer == null) continue;
                offer.normalize();
                normalizedTrades.add(offer);
            }
        }
        trades = normalizedTrades;

        movementMode = normalizeEnum(movementMode, "STATIONARY",
                "STATIONARY", "PATROL_LOOP", "PATROL_PINGPONG", "PATROL_ONCE", "WANDER");
        if (!Double.isFinite(moveSpeed) || moveSpeed <= 0.05) moveSpeed = 0.85;
        if (moveSpeed > 3.0) moveSpeed = 3.0;
        if (!Double.isFinite(wanderRadius) || wanderRadius < 1.0) wanderRadius = 5.0;
        if (wanderRadius > 48.0) wanderRadius = 48.0;

        List<NpcWaypoint> normalizedWaypoints = new ArrayList<>();
        if (waypoints != null) {
            for (NpcWaypoint wp : waypoints) {
                if (wp == null) continue;
                wp.normalize();
                normalizedWaypoints.add(wp);
            }
        }
        waypoints = normalizedWaypoints;

        if (witness == null) witness = new WitnessPatchConfig();
        witness.normalize();
        if (flee == null) flee = new FleePatchConfig();
        flee.normalize();
        if (chatter == null) chatter = new ChatterPatchConfig();
        chatter.normalize();
        if (guard == null) guard = new GuardPatchConfig();
        guard.normalize();
        if (medic == null) medic = new MedicModuleConfig();
        medic.normalize();
        if (informant == null) informant = new InformantModuleConfig();
        informant.normalize();
        if (escort == null) escort = new EscortModuleConfig();
        escort.normalize();
        if (technician == null) technician = new TechnicianModuleConfig();
        technician.normalize();
        if (gambler == null) gambler = new GamblerModuleConfig();
        gambler.normalize();
        if (coroner == null) coroner = new CoronerModuleConfig();
        coroner.normalize();
        if (conductor == null) conductor = new ConductorModuleConfig();
        conductor.normalize();
        if (bartender == null) bartender = new BartenderModuleConfig();
        bartender.normalize();
        if (bounty == null) bounty = new BountyModuleConfig();
        bounty.normalize();
        if (surveillance == null) surveillance = new SurveillanceModuleConfig();
        surveillance.normalize();
    }

    public OverlayMeta toOverlayMeta() {
        OverlayMeta meta = new OverlayMeta();
        meta.movementMode = movementMode;
        if (waypoints != null) {
            for (NpcWaypoint wp : waypoints) {
                if (wp != null) meta.waypoints.add(wp.copy());
            }
        }
        meta.witnessEnabled = witness != null && witness.enabled;
        meta.witnessRadius = witness != null ? witness.detectRadius : 0.0;
        meta.fleeEnabled = flee != null && flee.enabled;
        meta.fleeRadius = flee != null ? flee.triggerRadius : 0.0;
        meta.guardEnabled = guard != null && guard.enabled;
        meta.guardRadius = guard != null ? guard.guardRadius : 0.0;
        meta.medicAuraEnabled = medic != null && medic.enabled && medic.passiveAura;
        meta.medicAuraRadius = medic != null ? medic.auraRadius : 0.0;
        meta.coronerEnabled = coroner != null && coroner.enabled;
        meta.coronerRadius = coroner != null ? coroner.autopsyRadius : 0.0;
        meta.surveillanceEnabled = surveillance != null && surveillance.enabled;
        meta.surveillanceRadius = surveillance != null ? surveillance.scanRadius : 0.0;
        return meta;
    }

    public String toOverlayMetaJson() {
        return GSON.toJson(toOverlayMeta());
    }

    public static OverlayMeta parseOverlayMeta(String json) {
        if (json == null || json.isBlank()) return new OverlayMeta();
        try {
            OverlayMeta parsed = GSON.fromJson(json, OverlayMeta.class);
            if (parsed == null) return new OverlayMeta();
            if (parsed.waypoints == null) parsed.waypoints = new ArrayList<>();
            if (parsed.movementMode == null) parsed.movementMode = "STATIONARY";
            return parsed;
        } catch (Exception e) {
            return new OverlayMeta();
        }
    }

    public NpcConfigData copy() {
        NpcConfigData copy = fromJson(toJson());
        return copy != null ? copy : new NpcConfigData();
    }

    public String toJson() {
        return GSON.toJson(this);
    }

    public static NpcConfigData fromJson(String json) {
        if (json == null || json.isBlank()) {
            NpcConfigData data = new NpcConfigData();
            data.normalize();
            return data;
        }
        NpcConfigData parsed = GSON.fromJson(json, NpcConfigData.class);
        if (parsed == null) parsed = new NpcConfigData();
        parsed.normalize();
        return parsed;
    }

    public int parseNameColorRgb() {
        try {
            String hex = nameColor.startsWith("#") ? nameColor.substring(1) : nameColor;
            return Integer.parseUnsignedInt(hex, 16) & 0xFFFFFF;
        } catch (Exception e) {
            return 0xFFFFFF;
        }
    }

    public boolean isPlayerModel() {
        return "minecraft:player".equalsIgnoreCase(modelType) || "player".equalsIgnoreCase(modelType);
    }

    private static String safeTrim(String s) {
        return s == null ? "" : s.trim();
    }

    private static String normalizeHexColor(String c) {
        if (c == null || c.isBlank()) return "#FFFFFF";
        String s = c.trim();
        if (!s.startsWith("#")) s = "#" + s;
        if (s.length() != 7) return "#FFFFFF";
        try {
            Integer.parseUnsignedInt(s.substring(1), 16);
            return s.toUpperCase(Locale.ROOT);
        } catch (NumberFormatException e) {
            return "#FFFFFF";
        }
    }

    private static String normalizeEnum(String val, String def, String... allowed) {
        if (val == null || val.isBlank()) return def;
        String upper = val.trim().toUpperCase(Locale.ROOT);
        for (String a : allowed) {
            if (a.equals(upper)) return upper;
        }
        return def;
    }

    private static List<String> cleanStrings(List<String> src) {
        List<String> out = new ArrayList<>();
        if (src == null) return out;
        for (String s : src) {
            if (s != null && !s.isBlank()) out.add(s.trim());
        }
        return out;
    }
}
