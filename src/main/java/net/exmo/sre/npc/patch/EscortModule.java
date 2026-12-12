package net.exmo.sre.npc.patch;

import io.wifi.starrailexpress.cca.SREArmorPlayerComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import net.exmo.sre.client.chat.ChatDialogueData;
import net.exmo.sre.npc.data.NpcConfigData;
import net.exmo.sre.npc.entity.SreNpcEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

import java.util.List;
import java.util.UUID;

/**
 * 随行保镖模块：玩家付费雇佣后 NPC 贴身跟随、安抚雇主精神并预警拦截附近持械威胁。
 */
public final class EscortModule implements NpcModule {

    private static final long THREAT_WARN_COOLDOWN_TICKS = 100L;
    private static final String GLOBAL_REST_KEY = "escort_rest";

    @Override
    public String id() {
        return "escort";
    }

    @Override
    public String displayName() {
        return "随行保镖";
    }

    @Override
    public boolean isEnabled(NpcConfigData config) {
        return config != null && config.escort != null && config.escort.enabled;
    }

    @Override
    public boolean isInteractiveService(NpcConfigData config) {
        return isEnabled(config);
    }

    @Override
    public void onReset(SreNpcEntity npc) {
        npc.clearEscortState();
    }

    @Override
    public void onTick(SreNpcEntity npc) {
        NpcConfigData cfg = npc.getConfig();
        if (!cfg.escort.enabled) {
            npc.clearEscortState();
            return;
        }
        if (!npc.isEscorting()) return;
        if (!(npc.level() instanceof ServerLevel level) || level.getServer() == null) return;

        npc.decrementEscortTicks();
        UUID ownerUuid = npc.getEscortOwnerUuid();
        ServerPlayer owner = ownerUuid != null ? level.getServer().getPlayerList().getPlayer(ownerUuid) : null;
        if (owner == null || !owner.isAlive() || owner.isSpectator() || owner.level() != level || !npc.isEscorting()) {
            npc.clearEscortState();
            if (cfg.escort.restCooldownSeconds > 0) {
                npc.setGlobalCooldown(GLOBAL_REST_KEY, level.getGameTime() + cfg.escort.restCooldownSeconds * 20L);
            }
            npc.setChatterBubble("护卫契约已结束。", 60);
            return;
        }

        double distSq = npc.distanceToSqr(owner);
        double followSq = cfg.escort.followDistance * cfg.escort.followDistance;
        double tpSq = cfg.escort.teleportDistance * cfg.escort.teleportDistance;
        if (distSq > tpSq) {
            npc.teleportTo(owner.getX(), owner.getY(), owner.getZ());
            npc.getNavigation().stop();
        } else if (distSq > followSq) {
            if (npc.tickCount % 8 == 0 || npc.getNavigation().isDone()) {
                npc.getNavigation().moveTo(owner, cfg.moveSpeed * 1.25);
            }
        } else {
            npc.getNavigation().stop();
            npc.getLookControl().setLookAt(owner, 30.0F, 30.0F);
        }

        if (cfg.escort.ownerMoodRegenPerSecond > 0 && npc.tickCount % 20 == 0 && distSq <= 8.0 * 8.0) {
            SREPlayerMoodComponent mood = SREPlayerMoodComponent.KEY.get(owner);
            if (mood.getMood() < mood.getMoodMax() - 0.005f) {
                mood.setMood(mood.getMood() + cfg.escort.ownerMoodRegenPerSecond);
            }
        }

        if (cfg.escort.interceptThreats && npc.tickCount % 10 == 0 && !npc.isGuardPursuing()) {
            List<ServerPlayer> threats = level.getEntitiesOfClass(
                    ServerPlayer.class,
                    owner.getBoundingBox().inflate(6.5),
                    p -> p != owner && p.isAlive() && !p.isSpectator() && !p.isCreative());
            long now = level.getGameTime();
            for (ServerPlayer threat : threats) {
                boolean armed = FleePatch.isArmed(threat.getMainHandItem()) || FleePatch.isArmed(threat.getOffhandItem());
                if (!armed || !npc.hasLineOfSight(threat)) continue;
                if (!npc.canWarnPlayer(threat.getUUID(), now, THREAT_WARN_COOLDOWN_TICKS)) continue;

                npc.markPlayerWarned(threat.getUUID(), now);
                npc.getLookControl().setLookAt(threat, 30.0F, 30.0F);
                npc.swing(InteractionHand.MAIN_HAND, true);
                npc.playSound(SoundEvents.IRON_GOLEM_HURT, 0.7F, 1.3F);
                threat.addEffect(new MobEffectInstance(MobEffects.GLOWING, 80, 0, false, true));
                threat.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1, false, true));
                npc.setChatterBubble("退后！离我的雇主远点！", 60);
                owner.displayClientMessage(Component.literal("【保镖预警】发现持械可疑人员靠近！")
                        .withStyle(ChatFormatting.RED), true);
                if (cfg.guard.enabled) {
                    GuardPatch.engageTarget(npc, threat, cfg);
                }
                break;
            }
        }
    }

    @Override
    public void appendServiceGreeting(SreNpcEntity npc, ServerPlayer player, List<String> notes) {
        if (npc.isEscorting()) {
            int remSec = Math.max(1, (npc.getEscortTicksRemaining() + 19) / 20);
            if (player.getUUID().equals(npc.getEscortOwnerUuid())) {
                notes.add("当前正在为您提供贴身护卫（剩余约 " + remSec + " 秒）。");
            } else {
                notes.add("当前正受雇护卫其他乘客（约 " + remSec + " 秒后空闲）。");
            }
        } else {
            notes.add("可雇佣为贴身保镖，提供跟随警戒与持械威胁预警。");
        }
    }

    @Override
    public void appendServiceChoices(SreNpcEntity npc, ServerPlayer player, List<ChatDialogueData.DialogueChoice> out) {
        NpcConfigData.EscortModuleConfig cfg = npc.getConfig().escort;
        if (npc.isEscorting()) {
            if (player.getUUID().equals(npc.getEscortOwnerUuid())) {
                ChatDialogueData.DialogueChoice dismiss = new ChatDialogueData.DialogueChoice();
                dismiss.text = "提前解除当前保镖契约";
                dismiss.costCoins = 0;
                dismiss.actionType = "DISMISS_ESCORT";
                dismiss.nextLine = 0;
                out.add(dismiss);
            } else {
                ChatDialogueData.DialogueChoice busy = new ChatDialogueData.DialogueChoice();
                busy.text = "雇佣随行保镖（" + cfg.durationSeconds + "秒）";
                busy.costCoins = cfg.hireCostCoins;
                busy.actionType = "HIRE_ESCORT";
                busy.nextLine = 0;
                out.add(busy);
            }
            return;
        }

        ChatDialogueData.DialogueChoice hire = new ChatDialogueData.DialogueChoice();
        hire.text = "雇佣随行保镖（" + cfg.durationSeconds + "秒贴身护卫" + (cfg.grantHireShield ? "+护盾" : "") + "）";
        hire.costCoins = cfg.hireCostCoins;
        hire.actionType = "HIRE_ESCORT";
        hire.nextLine = 0;
        hire.failLine = "无法雇佣保镖！";
        out.add(hire);
    }

    @Override
    public ActionCheck checkAction(SreNpcEntity npc, ServerPlayer player, String actionType, String actionArg) {
        NpcConfigData.EscortModuleConfig cfg = npc.getConfig().escort;
        if (!cfg.enabled) return new ActionCheck(false, "模块未启用");
        if ("HIRE_ESCORT".equals(actionType)) {
            if (npc.isEscorting()) {
                return new ActionCheck(false, "护卫执勤中");
            }
            long now = player.serverLevel().getGameTime();
            long rem = npc.getGlobalCooldownRemainingTicks(GLOBAL_REST_KEY, now);
            if (rem > 0) {
                return new ActionCheck(false, "保镖休整中 " + ((rem + 19) / 20) + "s");
            }
            return ActionCheck.OK;
        }
        if ("DISMISS_ESCORT".equals(actionType)) {
            if (!npc.isEscorting() || !player.getUUID().equals(npc.getEscortOwnerUuid())) {
                return new ActionCheck(false, "非当前雇主");
            }
            return ActionCheck.OK;
        }
        return ActionCheck.OK;
    }

    @Override
    public boolean handleAction(SreNpcEntity npc, ServerPlayer player, String actionType,
                                String actionArg, boolean allowOpenReplyDialogue) {
        NpcConfigData.EscortModuleConfig cfg = npc.getConfig().escort;
        if (!cfg.enabled) return false;

        if ("HIRE_ESCORT".equals(actionType)) {
            if (npc.isEscorting()) return false;
            npc.setEscortContract(player.getUUID(), cfg.durationSeconds * 20);
            if (cfg.grantHireShield) {
                SREArmorPlayerComponent.KEY.get(player).addTimedArmor(1, cfg.durationSeconds * 20, true, false);
            }
            player.displayClientMessage(Component.literal("已雇佣【" + npc.getConfig().name + "】护卫 "
                    + cfg.durationSeconds + " 秒！").withStyle(ChatFormatting.GREEN), true);
            npc.setChatterBubble("契约成立，我会保护您的安全！", 60);
            return true;
        }

        if ("DISMISS_ESCORT".equals(actionType)) {
            if (!player.getUUID().equals(npc.getEscortOwnerUuid())) return false;
            npc.clearEscortState();
            if (cfg.restCooldownSeconds > 0) {
                npc.setGlobalCooldown(GLOBAL_REST_KEY, player.serverLevel().getGameTime() + cfg.restCooldownSeconds * 20L);
            }
            player.displayClientMessage(Component.literal("已解除保镖契约。").withStyle(ChatFormatting.YELLOW), true);
            npc.setChatterBubble("明白，随时听候差遣。", 60);
            return true;
        }

        return false;
    }
}
