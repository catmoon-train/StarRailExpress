package org.agmas.noellesroles.wheelchair;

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
 * 抓钩模块：沿用火炮的瞄准流程，左键发射，钩爪飞到方块后保持固定，
 * 再次左键解除。每次发射之间有内置冷却，牵引需要已开启的电机。
 */
public final class ChairGrapple {
    /** 两次发射之间的内置冷却（10s）。 */
    public static final int COOLDOWN_TICKS = 10 * 20;
    /** 最大发射距离。 */
    public static final double RANGE = 12.0D;
    private static final double HOOK_SPEED = 0.9D;
    private static final double PULL_SPEED = 0.65D;
    private static final double ARRIVE_DISTANCE = 1.4D;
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
        boolean attached;
        long cooldownEnd = -1L;
        int flightTicks;

        Session(WheelchairModuleEntity part) { this.part = part; }

        void sync(ServerPlayer player) {
            ChairToolAim.send(player, new ChairToolAim.State(part.getId(), ChairToolAim.GRAPPLE,
                cooldownEnd, attached, 0));
        }
    }

    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> sessions.entrySet().removeIf(entry -> {
            ServerPlayer player = entry.getKey();
            Session session = entry.getValue();
            if (!valid(player, session.part)) {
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
        if (!session.part.chair().hasPoweredMotor()) {
            ModularWheelchairEntity.tell(player, "motor_required");
            return;
        }
        var level = player.serverLevel();
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getViewVector(1.0F).scale(RANGE));
        BlockHitResult hit = level.clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE,
            ClipContext.Fluid.NONE, player));
        if (hit.getType() != HitResult.Type.BLOCK) {
            ModularWheelchairEntity.tell(player, "grapple_no_target");
            return;
        }
        session.hook = session.part.position();
        session.target = hit.getLocation();
        session.flightTicks = 0;
        session.cooldownEnd = now + COOLDOWN_TICKS;
        nextLaunch.put(key(session.part.chair(), session.part.slot()), session.cooldownEnd);
        level.playSound(null, eye.x, eye.y, eye.z, SoundEvents.TRIDENT_THROW, SoundSource.PLAYERS, 0.7f, 1.1f);
        session.sync(player);
        ModularWheelchairEntity.tell(player, "grapple_fired");
    }

    private static void tick(ServerPlayer player, Session session) {
        var chair = session.part.chair();
        if (chair == null || session.target == null) return;
        if (!session.attached) {
            Vec3 delta = session.target.subtract(session.hook);
            double distance = delta.length();
            if (distance <= HOOK_SPEED || ++session.flightTicks >= MAX_FLIGHT_TICKS) {
                session.hook = session.target;
                session.attached = true;
                session.sync(player);
                ModularWheelchairEntity.tell(player, "grapple_attached");
            } else {
                session.hook = session.hook.add(delta.scale(HOOK_SPEED / distance));
            }
        }
        if (session.attached) {
            Vec3 diff = session.target.subtract(chair.position());
            Vec3 flat = new Vec3(diff.x, 0, diff.z);
            if (flat.lengthSqr() > ARRIVE_DISTANCE * ARRIVE_DISTANCE) {
                Vec3 dir = flat.normalize();
                double pullY = diff.y > 0.5D ? Math.min(0.25D, diff.y * 0.08D) : 0.0D;
                chair.setGrapplePull(new Vec3(dir.x * PULL_SPEED, pullY, dir.z * PULL_SPEED));
            } else {
                chair.setGrapplePull(Vec3.ZERO);
            }
        }
        if (chair.tickCount % 4 == 0 && chair.level() instanceof ServerLevel level) {
            Vec3 origin = session.part.position();
            ParticleFx.sendCustom(level, GrappleHookItem.ROPE_FX, origin, 6,
                (float) session.hook.x, (float) session.hook.y, (float) session.hook.z);
        }
    }

    private static void release(Session session) {
        session.attached = false;
        session.hook = null;
        session.target = null;
        session.flightTicks = 0;
        var chair = session.part.chair();
        if (chair != null) chair.setGrapplePull(Vec3.ZERO);
    }

    public static void endAim(ServerPlayer player) {
        var session = sessions.remove(player);
        if (session != null) {
            release(session);
            ChairToolAim.send(player, ChairToolAim.CLOSED);
        }
    }
}
