package io.wifi.starrailexpress.client.particle;

import com.mojang.blaze3d.vertex.VertexConsumer;
import io.wifi.starrailexpress.game.modes.funny.nianshou.NianCombatFx.Impact;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import org.joml.Matrix4f;

/** 受击画在来向一侧，命中只在准星外沿留一个小印。使用界面坐标，不移动相机或准星。 */
public final class NianImpact {
    private static final int INK = 0x321021, GOLD = 0xffb835, LIGHT = 0xfff6cf;
    private static final int JADE = 0x54fbe3, ROSE = 0xff5083;
    private final VertexConsumer buffer;
    private final Matrix4f matrix;
    private final float opacity;
    private final boolean incoming;

    private NianImpact(GuiGraphics graphics, Placement pos, float angle, float opacity, boolean incoming) {
        this.buffer = graphics.bufferSource().getBuffer(RenderType.gui());
        this.matrix = new Matrix4f(graphics.pose().last().pose()).translate(pos.x, pos.y, 0)
                .rotateZ(angle).scale(pos.scale, pos.scale, 1);
        this.opacity = opacity;
        this.incoming = incoming;
    }

    /** 以正前方为零，顺时针弧度。进度从收到确认的瞬间算起，到 1 完全消失。 */
    public static void draw(GuiGraphics graphics, int width, int height, Impact impact, boolean incoming,
                            float angle, float progress) {
        if (width <= 0 || height <= 0 || impact != Impact.SHOT || !Float.isFinite(angle)
                || !(progress >= 0 && progress < 1)) return;
        var mark = new NianImpact(graphics, place(width, height, angle, incoming), angle,
                Math.min(1, (1 - progress) * 1.8f), incoming);
        mark.burst(progress);
        graphics.flush();
    }

    record Placement(float x, float y, float scale) {}

    static Placement place(int width, int height, float angle, boolean incoming) {
        float x = (float) Math.sin(angle), y = -(float) Math.cos(angle);
        float cx = width * .5f, cy = height * .5f;
        float unit = Math.min(width, height) / 300f;
        if (!incoming) {
            float scale = Math.clamp(unit, .9f, 1.4f);
            return new Placement(cx + x * 23 * scale, cy + y * 23 * scale, .24f * scale);
        }
        // 沿来向射线找边框，给转过角度的长笔划留出空间，宽屏仍指向正确方位。
        float scale = Math.min(unit, 2.2f);
        float sx = Math.abs(x), sy = Math.abs(y);
        float radius = Math.min((cx - (68 * sy + 31 * sx) * scale) / Math.max(.001f, sx),
                (cy - (68 * sx + 31 * sy) * scale) / Math.max(.001f, sy));
        return new Placement(cx + x * radius, cy + y * radius, scale);
    }

    private void burst(float progress) {
        // 冲击弧从来向向内推开；内外弧间留下透景的空带，彩星沿法线散开。
        float t = Math.min(1, progress * 2.6f);
        float spread = t * (2 - t);
        for (int ring = 0; ring < 2; ring++) {
            float span = (ring == 0 ? 39 : 24) + 25 * spread;
            float x = 0, y = 0, w = 0;
            for (int i = 0; i <= 24; i++) {
                float u = i / 12f - 1;
                float nx = span * u, ny = 1 + 16 * spread - 18 * u * u - 11 * ring;
                float nw = (1 - u * u) * (ring == 0 ? 1 : .52f);
                if (i > 0) stroke(x, y, w, nx, ny, nw, ring == 0 ? GOLD : JADE);
                x = nx;
                y = ny;
                w = nw;
            }
        }
        if (!incoming) return;
        for (int i = -2; i <= 2; i++) {
            float x = i * (12 + 10 * spread), y = -7 - 10 * spread - i * i * 1.8f;
            int color = i == 0 ? LIGHT : (i & 1) == 0 ? JADE : ROSE;
            point(x + i * 2, y - 5, color, .15f);
            point(x - 2, y, color, 1);
            point(x - i, y + 4, LIGHT, 1);
            point(x + 2, y, color, 1);
        }
    }

    private void stroke(float x, float y, float w, float nx, float ny, float nw, int color) {
        float weight = incoming ? 1 : 1.65f;
        band(x, y, w, nx, ny, nw, 5 * weight, INK, .74f);
        band(x, y, w, nx, ny, nw, 3.6f * weight, color, .96f);
        band(x, y, w, nx, ny, nw, 1.15f * weight, LIGHT, .96f);
    }

    private void band(float x, float y, float w, float nx, float ny, float nw, float size, int rgb, float alpha) {
        point(x, y - w * size, rgb, alpha);
        point(x, y + w * size, rgb, alpha);
        point(nx, ny + nw * size, rgb, alpha);
        point(nx, ny - nw * size, rgb, alpha);
    }

    private void point(float x, float y, int rgb, float alpha) {
        buffer.addVertex(matrix, x, y, 0).setColor(rgb | (Math.round(255 * opacity * alpha) << 24));
    }
}
