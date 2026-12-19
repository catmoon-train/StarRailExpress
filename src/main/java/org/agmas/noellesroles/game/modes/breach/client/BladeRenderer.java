package org.agmas.noellesroles.game.modes.breach.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.modes.breach.BreachItems;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** 裂隙：两片悬浮晶体共用一条光脉。仅在客户端播放动作，不驱动判定。 */
@Environment(EnvType.CLIENT)
public final class BladeRenderer {
    private static final ResourceLocation ATLAS = Noellesroles.id("textures/item/breach_blade.png");
    private static final Map<UUID, Swing> SWINGS = new HashMap<>();
    private record Swing(double start, boolean heavy) {
        boolean expired(double now) { return now < start - 1 || now - start >= (heavy ? 18 : 10); }
    }

    private BladeRenderer() {}

    public static void register() {
        BuiltinItemRendererRegistry.INSTANCE.register(BreachItems.BLADE, BladeRenderer::render);
    }

    public static void swing(UUID actor, boolean heavy) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || actor == null) return;
        double now = time(mc);
        SWINGS.values().removeIf(s -> s.expired(now));
        // 冷却与动画等长：未播完的同一击不重启，本地预测与服务端回执也不会互相打断。
        if (SWINGS.containsKey(actor)) return;
        SWINGS.put(actor, new Swing(now, heavy));
    }

    public static void clear() { SWINGS.clear(); }

    private static double time(Minecraft mc) {
        return (double) mc.level.getGameTime() + mc.getTimer().getGameTimeDeltaPartialTick(false);
    }

    private static Swing motion(Minecraft mc, ItemStack stack, boolean first) {
        if (first) return mc.player == null ? null : SWINGS.get(mc.player.getUUID());
        // builtin 回调没有持有者参数。第三人称手持层传入原栈，不能用物品类型或组件相等判断。
        if (SWINGS.isEmpty()) return null;
        for (var player : mc.level.players()) {
            if (player.getMainHandItem() == stack || player.getOffhandItem() == stack) {
                return SWINGS.get(player.getUUID());
            }
        }
        return null;
    }

    private static void render(ItemStack stack, ItemDisplayContext mode, PoseStack ps, MultiBufferSource out,
                               int light, int overlay) {
        boolean first = mode.firstPerson();
        boolean hand = first || mode == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                || mode == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
        int side = mode == ItemDisplayContext.FIRST_PERSON_LEFT_HAND
                || mode == ItemDisplayContext.THIRD_PERSON_LEFT_HAND ? -1 : 1;
        Minecraft mc = Minecraft.getInstance();
        Swing swing = hand && mc.level != null ? motion(mc, stack, first) : null;
        double now = swing == null ? 0 : time(mc);
        if (swing != null && swing.expired(now)) swing = null;
        boolean heavy = swing != null && swing.heavy;
        float age = swing == null ? 0 : Math.max(0, (float) (now - swing.start));
        float charge = heavy ? ease(age, 0, 8) - ease(age, 11, 17) : ease(age, 0, 4) - ease(age, 5, 9);
        VertexConsumer vertices = out.getBuffer(RenderType.entityCutoutNoCull(ATLAS));
        boolean showArm = first && mc.player != null && !mc.player.isInvisible();
        ps.pushPose();
        try {
            ps.translate(.5f, .5f, .5f);
            if (hand) {
                if (first) ps.translate(-.215f * side, .225f, -.015f);
                pose(ps, first, side, age, heavy, showArm ? vertices : null, light, overlay);
                float unit = first ? .039f : .055f;
                ps.scale(unit * side, unit, unit);
            } else {
                if (mode == ItemDisplayContext.GUI) {
                    ps.mulPose(Axis.ZP.rotationDegrees(-42));
                    ps.mulPose(Axis.YP.rotationDegrees(-23));
                }
                ps.scale(.056f, .056f, .056f);
                ps.translate(0, -6, 0);
            }
            Surface surface = new Surface(ps.last(), vertices, light, overlay);
            blade(surface, charge, heavy);
            if (showArm) glove(surface);
        } finally {
            ps.popPose();
        }
    }

    private static float ease(float age, float start, float end) {
        float u = Mth.clamp((age - start) / (end - start), 0, 1);
        return u * u * (3 - 2 * u);
    }

    // 第一人称带动整个手套；第三人称原点固定在原版手掌，仅绕腕旋转。
    private static void pose(PoseStack ps, boolean first, int side, float age, boolean heavy,
                             VertexConsumer arm, int light, int overlay) {
        float roll = first ? 21 : -12, pitch = first ? -41 : 12, yaw = first ? -16 : 36;
        if (heavy) {
            // 高举蓄光、停顿，8 tick 后纵向落下，再翻腕回位。
            float rise = ease(age, 0, 6.7f) - ease(age, 8, 10.6f);
            float drop = ease(age, 8, 10.6f) - ease(age, 12, 18);
            float turn = ease(age, 11, 14) - ease(age, 14, 18);
            if (first) ps.translate(side * (.065f * rise - .29f * drop), .29f * rise - .07f * drop,
                    .07f * rise - .27f * drop);
            pitch += (first ? 39 : 57) * rise - (first ? 67 : 70) * drop;
            roll += -37 * rise + 46 * drop - 23 * turn;
            yaw += 43 * rise - 33 * drop + 65 * turn;
        } else {
            // 向外收腕，4 tick 后横掠，末端轻微回弹。
            float pull = ease(age, 0, 4) - ease(age, 4, 5.6f);
            float sweep = ease(age, 4, 5.6f) - ease(age, 6, 10);
            float recoil = ease(age, 6, 8) - ease(age, 8, 10);
            if (first) ps.translate(side * (.105f * pull - .45f * sweep), .055f * pull + .1f * sweep,
                    .03f * pull - .14f * sweep);
            roll += -53 * pull + 86 * sweep;
            pitch += 19 * pull - 13 * sweep + 20 * recoil;
            yaw += 28 * pull - 27 * sweep - 22 * recoil;
        }
        // 袖甲跟随拳心平移，但不随手腕翻转，避免收势时手臂穿过镜头。
        if (arm != null) {
            ps.pushPose();
            ps.mulPose(Axis.ZP.rotationDegrees(34 * side));
            ps.mulPose(Axis.XP.rotationDegrees(-33));
            ps.scale(.04f, .04f, .04f);
            Surface sleeve = new Surface(ps.last(), arm, light, overlay);
            sleeve.band(0, -19, -2.75f, 2.75f, 0, -1.22f, 1.22f, 1.3f);
            sleeve.band(1, -13, -2.65f, 2.65f, -3, -1.84f, 1.84f, 1.69f);
            sleeve.band(2, -3.4f, -2, 2, -2.6f, -1.92f, 1.92f, 1.79f);
            sleeve.strip(0xff64faff, -4.2f, -2, 2, -3.8f, -2, 2, 1.74f);
            ps.popPose();
        }
        ps.mulPose(Axis.ZP.rotationDegrees(side * roll));
        ps.mulPose(Axis.XP.rotationDegrees(pitch));
        ps.mulPose(Axis.YP.rotationDegrees(side * yaw));
    }

    private static void blade(Surface s, float charge, boolean heavy) {
        int glow = heavy ? 0xffff98e2 : 0xff64faff;
        float split = charge * (heavy ? .77f : .33f);
        // 左右两片的切面、光脉与悬空外翼分层；中缝随蓄光展开。
        s.band(2, 3, -1.7f, .13f, 11, -1.32f, .05f, .34f);
        s.band(14, 11, -1.32f, .05f, 15.8f, .62f, .67f, .34f);
        s.band(3, 3, -1.88f, -1.42f, 11, -1.48f, -.97f, .38f);
        s.band(3, 11, -1.48f, -.97f, 15.8f, .55f, .62f, .38f);
        s.band(1, 3, -1.14f, .23f, 9.8f, -.79f, -.05f, .43f);
        s.band(6, 9.8f, -.79f, -.05f, 13.6f, .26f, .31f, .43f);
        s.strip(glow, 4, -.84f, -.51f, 12, -.13f, -.05f, .48f);
        s.band(4, 3, .16f, 1.52f, 7, .42f + split, 1.65f + split, .42f);
        s.band(5, 7, .42f + split, 1.65f + split, 14, .66f, .78f, .42f);
        s.strip(glow, 5, .41f + split / 2, .7f + split / 2, 7, .52f + split, .86f + split, .47f);
        s.strip(glow, 7, .52f + split, .86f + split, 13.4f, .72f, .76f, .47f);
        s.band(9, 6, 1.96f + split, 2.44f + split, 10.5f, 1.48f + split, 1.56f + split, .21f);
        // 折线护环与三段指示灯。
        s.band(0, -3, -.69f, .69f, 3, -.79f, .79f, .71f);
        for (int i = 0; i < 5; i++) {
            float y = -2.42f + i * .93f;
            s.band(8, y, -.8f, .8f, y + .76f, -.82f, .82f, .78f);
        }
        s.band(13, -3.8f, -.74f, .74f, -2.55f, -1.05f, 1.05f, .9f);
        s.strip(glow, -3.23f, -.94f, .94f, -2.98f, -.98f, .98f, .94f);
        s.band(0, 2, -1.37f, 1.37f, 3.65f, -2.63f, 2.63f, 1.02f);
        s.band(13, 3.35f, -2.68f, 1.87f, 4.32f, -3.17f, 2.37f, .86f);
        s.band(1, 3.65f, -1.86f, .87f, 5.32f, -.92f, .91f, .68f);
        s.strip(glow, 2.37f, -.04f, .04f, 3.36f, -.94f, .94f, 1.09f);
        s.strip(glow, 3.36f, -.94f, .94f, 4.35f, -.04f, .04f, 1.09f);
        for (int i = 0; i < 3; i++) {
            float y = 5.67f + i * .83f;
            s.strip(charge * 3 > i ? glow : 0xff395578, y, -1.31f, -.91f, y + .46f, -1.15f, -.75f, .49f);
        }
    }

    private static void glove(Surface s) {
        s.band(12, -1.97f, -1, 1.92f, 1.98f, -1.08f, 1.67f, 1.36f);
        for (int i = 0; i < 4; i++) {
            float y = -1.91f + .97f * i;
            s.band(9, y, -1.54f, .31f, y + .83f, -1.46f, .45f, 1.55f);
        }
        s.band(1, -.37f, .63f, 1.76f, 1.76f, -.83f, .5f, 1.69f);
        s.band(10, -.65f, 1.28f, 1.65f, 1.25f, 1.21f, 1.58f, 1.44f);
    }

    /** 沿 Y 轴连接两条截线，封闭前后及四周；贴图坐标留出一像素边界。 */
    private record Surface(PoseStack.Pose pose, VertexConsumer vertices, int light, int overlay) {
        void band(int tile, float y, float a, float b, float top, float c, float d, float z) {
            prism(tile, -1, light, y, a, b, top, c, d, z);
        }
        void strip(int color, float y, float a, float b, float top, float c, float d, float z) {
            prism(11, color, LightTexture.FULL_BRIGHT, y, a, b, top, c, d, z);
        }
        private void prism(int tile, int color, int lit, float y, float a, float b, float top, float c, float d, float z) {
            face(tile, color, lit, a,y,z, b,y,z, d,top,z, c,top,z, 0,0,1);
            face(tile, color, lit, b,y,-z, a,y,-z, c,top,-z, d,top,-z, 0,0,-1);
            face(tile, color, lit, a,y,-z, a,y,z, c,top,z, c,top,-z, y-top,c-a,0);
            face(tile, color, lit, b,y,z, b,y,-z, d,top,-z, d,top,z, top-y,b-d,0);
            face(tile, color, lit, c,top,z, d,top,z, d,top,-z, c,top,-z, 0,1,0);
            face(tile, color, lit, a,y,-z, b,y,-z, b,y,z, a,y,z, 0,-1,0);
        }
        private void face(int tile, int color, int lit, float ax,float ay,float az, float bx,float by,float bz,
                          float cx,float cy,float cz, float dx,float dy,float dz, float nx,float ny,float nz) {
            float u = (tile % 4 * 16 + 1) / 64f, v = (tile / 4 * 16 + 1) / 64f, span = 14 / 64f;
            float len = Mth.sqrt(nx * nx + ny * ny + nz * nz);
            nx /= len;
            ny /= len;
            nz /= len;
            vertex(ax,ay,az, u,v+span, color,lit,nx,ny,nz);
            vertex(bx,by,bz, u+span,v+span, color,lit,nx,ny,nz);
            vertex(cx,cy,cz, u+span,v, color,lit,nx,ny,nz);
            vertex(dx,dy,dz, u,v, color,lit,nx,ny,nz);
        }
        private void vertex(float x,float y,float z, float u,float v, int color,int lit, float nx,float ny,float nz) {
            vertices.addVertex(pose, x, y, z).setColor(color).setUv(u, v).setOverlay(overlay).setLight(lit)
                    .setNormal(pose, nx, ny, nz);
        }
    }
}
