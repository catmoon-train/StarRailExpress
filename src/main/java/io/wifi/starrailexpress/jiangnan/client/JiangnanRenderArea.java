package io.wifi.starrailexpress.jiangnan.client;

import io.wifi.starrailexpress.api.AreasSettings;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * 江南视听效果共用的镜头范围，不使用可能尚未更新的客户端跨维度缓存。
 *
 * <p>不绑定任何具体的地图 ID：是否生效完全由地图设置决定（
 * {@link AreasSettings#landscapeHorizonPreset}、{@link AreasSettings#worldShaderPreset}、
 * {@code skyboxType} 等），任何地图只要选了对应预设就生效。
 */
public final class JiangnanRenderArea {
    private JiangnanRenderArea() {
    }

    /** 镜头位于当前地图可玩区域内时返回地图组件，否则返回 null。 */
    @Nullable
    public static AreasWorldComponent activeAreas(@Nullable ClientLevel level, Camera camera) {
        if (level == null) {
            return null;
        }
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(level);
        return containsCamera(areas, level, camera) ? areas : null;
    }

    /**
     * 当前地图是否启用了需要按「可玩区域」取景的江南视觉（远景地平线 / 水墨世界滤镜）。
     *
     * <p>等价于「这张地图的江南山水要不要受 {@link #activeAreas} 的范围限制」，不再看地图 ID。
     */
    public static boolean usesJiangnanAreaVisuals(AreasWorldComponent areas) {
        AreasSettings settings = areas.areasSettings;
        if (settings == null) {
            return false;
        }
        return settings.landscapeHorizonPreset == AreasSettings.LandscapeHorizonPreset.JIANGNAN_MISTY_MOUNTAINS
                || settings.worldShaderPreset == AreasSettings.WorldShaderPreset.JIANGNAN_INK_SHANSHUI;
    }

    /** 启用了江南视觉的地图里，镜头是否已经离开可玩区域（此时应当让位给原版雾）。 */
    public static boolean isOutsideJiangnan(AreasWorldComponent areas, ClientLevel level, Camera camera) {
        return usesJiangnanAreaVisuals(areas) && !containsCamera(areas, level, camera);
    }

    /** 镜头是否落在当前地图的可玩区域内。 */
    static boolean containsCamera(AreasWorldComponent areas, ClientLevel level, Camera camera) {
        return camera.isInitialized() && camera.getEntity() != null && camera.getEntity().level() == level
                && contains(areas.getPlayArea(), camera.getPosition());
    }

    static boolean contains(@Nullable AABB playArea, Vec3 position) {
        return playArea != null && playArea.contains(position);
    }
}
