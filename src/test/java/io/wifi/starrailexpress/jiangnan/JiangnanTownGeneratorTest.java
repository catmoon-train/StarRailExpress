package io.wifi.starrailexpress.jiangnan;

import io.wifi.starrailexpress.jiangnan.gen.JiangnanTownPlanner;
import io.wifi.starrailexpress.jiangnan.gen.JiangnanTownValidator;
import io.wifi.starrailexpress.jiangnan.gen.JiangnanWaterwaySpec;
import io.wifi.starrailexpress.jiangnan.mesh.JiangnanMeshGeometry;
import org.junit.jupiter.api.Test;

import java.util.List;

import static io.wifi.starrailexpress.jiangnan.gen.JiangnanTownPlanner.Cell.*;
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
    void streetscapeFillsOpenLotsWithoutBlockingRoutesThroughPavilions() {
        var plan = JiangnanTownPlanner.generate(20261212L);
        int ground = JiangnanWaterwaySpec.GROUND_Y;
        int[][] sites = {{39, 27}, {78, 15}, {37, 98}, {82, 98}, {14, 50}, {103, 50}, {46, 110}, {76, 110}};
        for (int[] site : sites) {
            int x = site[0], z = site[1];
            assertEquals(DARK_ROOF, plan.get(x, ground + 6, z), "Missing pavilion at " + x + "," + z);
            assertEquals(PLANK_FLOOR, plan.get(x, ground, z));
            for (int offset = -5; offset <= 5; offset++) {
                for (int dy = 1; dy <= 2; dy++) {
                    assertEquals(AIR, plan.get(x + offset, ground + dy, z));
                    if (Math.abs(offset) <= 4) assertEquals(AIR, plan.get(x, ground + dy, z + offset));
                }
            }
        }
        int paths = 0;
        int plantsAndRocks = 0;
        for (int x = 0; x < plan.width; x++) {
            for (int z = 0; z < plan.depth; z++) {
                if (plan.get(x, ground, z) == FLAGSTONE_PATH) {
                    assertFalse(JiangnanWaterwaySpec.isCanal(x, z));
                    paths++;
                }
                var prop = plan.get(x, ground + 1, z);
                if (prop == WILLOW || prop == BAMBOO || prop == TAIHU_ROCK) {
                    assertFalse(JiangnanWaterwaySpec.isCanal(x, z));
                    plantsAndRocks++;
                }
            }
        }
        assertTrue(paths >= 500, "Expected paved links and plazas across the town");
        assertTrue(plantsAndRocks >= 70, "Expected landscape clusters beyond the original garden");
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
