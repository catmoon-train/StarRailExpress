package io.wifi.starrailexpress.jiangnan;

import io.wifi.starrailexpress.jiangnan.gen.JiangnanTownPlanner;
import io.wifi.starrailexpress.jiangnan.gen.JiangnanTownValidator;
import io.wifi.starrailexpress.jiangnan.gen.JiangnanWaterwaySpec;
import io.wifi.starrailexpress.jiangnan.mesh.JiangnanMeshGeometry;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class JiangnanTownGeneratorTest {

    @Test
    void proceduralTownValidatesAcrossMultipleSeeds() {
        long[] seeds = {20261212L, 1L, 42L, 99999L};
        for (long seed : seeds) {
            JiangnanTownPlanner.TownPlan plan = JiangnanTownPlanner.generate(seed);
            JiangnanTownValidator.ValidationReport report = JiangnanTownValidator.validate(plan);

            assertTrue(report.valid(), () -> "Seed " + seed + " validation failed: " + String.join("; ", report.errors()));
            assertEquals(32, report.reachableRooms(), "Seed " + seed + " should reach all 32 rooms");
            assertTrue(report.chairCount() >= 32, "Seed " + seed + " needs >= 32 meeting seats");
            assertTrue(plan.culvertHatches.size() >= 8, "Seed " + seed + " needs >= 8 culvert hatches");
        }
    }

    @Test
    void waterwaySpecRoutesStayOnCanal() {
        List<List<JiangnanWaterwaySpec.RoutePoint>> routes = JiangnanWaterwaySpec.buildClosedBoatRoutes();
        assertEquals(2, routes.size());
        for (List<JiangnanWaterwaySpec.RoutePoint> route : routes) {
            assertFalse(route.isEmpty());
            for (JiangnanWaterwaySpec.RoutePoint pt : route) {
                assertTrue(Double.isFinite(pt.x()) && Double.isFinite(pt.y()) && Double.isFinite(pt.z()));
                assertTrue(JiangnanWaterwaySpec.isCanal((int) Math.round(pt.x()), (int) Math.round(pt.z())),
                        () -> "Route point outside canal: " + pt);
            }
        }
    }

    @Test
    void meshGeometryProducesFiniteQuads() {
        List<List<JiangnanMeshGeometry.Quad>> meshes = List.of(
                JiangnanMeshGeometry.buildCurvedEave(false, false, false),
                JiangnanMeshGeometry.buildCurvedEave(true, false, false),
                JiangnanMeshGeometry.buildCurvedEave(false, true, true),
                JiangnanMeshGeometry.buildPavilionRoof(),
                JiangnanMeshGeometry.buildBridgeTrim(0),
                JiangnanMeshGeometry.buildBridgeTrim(1),
                JiangnanMeshGeometry.buildBridgeTrim(3),
                JiangnanMeshGeometry.buildLatticePanel(),
                JiangnanMeshGeometry.buildTaihuRock(0),
                JiangnanMeshGeometry.buildTaihuRock(1),
                JiangnanMeshGeometry.buildTaihuRock(2),
                JiangnanMeshGeometry.buildBellStand(),
                JiangnanMeshGeometry.buildBronzeBellBody(),
                JiangnanMeshGeometry.buildTaishiChair(),
                JiangnanMeshGeometry.buildDrumStool(),
                JiangnanMeshGeometry.buildPalaceLanternShell(true),
                JiangnanMeshGeometry.buildPalaceLanternShell(false),
                JiangnanMeshGeometry.buildStoneLanternShell(true),
                JiangnanMeshGeometry.buildStoneLanternShell(false),
                JiangnanMeshGeometry.buildWupengBoatHull()
        );

        for (int i = 0; i < meshes.size(); i++) {
            List<JiangnanMeshGeometry.Quad> quads = meshes.get(i);
            assertFalse(quads.isEmpty(), "Mesh #" + i + " should not be empty");
            for (JiangnanMeshGeometry.Quad q : quads) {
                assertTrue(Float.isFinite(q.x0()) && Float.isFinite(q.y0()) && Float.isFinite(q.z0()));
                assertTrue(Float.isFinite(q.x1()) && Float.isFinite(q.y1()) && Float.isFinite(q.z1()));
                assertTrue(Float.isFinite(q.x2()) && Float.isFinite(q.y2()) && Float.isFinite(q.z2()));
                assertTrue(Float.isFinite(q.x3()) && Float.isFinite(q.y3()) && Float.isFinite(q.z3()));
                assertTrue(Float.isFinite(q.nx()) && Float.isFinite(q.ny()) && Float.isFinite(q.nz()));
            }
        }
    }
}
