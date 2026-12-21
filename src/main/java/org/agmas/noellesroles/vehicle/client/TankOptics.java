package org.agmas.noellesroles.vehicle.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.vehicle.TankControl;
import org.agmas.noellesroles.vehicle.VehicleEntity;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

/** 炮镜的固定分划表示视线，活动准星表示炮口在当前地形上的预计落点。 */
final class TankOptics {
    private static final int SEGMENTS = 128;
    private static final int INK = 0xff060a0c;
    private static final int TICK = 0xe8e4e1c9;
    private Vec3 point;
    private int range;
    private double fov = 30;

    double zoom(double degrees) {
        fov = degrees * .42;
        return fov;
    }

    // 与原版投掷物一致：本刻先扫掠，再乘阻力、扣重力。不预测实体，最终命中由服务端决定。
    void update(VehicleEntity car) {
        var level = car.level();
        Vec3 start = TankControl.pivot(car), dir = TankControl.direction(car).normalize();
        Vec3 muzzle = start.add(dir.scale(TankControl.LENGTH));
        Vec3 velocity = dir.scale(TankControl.SHELL_SPEED);
        point = null;
        for (int tick = 0; tick <= 64; tick++) {
            Vec3 end = tick == 0 ? muzzle : start.add(velocity);
            if (!level.hasChunkAt(BlockPos.containing(end))) return;
            var hit = level.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, car));
            if (hit.getType() != HitResult.Type.MISS) {
                point = hit.getLocation();
                range = tick == 0 ? 0 : Math.max(1, (int) Math.round(muzzle.distanceTo(point)));
                return;
            }
            if (tick > 0) {
                boolean water = level.getFluidState(BlockPos.containing(start)).is(FluidTags.WATER);
                velocity = velocity.scale(water ? .8f : .99f).add(0, -TankControl.SHELL_GRAVITY, 0);
            }
            start = end;
        }
    }

    boolean blocked() { return point != null && range == 0; }

    void draw(GuiGraphics g, VehicleEntity car, int color) {
        var mc = Minecraft.getInstance();
        int cx = g.guiWidth()/2, cy = g.guiHeight()/2;
        int r = Math.min(cx, cy) - 18;
        var buffer = g.bufferSource().getBuffer(RenderType.gui());
        var matrix = g.pose().last().pose();
        ring(buffer, matrix, cx, cy, r * .71f, r, 0x0004080b, 0xaf04080b);
        ring(buffer, matrix, cx, cy, r, r+1, 0xff78918c, 0xff354540);
        ring(buffer, matrix, cx, cy, r+1, r+4, 0xff202c2f, INK);
        ring(buffer, matrix, cx, cy, r+4, (float) Math.hypot(cx+2, cy+2) + 2, INK, INK);
        g.flush();
        for (int i = -8; i <= 8; i++) {
            if (i == 0) continue;
            int offset = Math.round(i*r/10f), size = i % 2 == 0 ? 4 : 2;
            g.fill(cx+offset-1, cy-size-1, cx+offset+2, cy+size+2, 0xaa000000);
            g.fill(cx+offset, cy-size, cx+offset+1, cy+size+1, TICK);
            if (i > 0) {
                g.fill(cx-size-1, cy+offset-1, cx+size+2, cy+offset+2, 0xaa000000);
                g.fill(cx-size, cy+offset, cx+size+1, cy+offset+1, TICK);
            }
        }
        for (int sign = -1; sign <= 1; sign += 2) {
            g.fill(cx+sign*6, cy, cx+sign*r, cy+1, 0xb5091513);
            g.fill(cx, cy+sign*6, cx+1, cy+sign*r, 0xb5091513);
        }
        g.fill(cx-1, cy-1, cx+2, cy+2, INK);
        g.fill(cx, cy, cx+1, cy+1, TICK);
        g.drawCenteredString(mc.font, point == null ? "— m" : range + " m", cx, cy-r+9, TICK);

        var camera = mc.gameRenderer.getMainCamera();
        var view = new Quaternionf(camera.rotation()).conjugate();
        var local = (point == null ? TankControl.direction(car) : point.subtract(camera.getPosition())).toVector3f().rotate(view);
        double focal = cy / Math.tan(Math.toRadians(fov) * .5);
        double scale = focal / Math.max(.001, -local.z);
        double dx = local.x * scale, dy = -local.y * scale;
        double length = Math.hypot(dx, dy);
        if (local.z >= 0 || length > r-10) {
            double angle = Math.atan2(dy, dx);
            dx = Math.cos(angle) * (r-10);
            dy = Math.sin(angle) * (r-10);
            color = 0xffffb654;
        }
        int x = cx + (int)Math.round(dx), y = cy + (int)Math.round(dy);
        // 空心菱形，避免挡住远处目标。虚线角标表示没有读到地形落点。
        for (int i = -4; i <= 4; i++) {
            if (point == null && (i & 1) != 0) continue;
            int h = 4 - Math.abs(i);
            g.fill(x+i, y-h-1, x+i+1, y-h+2, INK);
            g.fill(x+i, y+h-1, x+i+1, y+h+2, INK);
            g.fill(x+i, y-h, x+i+1, y-h+1, color);
            g.fill(x+i, y+h, x+i+1, y+h+1, color);
        }
    }

    // 同一批次的环形四边形；外环延伸到四角，宽屏与窄屏均保持等圆。
    private static void ring(VertexConsumer out, Matrix4f mat, int x, int y, float inner, float outer, int a, int b) {
        float u = 1, v = 0;
        for (int i = 1; i <= SEGMENTS; i++) {
            float angle = Mth.TWO_PI * i / SEGMENTS;
            float s = Mth.cos(angle), t = Mth.sin(angle);
            out.addVertex(mat, x+inner*u, y+inner*v, 0).setColor(a);
            out.addVertex(mat, x+inner*s, y+inner*t, 0).setColor(a);
            out.addVertex(mat, x+outer*s, y+outer*t, 0).setColor(b);
            out.addVertex(mat, x+outer*u, y+outer*v, 0).setColor(b);
            u = s;
            v = t;
        }
    }
}
