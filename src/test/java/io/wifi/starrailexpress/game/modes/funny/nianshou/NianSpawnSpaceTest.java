package io.wifi.starrailexpress.game.modes.funny.nianshou;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class NianSpawnSpaceTest {
    private static final AABB PLAY = new AABB(-20, -1, -20, 20, 8, 20);
    private static final Vec3 START = new Vec3(1, 1, 1);
    private static final AABB FULL = new AABB(0, 0, 0, 1, 1, 1);
    private static final AABB SLAB = new AABB(0, 0, 0, 1, .5, 1);

    /** 让测试能区分无支撑、部分支撑、危险/未加载和上方碰撞，无需启动游戏注册表。 */
    private static final class Grid implements NianSpawnSpace.Floor {
        final List<AABB> blockers = new ArrayList<>();
        BiFunction<Integer, Integer, AABB> floor = (x, z) -> x >= 0 && x < 2 && z >= 0 && z < 6 ? FULL : null;

        @Override public List<AABB> shapes(int x, int y, int z) {
            AABB shape = y == 0 ? floor.apply(x, z) : null;
            return shape == null ? List.of() : List.of(shape);
        }
        @Override public boolean clear(AABB body) {
            return blockers.stream().noneMatch(body::intersects);
        }
        NianSpawnSpace space() { return new NianSpawnSpace(this, PLAY, .6, 1.5, List.of()); }
    }

    @Test void twoWidePassageNeedsGridLinesAndRealBeastDimensions() {
        Grid grid = new Grid();
        var space = grid.space();
        assertEquals(1.25, space.body(START).getXsize(), 1e-6);
        assertEquals(1.8, space.body(START).getYsize(), 1e-6);
        assertTrue(space.valid(START));
        assertFalse(space.valid(START.add(-.5, 0, 0)));
        assertFalse(space.valid(START.add(.5, 0, 0)));
        Vec3 anchor = new Vec3(.5, 1, .5);
        assertTrue(IntStream.range(0, 9).mapToObj(i -> NianSpawnScan.hint(anchor, i))
                .anyMatch(p -> START.equals(space.find(p))));
        assertFalse(new NianSpawnSpace(grid, PLAY, 2.1, 1.8, List.of()).valid(START));
        grid.blockers.add(new AABB(.4, 2.7, .4, .6, 3, .6));
        assertFalse(space.valid(START));
    }

    @Test void emergencyBudgetIncludesBothGridLinesAlongAllFourDirections() {
        Vec3 base = new Vec3(.5, 1, .5);
        var hints = IntStream.range(0, 21).mapToObj(i -> NianSpawnScan.hint(base, i)).toList();
        for (int side : new int[]{-4, 4}) for (double across : new double[]{-.5, 0, .5}) {
            assertTrue(hints.contains(base.add(side, 0, across)));
            assertTrue(hints.contains(base.add(across, 0, side)));
        }
    }

    @Test void slabHeightIsMeasuredAndAnOldPointCannotSlideToAnotherFloorAtDeploy() {
        Grid grid = new Grid();
        grid.floor = (x, z) -> SLAB;
        var space = grid.space();
        Vec3 slab = START.add(0, -.5, 0);
        assertEquals(slab, space.find(START));
        assertFalse(space.valid(START));
        assertTrue(space.valid(slab));
        grid.floor = (x, z) -> x == 0 && z == 0 ? new AABB(.6, 0, .6, 1, .5, 1) : SLAB;
        assertFalse(space.valid(slab), "角落缺一部分承托面也不能落地");
        grid.floor = (x, z) -> x == 0 && z == 0 ? null : SLAB;
        assertFalse(space.valid(slab));
    }

    @Test void needsFourBlocksOfDisplacementNotJustFourStepsAndCanTurn() {
        Grid grid = new Grid();
        var space = grid.space();
        grid.floor = (x, z) -> x >= 0 && x < 5 && z >= 0 && z < 5 ? FULL : null;
        assertFalse(space.valid(START));
        grid.floor = (x, z) -> (x >= 0 && x < 2 && z >= 0 && z < 4)
                || (x >= 0 && x < 6 && z >= 2 && z < 4) ? FULL : null;
        assertTrue(space.valid(START));
        grid.blockers.add(new AABB(3, 1, 2, 4, 3, 4));
        assertFalse(space.valid(START));
    }

    @Test void checksTheWholeStepSweepNotJustBothEndpoints() {
        Grid grid = new Grid();
        grid.floor = (x, z) -> x < 0 || x >= 2 || z < 0 || z >= 6 ? null : z < 2 ? SLAB : FULL;
        Vec3 feet = START.add(0, -.5, 0);
        var space = grid.space();
        assertTrue(space.valid(feet));
        AABB lowBeam = new AABB(.3, 2.4, .4, 1.7, 2.6, .9);
        assertFalse(space.body(feet).intersects(lowBeam));
        assertFalse(space.body(START.add(0, 0, 1)).intersects(lowBeam));
        grid.blockers.add(lowBeam);
        assertFalse(space.valid(feet));
    }

    @Test void pickupsUseHunterWidthAndCanFollowAStairOntoASlab() {
        Grid grid = new Grid();
        grid.floor = (x, z) -> x != 0 ? null : z < 2 ? FULL : SLAB;
        var start = new Vec3(.5, 1, .5);
        assertFalse(grid.space().valid(start));
        assertEquals(new Vec3(.5, .5, 6.5), NianSpawnSpace.supplySite(grid, PLAY, start, 0, 6));
        assertNull(NianSpawnSpace.supplySite(grid, PLAY, start, 0, 2));
        assertNull(NianSpawnSpace.supplySite(grid, PLAY, start, 4, 0));
    }

    @Test void pickupsCannotSpawnBeyondWallsGapsOrPlayBounds() {
        Grid grid = new Grid();
        var start = new Vec3(.5, 1, .5);
        grid.blockers.add(new AABB(0, 1, 2, 1, 3, 2.1));
        assertNull(NianSpawnSpace.supplySite(grid, PLAY, start, 0, 5));
        grid.blockers.clear();
        assertEquals(new Vec3(.5, 1, 3.5), NianSpawnSpace.supplySite(grid, new AABB(0, 0, 0, 2, 4, 4), start, 0, 8));
        grid.floor = (x, z) -> z == 2 ? null : FULL;
        assertNull(NianSpawnSpace.supplySite(grid, PLAY, start, 0, 8));
    }

    @Test void playEdgesUnknownOrDangerousCellsAndOccupantsBlockTheWholePath() {
        Grid grid = new Grid();
        var space = grid.space();
        assertTrue(space.valid(START));
        for (AABB play : List.of(new AABB(.4, 0, 0, 2, 4, 6), new AABB(0, 0, 0, 2, 4, 5.5),
                new AABB(0, 0, 0, 2, 2.75, 6))) {
            assertFalse(new NianSpawnSpace(grid, play, .6, 1.8, List.of()).valid(START));
        }
        for (int dz : new int[]{0, 2, 4}) {
            AABB other = space.body(START.add(0, 0, dz));
            assertFalse(new NianSpawnSpace(grid, PLAY, 1.25, 1.8, List.of(other)).valid(START));
            grid.blockers.add(other);
            assertFalse(space.valid(START));
            grid.blockers.clear();
        }
        assertFalse(new NianSpawnSpace(grid, null, .6, 1.8, List.of()).valid(START));
    }
}
