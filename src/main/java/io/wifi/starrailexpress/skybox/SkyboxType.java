package io.wifi.starrailexpress.skybox;

import org.jetbrains.annotations.Nullable;

import io.wifi.starrailexpress.SRE;
import net.minecraft.resources.ResourceLocation;

/**
 * 地图天空盒类型。
 *
 * <p>分两类：
 * <ul>
 * <li>贴图型：一张 2:1 等距柱状投影（equirectangular）全景贴图，
 * 渲染时被贴到以摄像机为中心的球面内侧，用来取代原版天空。</li>
 * <li>程序化型：{@link #STATION_STARFIELD} 复用主城的深空银河 Shader，不依赖任何贴图。</li>
 * </ul>
 *
 * <p>贴图放在 {@code assets/starrailexpress/textures/environment/skybox/} 下。
 */
public enum SkyboxType {

    /** 不显示天空盒（等价于未启用）。 */
    NONE(null, false),
    /** 像素夜空：黑底上的像素点星空。 */
    PIXEL_NIGHT("stars", false),
    /** 银河：细密星点。 */
    GALAXY("stars_far", false),
    /** 红蓝星云。 */
    STAR_CLOUD("star_cloud", false),
    /** 紫色星云。 */
    PURPLE_SKY("purple_sky", false),
    /** 幽匿深蓝星云。 */
    SCULK_SKY("sculk_sky", false),
    /** 毒绿星云。 */
    POISON_CLOUD("poison_cloud", false),
    /** 太极图。 */
    YINYANG("yinyang", false),
    /** 纯白天空。 */
    WHITE("white", false),
    /** 空间站星空：主城那套程序化深空银河（银河带、星云、流星），无贴图。 */
    STATION_STARFIELD(null, true);

    /** 贴图文件名（不含目录与扩展名）；贴图型才有。 */
    private final String textureName;
    /** 是否为程序化天空（复用主城星空 Shader，而不是采样贴图）。 */
    private final boolean procedural;

    SkyboxType(String textureName, boolean procedural) {
        this.textureName = textureName;
        this.procedural = procedural;
    }

    /** 贴图文件名；程序化型与 {@link #NONE} 返回 null。 */
    @Nullable
    public String getTextureName() {
        return textureName;
    }

    /** 是否为程序化天空（复用主城星空 Shader）。 */
    public boolean isProcedural() {
        return procedural;
    }

    /** 贴图资源位置；程序化型与 {@link #NONE} 返回 null。 */
    @Nullable
    public ResourceLocation getTextureLocation() {
        if (textureName == null) {
            return null;
        }
        return SRE.id("textures/environment/skybox/" + textureName + ".png");
    }
}
