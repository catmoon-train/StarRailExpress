package net.exmo.sre.npc.patch;
import io.wifi.utils.SreI18n;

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
        return SreI18n.tr("sre.auto.772a32941496");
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
            notes.add(SreI18n.tr("sre.auto.9075268436ab") + used + "/" + cfg.maxPurchasesPerPlayer + SreI18n.tr("sre.auto.77fe34e93451"));
        } else {
            notes.add(SreI18n.tr("sre.auto.21c284f72bd7"));
        }
    }

    @Override
    public void appendServiceChoices(SreNpcEntity npc, ServerPlayer player, List<ChatDialogueData.DialogueChoice> out) {
        NpcConfigData.InformantModuleConfig cfg = npc.getConfig().informant;
        if (cfg.allowAliveCensus) {
            out.add(makeIntelChoice(SreI18n.tr("sre.auto.a7946f20fdd2"), "ALIVE_CENSUS", cfg.intelCostCoins));
        }
        if (cfg.allowRolePresence) {
            out.add(makeIntelChoice(SreI18n.tr("sre.auto.37b2fe52793a"), "ROLE_PRESENCE", cfg.intelCostCoins));
        }
        if (cfg.allowSuspectRadar) {
            out.add(makeIntelChoice(SreI18n.tr("sre.auto.9b5685655175"), "SUSPECT_RADAR", cfg.intelCostCoins));
        }
        if (cfg.allowCorpseLocator) {
            out.add(makeIntelChoice(SreI18n.tr("sre.auto.c4e01885c796"), "CORPSE_LOCATOR", cfg.intelCostCoins));
        }
        if (cfg.allowKillerMisinfo && NpcModuleRegistry.isKillerPlayer(player)) {
            ChatDialogueData.DialogueChoice plant = new ChatDialogueData.DialogueChoice();
            plant.text = SreI18n.tr("sre.auto.9a472cc4564c");
            plant.costCoins = cfg.misinfoCostCoins;
            plant.actionType = "PLANT_FALSE_INTEL";
            plant.nextLine = 0;
            plant.failLine = SreI18n.tr("sre.auto.6966db1c5228");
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
        c.failLine = SreI18n.tr("sre.auto.145261faebf3");
        return c;
    }

    @Override
    public ActionCheck checkAction(SreNpcEntity npc, ServerPlayer player, String actionType, String actionArg) {
        NpcConfigData.InformantModuleConfig cfg = npc.getConfig().informant;
        if ("BUY_INTEL".equals(actionType)) {
            if (!cfg.enabled) return new ActionCheck(false, SreI18n.tr("sre.auto.ec27e8b36fcc"));
            if (cfg.maxPurchasesPerPlayer > 0
                    && npc.getModulePlayerCount(COUNT_INTEL, player.getUUID()) >= cfg.maxPurchasesPerPlayer) {
                return new ActionCheck(false, SreI18n.tr("sre.auto.b9883d746cff"));
            }
            long now = player.serverLevel().getGameTime();
            long rem = npc.getModuleCooldownRemainingTicks(COOLDOWN_KEY, player.getUUID(), now);
            if (rem > 0) return new ActionCheck(false, SreI18n.tr("sre.auto.710e0d900704") + ((rem + 19) / 20) + "s");
            return ActionCheck.OK;
        }
        if ("PLANT_FALSE_INTEL".equals(actionType)) {
            if (!cfg.enabled || !cfg.allowKillerMisinfo) return new ActionCheck(false, SreI18n.tr("sre.auto.e7d3ca278ef4"));
            if (!NpcModuleRegistry.isKillerPlayer(player)) return new ActionCheck(false, SreI18n.tr("sre.auto.961c36806958"));
            long now = player.serverLevel().getGameTime();
            long rem = npc.getModuleCooldownRemainingTicks(COOLDOWN_MISINFO, player.getUUID(), now);
            if (rem > 0) return new ActionCheck(false, SreI18n.tr("sre.auto.bed5b77a5479") + ((rem + 19) / 20) + "s");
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
            player.displayClientMessage(Component.translatable("sre.auto.20a6f3745990")
                    .withStyle(ChatFormatting.DARK_RED), true);
            npc.setChatterBubble(Component.translatable("sre.auto.79ea111dbd7d"), 60);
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

        npc.setChatterBubble(Component.translatable("sre.auto.1970025d7b67"), 60);
        if (allowOpenReplyDialogue) {
            ChatDialogueData reply = new ChatDialogueData();
            reply.id = "__informant_reply__:" + npc.getId();
            reply.title = cfg.name + SreI18n.tr("sre.auto.9b6b7d78a98f");
            ChatDialogueData.DialogueLine line = new ChatDialogueData.DialogueLine(
                    cfg.name, report, cfg.nameColor, "");
            ChatDialogueData.DialogueChoice back = new ChatDialogueData.DialogueChoice();
            back.text = SreI18n.tr("sre.auto.5785c0633102");
            back.actionType = "OPEN_MODULE_HUB";
            line.choices.add(back);
            ChatDialogueData.DialogueChoice close = new ChatDialogueData.DialogueChoice();
            close.text = SreI18n.tr("sre.auto.ec983a371b0b");
            close.nextLine = -1;
            line.choices.add(close);
            reply.lines.add(line);
            reply.normalize();
            NpcDialogueSessionManager.openDynamicDialogue(player, reply, npc, "");
        } else {
            player.displayClientMessage(Component.translatable("sre.auto.0ad32eca1f63").append(String.valueOf(report)).withStyle(ChatFormatting.GOLD), false);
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
        if (!(npc.level() instanceof ServerLevel level)) return SreI18n.tr("sre.auto.884adb5dac2a");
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
                    yield SreI18n.tr("sre.auto.342682ed8a1a");
                }
                if (interesting.isEmpty()) {
                    yield SreI18n.tr("sre.auto.b302380589c3");
                }
                String picked = interesting.get(npc.getRandom().nextInt(interesting.size()));
                yield SreI18n.tr("sre.auto.65ccaf4a8c86") + picked + SreI18n.tr("sre.auto.f7b8de6c9f64");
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
                        threatReason = armed ? SreI18n.tr("sre.auto.70bbcfb4dc11") : SreI18n.tr("sre.auto.d1161a4e9f1b");
                    }
                }
                if (!accurate) {
                    yield SreI18n.tr("sre.auto.aa037ea355b8");
                }
                if (nearestThreat == null) {
                    yield SreI18n.tr("sre.auto.0ed82896b650") + (int) cfg.scanRadius + SreI18n.tr("sre.auto.5a4df6d1f201");
                }
                String dir = WitnessPatch.computeDirection(npc.position(), nearestThreat.position());
                if (cfg.revealSuspectName && bestSq <= 12.0 * 12.0) {
                    String apparent = WitnessPatch.resolveApparentPlayerName(level, nearestThreat);
                    yield SreI18n.tr("sre.auto.05c148ea33a8") + apparent + SreI18n.tr("sre.auto.52a79a045f1a") + dir + threatReason + "！";
                }
                yield SreI18n.tr("sre.auto.4dab68db5ed7") + dir + threatReason + SreI18n.tr("sre.auto.3816b5365352");
            }
            case "CORPSE_LOCATOR" -> {
                List<PlayerBodyEntity> bodies = level.getEntitiesOfClass(
                        PlayerBodyEntity.class,
                        npc.getBoundingBox().inflate(cfg.scanRadius * 1.5));
                if (!accurate && !bodies.isEmpty()) {
                    yield SreI18n.tr("sre.auto.039dd547cddd");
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
                    yield SreI18n.tr("sre.auto.b4876e6b017d");
                }
                yield SreI18n.tr("sre.auto.35a583ff3767") + WitnessPatch.computeDirection(npc.position(), nearest.position()) + SreI18n.tr("sre.auto.2cd8820e092c");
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
                yield String.format(SreI18n.tr("sre.auto.5a9950f4bc5b"),
                        aliveCount, bodiesCount);
            }
        };
    }

    private static String buildMisinfoReport(SreNpcEntity npc, String category) {
        String[] dirs = {SreI18n.tr("sre.auto.0705b7093b1f"), SreI18n.tr("sre.auto.b08089584fdb"), SreI18n.tr("sre.auto.38dc983c9587"), SreI18n.tr("sre.auto.30c6f2ef7b94")};
        String dir = dirs[npc.getRandom().nextInt(dirs.length)];
        return switch (category) {
            case "ROLE_PRESENCE" -> SreI18n.tr("sre.auto.91d5ac1ec6b3");
            case "SUSPECT_RADAR" -> SreI18n.tr("sre.auto.c4ff8d97d1c9") + dir + SreI18n.tr("sre.auto.ae111709bcc0");
            case "CORPSE_LOCATOR" -> SreI18n.tr("sre.auto.f9bd98abe443") + dir + SreI18n.tr("sre.auto.ce99a211f6a6");
            default -> SreI18n.tr("sre.auto.33efcb131015");
        };
    }
}
