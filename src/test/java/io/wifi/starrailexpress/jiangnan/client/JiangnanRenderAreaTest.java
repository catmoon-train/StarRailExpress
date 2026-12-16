package io.wifi.starrailexpress.jiangnan.client;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JiangnanRenderAreaTest {
    private static final AABB PLACED_AREA = new AABB(2000, 52, -1000, 2151, 99, -849);

    /**
     * 范围判定只看镜头是否落在可玩区域内，与地图 ID 无关：
     * 江南视觉是通用预设，任何地图选了都能用。
     */
    @Test
    void onlyDependsOnThePlacedBounds() {
        Vec3 inside = new Vec3(2001, 65, -999);
        assertTrue(JiangnanRenderArea.contains(PLACED_AREA, inside));
        assertFalse(JiangnanRenderArea.contains(null, inside));
        assertFalse(JiangnanRenderArea.contains(PLACED_AREA, Vec3.ZERO));
    }

    @Test
    void crossingAnEdgeOrMovingAboveTheMapDisablesIt() {
        assertTrue(JiangnanRenderArea.contains(PLACED_AREA, new Vec3(2150.99, 65, -849.01)));
        assertFalse(JiangnanRenderArea.contains(PLACED_AREA, new Vec3(2151, 65, -900)));
        assertFalse(JiangnanRenderArea.contains(PLACED_AREA, new Vec3(2010, 65, -849)));
        assertFalse(JiangnanRenderArea.contains(PLACED_AREA, new Vec3(2010, 99, -900)));
        assertFalse(JiangnanRenderArea.contains(PLACED_AREA, new Vec3(2010, 51.99, -900)));
    }
}
