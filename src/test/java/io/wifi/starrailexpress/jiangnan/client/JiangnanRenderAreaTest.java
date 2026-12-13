package io.wifi.starrailexpress.jiangnan.client;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JiangnanRenderAreaTest {
    private static final AABB PLACED_AREA = new AABB(2000, 52, -1000, 2151, 99, -849);

    @Test
    void onlyEnablesForJiangnanInThePlacedBounds() {
        Vec3 inside = new Vec3(2001, 65, -999);
        assertTrue(JiangnanRenderArea.contains("jiangnan_town", PLACED_AREA, inside));
        assertFalse(JiangnanRenderArea.contains("other_map", PLACED_AREA, inside));
        assertFalse(JiangnanRenderArea.contains(null, PLACED_AREA, inside));
        assertFalse(JiangnanRenderArea.contains("jiangnan_town", null, inside));
        assertFalse(JiangnanRenderArea.contains("jiangnan_town", PLACED_AREA, Vec3.ZERO));
    }

    @Test
    void crossingAnEdgeOrMovingAboveTheMapDisablesIt() {
        assertTrue(JiangnanRenderArea.contains("jiangnan_town", PLACED_AREA, new Vec3(2150.99, 65, -849.01)));
        assertFalse(JiangnanRenderArea.contains("jiangnan_town", PLACED_AREA, new Vec3(2151, 65, -900)));
        assertFalse(JiangnanRenderArea.contains("jiangnan_town", PLACED_AREA, new Vec3(2010, 65, -849)));
        assertFalse(JiangnanRenderArea.contains("jiangnan_town", PLACED_AREA, new Vec3(2010, 99, -900)));
        assertFalse(JiangnanRenderArea.contains("jiangnan_town", PLACED_AREA, new Vec3(2010, 51.99, -900)));
    }
}
