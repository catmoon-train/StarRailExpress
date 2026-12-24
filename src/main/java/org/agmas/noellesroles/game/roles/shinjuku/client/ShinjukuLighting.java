package org.agmas.noellesroles.game.roles.shinjuku.client;

import com.mojang.blaze3d.systems.RenderSystem;
import io.wifi.starrailexpress.settlement.client.SettlementRenderState;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.roles.shinjuku.ShinjukuNet;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import static org.agmas.noellesroles.game.roles.shinjuku.client.DomainMesh.*;

/** 只给已提交的场景压光，再沿实际路面和屋顶补色。后绘制的角色、术式和界面不参与压光。 */
final class ShinjukuLighting {
    private static final int RED = 0xff153c, BLUE = 0x159aff, VIOLET = 0xb545ff, FIRE = 0xff6517;
    private static double exposure, focusX, focusY, lastTime;
    private record Light(Vec3 point, int color, double radius, double power) {}
    private final List<Light> lights = new ArrayList<>(4);
    private final WorldRenderContext context;
    private final Vec3 eye;
    private final float partial;
    private final boolean low = ShinjukuClient.lowFx(), soft = ShinjukuClient.reduceFlash();

    ShinjukuLighting(WorldRenderContext context, float partial) {
        this.context = context;
        this.eye = context.camera().getPosition();
        this.partial = partial;
    }

    static boolean fading() { return exposure > .002; }
    static void clear() { exposure = focusX = focusY = lastTime = 0; }

    void sample(ShinjukuNet.Fx fx, int kind, double age, int duration) {
        double fade = smooth(age / Math.min(duration * .34, soft ? 5 : 3))
                * smooth((duration - age) / Math.min(duration * .55, soft ? 10 : 7));
        if (fade < .005) return;
        var actor = ShinjukuClient.actor(fx.actor());
        if (actor == null) return;
        int team = actor.sukuna() ? RED : BLUE;
        Vec3 at = fx.to();
        switch (kind) {
            case 8, 15, 19, 20 -> {
                var entity = context.world().getEntity(fx.actor());
                if (entity == null || (kind == 19 || kind == 15) && actor.held() < 0) return;
                Vec3 caster = entity.getPosition(partial).add(0, 1, 0);
                int color = switch (kind) {
                    case 8 -> 0x62ffc3;
                    case 19 -> actor.sukuna() ? (actor.held() == 3 ? FIRE : RED)
                            : actor.held() == 3 ? VIOLET : actor.held() == 2 ? RED : BLUE;
                    default -> team;
                };
                double charge = smooth(age / duration);
                light(caster, color, kind == 20 ? 5.5 : 2.4 + charge,
                        fade * (kind == 20 ? .92 : kind == 19 ? .39 + .32 * charge : .27));
            }
            case 9, 10, 13, 14, 16, 17, 18 -> {
                int color = switch (kind) { case 13 -> FIRE; case 16 -> BLUE; case 18 -> VIOLET; default -> RED; };
                boolean major = kind == 14 || kind == 18;
                double power = major ? .78 : kind == 9 ? .33 : .53;
                if (kind != fx.kind()) power += .14;
                Vec3 tip = fx.from().lerp(at, clamp(age / fx.ticks()));
                light(tip, color, major ? 4.8 : 3.2, power * fade);
                double release = smooth((tip.distanceTo(fx.from()) - 1.5) / 2.5) * (1 - smooth(age / 7));
                light(fx.from(), color, 2.7, power * fade * release);
            }
            case 5 -> light(at, RED, 4.8, fade * .91);
            case 12 -> light(at, 0xffb444, 3.5, fade * .54);
            // 受击包的编号属于受击者，不能把重击打成自己的颜色。
            case ShinjukuNet.HEAVY_HIT -> light(at, actor.sukuna() ? BLUE : RED, 3.8, fade * .63);
            case ShinjukuNet.CUT_HIT -> {
                if (fx.ticks() >= 9) light(at, RED, 4.2, fade * .76);
            }
            case ShinjukuNet.CLASH, ShinjukuNet.BREAK -> light(fx.from(), team, 6.5, fade * .82);
            case ShinjukuNet.GATHER -> light(at, BLUE, 4.5, fade * .46);
            case ShinjukuNet.MERGE -> light(at, VIOLET, 5, fade * .8);
            case ShinjukuNet.BLUE_END -> light(at, BLUE, 5, fade * .72);
            case ShinjukuNet.BURST, ShinjukuNet.RED_END -> light(at, RED, 4.5, fade * .8);
            case ShinjukuNet.FIRE_END -> light(at, FIRE, 5, fade * .85);
            case ShinjukuNet.ARROW -> light(at, FIRE, 7, fade);
            case ShinjukuNet.PURPLE_NOVA, ShinjukuNet.PURPLE_END -> light(at, VIOLET, 6.5, fade);
        }
    }

    private void light(Vec3 point, int color, double radius, double power) {
        power *= 1 - smooth((point.distanceTo(eye) - 38) / 32);
        if (power > .01) lights.add(new Light(point, color, radius * (.74 + .26 * power), power));
    }

    /** 只取最强压光，避免连击叠黑；亮区跟随光源投影。即使提前打断蓄力也有平滑退场。 */
    private void adapt(double now) {
        Matrix4f vp = new Matrix4f(context.projectionMatrix()).mul(context.positionMatrix());
        double total = 0, x = 0, y = 0, peak = 0;
        for (var light : lights) {
            Vec3 p = light.point.subtract(eye);
            double strength = light.power * (1 - smooth((p.length() - 5) / (14 + 4 * light.radius)));
            if (strength <= 0) continue;
            Vector4f clip = vp.transform(new Vector4f((float) p.x, (float) p.y, (float) p.z, 1));
            double weight = strength * strength;
            double visible = smooth(clip.w / 2);
            x += weight * visible * Math.clamp(clip.x / Math.max(1, clip.w), -.72, .72);
            y += weight * visible * Math.clamp(clip.y / Math.max(1, clip.w), -.64, .64);
            total += weight;
            peak = Math.max(peak, strength);
        }
        double dt = now - lastTime;
        double mix = lastTime == 0 || dt < 0 ? 1 : 1 - Math.exp(-dt / (peak > exposure ? .8 : 1.65));
        lastTime = now;
        exposure += (peak - exposure) * mix;
        if (total > 0) {
            focusX += (x / total - focusX) * mix;
            focusY += (y / total - focusY) * mix;
        }
    }

    void draw(double now, double floor) {
        adapt(now);
        if (!fading() && lights.isEmpty()) { clear(); return; }
        Matrix4f projection = new Matrix4f(RenderSystem.getProjectionMatrix());
        Matrix4f worldView = new Matrix4f(context.positionMatrix());
        var sort = RenderSystem.getVertexSorting();
        var view = RenderSystem.getModelViewStack();
        try (SettlementRenderState ignored = new SettlementRenderState()) {
            view.pushMatrix();
            try {
                RenderSystem.enableBlend();
                RenderSystem.disableCull();
                RenderSystem.depthMask(false);
                RenderSystem.colorMask(true, true, true, false);
                RenderSystem.setShaderColor(1, 1, 1, 1);
                double shade = exposure * Minecraft.getInstance().options.screenEffectScale().get() * (soft ? .11 : .51);
                if (shade > .002) {
                    view.identity();
                    RenderSystem.applyModelViewMatrix();
                    RenderSystem.setProjectionMatrix(new Matrix4f(), sort);
                    RenderSystem.disableDepthTest();
                    RenderSystem.defaultBlendFunc();
                    vignette(shade);
                }
                if (lights.isEmpty()) return;
                view.set(worldView);
                RenderSystem.applyModelViewMatrix();
                RenderSystem.setProjectionMatrix(context.projectionMatrix(), sort);
                RenderSystem.enableDepthTest();
                RenderSystem.depthFunc(GL11.GL_LEQUAL);
                RenderSystem.blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO, GL11.GL_ONE);
                lights.sort(Comparator.comparingDouble(Light::power).reversed());
                DomainMesh mesh = new DomainMesh();
                int limit = Math.min(lights.size(), low ? 2 : 4);
                for (int i = 0; i < limit; i++) {
                    Light light = lights.get(i);
                    // 同一次命中的爆炸和受击包可能重合，以主光色为准，不把路面叠成白斑。
                    double overlap = 1;
                    for (int j = 0; j < i; j++) overlap *= smooth(light.point.distanceTo(lights.get(j).point) / 2.5);
                    if (overlap > .02) spill(mesh, new Light(light.point, light.color, light.radius, light.power * overlap), floor);
                }
                mesh.flush();
            } finally {
                RenderSystem.setProjectionMatrix(projection, sort);
                view.popMatrix();
                RenderSystem.applyModelViewMatrix();
            }
        }
    }

    /** 处决不走伤害包，单独按同一时间轴从施术者向落点传递主光源。 */
    void finale(ShinjukuNet.State state, double t) {
        boolean red = state.winner().sukuna();
        double hit = t - ShinjukuNet.FINISH_HIT;
        double x = ShinjukuNet.STAGE_X * (red ? 1 : -1);
        double power = smooth(t / 18) * (1 - smooth(hit / 15));
        Vec3 center = state.center().add(0, 1.32, 0);
        light(center.add(x * (2 * smooth((hit + 6) / 6) - 1), 0, 0), red ? RED : VIOLET,
                3.4 + 3 * smooth((hit + 3) / 5), power * (.62 + .38 * smooth((hit + 3) / 3)));
    }

    private void vignette(double shade) {
        DomainMesh mesh = new DomainMesh();
        int n = low ? 8 : 14;
        Vec3[] row = new Vec3[n + 1];
        int[] colors = new int[n + 1];
        for (int j = 0; j <= n; j++) {
            Vec3 last = null;
            int left = 0;
            for (int i = 0; i <= n; i++) {
                double x = i * 2.0 / n - 1, y = j * 2.0 / n - 1;
                Vec3 p = new Vec3(x, y, 0);
                int color = tint(0x03051a, shade * (.29 + .71 * smooth(Math.hypot(x - focusX, y - focusY) * .86)));
                if (i > 0 && j > 0) {
                    mesh.tri(last, row[i], p, left, colors[i], color);
                    mesh.tri(p, row[i-1], last, color, colors[i-1], left);
                }
                last = row[i]; left = colors[i];
                row[i] = p; colors[i] = color;
            }
        }
        mesh.flush();
    }

    /** 按顶面分片，跨屋顶、天桥或缺口时不会在半空留下一整块光盘。仅查光源半径内的方块。 */
    private void spill(DomainMesh mesh, Light light, double floor) {
        Vec3 p = light.point;
        double r = light.radius;
        var world = context.world();
        var pos = new BlockPos.MutableBlockPos();
        int bottom = (int) Math.floor(Math.max(floor - 1, p.y - r - 1));
        for (int x = (int) Math.floor(p.x - r); x < p.x + r; x++) {
            for (int z = (int) Math.floor(p.z - r); z < p.z + r; z++) {
                for (int y = (int) Math.floor(p.y - .001); y >= bottom; y--) {
                    pos.set(x, y, z);
                    var state = world.getBlockState(pos);
                    if (state.isAir()) continue;
                    var shape = state.getCollisionShape(world, pos);
                    if (shape.isEmpty()) continue;
                    double top = y + shape.max(Direction.Axis.Y);
                    if (top > p.y + .05 || top >= eye.y) break;
                    Vec3 a = new Vec3(x - eye.x, top - eye.y + .031, z - eye.z);
                    Vec3 b = a.add(1, 0, 0), c = a.add(1, 0, 1), d = a.add(0, 0, 1);
                    double h = Math.max(0, p.y - top - 1);
                    int ca = falloff(light, x - p.x, z - p.z, h), cb = falloff(light, x + 1 - p.x, z - p.z, h);
                    int cc = falloff(light, x + 1 - p.x, z + 1 - p.z, h), cd = falloff(light, x - p.x, z + 1 - p.z, h);
                    mesh.tri(a, b, c, ca, cb, cc);
                    mesh.tri(c, d, a, cc, cd, ca);
                    break;
                }
            }
        }
    }

    private int falloff(Light light, double x, double z, double h) {
        double f = clamp(1 - (x*x + z*z + h*h) / (light.radius * light.radius));
        return tint(light.color, light.power * f * f * (soft ? .24 : .63));
    }
}
