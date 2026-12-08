package io.wifi.starrailexpress.skybox;

import org.jetbrains.annotations.Nullable;

import io.wifi.starrailexpress.SRE;
import net.minecraft.resources.ResourceLocation;

/**
 * 地图天空盒类型。
 *
 * <p>每一种类型对应一张 2:1 等距柱状投影（equirectangular）全景贴图，
 * 渲染时被贴到以摄像机为中心的球面内侧，用来取代原版天空。
 *
 * <p>贴图放在 {@code assets/starrailexpress/textures/environment/skybox/} 下。
 */
public enum SkyboxType {

    /** 不显示天空盒（等价于未启用）。 */
    NONE(null),
    /** 像素夜空：黑底上的像素点星空。 */
    PIXEL_NIGHT("stars"),
    /** 银河：细密星点。 */
    GALAXY("stars_far"),
    /** 红蓝星云。 */
    STAR_CLOUD("star_cloud"),
    /** 紫色星云。 */
    PURPLE_SKY("purple_sky"),
    /** 幽匿深蓝星云。 */
    SCULK_SKY("sculk_sky"),
    /** 毒绿星云。 */
    POISON_CLOUD("poison_cloud"),
    /** 太极图。 */
    YINYANG("yinyang"),
    /** 纯白天空。 */
    WHITE("white");

    /** 贴图文件名（不含目录与扩展名）；{@link #NONE} 为 null。 */
    private final String textureName;

    SkyboxType(String textureName) {
        this.textureName = textureName;
    }

    /** 贴图文件名；{@link #NONE} 返回 null。 */
    @Nullable
    public String getTextureName() {
        return textureName;
    }

    /** 贴图资源位置；{@link #NONE} 返回 null。 */
    @Nullable
    public ResourceLocation getTextureLocation() {
        if (textureName == null) {
            return null;
        }
        return SRE.id("textures/environment/skybox/" + textureName + ".png");
    }
}
