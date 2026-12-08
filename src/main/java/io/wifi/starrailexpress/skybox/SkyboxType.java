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
    NONE(null, false, new Style(0f, 0f, 0f, false)),
    /** 像素夜空：黑底上的像素点星空。 */
    PIXEL_NIGHT("stars", false, new Style(0.80f, 0.55f, 0.30f, true)),
    /** 银河：细密星点。 */
    GALAXY("stars_far", false, new Style(0.75f, 0.40f, 0.35f, false)),
    /** 红蓝星云。 */
    STAR_CLOUD("star_cloud", false, new Style(0.55f, 0.18f, 0.60f, false)),
    /** 紫色星云。 */
    PURPLE_SKY("purple_sky", false, new Style(0.55f, 0.18f, 0.60f, false)),
    /** 幽匿深蓝星云。 */
    SCULK_SKY("sculk_sky", false, new Style(0.55f, 0.18f, 0.55f, false)),
    /** 毒绿星云。 */
    POISON_CLOUD("poison_cloud", false, new Style(0.55f, 0.18f, 0.55f, false)),
    /** 太极图。 */
    YINYANG("yinyang", false, new Style(0.90f, 0f, 0.20f, false)),
    /** 纯白天空。 */
    WHITE("white", false, new Style(0.60f, 0f, 0.15f, false)),
    /** 空间站星空：主城那套程序化深空银河（银河带、星云、流星），无贴图。 */
    STATION_STARFIELD(null, true, new Style(0f, 0f, 0f, false));

    /** 贴图宽度（像素）。贴图统一压到这个尺寸以控制模组体积。 */
    public static final int TEXTURE_WIDTH = 1024;
    /** 贴图高度（像素）。 */
    public static final int TEXTURE_HEIGHT = 512;

    /**
     * 画质增强参数。
     *
     * @param sharpen 锐化强度：贴图被放大约 6 倍后插值会抹平边缘，用 unsharp mask 找回一部分
     * @param stars   程序化星点强度：与贴图分辨率无关的清晰细节，用来压住模糊
     * @param glow    辉光强度：亮处向四周扩散，让星点与星云有通透感
     * @param nearest 是否用最近邻放大：像素画内容（硬边）用最近邻比线性插值更锐利
     */
    public record Style(float sharpen, float stars, float glow, boolean nearest) {
    }

    /** 贴图文件名（不含目录与扩展名）；贴图型才有。 */
    private final String textureName;
    /** 是否为程序化天空（复用主城星空 Shader，而不是采样贴图）。 */
    private final boolean procedural;
    /** 该类型的画质增强参数。 */
    private final Style style;

    SkyboxType(String textureName, boolean procedural, Style style) {
        this.textureName = textureName;
        this.procedural = procedural;
        this.style = style;
    }

    /** 该类型的画质增强参数。 */
    public Style getStyle() {
        return style;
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
