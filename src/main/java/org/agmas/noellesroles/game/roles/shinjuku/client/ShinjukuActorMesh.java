package org.agmas.noellesroles.game.roles.shinjuku.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/** 用不同宽度、厚度的倒角截面烘焙衣褶、发束和肢体。两人的图集共用同一套 UV。 */
final class ShinjukuActorMesh {
    record Tile(int x, int y, int w, int h) {}
    record Section(float y, float width, float depth, float z) {
        Section(float y, float width, float depth) { this(y, width, depth, 0); }

        Vector3f[] points() {
            float w = width / 2, d = depth / 2, a = w * .77f, b = d * .68f;
            return new Vector3f[]{
                    new Vector3f(a, y, z - d), new Vector3f(-a, y, z - d),
                    new Vector3f(-w, y, z - b), new Vector3f(-w, y, z + b),
                    new Vector3f(-a, y, z + d), new Vector3f(a, y, z + d),
                    new Vector3f(w, y, z + b), new Vector3f(w, y, z - b)};
        }
    }

    private record Vertex(Vector3f at, Vector3f normal, float u, float v) {}
    private final Vertex[] vertices;

    ShinjukuActorMesh(Tile all, Section... sections) {
        this(all, all, all, sections);
    }

    ShinjukuActorMesh(Tile front, Tile side, Tile back, Section... sections) {
        this(front, side, back, true, sections);
    }

    /** 发根、指根等嵌入相邻网格的底面不参与绘制，保留末端封口。 */
    static ShinjukuActorMesh rooted(Tile tile, Section... sections) {
        return new ShinjukuActorMesh(tile, tile, tile, false, sections);
    }

    private ShinjukuActorMesh(Tile front, Tile side, Tile back, boolean bottom, Section... sections) {
        List<Vertex> mesh = new ArrayList<>();
        float base = sections[0].y, height = sections[sections.length - 1].y - base;
        Vector3f[] lower = sections[0].points();
        if (bottom) cap(mesh, lower, side, false);
        for (int j = 1; j < sections.length; j++) {
            Vector3f[] upper = sections[j].points();
            float v0 = 1 - (lower[0].y - base) / height, v1 = 1 - (upper[0].y - base) / height;
            for (int i = 0; i < 8; i++) {
                int next = (i + 1) & 7;
                Tile tile = i == 0 ? front : i == 4 ? back : side;
                quad(mesh, tile, lower[i], lower[next], upper[next], upper[i], v0, v1);
            }
            lower = upper;
        }
        cap(mesh, lower, side, true);
        vertices = mesh.toArray(Vertex[]::new);
    }

    private static void cap(List<Vertex> mesh, Vector3f[] ring, Tile tile, boolean top) {
        for (int i = 0; i < 3; i++) {
            int a = (8 - i) & 7, b = 1 + i, c = b + 1, d = (a - 1) & 7;
            quad(mesh, tile, ring[top ? a : b], ring[top ? b : a], ring[top ? c : d], ring[top ? d : c], .59f, .41f);
        }
    }

    private static void quad(List<Vertex> mesh, Tile tile, Vector3f a, Vector3f b, Vector3f c, Vector3f d,
                             float v0, float v1) {
        Vector3f normal = new Vector3f(b).sub(a).cross(new Vector3f(d).sub(a)).normalize();
        float u0 = (tile.x + .5f) / 256, u1 = (tile.x + tile.w - .5f) / 256;
        v0 = (tile.y + .5f + v0 * (tile.h - 1)) / 256;
        v1 = (tile.y + .5f + v1 * (tile.h - 1)) / 256;
        mesh.add(new Vertex(a, normal, u0, v0));
        mesh.add(new Vertex(b, normal, u1, v0));
        mesh.add(new Vertex(c, normal, u1, v1));
        mesh.add(new Vertex(d, normal, u0, v1));
    }

    void draw(PoseStack.Pose pose, VertexConsumer out, int light, int overlay, int color) {
        for (Vertex v : vertices) {
            out.addVertex(pose, v.at.x, v.at.y, v.at.z).setColor(color).setUv(v.u, v.v)
                    .setOverlay(overlay).setLight(light).setNormal(pose, v.normal.x, v.normal.y, v.normal.z);
        }
    }
}
