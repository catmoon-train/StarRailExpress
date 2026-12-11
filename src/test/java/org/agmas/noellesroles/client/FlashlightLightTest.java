package org.agmas.noellesroles.client;

import net.minecraft.core.BlockPos;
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
}
