package net.exmo.sre.npc.runtime;

import io.wifi.starrailexpress.SRE;
import net.exmo.sre.client.chat.ChatDialogueManager;
import net.exmo.sre.npc.data.NpcConfigData;
import net.exmo.sre.npc.data.NpcItemSpec;
import net.exmo.sre.npc.data.NpcTradeOffer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 服务端 NPC 预设模板库：存储在 {@code <world>/sre_npc_presets/*.json}，首次自动生成 4 套常用模板。
 */
public final class NpcPresetManager {

    private static final Map<String, NpcConfigData> presets = new ConcurrentHashMap<>();
    private static @Nullable Path presetDir;

    private NpcPresetManager() {
    }

    public static String sanitizeId(String raw) {
        return ChatDialogueManager.sanitizeId(raw);
    }

    public static synchronized void load(MinecraftServer server) {
        presets.clear();
        if (server == null) return;
        presetDir = server.getWorldPath(LevelResource.ROOT).resolve("sre_npc_presets");
        boolean freshlyCreated = !Files.isDirectory(presetDir);
        try {
            Files.createDirectories(presetDir);
        } catch (IOException e) {
            SRE.LOGGER.error("[SRE-NPC] Failed to create sre_npc_presets directory", e);
            return;
        }

        if (freshlyCreated) {
            seedBuiltins();
        } else {
            seedMissingBuiltins();
        }

        try (DirectoryStream<Path> stream = Files.newDirectoryStream(presetDir, "*.json")) {
            for (Path file : stream) {
                try {
                    String raw = Files.readString(file, StandardCharsets.UTF_8);
                    NpcConfigData cfg = NpcConfigData.fromJson(raw);
                    String fileId = sanitizeId(file.getFileName().toString().replace(".json", ""));
                    String key = !cfg.id.isEmpty() ? sanitizeId(cfg.id) : fileId;
                    if (!key.isEmpty()) {
                        cfg.id = key;
                        presets.put(key, cfg);
                    }
                } catch (Exception e) {
                    SRE.LOGGER.warn("[SRE-NPC] Failed to read preset '{}': {}", file.getFileName(), e.getMessage());
                }
            }
        } catch (IOException e) {
            SRE.LOGGER.error("[SRE-NPC] Failed to list sre_npc_presets directory", e);
        }

        if (presets.isEmpty()) {
            seedBuiltins();
        }
        SRE.LOGGER.info("[SRE-NPC] Loaded {} NPC preset(s)", presets.size());
    }

    public static synchronized void clearOnStop() {
        presets.clear();
        presetDir = null;
    }

    private static void seedBuiltins() {
        Map<String, NpcConfigData> builtins = createBuiltinPresets();
        for (var entry : builtins.entrySet()) {
            presets.put(entry.getKey(), entry.getValue());
            writePresetFileQuietly(entry.getKey(), entry.getValue());
        }
    }

    private static void seedMissingBuiltins() {
        if (presetDir == null) return;
        Map<String, NpcConfigData> builtins = createBuiltinPresets();
        for (var entry : builtins.entrySet()) {
            Path target = presetDir.resolve(entry.getKey() + ".json");
            if (!Files.exists(target)) {
                writePresetFileQuietly(entry.getKey(), entry.getValue());
            }
        }
    }

    public static synchronized boolean savePreset(MinecraftServer server, String rawId, NpcConfigData cfg) {
        if (server == null || cfg == null) return false;
        String id = sanitizeId(rawId);
        if (id.isEmpty()) return false;
        if (presetDir == null) {
            presetDir = server.getWorldPath(LevelResource.ROOT).resolve("sre_npc_presets");
        }
        NpcConfigData copy = cfg.copy();
        copy.id = id;
        copy.waypoints.clear();
        copy.normalize();
        presets.put(id, copy);
        return writePresetFileQuietly(id, copy);
    }

    public static synchronized boolean deletePreset(MinecraftServer server, String rawId) {
        String id = sanitizeId(rawId);
        if (id.isEmpty()) return false;
        presets.remove(id);
        if (presetDir == null && server != null) {
            presetDir = server.getWorldPath(LevelResource.ROOT).resolve("sre_npc_presets");
        }
        if (presetDir == null) return false;
        try {
            return Files.deleteIfExists(presetDir.resolve(id + ".json"));
        } catch (IOException e) {
            return false;
        }
    }

    public static @Nullable NpcConfigData get(String id) {
        String clean = sanitizeId(id);
        return clean.isEmpty() ? null : presets.get(clean);
    }

    public static Map<String, NpcConfigData> getAll() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(presets));
    }

    /** 构建 14 套纯数据内置模板（供首次开服初始化与单元测试）。 */
    public static Map<String, NpcConfigData> createBuiltinPresets() {
        Map<String, NpcConfigData> map = new LinkedHashMap<>();

        // 1. 列车补给商人
        NpcConfigData merchant = new NpcConfigData();
        merchant.id = "merchant";
        merchant.name = "列车补给商";
        merchant.subtitle = "补给与以物换物";
        merchant.nameColor = "#FFD700";
        merchant.modelType = "minecraft:villager";
        merchant.interactMode = "TRADE";
        merchant.tradeTitle = "列车补给站";
        merchant.chatter.enabled = true;
        merchant.chatter.lines = List.of("新鲜补给，欢迎选购！", "手头紧的话也能以物换物哦~");
        NpcTradeOffer offer1 = new NpcTradeOffer();
        offer1.id = "bread_bundle";
        offer1.costCoins = 15;
        offer1.rewardItems.add(new NpcItemSpec("minecraft:bread", 2));
        offer1.description = "金币购买干粮";
        NpcTradeOffer offer2 = new NpcTradeOffer();
        offer2.id = "emerald_barter";
        offer2.costItems.add(new NpcItemSpec("minecraft:emerald", 1));
        offer2.rewardCoins = 25;
        offer2.description = "绿宝石兑换金币";
        merchant.trades.add(offer1);
        merchant.trades.add(offer2);
        merchant.normalize();
        map.put(merchant.id, merchant);

        // 2. 胆小目击乘客
        NpcConfigData witness = new NpcConfigData();
        witness.id = "timid_witness";
        witness.name = "胆小乘客";
        witness.subtitle = "容易受惊的目击者";
        witness.nameColor = "#A8D8FF";
        witness.interactMode = "WITNESS";
        witness.movementMode = "WANDER";
        witness.wanderRadius = 4.0;
        witness.witness.enabled = true;
        witness.witness.detectRadius = 16.0;
        witness.witness.cluePrecision = "EXACT";
        witness.witness.canIdentifyKiller = true;
        witness.witness.bribeCoins = 40;
        witness.witness.fleeOnWitness = true;
        witness.flee.enabled = true;
        witness.flee.triggerMode = "WITNESS_OR_HURT";
        witness.chatter.enabled = true;
        witness.chatter.lines = List.of("这趟列车真安静……", "希望能平安到达终点站。");
        witness.chatter.witnessPanicLines = List.of("救命！有人行凶！", "别过来！我什么都不知道！");
        witness.normalize();
        map.put(witness.id, witness);

        // 3. 巡逻安保警卫
        NpcConfigData guard = new NpcConfigData();
        guard.id = "security_guard";
        guard.name = "列车安保";
        guard.subtitle = "武装警戒巡逻";
        guard.nameColor = "#5EB7D8";
        guard.modelType = "minecraft:iron_golem";
        guard.killable = true;
        guard.maxHealth = 60.0;
        guard.interactMode = "DIALOGUE";
        guard.movementMode = "PATROL_LOOP";
        guard.moveSpeed = 1.0;
        guard.guard.enabled = true;
        guard.guard.reactMode = "WARN_AND_EXPOSE";
        guard.guard.guardRadius = 14.0;
        guard.guard.exposeGlowSeconds = 10;
        guard.guard.stunSlowSeconds = 4;
        guard.chatter.enabled = true;
        guard.chatter.lines = List.of("保持秩序，严禁携带违禁武器。", "安保巡检中……");
        guard.normalize();
        map.put(guard.id, guard);

        // 4. 大厅常驻引导员
        NpcConfigData guide = new NpcConfigData();
        guide.id = "lobby_guide";
        guide.name = "帕姆引导员";
        guide.subtitle = "大厅常驻服务";
        guide.nameColor = "#F0C878";
        guide.persistentLobby = true;
        guide.interactMode = "DIALOGUE";
        guide.dialogueId = "example_welcome";
        guide.chatter.enabled = true;
        guide.chatter.lines = List.of("欢迎来到星穹列车！右键我查看指引~");
        guide.normalize();
        map.put(guide.id, guide);

        // 5. 列车船医
        NpcConfigData medic = new NpcConfigData();
        medic.id = "train_medic";
        medic.name = "列车船医";
        medic.subtitle = "急救站与解毒服务";
        medic.nameColor = "#72C17B";
        medic.interactMode = "MODULE_SERVICE";
        medic.equipment.put("mainhand", new NpcItemSpec("minecraft:potion", 1));
        medic.medic.enabled = true;
        medic.medic.passiveAura = true;
        medic.medic.auraRadius = 6.0;
        medic.medic.auraMaxMoodCap = 0.65f;
        medic.medic.treatCostCoins = 65;
        medic.medic.shieldCostCoins = 140;
        medic.medic.timedShieldSeconds = 35;
        medic.medic.maxShieldsPerPlayer = 1;
        medic.chatter.enabled = true;
        medic.chatter.lines = List.of("身体不适或中毒了吗？我这里随时接诊。", "深呼吸，稳住情绪。");
        medic.normalize();
        map.put(medic.id, medic);

        // 6. 黑市情报商
        NpcConfigData broker = new NpcConfigData();
        broker.id = "intel_broker";
        broker.name = "黑市线人";
        broker.subtitle = "出售动态局势情报";
        broker.nameColor = "#E0AD5B";
        broker.interactMode = "MODULE_SERVICE";
        broker.equipment.put("mainhand", new NpcItemSpec("minecraft:spyglass", 1));
        broker.informant.enabled = true;
        broker.informant.intelCostCoins = 60;
        broker.informant.maxPurchasesPerPlayer = 2;
        broker.informant.revealSuspectName = false;
        broker.informant.accuracy = 0.85;
        broker.chatter.enabled = true;
        broker.chatter.lines = List.of("只要价钱合适，整列车的一举一动我都清楚。");
        broker.normalize();
        map.put(broker.id, broker);

        // 7. 雇佣随行保镖
        NpcConfigData bodyguard = new NpcConfigData();
        bodyguard.id = "hired_bodyguard";
        bodyguard.name = "铁卫保镖";
        bodyguard.subtitle = "付费贴身护卫";
        bodyguard.nameColor = "#5EB7D8";
        bodyguard.killable = true;
        bodyguard.maxHealth = 45.0;
        bodyguard.interactMode = "MODULE_SERVICE";
        bodyguard.equipment.put("mainhand", new NpcItemSpec("minecraft:iron_sword", 1));
        bodyguard.equipment.put("chest", new NpcItemSpec("minecraft:iron_chestplate", 1));
        bodyguard.escort.enabled = true;
        bodyguard.escort.hireCostCoins = 90;
        bodyguard.escort.durationSeconds = 45;
        bodyguard.escort.restCooldownSeconds = 35;
        bodyguard.escort.grantHireShield = false;
        bodyguard.guard.enabled = true;
        bodyguard.guard.reactMode = "WARN_ARMED";
        bodyguard.chatter.enabled = true;
        bodyguard.chatter.lines = List.of("雇主的安全由我负责。");
        bodyguard.normalize();
        map.put(bodyguard.id, bodyguard);

        // 8. 电力抢修员
        NpcConfigData tech = new NpcConfigData();
        tech.id = "power_technician";
        tech.name = "列车电工";
        tech.subtitle = "停电抢修与应急照明";
        tech.nameColor = "#F0C878";
        tech.interactMode = "MODULE_SERVICE";
        tech.equipment.put("mainhand", new NpcItemSpec("minecraft:lantern", 1));
        tech.technician.enabled = true;
        tech.technician.autoRepairBlackout = false;
        tech.technician.autoRepairSeconds = 18;
        tech.technician.instantRepairCostCoins = 95;
        tech.technician.repairCooldownSeconds = 75;
        tech.technician.offerNightVision = true;
        tech.chatter.enabled = true;
        tech.chatter.lines = List.of("电路检修正常，遇到停电找我就对了。");
        tech.normalize();
        map.put(tech.id, tech);

        // 9. 幸运荷官
        NpcConfigData gambler = new NpcConfigData();
        gambler.id = "lucky_gambler";
        gambler.name = "列车荷官";
        gambler.subtitle = "幸运轮盘盲盒";
        gambler.nameColor = "#FF88D1";
        gambler.interactMode = "MODULE_SERVICE";
        gambler.equipment.put("mainhand", new NpcItemSpec("minecraft:emerald", 1));
        gambler.gambler.enabled = true;
        gambler.gambler.rollCostCoins = 35;
        gambler.gambler.maxPlaysPerPlayer = 3;
        gambler.gambler.jackpotCoins = 110;
        gambler.gambler.prizePool.add(new NpcItemSpec("minecraft:golden_apple", 1));
        gambler.gambler.prizePool.add(new NpcItemSpec("minecraft:emerald", 2));
        gambler.chatter.enabled = true;
        gambler.chatter.lines = List.of("来转一圈轮盘吗？下一个头奖就是你！");
        gambler.normalize();
        map.put(gambler.id, gambler);

        // 10. 列车法医
        NpcConfigData coroner = new NpcConfigData();
        coroner.id = "forensic_coroner";
        coroner.name = "列车法医";
        coroner.subtitle = "死因尸检与毒理筛查";
        coroner.nameColor = "#C78CFF";
        coroner.interactMode = "MODULE_SERVICE";
        coroner.equipment.put("mainhand", new NpcItemSpec("minecraft:shears", 1));
        coroner.coroner.enabled = true;
        coroner.coroner.autopsyRadius = 20.0;
        coroner.coroner.autopsyCostCoins = 55;
        coroner.coroner.toxScreenCostCoins = 40;
        coroner.chatter.enabled = true;
        coroner.chatter.lines = List.of("任何伪装都骗不过尸体上的细节。");
        coroner.normalize();
        map.put(coroner.id, coroner);

        // 11. 列车乘务长
        NpcConfigData conductor = new NpcConfigData();
        conductor.id = "train_conductor";
        conductor.name = "列车乘务长";
        conductor.subtitle = "车厢门控与任务调配";
        conductor.nameColor = "#D9A441";
        conductor.interactMode = "MODULE_SERVICE";
        conductor.equipment.put("mainhand", new NpcItemSpec("minecraft:compass", 1));
        conductor.conductor.enabled = true;
        conductor.conductor.doorRadius = 16.0;
        conductor.conductor.doorServiceCostCoins = 50;
        conductor.conductor.rerollTaskCostCoins = 35;
        conductor.chatter.enabled = true;
        conductor.chatter.lines = List.of("请保管好车票，遇到卡死车门可向我求助。");
        conductor.normalize();
        map.put(conductor.id, conductor);

        // 12. 餐车调酒师
        NpcConfigData bartender = new NpcConfigData();
        bartender.id = "dining_bartender";
        bartender.name = "餐车调酒师";
        bartender.subtitle = "特调饮品与吧台社交";
        bartender.nameColor = "#FF9E7D";
        bartender.interactMode = "MODULE_SERVICE";
        bartender.equipment.put("mainhand", new NpcItemSpec("minecraft:glass_bottle", 1));
        bartender.bartender.enabled = true;
        bartender.bartender.drinkCostCoins = 40;
        bartender.bartender.toastCostCoins = 85;
        bartender.chatter.enabled = true;
        bartender.chatter.lines = List.of("今晚想喝点什么？莫吉托还是马提尼？");
        bartender.normalize();
        map.put(bartender.id, bartender);

        // 13. 巡查委托官
        NpcConfigData bounty = new NpcConfigData();
        bounty.id = "bounty_officer";
        bounty.name = "列车委托官";
        bounty.subtitle = "限时巡查悬赏令";
        bounty.nameColor = "#72C17B";
        bounty.interactMode = "MODULE_SERVICE";
        bounty.equipment.put("mainhand", new NpcItemSpec("minecraft:writable_book", 1));
        bounty.bounty.enabled = true;
        bounty.bounty.rewardCoins = 65;
        bounty.bounty.bonusMinigameTokens = 1;
        bounty.bounty.maxClaimsPerPlayer = 1;
        bounty.chatter.enabled = true;
        bounty.chatter.lines = List.of("有兴趣接一份列车安全巡查委托吗？");
        bounty.normalize();
        map.put(bounty.id, bounty);

        // 14. 安检监控岗
        NpcConfigData surv = new NpcConfigData();
        surv.id = "security_checkpoint";
        surv.name = "安检监控官";
        surv.subtitle = "通行日志与金属侦测";
        surv.nameColor = "#E0AD5B";
        surv.interactMode = "MODULE_SERVICE";
        surv.equipment.put("mainhand", new NpcItemSpec("minecraft:spyglass", 1));
        surv.surveillance.enabled = true;
        surv.surveillance.scanRadius = 5.5;
        surv.surveillance.metalDetector = true;
        surv.surveillance.queryCostCoins = 45;
        surv.chatter.enabled = true;
        surv.chatter.lines = List.of("请有序通过安检通道，配合例行检查。");
        surv.normalize();
        map.put(surv.id, surv);

        return map;
    }

    private static boolean writePresetFileQuietly(String id, NpcConfigData cfg) {
        if (presetDir == null) return false;
        try {
            Files.createDirectories(presetDir);
            Files.writeString(presetDir.resolve(id + ".json"), cfg.toJson(), StandardCharsets.UTF_8);
            return true;
        } catch (IOException e) {
            SRE.LOGGER.error("[SRE-NPC] Failed to save preset '{}'", id, e);
            return false;
        }
    }
}
