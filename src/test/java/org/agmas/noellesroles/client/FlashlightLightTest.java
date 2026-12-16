package org.agmas.noellesroles.client;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlashlightLightTest {
    @Test
    void coneIsBrightAheadAndDarkBesideTheHolder() {
        Vec3 origin = new Vec3(0.5, 1.6, 0.5);
        Vec3 forward = new Vec3(0.0, 0.0, 1.0);
        int ahead = FlashlightLight.coneLight(new BlockPos(0, 1, 6), origin, forward,
                FlashlightLight.RADIUS, FlashlightLight.DEPTH);
        int beside = FlashlightLight.coneLight(new BlockPos(4, 1, 1), origin, forward,
                FlashlightLight.RADIUS, FlashlightLight.DEPTH);
        int behind = FlashlightLight.coneLight(new BlockPos(0, 1, -2), origin, forward,
                FlashlightLight.RADIUS, FlashlightLight.DEPTH);

        assertTrue(ahead >= 8, "光锥前方应足够亮");
        assertEquals(0, beside);
        assertEquals(0, behind);
    }

    @Test
    void hotspotAndRangeFadeWithoutLightingTheOldAim() {
        Vec3 origin = new Vec3(0.5, 1.5, 0.5);
        Vec3 forward = new Vec3(0, 0, 1);
        int near = light(new BlockPos(0, 1, 3), origin, forward);
        int center = light(new BlockPos(0, 1, 6), origin, forward);
        int edge = light(new BlockPos(2, 1, 6), origin, forward);
        int far = light(new BlockPos(0, 1, 10), origin, forward);
        assertTrue(near > center && center > far && far > 0);
        assertTrue(center > edge && edge > 0);
        // 光照深度为 FlashlightLight.DEPTH（14 格），超出该距离才完全熄灭
        assertEquals(0, light(new BlockPos(0, 1, 15), origin, forward));
        assertEquals(0, light(new BlockPos(0, 1, 6), origin, new Vec3(1, 0, 0)));
    }

    @Test
    void sectionMergeDoesNotOverwriteVanillaLightOrMutateEitherInput() {
        DataLayer base = new DataLayer(2);
        base.set(1, 2, 3, 14);
        DataLayer torch = new DataLayer();
        torch.set(1, 2, 3, 10);
        torch.set(4, 5, 6, 12);
        DataLayer merged = FlashlightLight.mergeBlockLight(base, torch);
        assertEquals(14, merged.get(1, 2, 3));
        assertEquals(12, merged.get(4, 5, 6));
        assertEquals(2, base.get(4, 5, 6));
        assertEquals(10, torch.get(1, 2, 3));
        assertEquals(2, FlashlightLight.mergeBlockLight(base, null).get(4, 5, 6));
    }

    private static int light(BlockPos pos, Vec3 origin, Vec3 forward) {
        return FlashlightLight.coneLight(pos, origin, forward, FlashlightLight.RADIUS, FlashlightLight.DEPTH);
    }
}
