package org.agmas.noellesroles.game.roles.shinjuku.client;

import io.wifi.starrailexpress.client.SecurityCameraClientState;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.roles.shinjuku.DomainClashRules;
import org.agmas.noellesroles.game.roles.shinjuku.ShinjukuNet;
import org.agmas.noellesroles.game.roles.shinjuku.ShinjukuNet.State;

/** 只读转播镜头。用本地已插值的演员坐标取景，既不传送观众，也不向服务端发送坐标。 */
public final class ShinjukuMonitor {
    private static int previous = -1;
    private static double lastFrame;
    private static Vec3 eye;

    private ShinjukuMonitor() {}

    static void reset() { previous = -1; eye = null; }

    record Shot(Vec3 anchor, Vec3 focus, Vec3 target) {}

    static Shot shot(int mode, Vec3 a, Vec3 b) {
        Vec3 focus = a.lerp(b, .5).add(0, 1.16, 0);
        double span = a.distanceTo(b);
        if (mode == 1 || mode == 2) {
            Vec3 axis = b.subtract(a).multiply(1,0,1).normalize();
            if (axis.lengthSqr() < .5) axis = new Vec3(1,0,0);
            Vec3 side = new Vec3(-axis.z, 0, axis.x);
            boolean followRed = mode == 1;
            Vec3 anchor = (followRed ? a : b).add(0, 1.72, 0);
            Vec3 target = anchor.add(axis.scale(followRed ? -3.65 : 3.65))
                    .add(side.scale(followRed ? 1.45 : -1.45)).add(0, 1.24, 0);
            return new Shot(anchor, (followRed ? b : a).add(0, 1.3, 0), target);
        }
        if (mode == 3) return new Shot(focus, focus, focus.add(0, Math.clamp(span * .92 + 4, 8, 156), 2.8));
        // 远距离逐渐升高，镜头不沿地面退进外围楼群。
        double pull = Math.clamp(span * .73 + 3.2, 5.6, 48);
        double lift = Math.max(pull * .43, span * .86 - 15);
        return new Shot(focus, focus, focus.add(0, lift, pull));
    }

    public static boolean setup(Camera camera, float partial) {
        var feed = ShinjukuClient.view();
        if (feed == null) return false;
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return false;
        State s = feed.state();
        var red = mc.level.getPlayerByUUID(feed.redPlayer());
        var blue = mc.level.getPlayerByUUID(feed.bluePlayer());
        // 加载未完成时让通用监控使用该机位自己的坐标，不能把缺失的演员假定在出生点。
        if (red == null || blue == null) { reset(); return false; }
        int mode = feed.angle();
        Shot shot = shot(mode, red.getPosition(partial), blue.getPosition(partial));
        Vec3 anchor = shot.anchor(), focus = shot.focus(), target = shot.target();
        Vec3 horizontal = target.subtract(s.center()).multiply(1,0,1);
        if (horizontal.length() > ShinjukuNet.ARENA_RADIUS - 2) {
            target = target.add(horizontal.normalize().scale(ShinjukuNet.ARENA_RADIUS - 2 - horizontal.length()));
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
            // 若取景锚点埋进墙里，退回当前固定机位，而不是所有角度都切到同一人头顶。
            if (length <= .45) { reset(); return false; }
            at = anchor.add(at.subtract(anchor).normalize().scale(length - .26));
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
