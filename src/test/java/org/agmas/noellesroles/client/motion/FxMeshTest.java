package org.agmas.noellesroles.client.motion;

import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.client.motion.fx.FxMesh;
import org.agmas.noellesroles.client.motion.fx.FxParticles;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class FxMeshTest {
    private static final Vec3 AT = new Vec3(0, 0, -6);
    private static final class Capture extends FxMesh {
        final List<Vec3> vertices = new ArrayList<>();
        int peak;
        Capture(boolean shader, boolean quiet, int count) { super(shader, false, quiet, 6, count); }
        @Override protected void vertex(Vec3 p, int argb, float u, float v) {
            assertTrue(Double.isFinite(p.lengthSqr()));
            vertices.add(p);
            peak = Math.max(peak, argb >>> 24);
        }
    }

    @Test void distinctUnshadedSilhouettesAndSoftenedHighlightsSurviveParticleLimit() {
        var eclipse = new Capture(false, false, 0);
        var well = new Capture(false, false, 0);
        eclipse.core(FxMesh.Core.ECLIPSE, AT, 1, 0xffffff, 1);
        well.core(FxMesh.Core.WELL, AT, 1, 0xffffff, 1);
        assertNotEquals(well.vertices, eclipse.vertices);
        for (var style : FxMesh.Core.values()) {
            var m = new Capture(true, true, 0);
            m.core(style, Vec3.ZERO, 1, 0xffffff, 1);
            assertTrue(m.vertices.isEmpty());
            m.core(style, AT, 1, 0xffffff, 1);
            assertEquals(6, m.vertices.size());
            assertTrue(m.peak > 0 && m.peak < 200);
        }
    }

    @Test void lowerParticleBudgetKeepsTheSamePaths() {
        var full = new Capture(false, false, 64);
        var limited = new Capture(false, false, 2);
        for (var batch : List.of(full, limited)) {
            FxParticles.burst(batch, FxParticles.Style.PIXEL, AT, .4, 1.5, 0x91eaff, 16, 7);
        }
        assertEquals(12, limited.vertices.size());
        assertEquals(limited.vertices, full.vertices.subList(0, 12));
    }
}
