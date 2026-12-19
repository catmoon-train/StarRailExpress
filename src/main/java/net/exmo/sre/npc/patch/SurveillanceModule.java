package net.exmo.sre.npc.patch;
import io.wifi.utils.SreI18n;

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

import java.util.ArrayList;
import java.util.List;

/**
 * 安检监控岗模块：记录视野内过往乘员（基于 Morph 表观名），近距安检门触发模糊金属蜂鸣提示，支持杀手黑入清空日志。
 */
public final class SurveillanceModule implements NpcModule {

    private static final String COOLDOWN_LOG_DEDUP = "surv_log_dedup";
    private static final String GLOBAL_BEEP_CD = "surv_beep_cd";
    private static final String COOLDOWN_QUERY = "surv_query";
    private static final String COOLDOWN_HACK = "surv_hack";
    private static final long LOG_DEDUP_TICKS = 30L * 20L;

    @Override
    public String id() {
        return "surveillance";
    }

    @Override
    public String displayName() {
        return SreI18n.tr("sre.auto.713bae8cf06a");
    }

    @Override
    public boolean isEnabled(NpcConfigData config) {
        return config != null && config.surveillance != null && config.surveillance.enabled;
    }

    @Override
    public boolean isInteractiveService(NpcConfigData config) {
        return isEnabled(config);
    }

    @Override
    public void onReset(SreNpcEntity npc) {
        npc.clearPassageLogs();
        npc.setSurveillanceHackedUntil(0L);
    }

    @Override
    public void onTick(SreNpcEntity npc) {
        NpcConfigData.SurveillanceModuleConfig cfg = npc.getConfig().surveillance;
        if (!cfg.enabled || !(npc.level() instanceof ServerLevel level)) return;
        if (npc.tickCount % 10 != 0) return;

        long now = level.getGameTime();
        if (npc.isSurveillanceHacked(now)) return;

        List<ServerPlayer> passers = level.getEntitiesOfClass(
                ServerPlayer.class,
                npc.getBoundingBox().inflate(cfg.scanRadius),
                p -> p.isAlive() && !p.isSpectator() && !p.isCreative());
        double gateSq = cfg.detectorGateRadius * cfg.detectorGateRadius;

        for (ServerPlayer sp : passers) {
            if (!npc.hasLineOfSight(sp)) continue;

            boolean metalAlert = false;
            if (cfg.metalDetector && !sp.isShiftKeyDown() && npc.distanceToSqr(sp) <= gateSq) {
                if (npc.getGlobalCooldownRemainingTicks(GLOBAL_BEEP_CD, now) == 0 && hasHotbarWeapon(sp)) {
                    metalAlert = true;
                    npc.setGlobalCooldown(GLOBAL_BEEP_CD, now + cfg.detectorCooldownSeconds * 20L);
                    level.playSound(null, npc.blockPosition(), SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.BLOCKS, 1.0F, 1.8F);
                    // 仅播放模糊蜂鸣，不点名、不发光，为潜行避检与伪装周旋留出空间
                    npc.setChatterBubble(Component.translatable("sre.auto.176c648fee34"), 50);
                }
            }

            if (metalAlert || npc.getModuleCooldownRemainingTicks(COOLDOWN_LOG_DEDUP, sp.getUUID(), now) == 0) {
                String apparentName = WitnessPatch.resolveApparentPlayerName(level, sp);
                npc.addPassageLog(new SreNpcEntity.PassageLogEntry(apparentName, now, metalAlert), cfg.maxLogEntries);
                npc.setModuleCooldown(COOLDOWN_LOG_DEDUP, sp.getUUID(), now + LOG_DEDUP_TICKS);
            }
        }
    }

    @Override
    public void appendServiceGreeting(SreNpcEntity npc, ServerPlayer player, List<String> notes) {
        long now = player.serverLevel().getGameTime();
        if (npc.isSurveillanceHacked(now)) {
            int rem = (int) ((npc.getSurveillanceHackRemainingTicks(now) + 19) / 20);
            notes.add(SreI18n.tr("sre.auto.f85687cd937f") + rem + SreI18n.tr("sre.auto.a2ae5018e169"));
        } else {
            int count = npc.getPassageLogsSnapshot().size();
            notes.add(SreI18n.tr("sre.auto.49c6bd82c6ea") + count + SreI18n.tr("sre.auto.bf0e2a81bf9e"));
        }
    }

    @Override
    public void appendServiceChoices(SreNpcEntity npc, ServerPlayer player, List<ChatDialogueData.DialogueChoice> out) {
        NpcConfigData.SurveillanceModuleConfig cfg = npc.getConfig().surveillance;
        ChatDialogueData.DialogueChoice query = new ChatDialogueData.DialogueChoice();
        query.text = SreI18n.tr("sre.auto.8bd662ad9602");
        query.costCoins = cfg.queryCostCoins;
        query.actionType = "SURVEILLANCE_QUERY";
        query.nextLine = -1;
        query.failLine = SreI18n.tr("sre.auto.5002750bd3ea");
        out.add(query);

        if (cfg.allowKillerHack && NpcModuleRegistry.isKillerPlayer(player)) {
            ChatDialogueData.DialogueChoice hack = new ChatDialogueData.DialogueChoice();
            hack.text = SreI18n.tr("sre.auto.34c838dfda9b") + cfg.hackDisableSeconds + SreI18n.tr("sre.auto.585d9c5a96a3");
            hack.costCoins = cfg.hackCostCoins;
            hack.actionType = "SURVEILLANCE_HACK";
            hack.nextLine = 0;
            hack.failLine = SreI18n.tr("sre.auto.6a875b906d54");
            out.add(hack);
        }
    }

    @Override
    public ActionCheck checkAction(SreNpcEntity npc, ServerPlayer player, String actionType, String actionArg) {
        NpcConfigData.SurveillanceModuleConfig cfg = npc.getConfig().surveillance;
        if (!cfg.enabled) return new ActionCheck(false, SreI18n.tr("sre.auto.ec27e8b36fcc"));
        long now = player.serverLevel().getGameTime();

        if ("SURVEILLANCE_QUERY".equals(actionType)) {
            if (npc.isSurveillanceHacked(now)) {
                int rem = (int) ((npc.getSurveillanceHackRemainingTicks(now) + 19) / 20);
                return new ActionCheck(false, SreI18n.tr("sre.auto.f8b66aa6179f") + rem + "s");
            }
            if (npc.getPassageLogsSnapshot().isEmpty()) {
                return new ActionCheck(false, SreI18n.tr("sre.auto.5d12295b1aba"));
            }
            long rem = npc.getModuleCooldownRemainingTicks(COOLDOWN_QUERY, player.getUUID(), now);
            if (rem > 0) return new ActionCheck(false, SreI18n.tr("sre.auto.0eca7738e1f9") + ((rem + 19) / 20) + "s");
            return ActionCheck.OK;
        }

        if ("SURVEILLANCE_HACK".equals(actionType)) {
            if (!cfg.allowKillerHack || !NpcModuleRegistry.isKillerPlayer(player)) {
                return new ActionCheck(false, SreI18n.tr("sre.auto.961c36806958"));
            }
            if (npc.isSurveillanceHacked(now)) {
                return new ActionCheck(false, SreI18n.tr("sre.auto.e69cad898823"));
            }
            long rem = npc.getModuleCooldownRemainingTicks(COOLDOWN_HACK, player.getUUID(), now);
            if (rem > 0) return new ActionCheck(false, SreI18n.tr("sre.auto.bed5b77a5479") + ((rem + 19) / 20) + "s");
            return ActionCheck.OK;
        }

        return ActionCheck.OK;
    }

    @Override
    public boolean handleAction(SreNpcEntity npc, ServerPlayer player, String actionType,
                                String actionArg, boolean allowOpenReplyDialogue) {
        NpcConfigData fullCfg = npc.getConfig();
        NpcConfigData.SurveillanceModuleConfig cfg = fullCfg.surveillance;
        if (!cfg.enabled) return false;
        long now = player.serverLevel().getGameTime();

        if ("SURVEILLANCE_QUERY".equals(actionType)) {
            if (npc.isSurveillanceHacked(now)) return false;
            List<SreNpcEntity.PassageLogEntry> logs = npc.getPassageLogsSnapshot();
            if (logs.isEmpty()) return false;
            npc.setModuleCooldown(COOLDOWN_QUERY, player.getUUID(), now + cfg.queryCooldownSeconds * 20L);

            List<String> lines = new ArrayList<>();
            for (int i = logs.size() - 1; i >= 0; i--) {
                SreNpcEntity.PassageLogEntry e = logs.get(i);
                long secAgo = Math.max(0L, (now - e.gameTick()) / 20L);
                lines.add(String.format(SreI18n.tr("sre.auto.aa3484663217"),
                        secAgo, e.apparentName(), e.metalAlert() ? SreI18n.tr("sre.auto.6c51fa382e25") : ""));
            }
            String report = SreI18n.tr("sre.auto.71c94cf70468") + String.join("\n", lines);
            player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, 0.8F, 1.2F);

            if (allowOpenReplyDialogue) {
                ChatDialogueData reply = new ChatDialogueData();
                reply.id = "__surveillance_reply__:" + npc.getId();
                reply.title = fullCfg.name + SreI18n.tr("sre.auto.3cbc2a2ffc94");
                ChatDialogueData.DialogueLine line = new ChatDialogueData.DialogueLine(
                        fullCfg.name, report, fullCfg.nameColor, "");
                ChatDialogueData.DialogueChoice back = new ChatDialogueData.DialogueChoice();
                back.text = SreI18n.tr("sre.auto.9193953e0fb5");
                back.actionType = "OPEN_MODULE_HUB";
                line.choices.add(back);
                ChatDialogueData.DialogueChoice close = new ChatDialogueData.DialogueChoice();
                close.text = SreI18n.tr("sre.auto.b15d91274e9f");
                close.nextLine = -1;
                line.choices.add(close);
                reply.lines.add(line);
                reply.normalize();
                NpcDialogueSessionManager.openDynamicDialogue(player, reply, npc, "");
            } else {
                player.displayClientMessage(Component.translatable("sre.auto.caa45f468420").append(String.valueOf(report)).withStyle(ChatFormatting.YELLOW), false);
            }
            return true;
        }

        if ("SURVEILLANCE_HACK".equals(actionType)) {
            if (!cfg.allowKillerHack || !NpcModuleRegistry.isKillerPlayer(player)) return false;
            npc.clearPassageLogs();
            npc.setSurveillanceHackedUntil(now + cfg.hackDisableSeconds * 20L);
            npc.setModuleCooldown(COOLDOWN_HACK, player.getUUID(), now + 90L * 20L);
            player.serverLevel().playSound(null, npc.blockPosition(), SoundEvents.REDSTONE_TORCH_BURNOUT, SoundSource.BLOCKS, 0.7F, 0.8F);
            player.displayClientMessage(Component.translatable("sre.auto.3667747a2637").append(String.valueOf(cfg.hackDisableSeconds)).append(Component.translatable("sre.auto.0081e2f83119"))
                    .withStyle(ChatFormatting.DARK_RED), true);
            npc.setChatterBubble(Component.translatable("sre.auto.4d7eec2973e0"), 60);
            return true;
        }

        return false;
    }

    private static boolean hasHotbarWeapon(ServerPlayer sp) {
        if (FleePatch.isArmed(sp.getOffhandItem())) return true;
        for (int i = 0; i < 9; i++) {
            if (FleePatch.isArmed(sp.getInventory().getItem(i))) {
                return true;
            }
        }
        return false;
    }
}
