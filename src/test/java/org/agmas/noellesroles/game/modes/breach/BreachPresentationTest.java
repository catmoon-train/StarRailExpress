package org.agmas.noellesroles.game.modes.breach;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.modes.breach.BreachNet.Phase;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BreachPresentationTest {
    @Test void everyPelletKeepsItsOwnEndpointAtLargeCoordinates() {
        var from = new Vec3(29_990_000.75, 74.3, -29_990_000.125);
        for (var gun : Arsenal.values()) {
            var ends = new Vec3[gun.pellets];
            for (int i=0;i<ends.length;i++) ends[i] = from.add(.123*i, -.2*i, i%2==0 ? 128 : 3.4);
            var data = new CompoundTag();
            ShotTrails.write(data,from,ends);
            var trails = ShotTrails.read(data,gun.pellets);
            assertNotNull(trails);
            assertEquals(from,trails.from());
            for (int i=0;i<ends.length;i++) assertTrue(trails.end(i).distanceTo(ends[i]) < .00022);
            assertNull(ShotTrails.read(data,gun.pellets+1));
        }
        assertNull(ShotTrails.read(new CompoundTag(),1));
    }

    @Test void followStopsAtSettlementAndStaysOffDuringNextBuy() {
        assertTrue(Phase.LIVE.allowsFollow());
        assertTrue(Phase.ARMED.allowsFollow());
        assertTrue(Phase.WAVE.allowsFollow());
        assertFalse(Phase.END.allowsFollow());
        assertFalse(Phase.BUY.allowsFollow());
        assertFalse(Phase.DRAFT.allowsFollow());
    }

    @Test void smokeOpensAndDispersesWithinTheExtendedLifetime() {
        for (boolean wall : new boolean[]{false,true}) {
            int duration = wall ? 240 : 300;
            assertEquals(0f,SmokeFields.size(wall,duration));
            assertEquals(.5f,SmokeFields.size(wall,duration-5));
            assertEquals(1f,SmokeFields.size(wall,duration-10));
            assertEquals(1f,SmokeFields.size(wall,20));
            assertEquals(.5f,SmokeFields.size(wall,10));
            assertEquals(0f,SmokeFields.size(wall,0));
        }
    }

    @Test void smokeOcclusionFollowsRadiusHeightAndWallLength() {
        var wall = new SmokeFields.Shape(new Vec3(-7,0,0),new Vec3(7,0,0),SmokeFields.CURTAIN_RADIUS);
        var half = SmokeFields.scaled(wall,.5f);
        assertTrue(SmokeFields.intersects(half,new Vec3(2,1,-3),new Vec3(2,1,3)));
        assertFalse(SmokeFields.intersects(half,new Vec3(2,2,-3),new Vec3(2,2,3)));
        assertFalse(SmokeFields.intersects(half,new Vec3(5,0,-3),new Vec3(5,0,3)));
        var dome = new SmokeFields.Shape(Vec3.ZERO,Vec3.ZERO,SmokeFields.DOME_RADIUS);
        assertFalse(SmokeFields.intersects(SmokeFields.scaled(dome,0),Vec3.ZERO,Vec3.ZERO));
        assertFalse(SmokeFields.intersects(SmokeFields.scaled(dome,.5f),new Vec3(3,0,-5),new Vec3(3,0,5)));
        assertTrue(SmokeFields.intersects(dome,new Vec3(3,0,-5),new Vec3(3,0,5)));
    }
}
