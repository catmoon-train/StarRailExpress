package org.agmas.noellesroles.game.roles.shinjuku.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.phys.Vec3;

/** 不借用实体缓冲；装饰、镜像和裂隙均在本次局部矩阵有效期间提交。 */
final class DomainMesh {
    private final BufferBuilder out = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);

    static double clamp(double t) { return Math.max(0, Math.min(1, t)); }
    static double smooth(double t) {
        double p = clamp(t);
        return p * p * (3 - 2 * p);
    }

    // 各阶段复用同一组种子，反向愈合时碎片沿原路归位。
    static double hash(int seed) {
        int v = seed * 0x9E3779B9;
        v = (v ^ (v >>> 16)) * 0x7feb352d;
        v = (v ^ (v >>> 15)) * 0x846ca68b;
        return ((v ^ (v >>> 16)) & 0xFFFFFF) / 16777216.0;
    }

    static int tint(int rgb, double alpha) { return ((int) (clamp(alpha) * 255 + .5) << 24) | rgb; }

    void tri(Vec3 a, Vec3 b, Vec3 c, int color) {
        if ((color >>> 24) == 0) return;
        tri(a,b,c,color,color,color);
    }

    void tri(Vec3 a, Vec3 b, Vec3 c, int ca, int cb, int cc) {
        out.addVertex((float) a.x, (float) a.y, (float) a.z).setColor(ca);
        out.addVertex((float) b.x, (float) b.y, (float) b.z).setColor(cb);
        out.addVertex((float) c.x, (float) c.y, (float) c.z).setColor(cc);
    }

    void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int color) {
        tri(a, b, c, color);
        tri(c, d, a, color);
    }

    void line(Vec3 a, Vec3 b, Vec3 normal, double width, int color) {
        Vec3 offset = b.subtract(a).cross(normal).normalize().scale(width * .5);
        quad(a.subtract(offset), a.add(offset), b.add(offset), b.subtract(offset), color);
    }

    void flush() {
        var data = out.build();
        if (data == null) return;
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferUploader.drawWithShader(data);
    }
}
