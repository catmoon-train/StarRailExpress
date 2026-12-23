package org.agmas.noellesroles.game.roles.shinjuku.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.game.roles.shinjuku.client.ShinjukuDomainRenderer.Frame;

import static org.agmas.noellesroles.game.roles.shinjuku.client.DomainMesh.*;

/** 用垂直于对决轴的一组半圆截面铺穹顶；每个截面的两个端点亦是地面边界。 */
final class DomainSurface {
    private static final ResourceLocation ECLIPSE = texture("eclipse"), HORIZON = texture("horizon"),
            WATER = texture("shallows"), RIFT = texture("rift");
    private static final Grid FULL = new Grid(64, 48), LOW = new Grid(36, 24);

    private static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath("noellesroles", "textures/shinjuku/domain/" + name + ".png");
    }

    private static final class Grid {
        final double[] x, height, sin, cos;

        Grid(int columns, int rows) {
            x = new double[columns + 1];
            sin = new double[rows + 1];
            cos = new double[rows + 1];
            height = new double[columns + 1];
            for (int i = 0; i <= columns; i++) {
                x[i] = -Math.cos(Math.PI * i / columns);
                height[i] = Math.sqrt(1 - x[i] * x[i]);
            }
            for (int j = 0; j <= rows; j++) {
                sin[j] = Math.sin(Math.PI * j / rows);
                cos[j] = Math.cos(Math.PI * j / rows);
            }
        }
    }

    static void draw(Frame f, ShaderInstance shader) {
        if (shader == null) {
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        } else {
            RenderSystem.setShader(() -> shader);
            shader.safeGetUniform("Eye").set((float) f.eye().x, (float) f.eye().y, (float) f.eye().z);
            shader.safeGetUniform("Boundary").set((float) f.cut(), (float) f.motion(), (float) f.stress());
        }
        for (int side = -1; side <= 1; side += 2) {
            if (side * f.cut() >= 1) continue;
            RenderSystem.depthMask(true);
            surface(f, shader, side, false, false);
            // 破片往场内坠落，仍测地形深度，但绝不提前遮住后绘制的参战者。
            RenderSystem.depthMask(f.collapse() <= 0 && (side != f.weak() || f.stress() <= .24));
            surface(f, shader, side, true, false);
        }
        // 新地面立即属于胜者；旧壳在它前面剥离，不再挡住人物或在地面上留下假分界。
        if (f.shatter() < 1) {
            RenderSystem.depthMask(false);
            surface(f, shader, f.cut() > 0 ? 1 : -1, true, true);
        }
    }

    private static void surface(Frame f, ShaderInstance shader, int side, boolean sky, boolean debris) {
        Grid grid = f.low() ? LOW : FULL;
        ResourceLocation dome = side < 0 ? ECLIPSE : HORIZON;
        RenderSystem.setShaderTexture(0, sky ? dome : side < 0 ? WATER : RIFT);
        if (shader != null) {
            RenderSystem.setShaderTexture(1, dome);
            shader.safeGetUniform("Surface").set((float) side, sky ? 1f : 0f, (float) (f.time() * .05), f.quiet() ? .18f : 1f);
        }
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        int rows = sky ? grid.sin.length - 1 : f.collapse() > 0 ? 16 : 1;
        double cut = debris ? f.brokenCut() : f.cut();
        double stress = debris ? 1 : side == f.weak() ? f.stress() : 0;
        boolean stable = !debris && f.opening() >= 1 && f.collapse() <= 0 && (!sky || stress <= .24);
        int solid = f.quiet() ? 0xffdadbe2 : 0xffffffff;
        for (int i = 0; i < grid.x.length - 1; i++) {
            // 只切当前列，其他列不随份额改变而缩放、滑动或重排。
            double x0 = side < 0 ? grid.x[i] : Math.max(grid.x[i], cut);
            double x1 = side > 0 ? grid.x[i + 1] : Math.min(grid.x[i + 1], cut);
            if (x1 <= x0) continue;
            double h0 = x0 == grid.x[i] ? grid.height[i] : Math.sqrt(1 - x0 * x0);
            double h1 = x1 == grid.x[i+1] ? grid.height[i+1] : Math.sqrt(1 - x1 * x1);
            for (int j = 0; j < rows; j++) {
                double y0 = sky ? grid.sin[j] : 0, y1 = sky ? grid.sin[j + 1] : 0;
                double z0 = sky ? -grid.cos[j] : 1 - 2.0 * j / rows, z1 = sky ? -grid.cos[j + 1] : 1 - 2.0 * (j + 1) / rows;
                // 稳定态不需要逐片求随机数、剥落距离与透明度。
                if (stable) {
                    vertex(buf, x0, y0 * h0, z0 * h0, 1, 0, solid);
                    vertex(buf, x1, y0 * h1, z0 * h1, 1, 0, solid);
                    vertex(buf, x1, y1 * h1, z1 * h1, 1, 0, solid);
                    vertex(buf, x0, y1 * h0, z1 * h0, 1, 0, solid);
                    continue;
                }
                double y = (y0 + y1) * (h0 + h1) * .25;
                double seed = hash(i * 83 + j + 1);
                double alpha = smooth(f.opening() * 1.65 - (sky ? .55 * y : .25 * h0) - .1 * seed);
                double peel = 0;
                if (sky && (stress > .24 || debris || f.collapse() > 0)) {
                    double distance = Math.hypot(y - .45, (z0 + z1) * (h0 + h1) * .25);
                    peel = smooth((stress - .24 - distance * .56 - seed * 1.09) * 3);
                    if (debris) peel = Math.max(peel, smooth(.16 + f.shatter() * 1.42 - .55 * seed));
                    if (f.collapse() > 0) peel = smooth(f.collapse() * 1.74 - .44 * seed - .26 * (1 - y));
                    alpha *= 1 - peel;
                } else if (!sky && f.collapse() > 0) {
                    alpha *= 1 - smooth(f.collapse() * 2.15 - .46 - seed * .67);
                }
                if (alpha < .015) continue;
                int color = tint(f.quiet() ? 0xDADBE2 : 0xFFFFFF, alpha);
                double scale = 1 - peel * (.105 + .11 * seed);
                double tilt = peel * (seed - .5) * .11;
                double fall = -.22 * peel * peel;
                vertex(buf, x0, y0 * h0, z0 * h0, scale, fall - tilt, color);
                vertex(buf, x1, y0 * h1, z0 * h1, scale, fall + tilt, color);
                vertex(buf, x1, y1 * h1, z1 * h1, scale, fall + tilt, color);
                vertex(buf, x0, y1 * h0, z1 * h0, scale, fall - tilt, color);
            }
        }
        var data = buf.build();
        if (data != null) BufferUploader.drawWithShader(data);
    }

    private static void vertex(BufferBuilder out, double x, double y, double z, double scale, double fall, int color) {
        // 立体投影无经线接缝。UV 固着在破片未离壳的位置，原版通道亦使用同一份坐标。
        double uv = .488 / (1 + y);
        out.addVertex((float) (x * scale), (float) (y * scale + fall), (float) (z * scale))
                .setUv((float) (.5 + x * uv), (float) (.5 + z * uv)).setColor(color);
    }
}
