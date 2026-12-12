package org.agmas.noellesroles.wheelchair;

import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.content.entity.WheelchairEntity;
import org.agmas.noellesroles.init.ModEffects;

import java.util.HashMap;
import java.util.Map;

/**
 * 电击枪模块：沿用火炮的瞄准方式，左键发射并消耗自身存储电量，
 * 对前方 180 度扇形内的玩家施加与捕网相同的 8 秒控制。发射后 30 秒充能，
 * 期间从车体电池取电并转移到模块自身存储。
 */
public final class ChairShockGun {
    /** 单次发射消耗的自身电量充能。 */
    public static final int SHOT_COST = 100;
    /** 发射后的充能时间（30s）。 */
    public static final int RECHARGE_TICKS = 30 * 20;
    /** 控制时长（8s），与捕网一致。 */
    public static final int CONTROL_TICKS = 8 * 20;
    /** 扇形半径（格），与设陷者捕网一致。 */
    public static final double RADIUS = 5.0D;
    private static final double RADIUS_SQ = RADIUS * RADIUS;

    private static final Map<ServerPlayer, Session> sessions = new HashMap<>();
    private static final Map<String, Recharge> recharges = new HashMap<>();

    private record Recharge(ModularWheelchairEntity chair, String slot, long end) {}

    private static String key(ModularWheelchairEntity chair, String slot) {
        return chair.getUUID() + ":" + slot;
    }

    private static final class Session {
        final WheelchairModuleEntity part;
        long cooldownEnd = -1L;

        Session(WheelchairModuleEntity part) { this.part = part; }

        void sync(ServerPlayer player) {
            var chair = part.chair();
            var module = chair == null ? null : chair.modules.get(part.slot());
            ChairToolAim.send(player, new ChairToolAim.State(part.getId(), ChairToolAim.SHOCK_GUN,
                cooldownEnd, false, module == null ? 0 : module.charge()));
        }
    }

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            long now = server.overworld().getGameTime();
            recharges.entrySet().removeIf(entry -> {
                Recharge charge = entry.getValue();
                var module = charge.chair().modules.get(charge.slot());
                boolean done = charge.chair().isRemoved() || now >= charge.end()
                    || module == null || module.charge() >= SHOT_COST;
                if (!done) {
                    long elapsed = RECHARGE_TICKS - (charge.end() - now);
                    int target = (int) Math.min(SHOT_COST, elapsed * SHOT_COST / RECHARGE_TICKS);
                    int needed = target - module.charge();
                    if (needed > 0) {
                        int taken = charge.chair().drainBattery(needed);
                        if (taken > 0) {
                            charge.chair().modules.put(charge.slot(), module.charge(module.charge() + taken));
                            charge.chair().revision++;
                        }
                    }
                }
                if (done) syncCharge(charge.chair(), charge.slot());
                return done;
            });
            sessions.entrySet().removeIf(entry -> {
                ServerPlayer player = entry.getKey();
                Session session = entry.getValue();
                if (!valid(player, session.part)) {
                    ChairToolAim.send(player, ChairToolAim.CLOSED);
                    return true;
                }
                session.part.aimAt(player);
                return false;
            });
        });
    }

    static void begin(ServerPlayer player, WheelchairModuleEntity part) {
        if (!valid(player, part) || sessions.containsKey(player)) return;
        ChairCannon.endAim(player);
        ChairGrapple.endAim(player);
        var session = new Session(part);
        var charge = recharges.get(key(part.chair(), part.slot()));
        session.cooldownEnd = charge == null ? -1L : charge.end();
        sessions.put(player, session);
        session.sync(player);
        ModularWheelchairEntity.tell(player, "aim_shock");
    }

    private static boolean valid(ServerPlayer player, WheelchairModuleEntity part) {
        return part != null && !part.isRemoved() && part.level() == player.level() && player.isAlive()
            && !player.isSpectator() && player.canInteractWithEntity(part, 0)
            && player.hasLineOfSight(part) && part.chair() != null
            && part.chair().isModule(part, "shock_gun") && part.chair().hasLockAccess(player);
    }

    static void input(ServerPlayer player, int id, boolean fire) {
        var session = sessions.get(player);
        if (session == null || session.part.getId() != id) return;
        if (!fire || !valid(player, session.part)) {
            endAim(player);
            return;
        }
        var chair = session.part.chair();
        var module = chair.modules.get(session.part.slot());
        long now = player.level().getGameTime();
        if (session.cooldownEnd > now) {
            ModularWheelchairEntity.tell(player, "shock_charging", (session.cooldownEnd - now + 19) / 20);
            return;
        }
        if (!chair.hasPoweredMotor()) {
            ModularWheelchairEntity.tell(player, "motor_required");
            return;
        }
        if (module.charge() < SHOT_COST) {
            ModularWheelchairEntity.tell(player, "shock_no_charge", module.charge());
            return;
        }
        chair.modules.put(session.part.slot(), module.charge(module.charge() - SHOT_COST));
        chair.revision++;
        recharges.put(key(chair, session.part.slot()), new Recharge(chair, session.part.slot(), now + RECHARGE_TICKS));
        session.cooldownEnd = now + RECHARGE_TICKS;
        int shocked = discharge(player, chair, session.part);
        session.sync(player);
        ModularWheelchairEntity.tell(player, "shock_fired", shocked);
    }

    /** 对前方 180 度扇形内的玩家施加 8 秒禁锢，效果与设陷者捕网一致。 */
    private static int discharge(ServerPlayer player, ModularWheelchairEntity chair, WheelchairModuleEntity part) {
        if (!(player.level() instanceof ServerLevel level)) return 0;
        Vec3 origin = part.position();
        Vec3 look = player.getViewVector(1.0F);
        Vec3 forward = new Vec3(look.x, 0, look.z);
        if (forward.lengthSqr() < 1e-6D) {
            double yaw = Math.toRadians(player.getYRot());
            forward = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
        }
        forward = forward.normalize();
        // 在前方 180 度扇形区域内生成电火花粒子，保持视觉范围与实际判定一致
        for (int angleDeg = -90; angleDeg <= 90; angleDeg += 15) {
            Vec3 ray = forward.yRot((float) Math.toRadians(angleDeg));
            for (double dist = 1.0D; dist <= RADIUS; dist += 1.0D) {
                Vec3 p = origin.add(ray.scale(dist));
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK, p.x, origin.y + 0.4D, p.z,
                    2, 0.15D, 0.2D, 0.15D, 0.04D);
            }
        }
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, origin.x, origin.y + 0.4, origin.z,
            24, 0.6D, 0.4D, 0.6D, 0.08D);
        level.playSound(null, part.blockPosition(), SoundEvents.TRIPWIRE_ATTACH,
            SoundSource.PLAYERS, 1.0F, 0.7F);
        int count = 0;
        for (Player victim : level.players()) {
            if (victim == player || !GameUtils.isPlayerAliveAndSurvival(victim) || victim.getVehicle() == chair) continue;
            if (Math.abs(victim.getY() - origin.y) > 3.0D) continue;
            Vec3 to = victim.position().subtract(origin);
            to = new Vec3(to.x, 0, to.z);
            double distSq = to.lengthSqr();
            if (distSq > RADIUS_SQ) continue;
            if (distSq > 1e-4D && to.normalize().dot(forward) < 0) continue;
            if (victim.getVehicle() instanceof WheelchairEntity targetChair) {
                targetChair.setStunTime(CONTROL_TICKS);
            }
            victim.stopRiding();
            victim.addEffect(new MobEffectInstance(ModEffects.MOVE_BANED, CONTROL_TICKS, 0, false, false, true));
            victim.addEffect(new MobEffectInstance(ModEffects.USED_BANED, CONTROL_TICKS, 0, false, false, true));
            victim.addEffect(new MobEffectInstance(ModEffects.SKILL_BANED, CONTROL_TICKS, 0, false, false, true));
            if (victim instanceof ServerPlayer target) {
                target.displayClientMessage(Component.translatable("message.noellesroles.chair_shocked")
                    .withStyle(ChatFormatting.RED, ChatFormatting.BOLD), true);
            }
            count++;
        }
        return count;
    }

    private static void syncCharge(ModularWheelchairEntity chair, String slot) {
        sessions.forEach((player, session) -> {
            if (session.part.chair() == chair && session.part.slot().equals(slot)) session.sync(player);
        });
    }

    public static void endAim(ServerPlayer player) {
        if (sessions.remove(player) != null) ChairToolAim.send(player, ChairToolAim.CLOSED);
    }
}
