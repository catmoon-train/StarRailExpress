package org.agmas.noellesroles.game.roles.shinjuku.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.roles.shinjuku.ShinjukuWeapons;
import org.agmas.noellesroles.init.ModItems;
import org.joml.Matrix4f;

import static org.agmas.noellesroles.game.roles.shinjuku.client.DomainMesh.*;

/** 列车上的「解」。与 HIM 法器共用原版发光批次，不接管原版手部动画。 */
final class DismantleRenderer {
    private static final Vec3 EDGE = new Vec3(.73,.683,0).normalize();
    private static final Vec3 NORMAL = new Vec3(-EDGE.y,EDGE.x,0);
    private final VertexConsumer out;
    private final Matrix4f matrix;

    private DismantleRenderer(VertexConsumer out, Matrix4f matrix) {
        this.out = out;
        this.matrix = matrix;
    }

    static void register() {
        BuiltinItemRendererRegistry.INSTANCE.register(ModItems.SUKUNA_DISMANTLE, DismantleRenderer::render);
    }

    private static void render(ItemStack stack, ItemDisplayContext mode, PoseStack poses,
                               MultiBufferSource buffers, int light, int overlay) {
        Minecraft mc = Minecraft.getInstance();
        float partial = mc.getTimer().getGameTimeDeltaPartialTick(false);
        double t = mc.level == null ? 0 : mc.level.getGameTime() + (double)partial;
        boolean gui = mode == ItemDisplayContext.GUI;
        double charge = 0;
        if (mode.firstPerson() && mc.player != null && mc.player.isUsingItem() && mc.player.getUseItem().is(stack.getItem())
                && stack.getItem() instanceof ShinjukuWeapons.DismantleItem knife) {
            charge = smooth((mc.player.getTicksUsingItem() + partial) / (knife.getMinKnifeChargeTicks(stack, mc.player) + 1));
        }
        poses.pushPose();
        try {
            poses.translate(.5, .5, .5);
            if (gui) poses.scale(.89f,.89f,.89f);
            // 实色刃面独立于加色光晕，明亮背景和不绘制闪电层的光影下也有清晰轮廓。
            drawCore(buffers.getBuffer(RenderType.debugQuads()), poses.last().pose(), charge);
            draw(buffers.getBuffer(RenderType.lightning()), poses.last().pose(), t, charge, gui, ShinjukuClient.reduceFlash());
        } finally { poses.popPose(); }
    }

    static void drawCore(VertexConsumer out, Matrix4f matrix, double charge) {
        var glyph = new DismantleRenderer(out, matrix);
        Vec3 prev = null, back = null;
        for (int i = 0; i <= 20; i++) {
            double x = i / 10.0 - 1, f = 1 - x*x;
            Vec3 p = EDGE.scale(.625*x).add(NORMAL.scale(.138*(.45-f))).add(0, 0, .065*f - .012);
            Vec3 n = NORMAL.scale((.076 + .022*charge)*f*(1+.29*x));
            if (i > 0) glyph.band(prev, p, back, n, 0xffff6037, 0xff370420);
            prev = p;
            back = n;
        }
    }

    static void draw(VertexConsumer out, Matrix4f matrix, double time, double charge, boolean gui, boolean quiet) {
        var glyph = new DismantleRenderer(out, matrix);
        double t = time * (quiet ? .043 : .091);
        double pulse = .5 + .5*Math.sin(t * 1.8);
        double spread = (.14 + .021*pulse) * (1 - .59*charge);
        // 三道错位刃口聚成一束，第二道刻意从背面穿过主刃。
        glyph.crescent(Vec3.ZERO, .625, .054 + .022*charge, .138, 1, gui);
        for (int s : new int[]{-1,1}) {
            Vec3 center = NORMAL.scale(s * spread).add(EDGE.scale(s * (.092 + .023*Math.sin(t))));
            center = center.add(0, 0, s * (.065 + .065*Math.sin(t + s)));
            glyph.crescent(center, s > 0 ? .415 : .486, .024 + .015*charge, .09, .72 + .23*charge, gui);
        }
        Vec3 origin = EDGE.scale(-.118).add(NORMAL.scale(-.038));
        for (int s : new int[]{-1,1}) {
            double r = (.226 + s*.037) * (1 - .23*charge);
            for (int j=0; j<3; j++) {
                double a = s*t + j*Math.PI*2/3;
                Vec3 last = null, lastN = null;
                for (int i=0; i<=12; i++) {
                    double u=i/12.0, angle=a + u*1.47;
                    Vec3 n = EDGE.scale(Math.cos(angle)).add(NORMAL.scale(Math.sin(angle)*.82))
                            .add(0,0,Math.sin(angle)*.57*s);
                    Vec3 p = origin.add(n.scale(r));
                    Vec3 w = n.scale((.003 + .011*u) * (gui ? 1.6 : 1));
                    if (i>0) glyph.band(last, p, lastN, w, 0xfffc1839, 0xfffb6030);
                    last = p; lastN = w;
                }
            }
        }
        for (int s : new int[]{-1,1}) {
            Vec3 tip = NORMAL.scale(s*(.134+.06*charge));
            Vec3 root = EDGE.scale(.024+.008*pulse);
            glyph.quad(origin.add(tip),origin.add(root),origin,origin.subtract(root),
                    0x00ff092e,0xffffbd67,0xfffff7db,0xffffbd67);
        }
        for (int i=0;i<(gui?5:13);i++) {
            double life = (hash(i+11)+t*.16)%1, sign = i%2==0 ? 1 : -1;
            Vec3 pos = origin.add(EDGE.scale((hash(i+37)-.31)*.81 + life*.12))
                    .add(NORMAL.scale(sign*(.115+life*.19)*(1-.35*charge))).add(0,0,.08*Math.sin(i+t));
            double w = .014*Math.sin(Math.PI*life);
            glyph.quad(pos.add(EDGE.scale(w*3.6)),pos.add(NORMAL.scale(w)),pos.subtract(EDGE.scale(w*2)),
                    pos.subtract(NORMAL.scale(w)),0x00ff1a3c,0xfffe5623,0x55ff1232,0xffffc275);
        }
    }

    private void crescent(Vec3 offset, double length, double width, double bow, double power, boolean gui) {
        int steps = gui ? 18 : 32;
        Vec3 prev = null, back = null;
        for (int i=0; i<=steps; i++) {
            double x = i*2.0/steps-1, f = 1-x*x;
            Vec3 p = offset.add(EDGE.scale(length*x)).add(NORMAL.scale(bow*(.45-f))).add(0,0,.065*f);
            Vec3 n = NORMAL.scale(width*f*(1+.29*x)).add(0,0,width*f*.41);
            if (i>0) {
                band(prev,p,back.scale(2.16),n.scale(2.16),tint(0xff001e,.41*power),0x00ff0018);
                band(prev,p,back,n,tint(0xff643d,power),tint(0xf50028,.7*power));
                band(prev,p,back.scale(.27),n.scale(.27),tint(0xfffee4,power),tint(0xffab87,power));
            }
            prev = p; back = n;
        }
    }

    private void band(Vec3 a, Vec3 b, Vec3 from, Vec3 to, int core, int rim) {
        quad(a, b, b.add(to), a.add(from), core, core, rim, rim);
        quad(a.subtract(from), b.subtract(to), b, a, rim, rim, core, core);
    }

    private void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int ca, int cb, int cc, int cd) {
        vertex(a,ca); vertex(b,cb); vertex(c,cc); vertex(d,cd);
        vertex(d,cd); vertex(c,cc); vertex(b,cb); vertex(a,ca);
    }

    private void vertex(Vec3 p, int color) {
        out.addVertex(matrix, (float)p.x, (float)p.y, (float)p.z).setColor(color);
    }
}
