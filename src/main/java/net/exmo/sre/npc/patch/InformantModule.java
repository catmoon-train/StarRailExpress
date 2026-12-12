package net.exmo.sre.npc.patch;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import net.exmo.sre.client.chat.ChatDialogueData;
import net.exmo.sre.npc.data.NpcConfigData;
import net.exmo.sre.npc.entity.SreNpcEntity;
import net.exmo.sre.npc.runtime.NpcDialogueSessionManager;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;

/**
 * 情报线人模块：实时统计本局幸存人数、特殊职业风声、高危持械目标动向与未发现遗体方位。
 */
public final class InformantModule implements NpcModule {

    private static final String COOLDOWN_KEY = "informant_intel";
    private static final String COOLDOWN_MISINFO = "informant_misinfo";
    private static final String COUNT_INTEL = "informant_buys";

    @Override
    public String id() {
        return "informant";
    }

    @Override
    public String displayName() {
        return "情报线人";
    }

    @Override
    public boolean isEnabled(NpcConfigData config) {
        return config != null && config.informant != null && config.informant.enabled;
    }

    @Override
    public boolean isInteractiveService(NpcConfigData config) {
        return isEnabled(config);
    }

    @Override
    public void onReset(SreNpcEntity npc) {
        npc.clearFalseIntelCharges();
    }

    @Override
    public void appendServiceGreeting(SreNpcEntity npc, ServerPlayer player, List<String> notes) {
        NpcConfigData.InformantModuleConfig cfg = npc.getConfig().informant;
        if (cfg.maxPurchasesPerPlayer > 0) {
            int used = npc.getModulePlayerCount(COUNT_INTEL, player.getUUID());
            notes.add("消息灵通，知道不少列车上的内部风声（本局可用 " + used + "/" + cfg.maxPurchasesPerPlayer + " 次）。");
        } else {
            notes.add("消息灵通，知道不少列车上的内部风声。");
        }
    }

    @Override
    public void appendServiceChoices(SreNpcEntity npc, ServerPlayer player, List<ChatDialogueData.DialogueChoice> out) {
        NpcConfigData.InformantModuleConfig cfg = npc.getConfig().informant;
        if (cfg.allowAliveCensus) {
            out.add(makeIntelChoice("打听列车幸存人数与遗体状况", "ALIVE_CENSUS", cfg.intelCostCoins));
        }
        if (cfg.allowRolePresence) {
            out.add(makeIntelChoice("打听本局特殊身份风声", "ROLE_PRESENCE", cfg.intelCostCoins));
        }
        if (cfg.allowSuspectRadar) {
            out.add(makeIntelChoice("追查附近持械/靠近遗体的异常动向", "SUSPECT_RADAR", cfg.intelCostCoins));
        }
        if (cfg.allowCorpseLocator) {
            out.add(makeIntelChoice("打听未处理的现场遗体方位", "CORPSE_LOCATOR", cfg.intelCostCoins));
        }
        if (cfg.allowKillerMisinfo && NpcModuleRegistry.isKillerPlayer(player)) {
            ChatDialogueData.DialogueChoice plant = new ChatDialogueData.DialogueChoice();
            plant.text = "【暗中收买】散播一条误导假线报";
            plant.costCoins = cfg.misinfoCostCoins;
            plant.actionType = "PLANT_FALSE_INTEL";
            plant.nextLine = 0;
            plant.failLine = "当前无法散播假线报！";
            out.add(plant);
        }
    }

    private static ChatDialogueData.DialogueChoice makeIntelChoice(String text, String arg, int cost) {
        ChatDialogueData.DialogueChoice c = new ChatDialogueData.DialogueChoice();
        c.text = text;
        c.costCoins = cost;
        c.actionType = "BUY_INTEL";
        c.actionArg = arg;
        c.nextLine = -1;
        c.failLine = "当前无法购买情报！";
        return c;
    }

    @Override
    public ActionCheck checkAction(SreNpcEntity npc, ServerPlayer player, String actionType, String actionArg) {
        NpcConfigData.InformantModuleConfig cfg = npc.getConfig().informant;
        if ("BUY_INTEL".equals(actionType)) {
            if (!cfg.enabled) return new ActionCheck(false, "模块未启用");
            if (cfg.maxPurchasesPerPlayer > 0
                    && npc.getModulePlayerCount(COUNT_INTEL, player.getUUID()) >= cfg.maxPurchasesPerPlayer) {
                return new ActionCheck(false, "线报购买次数已满");
            }
            long now = player.serverLevel().getGameTime();
            long rem = npc.getModuleCooldownRemainingTicks(COOLDOWN_KEY, player.getUUID(), now);
            if (rem > 0) return new ActionCheck(false, "情报核实冷却 " + ((rem + 19) / 20) + "s");
            return ActionCheck.OK;
        }
        if ("PLANT_FALSE_INTEL".equals(actionType)) {
            if (!cfg.enabled || !cfg.allowKillerMisinfo) return new ActionCheck(false, "功能未开启");
            if (!NpcModuleRegistry.isKillerPlayer(player)) return new ActionCheck(false, "仅限杀手阵营");
            long now = player.serverLevel().getGameTime();
            long rem = npc.getModuleCooldownRemainingTicks(COOLDOWN_MISINFO, player.getUUID(), now);
            if (rem > 0) return new ActionCheck(false, "冷却中 " + ((rem + 19) / 20) + "s");
            return ActionCheck.OK;
        }
        return ActionCheck.OK;
    }

    @Override
    public boolean handleAction(SreNpcEntity npc, ServerPlayer player, String actionType,
                                String actionArg, boolean allowOpenReplyDialogue) {
        NpcConfigData cfg = npc.getConfig();
        if (!cfg.informant.enabled) return false;
        long now = player.serverLevel().getGameTime();

        if ("PLANT_FALSE_INTEL".equals(actionType)) {
            if (!cfg.informant.allowKillerMisinfo || !NpcModuleRegistry.isKillerPlayer(player)) return false;
            npc.setModuleCooldown(COOLDOWN_MISINFO, player.getUUID(), now + 60L * 20L);
            npc.addPlantedFalseIntelCharge();
            player.displayClientMessage(Component.literal("已暗中买通线人，下一份被查询的线报将带有误导信息！")
                    .withStyle(ChatFormatting.DARK_RED), true);
            npc.setChatterBubble("放心，我知道该怎么应付下一位打听的人。", 60);
            return true;
        }

        if (!"BUY_INTEL".equals(actionType)) return false;

        npc.setModuleCooldown(COOLDOWN_KEY, player.getUUID(), now + cfg.informant.cooldownSeconds * 20L);
        npc.incrementModulePlayerCount(COUNT_INTEL, player.getUUID());

        String category = resolveCategory(npc, cfg.informant, actionArg);
        boolean plantedMisinfo = !NpcModuleRegistry.isKillerPlayer(player) && npc.consumePlantedFalseIntelCharge();
        boolean accurate = !plantedMisinfo && npc.getRandom().nextDouble() <= cfg.informant.accuracy;
        String report = plantedMisinfo
                ? buildMisinfoReport(npc, category)
                : buildReport(npc, player, cfg.informant, category, accurate);

        npc.setChatterBubble("嘘……这消息只有你知道。", 60);
        if (allowOpenReplyDialogue) {
            ChatDialogueData reply = new ChatDialogueData();
            reply.id = "__informant_reply__:" + npc.getId();
            reply.title = cfg.name + " - 线报简报";
            ChatDialogueData.DialogueLine line = new ChatDialogueData.DialogueLine(
                    cfg.name, report, cfg.nameColor, "");
            ChatDialogueData.DialogueChoice back = new ChatDialogueData.DialogueChoice();
            back.text = "查看其他服务";
            back.actionType = "OPEN_MODULE_HUB";
            line.choices.add(back);
            ChatDialogueData.DialogueChoice close = new ChatDialogueData.DialogueChoice();
            close.text = "记下了";
            close.nextLine = -1;
            line.choices.add(close);
            reply.lines.add(line);
            reply.normalize();
            NpcDialogueSessionManager.openDynamicDialogue(player, reply, npc, "");
        } else {
            player.displayClientMessage(Component.literal("【线报】" + report).withStyle(ChatFormatting.GOLD), false);
        }
        return true;
    }

    private static String resolveCategory(SreNpcEntity npc, NpcConfigData.InformantModuleConfig cfg, String rawArg) {
        String arg = rawArg == null ? "" : rawArg.trim().toUpperCase();
        if (!arg.isEmpty()) return arg;
        List<String> enabled = new ArrayList<>();
        if (cfg.allowAliveCensus) enabled.add("ALIVE_CENSUS");
        if (cfg.allowRolePresence) enabled.add("ROLE_PRESENCE");
        if (cfg.allowSuspectRadar) enabled.add("SUSPECT_RADAR");
        if (cfg.allowCorpseLocator) enabled.add("CORPSE_LOCATOR");
        if (enabled.isEmpty()) return "ALIVE_CENSUS";
        return enabled.get(npc.getRandom().nextInt(enabled.size()));
    }

    private static String buildReport(SreNpcEntity npc, ServerPlayer buyer,
                                      NpcConfigData.InformantModuleConfig cfg, String category, boolean accurate) {
        if (!(npc.level() instanceof ServerLevel level)) return "暂时没有可核实的消息。";
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);

        return switch (category) {
            case "ROLE_PRESENCE" -> {
                List<String> interesting = new ArrayList<>();
                for (ServerPlayer sp : level.players()) {
                    if (!sp.isAlive() || sp.isSpectator()) continue;
                    SRERole role = game.getRole(sp);
                    if (role == null || role.identifier() == null) continue;
                    String path = role.identifier().getPath();
                    if (!"civilian".equalsIgnoreCase(path)) {
                        interesting.add(path);
                    }
                }
                if (!accurate) {
                    yield "风声很乱……听说车上藏着好几个身份不明的乘客，务必当心暗处。";
                }
                if (interesting.isEmpty()) {
                    yield "据我探听，目前活跃的乘客大多身份普通，暂未确认特殊角色信号。";
                }
                String picked = interesting.get(npc.getRandom().nextInt(interesting.size()));
                yield "可靠消息：这趟列车上确实存在【" + picked + "】正在活动，多留意身边人。";
            }
            case "SUSPECT_RADAR" -> {
                ServerPlayer nearestThreat = null;
                String threatReason = "";
                double bestSq = Double.MAX_VALUE;
                double maxSq = cfg.scanRadius * cfg.scanRadius;
                List<PlayerBodyEntity> bodies = level.getEntitiesOfClass(
                        PlayerBodyEntity.class,
                        npc.getBoundingBox().inflate(cfg.scanRadius));
                for (ServerPlayer sp : level.players()) {
                    if (sp == buyer || !sp.isAlive() || sp.isSpectator() || sp.isCreative()) continue;
                    double distSq = npc.distanceToSqr(sp);
                    if (distSq > maxSq) continue;
                    boolean armed = FleePatch.isArmed(sp.getMainHandItem()) || FleePatch.isArmed(sp.getOffhandItem());
                    boolean nearBody = false;
                    if (!armed) {
                        for (PlayerBodyEntity b : bodies) {
                            if (sp.distanceToSqr(b) <= 7.0 * 7.0) {
                                nearBody = true;
                                break;
                            }
                        }
                    }
                    if (!armed && !nearBody) continue;
                    if (distSq < bestSq) {
                        bestSq = distSq;
                        nearestThreat = sp;
                        threatReason = armed ? "亮出可疑器械" : "在遗体旁长时间徘徊";
                    }
                }
                if (!accurate) {
                    yield "刚刚车厢人来人往，好几个身影在走道附近闪过，我也分不清谁举动异常。";
                }
                if (nearestThreat == null) {
                    yield "附近 " + (int) cfg.scanRadius + " 格内暂时风平浪静，没人当众亮器械或靠近遗体。";
                }
                String dir = WitnessPatch.computeDirection(npc.position(), nearestThreat.position());
                if (cfg.revealSuspectName && bestSq <= 12.0 * 12.0) {
                    String apparent = WitnessPatch.resolveApparentPlayerName(level, nearestThreat);
                    yield "高危预警！刚才【" + apparent + "】在我的" + dir + threatReason + "！";
                }
                yield "异动信号：有人在我的" + dir + threatReason + "，经过那边当心！";
            }
            case "CORPSE_LOCATOR" -> {
                List<PlayerBodyEntity> bodies = level.getEntitiesOfClass(
                        PlayerBodyEntity.class,
                        npc.getBoundingBox().inflate(cfg.scanRadius * 1.5));
                if (!accurate && !bodies.isEmpty()) {
                    yield "我隐约闻到血腥味，但黑灯瞎火的，没看清到底在哪个方向……";
                }
                PlayerBodyEntity nearest = null;
                double bestSq = Double.MAX_VALUE;
                for (PlayerBodyEntity b : bodies) {
                    double d = npc.distanceToSqr(b);
                    if (d < bestSq) {
                        bestSq = d;
                        nearest = b;
                    }
                }
                if (nearest == null) {
                    yield "我搜了一圈，搜索范围内暂未发现遇害者遗体。";
                }
                yield "最新急报：在我" + WitnessPatch.computeDirection(npc.position(), nearest.position()) + "发现了一具遇害者遗体！";
            }
            default -> {
                int aliveCount = 0;
                for (ServerPlayer sp : level.players()) {
                    if (sp.isAlive() && !sp.isSpectator() && (!game.isRunning() || !sp.isCreative())) {
                        aliveCount++;
                    }
                }
                int bodiesCount = level.getEntitiesOfClass(
                        PlayerBodyEntity.class,
                        npc.getBoundingBox().inflate(cfg.scanRadius * 2.0)).size();
                if (!accurate) {
                    aliveCount = Math.max(1, aliveCount + (npc.getRandom().nextBoolean() ? 1 : -1));
                }
                yield String.format("粗略清点：列车当前约有 %d 名存活乘员，搜索区内发现 %d 具遗体。",
                        aliveCount, bodiesCount);
            }
        };
    }

    private static String buildMisinfoReport(SreNpcEntity npc, String category) {
        String[] dirs = {"东侧", "西侧", "南侧", "北侧"};
        String dir = dirs[npc.getRandom().nextInt(dirs.length)];
        return switch (category) {
            case "ROLE_PRESENCE" -> "我听说这趟列车上混进了额外帮凶，不过目前各车厢都安安静静的。";
            case "SUSPECT_RADAR" -> "急报！刚刚有人提着凶器往" + dir + "（约 18 格外）急匆匆跑过去了！";
            case "CORPSE_LOCATOR" -> "我刚隐约听见" + dir + "（约 22 格外）有人倒地，建议去那边搜查一下。";
            default -> "刚才粗略点过一遍，一切正常，周围连一具遗体都没有。";
        };
    }
}
