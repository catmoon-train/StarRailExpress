package net.exmo.sre.npc.patch;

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
        return "电力技师";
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
            npc.setChatterBubble("断电了！正在紧急抢修电路！", 80);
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
                npc.setChatterBubble("电力抢修完毕，恢复供电！", 80);
            }
        }
    }

    @Override
    public void appendServiceGreeting(SreNpcEntity npc, ServerPlayer player, List<String> notes) {
        long now = player.serverLevel().getGameTime();
        if (npc.isTechnicianSabotaged(now)) {
            int rem = (int) ((npc.getTechnicianSabotageRemainingTicks(now) + 19) / 20);
            notes.add("警告：配电箱继电器似乎遭人破坏烧毁了（约 " + rem + " 秒后修复）。");
            return;
        }
        SREWorldBlackoutComponent blackout = SREWorldBlackoutComponent.KEY.get(player.level());
        if (blackout.isNightEventActive()) {
            notes.add("当前处于黑夜事件封锁状态，主电闸无法提前强行恢复，建议使用夜视支援。");
        } else if (blackout.isBlackoutActive()) {
            NpcConfigData.TechnicianModuleConfig cfg = npc.getConfig().technician;
            if (cfg.autoRepairBlackout) {
                int rem = Math.max(1, cfg.autoRepairSeconds - (npc.getBlackoutRepairTicks() / 20));
                notes.add("正在抢修停电线路（预计 " + rem + " 秒后自动恢复），也可付费立即合闸。");
            } else {
                notes.add("列车正在停电！可付费进行加急供电抢修。");
            }
        } else {
            notes.add("目前全车电力系统运转正常，随时候命。");
        }
    }

    @Override
    public void appendServiceChoices(SreNpcEntity npc, ServerPlayer player, List<ChatDialogueData.DialogueChoice> out) {
        NpcConfigData.TechnicianModuleConfig cfg = npc.getConfig().technician;
        ChatDialogueData.DialogueChoice repair = new ChatDialogueData.DialogueChoice();
        repair.text = "紧急付费恢复全车供电";
        repair.costCoins = cfg.instantRepairCostCoins;
        repair.actionType = "REPAIR_BLACKOUT";
        repair.nextLine = 0;
        repair.failLine = "当前无法恢复供电！";
        out.add(repair);

        if (cfg.offerNightVision) {
            ChatDialogueData.DialogueChoice nv = new ChatDialogueData.DialogueChoice();
            nv.text = "购买应急夜视支援（" + cfg.nightVisionSeconds + "秒）";
            nv.costCoins = cfg.nightVisionCostCoins;
            nv.actionType = "TECH_NIGHT_VISION";
            nv.nextLine = 0;
            nv.failLine = "无法获取夜视支援！";
            out.add(nv);
        }

        if (cfg.allowKillerSabotage && NpcModuleRegistry.isKillerPlayer(player)) {
            ChatDialogueData.DialogueChoice sab = new ChatDialogueData.DialogueChoice();
            sab.text = "【暗中破坏】烧毁抢修继电器（" + cfg.sabotageSeconds + "秒禁修）";
            sab.costCoins = cfg.sabotageCostCoins;
            sab.actionType = "SABOTAGE_TECHNICIAN";
            sab.nextLine = 0;
            sab.failLine = "当前无法破坏配电箱！";
            out.add(sab);
        }
    }

    @Override
    public ActionCheck checkAction(SreNpcEntity npc, ServerPlayer player, String actionType, String actionArg) {
        NpcConfigData.TechnicianModuleConfig cfg = npc.getConfig().technician;
        if (!cfg.enabled) return new ActionCheck(false, "模块未启用");
        long now = player.serverLevel().getGameTime();

        if ("REPAIR_BLACKOUT".equals(actionType)) {
            if (npc.isTechnicianSabotaged(now)) {
                int rem = (int) ((npc.getTechnicianSabotageRemainingTicks(now) + 19) / 20);
                return new ActionCheck(false, "配电箱遭破坏瘫痪 " + rem + "s");
            }
            SREWorldBlackoutComponent blackout = SREWorldBlackoutComponent.KEY.get(player.level());
            if (blackout.isNightEventActive()) {
                return new ActionCheck(false, "黑夜锁定无法修电");
            }
            if (!blackout.isBlackoutActive()) {
                return new ActionCheck(false, "当前供电正常");
            }
            long cd = npc.getGlobalCooldownRemainingTicks(GLOBAL_REPAIR_CD, now);
            if (cd > 0) {
                return new ActionCheck(false, "合闸冷却 " + ((cd + 19) / 20) + "s");
            }
            return ActionCheck.OK;
        }
        if ("TECH_NIGHT_VISION".equals(actionType) && !cfg.offerNightVision) {
            return new ActionCheck(false, "未提供夜视服务");
        }
        if ("SABOTAGE_TECHNICIAN".equals(actionType)) {
            if (!cfg.allowKillerSabotage || !NpcModuleRegistry.isKillerPlayer(player)) {
                return new ActionCheck(false, "仅限杀手阵营");
            }
            if (npc.isTechnicianSabotaged(now)) {
                return new ActionCheck(false, "配电箱已处于瘫痪");
            }
            long cd = npc.getModuleCooldownRemainingTicks(COOLDOWN_SABOTAGE, player.getUUID(), now);
            if (cd > 0) {
                return new ActionCheck(false, "冷却中 " + ((cd + 19) / 20) + "s");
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
            player.displayClientMessage(Component.literal("已加急合闸恢复全车供电！").withStyle(ChatFormatting.GREEN), true);
            npc.setChatterBubble("收到加急费，电闸已合上！", 70);
            return true;
        }

        if ("SABOTAGE_TECHNICIAN".equals(actionType)) {
            if (!cfg.allowKillerSabotage || !NpcModuleRegistry.isKillerPlayer(player)) return false;
            npc.setTechnicianSabotagedUntil(now + cfg.sabotageSeconds * 20L);
            npc.setModuleCooldown(COOLDOWN_SABOTAGE, player.getUUID(), now + 90L * 20L);
            player.serverLevel().playSound(null, npc.blockPosition(), SoundEvents.COPPER_BREAK, SoundSource.PLAYERS, 0.6F, 0.8F);
            player.displayClientMessage(Component.literal("已暗中烧毁技师配电箱（" + cfg.sabotageSeconds + "秒内无法修电）！")
                    .withStyle(ChatFormatting.DARK_RED), true);
            npc.setChatterBubble("咦……配电箱怎么突然冒烟短路了？！", 70);
            return true;
        }

        if ("TECH_NIGHT_VISION".equals(actionType) && cfg.offerNightVision) {
            player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, cfg.nightVisionSeconds * 20, 0, false, true));
            player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.7F, 1.3F);
            player.displayClientMessage(Component.literal("获得 " + cfg.nightVisionSeconds + " 秒应急夜视效果！")
                    .withStyle(ChatFormatting.AQUA), true);
            npc.setChatterBubble("应急照明镜片拿好！", 60);
            return true;
        }

        return false;
    }
}
