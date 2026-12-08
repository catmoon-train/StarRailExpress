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
    NONE(null, false, new Style(0f, 0f, 0f)),
    /** 像素夜空：黑底上的像素点星空。 */
    PIXEL_NIGHT("stars", false, new Style(0.35f, 0f, 0.15f)),
    /** 银河：细密星点。 */
    GALAXY("stars_far", false, new Style(0.30f, 0.15f, 0.20f)),
    /** 红蓝星云。 */
    STAR_CLOUD("star_cloud", false, new Style(0.25f, 0.35f, 0.28f)),
    /** 紫色星云。 */
    PURPLE_SKY("purple_sky", false, new Style(0.25f, 0.35f, 0.28f)),
    /** 幽匿深蓝星云。 */
    SCULK_SKY("sculk_sky", false, new Style(0.25f, 0.32f, 0.25f)),
    /** 毒绿星云。 */
    POISON_CLOUD("poison_cloud", false, new Style(0.25f, 0.32f, 0.25f)),
    /** 太极图。 */
    YINYANG("yinyang", false, new Style(0.35f, 0f, 0.10f)),
    /** 纯白天空。 */
    WHITE("white", false, new Style(0.20f, 0f, 0.05f)),
    /** 空间站星空：主城那套程序化深空银河（银河带、星云、流星），无贴图。 */
    STATION_STARFIELD(null, true, new Style(0f, 0f, 0f));

    /** 贴图宽度（像素）。贴图统一压到这个尺寸以控制模组体积。 */
    public static final int TEXTURE_WIDTH = 1024;
    /** 贴图高度（像素）。 */
    public static final int TEXTURE_HEIGHT = 512;

    /**
     * 画质增强参数。
     *
     * @param sharpen 高频增强强度：shader 里用「bicubic 与线性采样的差」做对比度增强。
     *                注意不能用邻域 unsharp mask——贴图被放大 6 倍后那会把每个 texel
     *                的边界勾出来，屏幕上变成马赛克方格
     * @param nebula  噪声细节强度：给星云补上贴图分辨率给不了的絮状结构。
     *                必须用连续 fbm —— 早先用「方向 hash 网格」做星点，
     *                在天顶方向被压缩后变成一片规则纱窗
     * @param glow    辉光强度：亮处向四周扩散，让星点与星云有通透感
     */
    public record Style(float sharpen, float nebula, float glow) {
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
