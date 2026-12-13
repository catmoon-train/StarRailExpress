package io.wifi.starrailexpress.jiangnan.client;

import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.jiangnan.gen.JiangnanTownPackageService;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** 江南专用视觉效果共用的镜头范围，不使用可能尚未更新的客户端跨维度缓存。 */
public final class JiangnanRenderArea {
    private JiangnanRenderArea() {
    }

    @Nullable
    public static AreasWorldComponent activeAreas(@Nullable ClientLevel level, Camera camera) {
        if (level == null) {
            return null;
        }
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(level);
        return containsCamera(areas, level, camera) ? areas : null;
    }

    public static boolean isOutsideJiangnan(AreasWorldComponent areas, ClientLevel level, Camera camera) {
        return JiangnanTownPackageService.MAP_ID.equals(areas.mapName) && !containsCamera(areas, level, camera);
    }

    static boolean containsCamera(AreasWorldComponent areas, ClientLevel level, Camera camera) {
        return camera.isInitialized() && camera.getEntity() != null && camera.getEntity().level() == level
                && contains(areas.mapName, areas.getPlayArea(), camera.getPosition());
    }

    static boolean contains(@Nullable String mapId, @Nullable AABB playArea, Vec3 position) {
        return JiangnanTownPackageService.MAP_ID.equals(mapId) && playArea != null && playArea.contains(position);
    }
}
