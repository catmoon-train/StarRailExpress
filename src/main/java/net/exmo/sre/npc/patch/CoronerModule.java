package net.exmo.sre.npc.patch;
import io.wifi.utils.SreI18n;

import io.wifi.starrailexpress.cca.PlayerBodyEntityComponent;
import io.wifi.starrailexpress.cca.SREPlayerPoisonComponent;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import net.exmo.sre.client.chat.ChatDialogueData;
import net.exmo.sre.npc.data.NpcConfigData;
import net.exmo.sre.npc.entity.SreNpcEntity;
import net.exmo.sre.npc.runtime.NpcDialogueSessionManager;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * 法医验尸官模块：鉴定附近遗体死亡类别/时长与假尸真伪、提供自身毒理筛查，及杀手销毁物证反制。
 */
public final class CoronerModule implements NpcModule {

    private static final String COOLDOWN_AUTOPSY = "coroner_autopsy";
    private static final String COOLDOWN_TOX = "coroner_tox";
    private static final String COUNT_AUTOPSY = "coroner_autopsies";

    @Override
    public String id() {
        return "coroner";
    }

    @Override
    public String displayName() {
        return SreI18n.tr("sre.auto.3ac8fb1d3129");
    }

    @Override
    public boolean isEnabled(NpcConfigData config) {
        return config != null && config.coroner != null && config.coroner.enabled;
    }

    @Override
    public boolean isInteractiveService(NpcConfigData config) {
        return isEnabled(config);
    }

    @Override
    public void onReset(SreNpcEntity npc) {
        npc.clearTamperedCorpses();
    }

    @Override
    public void appendServiceGreeting(SreNpcEntity npc, ServerPlayer player, List<String> notes) {
        NpcConfigData.CoronerModuleConfig cfg = npc.getConfig().coroner;
        PlayerBodyEntity body = findNearestBody(npc, cfg.autopsyRadius);
        if (body != null) {
            notes.add(SreI18n.tr("sre.auto.1cb07fc79d47") + String.format("%.0f", cfg.autopsyRadius) + SreI18n.tr("sre.auto.744c20572b41"));
        } else {
            notes.add(SreI18n.tr("sre.auto.bcb9ac2330a9"));
        }
    }

    @Override
    public void appendServiceChoices(SreNpcEntity npc, ServerPlayer player, List<ChatDialogueData.DialogueChoice> out) {
        NpcConfigData.CoronerModuleConfig cfg = npc.getConfig().coroner;
        ChatDialogueData.DialogueChoice autopsy = new ChatDialogueData.DialogueChoice();
        autopsy.text = SreI18n.tr("sre.auto.fb1e1e072208");
        autopsy.costCoins = cfg.autopsyCostCoins;
        autopsy.actionType = "CORONER_AUTOPSY";
        autopsy.nextLine = -1;
        autopsy.failLine = SreI18n.tr("sre.auto.b442d155ec71");
        out.add(autopsy);

        ChatDialogueData.DialogueChoice tox = new ChatDialogueData.DialogueChoice();
        tox.text = SreI18n.tr("sre.auto.ff45273e41ea");
        tox.costCoins = cfg.toxScreenCostCoins;
        tox.actionType = "CORONER_TOX_SCREEN";
        tox.nextLine = 0;
        tox.failLine = SreI18n.tr("sre.auto.7c3fb2713938");
        out.add(tox);

        if (cfg.allowKillerTamper && NpcModuleRegistry.isKillerPlayer(player)) {
            ChatDialogueData.DialogueChoice tamper = new ChatDialogueData.DialogueChoice();
            tamper.text = SreI18n.tr("sre.auto.c567164416de");
            tamper.costCoins = cfg.tamperCostCoins;
            tamper.actionType = "CORONER_TAMPER";
            tamper.nextLine = 0;
            tamper.failLine = SreI18n.tr("sre.auto.4c21a8661e00");
            out.add(tamper);
        }
    }

    @Override
    public ActionCheck checkAction(SreNpcEntity npc, ServerPlayer player, String actionType, String actionArg) {
        NpcConfigData.CoronerModuleConfig cfg = npc.getConfig().coroner;
        if (!cfg.enabled) return new ActionCheck(false, SreI18n.tr("sre.auto.ec27e8b36fcc"));
        long now = player.serverLevel().getGameTime();

        if ("CORONER_AUTOPSY".equals(actionType)) {
            if (cfg.maxAutopsiesPerPlayer > 0
                    && npc.getModulePlayerCount(COUNT_AUTOPSY, player.getUUID()) >= cfg.maxAutopsiesPerPlayer) {
                return new ActionCheck(false, SreI18n.tr("sre.auto.ff69396d41e6"));
            }
            long rem = npc.getModuleCooldownRemainingTicks(COOLDOWN_AUTOPSY, player.getUUID(), now);
            if (rem > 0) return new ActionCheck(false, SreI18n.tr("sre.auto.bed5b77a5479") + ((rem + 19) / 20) + "s");
            if (findNearestBody(npc, cfg.autopsyRadius) == null) {
                return new ActionCheck(false, SreI18n.tr("sre.auto.0cca3ab36f6a"));
            }
            return ActionCheck.OK;
        }
        if ("CORONER_TOX_SCREEN".equals(actionType)) {
            long rem = npc.getModuleCooldownRemainingTicks(COOLDOWN_TOX, player.getUUID(), now);
            if (rem > 0) return new ActionCheck(false, SreI18n.tr("sre.auto.bed5b77a5479") + ((rem + 19) / 20) + "s");
            return ActionCheck.OK;
        }
        if ("CORONER_TAMPER".equals(actionType)) {
            if (!cfg.allowKillerTamper || !NpcModuleRegistry.isKillerPlayer(player)) {
                return new ActionCheck(false, SreI18n.tr("sre.auto.961c36806958"));
            }
            if (findNearestUntamperedBody(npc, cfg.autopsyRadius) == null) {
                return new ActionCheck(false, SreI18n.tr("sre.auto.632ed401b1e1"));
            }
            return ActionCheck.OK;
        }
        return ActionCheck.OK;
    }

    @Override
    public boolean handleAction(SreNpcEntity npc, ServerPlayer player, String actionType,
                                String actionArg, boolean allowOpenReplyDialogue) {
        NpcConfigData fullCfg = npc.getConfig();
        NpcConfigData.CoronerModuleConfig cfg = fullCfg.coroner;
        if (!cfg.enabled) return false;
        long now = player.serverLevel().getGameTime();

        if ("CORONER_AUTOPSY".equals(actionType)) {
            PlayerBodyEntity body = findNearestBody(npc, cfg.autopsyRadius);
            if (body == null) return false;
            npc.setModuleCooldown(COOLDOWN_AUTOPSY, player.getUUID(), now + cfg.cooldownSeconds * 20L);
            npc.incrementModulePlayerCount(COUNT_AUTOPSY, player.getUUID());

            String report = buildAutopsyReport(npc, cfg, body);
            player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.9F, 1.0F);
            npc.setChatterBubble(Component.translatable("sre.auto.2c4f79c92b3b"), 60);

            if (allowOpenReplyDialogue) {
                ChatDialogueData reply = new ChatDialogueData();
                reply.id = "__coroner_reply__:" + npc.getId();
                reply.title = fullCfg.name + SreI18n.tr("sre.auto.cfde7e35ddde");
                ChatDialogueData.DialogueLine line = new ChatDialogueData.DialogueLine(
                        fullCfg.name, report, fullCfg.nameColor, "");
                ChatDialogueData.DialogueChoice back = new ChatDialogueData.DialogueChoice();
                back.text = SreI18n.tr("sre.auto.49698388abb7");
                back.actionType = "OPEN_MODULE_HUB";
                line.choices.add(back);
                ChatDialogueData.DialogueChoice close = new ChatDialogueData.DialogueChoice();
                close.text = SreI18n.tr("sre.auto.015040f8fa5b");
                close.nextLine = -1;
                line.choices.add(close);
                reply.lines.add(line);
                reply.normalize();
                NpcDialogueSessionManager.openDynamicDialogue(player, reply, npc, "");
            } else {
                player.displayClientMessage(Component.translatable("sre.auto.a4866eac958d").append(String.valueOf(report)).withStyle(ChatFormatting.LIGHT_PURPLE), false);
            }
            return true;
        }

        if ("CORONER_TOX_SCREEN".equals(actionType)) {
            npc.setModuleCooldown(COOLDOWN_TOX, player.getUUID(), now + 20L * 20L);
            SREPlayerPoisonComponent poison = SREPlayerPoisonComponent.KEY.get(player);
            if (poison.getPoisonTicks() > 0) {
                if (poison.fakePoison) {
                    player.displayClientMessage(Component.translatable("sre.auto.c5ce24a8709c")
                            .withStyle(ChatFormatting.YELLOW), false);
                } else {
                    player.displayClientMessage(Component.translatable("sre.auto.5177497531bb")
                            .withStyle(ChatFormatting.RED), false);
                }
            } else {
                player.displayClientMessage(Component.translatable("sre.auto.28ae81b29fe5")
                        .withStyle(ChatFormatting.GREEN), false);
            }
            npc.setChatterBubble(Component.translatable("sre.auto.3edab7c29b89"), 50);
            return true;
        }

        if ("CORONER_TAMPER".equals(actionType)) {
            if (!cfg.allowKillerTamper || !NpcModuleRegistry.isKillerPlayer(player)) return false;
            PlayerBodyEntity body = findNearestUntamperedBody(npc, cfg.autopsyRadius);
            if (body == null) return false;
            npc.markCorpseTampered(body.getId());
            player.serverLevel().playSound(null, body.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.5F, 1.4F);
            player.displayClientMessage(Component.translatable("sre.auto.bbcd5b8e2309")
                    .withStyle(ChatFormatting.DARK_RED), true);
            npc.setChatterBubble(Component.translatable("sre.auto.5d32db79707c"), 60);
            return true;
        }

        return false;
    }

    private static String buildAutopsyReport(SreNpcEntity npc, NpcConfigData.CoronerModuleConfig cfg, PlayerBodyEntity body) {
        PlayerBodyEntityComponent comp = body.getComponent();
        String victim = comp.getOwnerName();
        if (victim == null || victim.isBlank() || victim.startsWith("trl:")) {
            victim = body.hasCustomName() && body.getCustomName() != null
                    ? body.getCustomName().getString() : SreI18n.tr("sre.auto.48463946de4c");
        }
        if (npc.isCorpseTampered(body.getId())) {
            return SreI18n.tr("sre.auto.070d9e3fbf74") + victim + SreI18n.tr("sre.auto.06885a4c5902");
        }
        if (cfg.allowDetectFakeBody && comp.isFakeBody) {
            return SreI18n.tr("sre.auto.7d5d1164eda4") + victim + SreI18n.tr("sre.auto.9c5e07783d10");
        }
        int deadSec = Math.max(0, body.tickCount / 20);
        String freshness = deadSec < 30 ? SreI18n.tr("sre.auto.8b9adbf5d1f8") : (deadSec < 120 ? SreI18n.tr("sre.auto.5ed95ec350fd") : SreI18n.tr("sre.auto.209a2dff0c7d"));
        String category = classifyDeathReason(comp.getDeathReason());
        // 严禁在此输出 comp.getKillerUuid()，防止直接点破真凶破坏推理对抗
        return String.format(SreI18n.tr("sre.auto.6367e3419ab5"),
                victim, deadSec, freshness, category);
    }

    private static String classifyDeathReason(String raw) {
        if (raw == null || raw.isBlank()) return SreI18n.tr("sre.auto.5e0f3a383c82");
        String lower = raw.toLowerCase(Locale.ROOT);
        if (lower.contains("knife") || lower.contains("sword") || lower.contains("katana")
                || lower.contains("spear") || lower.contains("axe") || lower.contains("blade") || lower.contains("needle")) {
            return SreI18n.tr("sre.auto.b9acab808d16");
        }
        if (lower.contains("revolver") || lower.contains("gun") || lower.contains("shot")
                || lower.contains("sniper") || lower.contains("derringer") || lower.contains("arrow")) {
            return SreI18n.tr("sre.auto.ffd8da8093a1");
        }
        if (lower.contains("poison") || lower.contains("radiation") || lower.contains("infected")) {
            return SreI18n.tr("sre.auto.3655e9aa4016");
        }
        if (lower.contains("grenade") || lower.contains("bomb") || lower.contains("c4") || lower.contains("explosion")) {
            return SreI18n.tr("sre.auto.1b99232d708d");
        }
        if (lower.contains("bat") || lower.contains("nunchuck") || lower.contains("mace") || lower.contains("crush")) {
            return SreI18n.tr("sre.auto.b57f42538460");
        }
        if (lower.contains("burn") || lower.contains("fire") || lower.contains("lava")) {
            return SreI18n.tr("sre.auto.afe7df24f1f5");
        }
        return SreI18n.tr("sre.auto.3069be258200");
    }

    private static PlayerBodyEntity findNearestBody(SreNpcEntity npc, double radius) {
        if (!(npc.level() instanceof ServerLevel level)) return null;
        return level.getEntitiesOfClass(PlayerBodyEntity.class, npc.getBoundingBox().inflate(radius))
                .stream()
                .min(Comparator.comparingDouble(npc::distanceToSqr))
                .orElse(null);
    }

    private static PlayerBodyEntity findNearestUntamperedBody(SreNpcEntity npc, double radius) {
        if (!(npc.level() instanceof ServerLevel level)) return null;
        return level.getEntitiesOfClass(PlayerBodyEntity.class, npc.getBoundingBox().inflate(radius))
                .stream()
                .filter(b -> !npc.isCorpseTampered(b.getId()))
                .min(Comparator.comparingDouble(npc::distanceToSqr))
                .orElse(null);
    }
}
