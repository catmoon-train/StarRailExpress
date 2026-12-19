package net.exmo.sre.npc.patch;
import io.wifi.utils.SreI18n;

import io.wifi.starrailexpress.cca.SREWorldBlackoutComponent;
import net.exmo.sre.client.chat.ChatDialogueData;
import net.exmo.sre.npc.data.NpcConfigData;
import net.exmo.sre.npc.entity.SreNpcEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

import java.util.List;

/**
 * 电力技师模块：停电期间自动抢修普通停电故障，也可接受加急费用立即合闸或售卖应急夜视。
 */
public final class TechnicianModule implements NpcModule {

    private static final String GLOBAL_REPAIR_CD = "tech_repair_cd";
    private static final String COOLDOWN_SABOTAGE = "tech_sabotage";

    @Override
    public String id() {
        return "technician";
    }

    @Override
    public String displayName() {
        return SreI18n.tr("sre.auto.83e5582425cf");
    }

    @Override
    public boolean isEnabled(NpcConfigData config) {
        return config != null && config.technician != null && config.technician.enabled;
    }

    @Override
    public boolean isInteractiveService(NpcConfigData config) {
        return isEnabled(config);
    }

    @Override
    public void onReset(SreNpcEntity npc) {
        npc.setBlackoutRepairTicks(0);
        npc.setWasBlackoutRepairing(false);
        npc.setTechnicianSabotagedUntil(0L);
    }

    @Override
    public void onTick(SreNpcEntity npc) {
        NpcConfigData.TechnicianModuleConfig cfg = npc.getConfig().technician;
        if (!cfg.enabled || !(npc.level() instanceof ServerLevel level)) {
            if (npc.wasBlackoutRepairing()) {
                npc.setBlackoutRepairTicks(0);
                npc.setWasBlackoutRepairing(false);
            }
            return;
        }

        if (npc.isTechnicianSabotaged(level.getGameTime())) {
            return;
        }

        SREWorldBlackoutComponent blackout = SREWorldBlackoutComponent.KEY.get(level);
        boolean normalOutage = blackout.isBlackoutActive() && !blackout.isNightEventActive();
        if (!normalOutage) {
            if (npc.wasBlackoutRepairing()) {
                npc.setBlackoutRepairTicks(0);
                npc.setWasBlackoutRepairing(false);
            }
            return;
        }

        if (!npc.wasBlackoutRepairing()) {
            npc.setWasBlackoutRepairing(true);
            npc.setBlackoutRepairTicks(0);
            npc.setChatterBubble(Component.translatable("sre.auto.c995f815b72f"), 80);
        }

        if (npc.tickCount % 20 == 0) {
            npc.swing(InteractionHand.MAIN_HAND, true);
            level.playSound(null, npc.blockPosition(), SoundEvents.COPPER_HIT, SoundSource.NEUTRAL, 0.45F, 1.4F);
        }

        if (cfg.autoRepairBlackout) {
            int next = npc.getBlackoutRepairTicks() + 1;
            npc.setBlackoutRepairTicks(next);
            if (next >= cfg.autoRepairSeconds * 20) {
                blackout.reset();
                npc.setBlackoutRepairTicks(0);
                npc.setWasBlackoutRepairing(false);
                if (cfg.repairCooldownSeconds > 0) {
                    npc.setGlobalCooldown(GLOBAL_REPAIR_CD, level.getGameTime() + cfg.repairCooldownSeconds * 20L);
                }
                level.playSound(null, npc.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.NEUTRAL, 0.85F, 1.2F);
                npc.setChatterBubble(Component.translatable("sre.auto.8c46d0c0ad24"), 80);
            }
        }
    }

    @Override
    public void appendServiceGreeting(SreNpcEntity npc, ServerPlayer player, List<String> notes) {
        long now = player.serverLevel().getGameTime();
        if (npc.isTechnicianSabotaged(now)) {
            int rem = (int) ((npc.getTechnicianSabotageRemainingTicks(now) + 19) / 20);
            notes.add(SreI18n.tr("sre.auto.cec290714a08") + rem + SreI18n.tr("sre.auto.84fb4e38ac42"));
            return;
        }
        SREWorldBlackoutComponent blackout = SREWorldBlackoutComponent.KEY.get(player.level());
        if (blackout.isNightEventActive()) {
            notes.add(SreI18n.tr("sre.auto.018fd23a370d"));
        } else if (blackout.isBlackoutActive()) {
            NpcConfigData.TechnicianModuleConfig cfg = npc.getConfig().technician;
            if (cfg.autoRepairBlackout) {
                int rem = Math.max(1, cfg.autoRepairSeconds - (npc.getBlackoutRepairTicks() / 20));
                notes.add(SreI18n.tr("sre.auto.d62beef56bad") + rem + SreI18n.tr("sre.auto.fd50313fcf01"));
            } else {
                notes.add(SreI18n.tr("sre.auto.a8155d210e76"));
            }
        } else {
            notes.add(SreI18n.tr("sre.auto.c99031077fdd"));
        }
    }

    @Override
    public void appendServiceChoices(SreNpcEntity npc, ServerPlayer player, List<ChatDialogueData.DialogueChoice> out) {
        NpcConfigData.TechnicianModuleConfig cfg = npc.getConfig().technician;
        ChatDialogueData.DialogueChoice repair = new ChatDialogueData.DialogueChoice();
        repair.text = SreI18n.tr("sre.auto.c591647164cc");
        repair.costCoins = cfg.instantRepairCostCoins;
        repair.actionType = "REPAIR_BLACKOUT";
        repair.nextLine = 0;
        repair.failLine = SreI18n.tr("sre.auto.9b3b74dd2869");
        out.add(repair);

        if (cfg.offerNightVision) {
            ChatDialogueData.DialogueChoice nv = new ChatDialogueData.DialogueChoice();
            nv.text = SreI18n.tr("sre.auto.ecefc6eebdd3") + cfg.nightVisionSeconds + SreI18n.tr("sre.auto.585d9c5a96a3");
            nv.costCoins = cfg.nightVisionCostCoins;
            nv.actionType = "TECH_NIGHT_VISION";
            nv.nextLine = 0;
            nv.failLine = SreI18n.tr("sre.auto.f3ac3ae9a925");
            out.add(nv);
        }

        if (cfg.allowKillerSabotage && NpcModuleRegistry.isKillerPlayer(player)) {
            ChatDialogueData.DialogueChoice sab = new ChatDialogueData.DialogueChoice();
            sab.text = SreI18n.tr("sre.auto.1741fc069410") + cfg.sabotageSeconds + SreI18n.tr("sre.auto.2bc547559676");
            sab.costCoins = cfg.sabotageCostCoins;
            sab.actionType = "SABOTAGE_TECHNICIAN";
            sab.nextLine = 0;
            sab.failLine = SreI18n.tr("sre.auto.f7569568c9cf");
            out.add(sab);
        }
    }

    @Override
    public ActionCheck checkAction(SreNpcEntity npc, ServerPlayer player, String actionType, String actionArg) {
        NpcConfigData.TechnicianModuleConfig cfg = npc.getConfig().technician;
        if (!cfg.enabled) return new ActionCheck(false, SreI18n.tr("sre.auto.ec27e8b36fcc"));
        long now = player.serverLevel().getGameTime();

        if ("REPAIR_BLACKOUT".equals(actionType)) {
            if (npc.isTechnicianSabotaged(now)) {
                int rem = (int) ((npc.getTechnicianSabotageRemainingTicks(now) + 19) / 20);
                return new ActionCheck(false, SreI18n.tr("sre.auto.0363b4f8cd87") + rem + "s");
            }
            SREWorldBlackoutComponent blackout = SREWorldBlackoutComponent.KEY.get(player.level());
            if (blackout.isNightEventActive()) {
                return new ActionCheck(false, SreI18n.tr("sre.auto.ec3aeaf89a6c"));
            }
            if (!blackout.isBlackoutActive()) {
                return new ActionCheck(false, SreI18n.tr("sre.auto.f134e104a832"));
            }
            long cd = npc.getGlobalCooldownRemainingTicks(GLOBAL_REPAIR_CD, now);
            if (cd > 0) {
                return new ActionCheck(false, SreI18n.tr("sre.auto.11439c417fba") + ((cd + 19) / 20) + "s");
            }
            return ActionCheck.OK;
        }
        if ("TECH_NIGHT_VISION".equals(actionType) && !cfg.offerNightVision) {
            return new ActionCheck(false, SreI18n.tr("sre.auto.fc808b9139bb"));
        }
        if ("SABOTAGE_TECHNICIAN".equals(actionType)) {
            if (!cfg.allowKillerSabotage || !NpcModuleRegistry.isKillerPlayer(player)) {
                return new ActionCheck(false, SreI18n.tr("sre.auto.961c36806958"));
            }
            if (npc.isTechnicianSabotaged(now)) {
                return new ActionCheck(false, SreI18n.tr("sre.auto.82a9a095fe1d"));
            }
            long cd = npc.getModuleCooldownRemainingTicks(COOLDOWN_SABOTAGE, player.getUUID(), now);
            if (cd > 0) {
                return new ActionCheck(false, SreI18n.tr("sre.auto.bed5b77a5479") + ((cd + 19) / 20) + "s");
            }
            return ActionCheck.OK;
        }
        return ActionCheck.OK;
    }

    @Override
    public boolean handleAction(SreNpcEntity npc, ServerPlayer player, String actionType,
                                String actionArg, boolean allowOpenReplyDialogue) {
        NpcConfigData.TechnicianModuleConfig cfg = npc.getConfig().technician;
        if (!cfg.enabled) return false;
        long now = player.serverLevel().getGameTime();

        if ("REPAIR_BLACKOUT".equals(actionType)) {
            if (npc.isTechnicianSabotaged(now)) return false;
            SREWorldBlackoutComponent blackout = SREWorldBlackoutComponent.KEY.get(player.level());
            if (blackout.isNightEventActive() || !blackout.isBlackoutActive()) return false;
            blackout.reset();
            npc.setBlackoutRepairTicks(0);
            npc.setWasBlackoutRepairing(false);
            if (cfg.repairCooldownSeconds > 0) {
                npc.setGlobalCooldown(GLOBAL_REPAIR_CD, now + cfg.repairCooldownSeconds * 20L);
            }
            player.serverLevel().playSound(null, npc.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.9F, 1.2F);
            player.displayClientMessage(Component.translatable("sre.auto.b1b6abb13f03").withStyle(ChatFormatting.GREEN), true);
            npc.setChatterBubble(Component.translatable("sre.auto.f6a2dfcaf1e5"), 70);
            return true;
        }

        if ("SABOTAGE_TECHNICIAN".equals(actionType)) {
            if (!cfg.allowKillerSabotage || !NpcModuleRegistry.isKillerPlayer(player)) return false;
            npc.setTechnicianSabotagedUntil(now + cfg.sabotageSeconds * 20L);
            npc.setModuleCooldown(COOLDOWN_SABOTAGE, player.getUUID(), now + 90L * 20L);
            player.serverLevel().playSound(null, npc.blockPosition(), SoundEvents.COPPER_BREAK, SoundSource.PLAYERS, 0.6F, 0.8F);
            player.displayClientMessage(Component.translatable("sre.auto.61b1c68451d5").append(String.valueOf(cfg.sabotageSeconds)).append(Component.translatable("sre.auto.e5d5fc9de9ba"))
                    .withStyle(ChatFormatting.DARK_RED), true);
            npc.setChatterBubble(Component.translatable("sre.auto.59d87d2c61b5"), 70);
            return true;
        }

        if ("TECH_NIGHT_VISION".equals(actionType) && cfg.offerNightVision) {
            player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, cfg.nightVisionSeconds * 20, 0, false, true));
            player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.7F, 1.3F);
            player.displayClientMessage(Component.translatable("sre.auto.af6c8ca6c3ce").append(String.valueOf(cfg.nightVisionSeconds)).append(Component.translatable("sre.auto.9897bd033412"))
                    .withStyle(ChatFormatting.AQUA), true);
            npc.setChatterBubble(Component.translatable("sre.auto.93dc19b235b7"), 60);
            return true;
        }

        return false;
    }
}
