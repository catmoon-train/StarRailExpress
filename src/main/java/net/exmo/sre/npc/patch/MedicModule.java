package net.exmo.sre.npc.patch;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREArmorPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.cca.SREPlayerPoisonComponent;
import io.wifi.starrailexpress.content.command.StaminaCommand;
import net.exmo.sre.client.chat.ChatDialogueData;
import net.exmo.sre.npc.data.NpcConfigData;
import net.exmo.sre.npc.entity.SreNpcEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffects;

import java.util.List;

/**
 * 船医医疗模块：支持被动光环回血/舒缓精神，以及付费解毒、恢复状态与限时护盾服务。
 */
public final class MedicModule implements NpcModule {

    private static final String COOLDOWN_TREAT = "medic_treat";
    private static final String COOLDOWN_SHIELD = "medic_shield";

    @Override
    public String id() {
        return "medic";
    }

    @Override
    public String displayName() {
        return "船医医疗";
    }

    @Override
    public boolean isEnabled(NpcConfigData config) {
        return config != null && config.medic != null && config.medic.enabled;
    }

    @Override
    public boolean isInteractiveService(NpcConfigData config) {
        return isEnabled(config);
    }

    @Override
    public void onTick(SreNpcEntity npc) {
        NpcConfigData.MedicModuleConfig cfg = npc.getConfig().medic;
        if (!cfg.enabled || !cfg.passiveAura) return;
        if (!(npc.level() instanceof ServerLevel level)) return;
        if (npc.tickCount % cfg.auraIntervalTicks != 0) return;

        List<ServerPlayer> nearby = level.getEntitiesOfClass(
                ServerPlayer.class,
                npc.getBoundingBox().inflate(cfg.auraRadius),
                p -> p.isAlive() && !p.isSpectator());
        if (nearby.isEmpty()) return;

        boolean affectedAny = false;
        for (ServerPlayer sp : nearby) {
            if (cfg.auraHealAmount > 0 && sp.getHealth() < sp.getMaxHealth()) {
                sp.heal(cfg.auraHealAmount);
                affectedAny = true;
            }
            if (cfg.auraMoodGain > 0) {
                SREPlayerMoodComponent mood = SREPlayerMoodComponent.KEY.get(sp);
                float moodCap = Math.min(mood.getMoodMax(), cfg.auraMaxMoodCap);
                if (mood.getMood() < moodCap - 0.01f) {
                    float nextMood = Math.min(moodCap, mood.getMood() + cfg.auraMoodGain);
                    mood.setMood(nextMood);
                    affectedAny = true;
                }
            }
        }
        if (affectedAny && npc.getChatterBubble().isEmpty()) {
            npc.setChatterBubble("医疗站正在照料周围乘客……", 50);
        }
    }

    @Override
    public void appendServiceGreeting(SreNpcEntity npc, ServerPlayer player, List<String> notes) {
        NpcConfigData.MedicModuleConfig cfg = npc.getConfig().medic;
        if (cfg.passiveAura) {
            notes.add("周围 " + String.format("%.0f", cfg.auraRadius) + " 格内提供生命与精神舒缓光环。");
        } else {
            notes.add("可提供紧急解毒、生命恢复" + (cfg.timedShieldSeconds > 0 ? "与限时护盾" : "") + "服务。");
        }
    }

    @Override
    public void appendServiceChoices(SreNpcEntity npc, ServerPlayer player, List<ChatDialogueData.DialogueChoice> out) {
        NpcConfigData.MedicModuleConfig cfg = npc.getConfig().medic;
        ChatDialogueData.DialogueChoice treat = new ChatDialogueData.DialogueChoice();
        treat.text = "紧急医疗处置（解毒/回血/恢复精神" + (cfg.refillStamina ? "/补满体力" : "") + "）";
        treat.costCoins = cfg.treatCostCoins;
        treat.actionType = "MEDIC_TREAT";
        treat.nextLine = 0;
        treat.failLine = "无法进行医疗处置！";
        out.add(treat);

        if (cfg.timedShieldSeconds > 0) {
            ChatDialogueData.DialogueChoice shield = new ChatDialogueData.DialogueChoice();
            shield.text = "注射临时防护试剂（" + cfg.timedShieldSeconds + "秒护盾）";
            shield.costCoins = cfg.shieldCostCoins;
            shield.actionType = "MEDIC_SHIELD";
            shield.nextLine = 0;
            shield.failLine = "无法注射防护试剂！";
            out.add(shield);
        }
    }

    @Override
    public ActionCheck checkAction(SreNpcEntity npc, ServerPlayer player, String actionType, String actionArg) {
        NpcConfigData.MedicModuleConfig cfg = npc.getConfig().medic;
        if (!cfg.enabled) return new ActionCheck(false, "模块未启用");
        long now = player.serverLevel().getGameTime();
        if ("MEDIC_TREAT".equals(actionType)) {
            long rem = npc.getModuleCooldownRemainingTicks(COOLDOWN_TREAT, player.getUUID(), now);
            if (rem > 0) return new ActionCheck(false, "冷却中 " + ((rem + 19) / 20) + "s");
            return ActionCheck.OK;
        }
        if ("MEDIC_SHIELD".equals(actionType)) {
            if (cfg.timedShieldSeconds <= 0) return new ActionCheck(false, "未提供护盾");
            if (cfg.maxShieldsPerPlayer >= 0
                    && npc.getModulePlayerCount(COOLDOWN_SHIELD, player.getUUID()) >= cfg.maxShieldsPerPlayer) {
                return new ActionCheck(false, "本局护盾限购已满");
            }
            if (SREArmorPlayerComponent.KEY.get(player).getArmor() > 0) {
                return new ActionCheck(false, "已有护盾保护");
            }
            long rem = npc.getModuleCooldownRemainingTicks(COOLDOWN_SHIELD, player.getUUID(), now);
            if (rem > 0) return new ActionCheck(false, "冷却中 " + ((rem + 19) / 20) + "s");
            return ActionCheck.OK;
        }
        return ActionCheck.OK;
    }

    @Override
    public boolean handleAction(SreNpcEntity npc, ServerPlayer player, String actionType,
                                String actionArg, boolean allowOpenReplyDialogue) {
        NpcConfigData.MedicModuleConfig cfg = npc.getConfig().medic;
        if (!cfg.enabled) return false;
        long now = player.serverLevel().getGameTime();

        if ("MEDIC_TREAT".equals(actionType)) {
            npc.setModuleCooldown(COOLDOWN_TREAT, player.getUUID(), now + cfg.cooldownSeconds * 20L);
            player.heal(player.getMaxHealth());
            boolean curedPoison = false;
            if (cfg.curePoison) {
                SREPlayerPoisonComponent poison = SREPlayerPoisonComponent.KEY.get(player);
                if (poison.getPoisonTicks() > 0) curedPoison = true;
                poison.cure(null);
                player.removeEffect(MobEffects.POISON);
                player.removeEffect(MobEffects.WITHER);
            }
            if (cfg.restoreMoodAmount > 0) {
                SREPlayerMoodComponent mood = SREPlayerMoodComponent.KEY.get(player);
                mood.setMood(mood.getMood() + cfg.restoreMoodAmount);
            }
            if (cfg.refillStamina) {
                SRERole role = SREGameWorldComponent.KEY.get(player.level()).getRole(player);
                int maxSprint = role != null ? role.getMaxSprintTime(player) : -1;
                if (maxSprint > 0 && maxSprint != Integer.MAX_VALUE) {
                    StaminaCommand.setStamina(player, (float) maxSprint, true);
                }
            }
            player.serverLevel().playSound(null, player.blockPosition(),
                    SoundEvents.BREWING_STAND_BREW, SoundSource.PLAYERS, 0.85F, 1.15F);
            player.displayClientMessage(Component.literal(
                    curedPoison ? "已清除毒素并恢复全部生命与状态！" : "已完成医疗处置，状态已恢复！")
                    .withStyle(ChatFormatting.GREEN), true);
            npc.setChatterBubble("处置完成，请多保重！", 60);
            return true;
        }

        if ("MEDIC_SHIELD".equals(actionType) && cfg.timedShieldSeconds > 0) {
            npc.setModuleCooldown(COOLDOWN_SHIELD, player.getUUID(), now + cfg.cooldownSeconds * 20L);
            npc.incrementModulePlayerCount(COOLDOWN_SHIELD, player.getUUID());
            SREArmorPlayerComponent.KEY.get(player).addTimedArmor(1, cfg.timedShieldSeconds * 20, true, false);
            player.serverLevel().playSound(null, player.blockPosition(),
                    SoundEvents.ARMOR_EQUIP_IRON.value(), SoundSource.PLAYERS, 0.9F, 1.1F);
            player.displayClientMessage(Component.literal("获得 " + cfg.timedShieldSeconds + " 秒临时防护护盾！")
                    .withStyle(ChatFormatting.AQUA), true);
            npc.setChatterBubble("防护试剂已注入！", 60);
            return true;
        }

        return false;
    }
}
