package net.exmo.sre.npc.patch;
import io.wifi.utils.SreI18n;

import net.exmo.sre.npc.data.NpcConfigData;
import net.exmo.sre.npc.entity.SreNpcEntity;
import net.exmo.sre.npc.runtime.NpcCommandExecutor;
import net.exmo.sre.npc.runtime.NpcRuntimeManager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;
import net.minecraft.network.chat.Component;

/**
 * 安保警卫拓展补丁：巡检持械玩家、响应目击警报、施加高亮标记或追击打击。
 */
public final class GuardPatch {

    private static final double WITNESS_ALARM_RANGE_SQ = 24.0 * 24.0;
    private static final long WARN_COOLDOWN_TICKS = 160L;

    private GuardPatch() {
    }

    public static void onWitnessAlarm(ServerLevel level, SreNpcEntity witness, @Nullable Player killer, Vec3 scenePos) {
        if (level == null || witness == null) return;
        for (SreNpcEntity npc : NpcRuntimeManager.getNpcsInLevel(level)) {
            if (npc == witness || !npc.isAlive() || npc.isRemoved() || npc.isHiddenByRespawn()) continue;
            NpcConfigData cfg = npc.getConfig();
            if (!cfg.guard.enabled) continue;
            if (npc.distanceToSqr(witness) > WITNESS_ALARM_RANGE_SQ) continue;

            if (killer instanceof ServerPlayer sp && !sp.isSpectator() && !sp.isCreative()) {
                engageTarget(npc, sp, cfg);
            } else {
                npc.getNavigation().moveTo(scenePos.x, scenePos.y, scenePos.z, cfg.moveSpeed * 1.25);
                npc.setChatterBubble(Component.translatable("sre.auto.b7e14ce43573"), 60);
            }
        }
    }

    public static void engageTarget(SreNpcEntity npc, ServerPlayer target, NpcConfigData cfg) {
        if (target == null || !target.isAlive() || target.isSpectator() || target.isCreative()) return;
        npc.setGuardTarget(target.getUUID(), 200);
        if (!"WARN_ARMED".equals(cfg.guard.reactMode)) {
            target.addEffect(new MobEffectInstance(MobEffects.GLOWING, cfg.guard.exposeGlowSeconds * 20, 0, false, true));
            if (cfg.guard.stunSlowSeconds > 0) {
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, cfg.guard.stunSlowSeconds * 20, 1, false, true));
            }
        }
        npc.setChatterBubble(Component.translatable("sre.auto.e001ef5cd968"), 60);
        fireTrigger(npc, target, cfg);
    }

    public static void tickGuard(SreNpcEntity npc) {
        NpcConfigData cfg = npc.getConfig();
        if (!cfg.guard.enabled) {
            npc.clearGuardState();
            return;
        }
        if (!(npc.level() instanceof ServerLevel level)) return;

        npc.decrementGuardCooldowns();

        // 1. 若正在锁定追击嫌疑目标
        UUID targetId = npc.getGuardTargetUuid();
        if (targetId != null) {
            ServerPlayer target = level.getServer() != null ? level.getServer().getPlayerList().getPlayer(targetId) : null;
            double maxRange = cfg.guard.guardRadius * 2.0;
            if (target == null || !target.isAlive() || target.isSpectator() || target.isCreative()
                    || target.level() != level || npc.distanceToSqr(target) > maxRange * maxRange) {
                npc.clearGuardTarget();
            } else {
                npc.getLookControl().setLookAt(target, 30.0F, 30.0F);
                if ("PURSUE_AND_STRIKE".equals(cfg.guard.reactMode)) {
                    if (npc.tickCount % 6 == 0 || npc.getNavigation().isDone()) {
                        npc.getNavigation().moveTo(target, cfg.moveSpeed * 1.35);
                    }
                    if (npc.distanceToSqr(target) <= 2.5 * 2.5 && npc.canGuardStrike()) {
                        npc.swing(InteractionHand.MAIN_HAND, true);
                        target.hurt(npc.damageSources().mobAttack(npc), (float) cfg.guard.strikeDamage);
                        npc.resetGuardStrikeCooldown(20);
                    }
                }
                return;
            }
        }

        // 2. 巡检半径内持械玩家
        if (npc.tickCount % 10 != 0) return;
        String mode = cfg.guard.reactMode;
        if (!"WARN_ARMED".equals(mode) && !"WARN_AND_EXPOSE".equals(mode) && !"PURSUE_AND_STRIKE".equals(mode)) {
            return;
        }

        List<ServerPlayer> candidates = level.getEntitiesOfClass(
                ServerPlayer.class,
                npc.getBoundingBox().inflate(cfg.guard.guardRadius),
                p -> p.isAlive() && !p.isSpectator() && !p.isCreative());
        long now = level.getGameTime();
        for (ServerPlayer sp : candidates) {
            boolean armed = FleePatch.isArmed(sp.getMainHandItem()) || FleePatch.isArmed(sp.getOffhandItem());
            if (!armed) continue;
            if (!npc.hasLineOfSight(sp)) continue;
            if (!npc.canWarnPlayer(sp.getUUID(), now, WARN_COOLDOWN_TICKS)) continue;

            npc.markPlayerWarned(sp.getUUID(), now);
            npc.getLookControl().setLookAt(sp, 30.0F, 30.0F);
            npc.swing(InteractionHand.MAIN_HAND, true);
            npc.playSound(SoundEvents.VILLAGER_NO, 1.0F, 1.0F);
            npc.setChatterBubble(Component.translatable("sre.auto.51c72149add4"), 60);
            fireTrigger(npc, sp, cfg);

            if ("PURSUE_AND_STRIKE".equals(mode)) {
                engageTarget(npc, sp, cfg);
            }
            break;
        }
    }

    private static void fireTrigger(SreNpcEntity npc, @Nullable ServerPlayer player, NpcConfigData cfg) {
        if (npc.level().getServer() == null) return;
        if (!cfg.guard.onTriggerFunction.isEmpty() || !cfg.guard.onTriggerCommand.isEmpty()) {
            NpcCommandExecutor.executeAction(
                    npc.level().getServer(), npc, player, cfg.name,
                    cfg.guard.onTriggerFunction, cfg.guard.onTriggerCommand, "");
        }
    }
}
