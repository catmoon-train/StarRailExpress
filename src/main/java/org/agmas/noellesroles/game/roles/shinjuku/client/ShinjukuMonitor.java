package org.agmas.noellesroles.game.roles.shinjuku.client;

import io.wifi.starrailexpress.client.SecurityCameraClientState;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.roles.shinjuku.DomainClashRules;
import org.agmas.noellesroles.game.roles.shinjuku.ShinjukuNet.State;

/** 只读转播镜头。用本地已插值的演员坐标取景，既不传送观众，也不向服务端发送坐标。 */
public final class ShinjukuMonitor {
    private static int previous = -1;
    private static double lastFrame;
    private static Vec3 eye;

    private ShinjukuMonitor() {}

    static void reset() { previous = -1; eye = null; }

    public static boolean setup(Camera camera, float partial) {
        if (!ShinjukuClient.watching()) return false;
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return false;
        State s = ShinjukuClient.scene();
        var red = mc.level.getEntity(s.red().id());
        var blue = mc.level.getEntity(s.blue().id());
        Vec3 a = red == null ? s.center().add(-12,0,0) : red.getPosition(partial);
        Vec3 b = blue == null ? s.center().add(12,0,0) : blue.getPosition(partial);
        int mode = SecurityCameraClientState.getArenaAngle();
        Vec3 focus = a.lerp(b, .5).add(0, 1.16, 0);
        Vec3 axis = b.subtract(a).multiply(1,0,1).normalize();
        if (axis.lengthSqr() < .5) axis = new Vec3(1,0,0);
        Vec3 side = new Vec3(-axis.z, 0, axis.x);
        double span = a.distanceTo(b);
        Vec3 anchor = focus, target;
        if (mode == 1 || mode == 2) {
            boolean followRed = mode == 1;
            anchor = (followRed ? a : b).add(0, 1.72, 0);
            focus = (followRed ? b : a).add(0, 1.3, 0);
            target = anchor.add(axis.scale(followRed ? -3.65 : 3.65))
                    .add(side.scale(followRed ? 1.45 : -1.45)).add(0, 1.24, 0);
        } else if (mode == 3) {
            target = focus.add(0, Math.clamp(span * .92 + 4, 8, 28), 2.8);
        } else {
            // 从同一侧横看双方，交换身位时不会把越肩机位一起翻转。
            double pull = Math.clamp(span * .73 + 3.2, 5.6, 32);
            target = focus.add(0, pull * .43, pull);
        }
        double now = mc.level.getGameTime() + (double)partial;
        double dt = now - lastFrame;
        if (previous != mode || eye == null || dt < 0 || dt > 4 || eye.distanceToSqr(target) > 400) eye = target;
        else eye = eye.lerp(target, 1 - Math.exp(-dt * .47));
        lastFrame = now;
        previous = mode;
        boolean inside = s.phase() == DomainClashRules.CLASH || s.phase() == DomainClashRules.SURE
                || s.phase() == DomainClashRules.BURN && s.remaining() > 84;
        if (inside) {
            Vec3 offset = eye.subtract(s.center());
            if (offset.length() > s.radius() - .65) eye = s.center().add(offset.normalize().scale(s.radius() - .65));
        }
        Vec3 at = eye;
        var hit = mc.level.clip(new ClipContext(anchor, at, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mc.player));
        if (hit.getType() == HitResult.Type.BLOCK) {
            double length = anchor.distanceTo(hit.getLocation());
            if (length > .45) at = anchor.add(at.subtract(anchor).normalize().scale(length - .26));
            else at = a.add(0, 2.68, 0);
        }
        Vec3 d = focus.subtract(at);
        float yaw = (float)Math.toDegrees(Math.atan2(-d.x, d.z));
        float pitch = (float)-Math.toDegrees(Math.atan2(d.y, d.horizontalDistance()));
        camera.setRotation(yaw, pitch);
        camera.setPosition(at);
        SecurityCameraClientState.lastCameraYaw = yaw;
        SecurityCameraClientState.lastCameraPitch = pitch;
        SecurityCameraClientState.yawIncrease = SecurityCameraClientState.pitchIncrease = 0;
        return true;
    }
}
