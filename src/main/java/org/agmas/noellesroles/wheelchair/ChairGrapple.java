package org.agmas.noellesroles.wheelchair;

import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.AABB;
import io.wifi.starrailexpress.util.ParticleFx;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.content.item.GrappleHookItem;

import java.util.HashMap;
import java.util.Map;

/**
 * 抓钩模块：左键发射，钩住方块时牵引轮椅，钩住玩家时将其拉到车前，
 * 再次左键解除。每次发射之间有内置冷却，通电的电机自动收绳，断电后锁住绳长。
 */
public final class ChairGrapple {
    /** 两次发射之间的内置冷却（10s）。 */
    public static final int COOLDOWN_TICKS = 10 * 20;
    /** 最大发射距离。 */
    public static final double RANGE = 40.0D;
    private static final double HOOK_SPEED = 0.9D;
    private static final int MAX_FLIGHT_TICKS = 200;

    private static final Map<ServerPlayer, Session> sessions = new HashMap<>();
    private static final Map<String, Long> nextLaunch = new HashMap<>();

    private static String key(ModularWheelchairEntity chair, String slot) {
        return chair.getUUID() + ":" + slot;
    }

    private static final class Session {
        final WheelchairModuleEntity part;
        Vec3 hook;
        Vec3 target;
        ServerPlayer victim;
        final ModularWheelchairEntity chair;
        BlockPos block;
        ChairGrapplePhysics winch;
        boolean attached;
        long cooldownEnd = -1L;
        int flightTicks;

        Session(WheelchairModuleEntity part) {
            this.part = part;
            this.chair = part.chair();
        }

        void sync(ServerPlayer player) {
            ChairToolAim.send(player, new ChairToolAim.State(part.getId(), ChairToolAim.GRAPPLE,
                cooldownEnd, attached, 0));
        }
    }

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> sessions.entrySet().removeIf(entry -> {
            ServerPlayer player = entry.getKey();
            Session session = entry.getValue();
            if (!valid(player, session.part) || session.part.chair() != session.chair) {
                release(session);
                ChairToolAim.send(player, ChairToolAim.CLOSED);
                return true;
            }
            session.part.aimAt(player);
            tick(player, session);
            return false;
        }));
    }

    static void begin(ServerPlayer player, WheelchairModuleEntity part) {
        if (!valid(player, part) || sessions.containsKey(player)) return;
        ChairCannon.endAim(player);
        ChairShockGun.endAim(player);
        var session = new Session(part);
        session.cooldownEnd = nextLaunch.getOrDefault(key(part.chair(), part.slot()), -1L);
        sessions.put(player, session);
        session.sync(player);
        ModularWheelchairEntity.tell(player, "aim_grapple");
    }

    private static boolean valid(ServerPlayer player, WheelchairModuleEntity part) {
        return part != null && !part.isRemoved() && part.level() == player.level() && player.isAlive()
            && !player.isSpectator() && player.canInteractWithEntity(part, 0)
            && player.hasLineOfSight(part) && part.chair() != null
            && part.chair().isModule(part, "grapple") && part.chair().hasLockAccess(player);
    }

    static void input(ServerPlayer player, int id, boolean fire) {
        var session = sessions.get(player);
        if (session == null || session.part.getId() != id) return;
        if (!fire || !valid(player, session.part)) {
            endAim(player);
            return;
        }
        if (session.attached) {
            release(session);
            session.sync(player);
            ModularWheelchairEntity.tell(player, "grapple_released");
            return;
        }
        if (session.target != null) {
            ModularWheelchairEntity.tell(player, "grapple_flying");
            return;
        }
        long now = player.level().getGameTime();
        if (session.cooldownEnd > now) {
            ModularWheelchairEntity.tell(player, "grapple_cooldown", (session.cooldownEnd - now + 19) / 20);
            return;
        }
        var level = player.serverLevel();
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getViewVector(1.0F).scale(RANGE));
        BlockHitResult hit = level.clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE,
            ClipContext.Fluid.NONE, player));
        Vec3 limit = hit.getLocation();
        var entityHit = ProjectileUtil.getEntityHitResult(player, eye, limit, new AABB(eye, limit).inflate(1),
            entity -> entity instanceof ServerPlayer other && canHook(player, session, other),
            eye.distanceToSqr(limit));
        if (entityHit == null && hit.getType() != HitResult.Type.BLOCK) {
            ModularWheelchairEntity.tell(player, "grapple_no_target");
            return;
        }
        // 同一车体只有一组同步锚点，抓取玩家的钩索不占用它。
        if (entityHit == null && sessions.values().stream().anyMatch(other ->
                other.chair == session.chair && other.block != null)) {
            ModularWheelchairEntity.tell(player, "grapple_busy");
            return;
        }
        if (entityHit != null && session.chair.winchPower() <= 0) {
            ModularWheelchairEntity.tell(player, "grapple_motor_required");
            return;
        }
        session.block = entityHit == null ? hit.getBlockPos() : null;
        session.hook = session.part.position();
        session.victim = entityHit == null ? null : (ServerPlayer) entityHit.getEntity();
        session.target = entityHit == null ? limit : session.victim.getBoundingBox().getCenter();
        session.flightTicks = 0;
        session.cooldownEnd = now + COOLDOWN_TICKS;
        nextLaunch.put(key(session.part.chair(), session.part.slot()), session.cooldownEnd);
        level.playSound(null, eye.x, eye.y, eye.z, SoundEvents.TRIDENT_THROW, SoundSource.PLAYERS, 0.7f, 1.1f);
        session.sync(player);
        ModularWheelchairEntity.tell(player, "grapple_fired");
    }

    private static boolean canHook(ServerPlayer player, Session session, ServerPlayer other) {
        return other != player && !other.isRemoved() && other.level() == player.level()
            && GameUtils.isPlayerAliveAndSurvival(other) && other.getVehicle() != session.part.chair()
            && player.hasLineOfSight(other);
    }

    private static void tick(ServerPlayer player, Session session) {
        if (session.target == null) return;
        var chair = session.chair;
        var victim = session.victim;
        if (victim == null) {
            var level = player.serverLevel();
            if (!level.hasChunkAt(session.block) || level.getBlockState(session.block).isAir()
                    || chair.position().distanceTo(session.target) > RANGE + 4) {
                release(session);
                session.sync(player);
                return;
            }
        } else {
            if (chair.winchPower() <= 0 || !canHook(player, session, victim)
                    || player.distanceToSqr(victim) > RANGE * RANGE || ++session.flightTicks > MAX_FLIGHT_TICKS) {
                release(session);
                session.sync(player);
                return;
            }
            session.target = victim.getBoundingBox().getCenter();
        }
        if (!session.attached) {
            Vec3 delta = session.target.subtract(session.hook);
            double distance = delta.length();
            if (distance <= HOOK_SPEED) {
                session.hook = session.target;
                session.attached = true;
                if (victim != null) {
                    victim.stopRiding();
                } else {
                    session.winch = new ChairGrapplePhysics(chair.position().distanceTo(session.target));
                    chair.attachRope(session.block, session.target);
                }
                session.sync(player);
                ModularWheelchairEntity.tell(player, "grapple_attached");
            } else {
                session.hook = session.hook.add(delta.scale(HOOK_SPEED / distance));
            }
        }
        if (session.attached && victim != null) {
            session.hook = session.target;
            Vec3 forward = Vec3.directionFromRotation(0, player.getYRot());
            Vec3 destination = chair.position().add(forward.scale(2.0D));
            Vec3 delta = destination.subtract(victim.position());
            double distance = delta.length();
            if (distance <= 0.6D) {
                victim.setDeltaMovement(Vec3.ZERO);
                release(session);
                session.sync(player);
            } else {
                // 抓人时卷扬机承受被拉玩家的负载，靠近落点时减速。
                double speed = ChairGrapplePhysics.reelSpeed(chair.winchPower(), 20);
                victim.setDeltaMovement(delta.scale(Math.min(.5, speed / distance)));
            }
            victim.hurtMarked = true;
            if (!session.attached) return;
        } else if (session.attached) {
            double distance = chair.position().distanceTo(session.target);
            chair.setRopeLength(session.winch.reel(distance, chair.winchPower(), chair.winchLoad()));
        }
        if (chair.tickCount % 4 == 0 && chair.level() instanceof ServerLevel level) {
            Vec3 origin = session.part.position();
            double slack = session.winch == null ? 0 :
                Math.max(0, chair.ropeLength() - chair.position().distanceTo(session.target));
            ParticleFx.sendCustom(level, GrappleHookItem.ROPE_FX, origin, 6,
                (float) session.hook.x, (float) session.hook.y, (float) session.hook.z, (float) slack);
        }
    }

    private static void release(Session session) {
        session.attached = false;
        session.hook = null;
        session.target = null;
        session.victim = null;
        session.block = null;
        if (session.winch != null) {
            session.chair.setRopeLength(0);
            session.winch = null;
        }
        session.flightTicks = 0;
    }

    public static void endAim(ServerPlayer player) {
        var session = sessions.remove(player);
        if (session != null) {
            release(session);
            ChairToolAim.send(player, ChairToolAim.CLOSED);
        }
    }
}
