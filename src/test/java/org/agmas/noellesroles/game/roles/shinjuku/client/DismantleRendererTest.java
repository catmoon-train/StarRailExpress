package org.agmas.noellesroles.game.roles.shinjuku.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DismantleRendererTest {
    @Test void solidBladeAndGlowBothEmitVisibleQuadsWithoutRelyingOnTheOtherLayer() {
        for (double charge : new double[]{0, .5, 1}) {
            var matrix = new Matrix4f().rotateY(.35f);
            var blade = new Mesh();
            var glow = new Mesh();
            DismantleRenderer.drawCore(blade, matrix, charge);
            DismantleRenderer.draw(glow, matrix, 12.5, charge, false, false);
            for (Mesh mesh : new Mesh[]{blade, glow}) {
                assertTrue(mesh.visible > 0);
                assertEquals(0, mesh.vertices % 4);
                assertTrue(mesh.maxX - mesh.minX > .5f);
            }
            assertEquals(blade.vertices, blade.visible);
        }
    }

    private static final class Mesh implements VertexConsumer {
        int vertices, visible;
        float minX = Float.POSITIVE_INFINITY, maxX = Float.NEGATIVE_INFINITY;
        @Override public VertexConsumer addVertex(float x, float y, float z) {
            assertTrue(Float.isFinite(x) && Float.isFinite(y) && Float.isFinite(z));
            vertices++;
            minX = Math.min(minX, x);
            maxX = Math.max(maxX, x);
            return this;
        }
        @Override public VertexConsumer setColor(int r, int g, int b, int a) {
            if (a > 0) visible++;
            return this;
        }
        @Override public VertexConsumer setUv(float u, float v) { return this; }
        @Override public VertexConsumer setUv1(int u, int v) { return this; }
        @Override public VertexConsumer setUv2(int u, int v) { return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) { return this; }
    }
}
