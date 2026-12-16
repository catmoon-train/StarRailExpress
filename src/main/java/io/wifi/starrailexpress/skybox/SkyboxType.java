package io.wifi.starrailexpress.skybox;

import org.jetbrains.annotations.Nullable;

import net.minecraft.world.phys.Vec3;

/**
 * 地图天空盒类型。
 *
 * <p><b>全部为程序化生成</b>：复用主城的深空银河算法（{@code station_sky}），
 * 每种类型只是换一套参数（配色、银河带方向与强度、星点密度、流星强度等）。
 * 因为每个像素都是实时算出来的，所以完全不存在贴图放大后的马赛克 / 像素感。
 */
public enum SkyboxType {

    /** 不显示天空盒（等价于未启用）。 */
    NONE(null),
    /** 像素夜空：近黑的底 + 密集小白点，没有银河带也没有星云。 */
    PIXEL_NIGHT(new Style(
            new Vec3(0.004, 0.005, 0.012), new Vec3(0.010, 0.012, 0.026),
            Vec3.ZERO, Vec3.ZERO, Vec3.ZERO,
            new Vec3(0.25, 0.30, 0.45), new Vec3(0.42, 0.58, -0.70),
            7.5f, 0.0f, 3.6f, 0.0f,
            95.0f, 0.94f, 1.0f, 0.05f,
            0.0f)),
    /** 银河：银白银河带 + 细密星点。 */
    GALAXY(new Style(
            new Vec3(0.008, 0.010, 0.022), new Vec3(0.016, 0.020, 0.040),
            new Vec3(0.16, 0.20, 0.32), new Vec3(0.26, 0.32, 0.46), new Vec3(0.34, 0.28, 0.42),
            new Vec3(0.40, 0.48, 0.70), new Vec3(0.42, 0.58, -0.70),
            5.0f, 1.25f, 4.2f, 0.95f,
            78.0f, 0.90f, 1.35f, 0.10f,
            0.6f)),
    /** 红蓝星云。 */
    STAR_CLOUD(new Style(
            new Vec3(0.022, 0.006, 0.014), new Vec3(0.034, 0.012, 0.030),
            new Vec3(0.62, 0.12, 0.16), new Vec3(0.12, 0.28, 0.68), new Vec3(0.38, 0.14, 0.34),
            new Vec3(0.45, 0.35, 0.72), new Vec3(0.42, 0.58, -0.70),
            6.0f, 1.45f, 3.2f, 1.70f,
            58.0f, 0.93f, 0.95f, 0.18f,
            0.9f)),
    /** 紫色星云。 */
    PURPLE_SKY(new Style(
            new Vec3(0.016, 0.008, 0.028), new Vec3(0.026, 0.014, 0.046),
            new Vec3(0.36, 0.14, 0.62), new Vec3(0.16, 0.26, 0.70), new Vec3(0.44, 0.20, 0.52),
            new Vec3(0.45, 0.30, 0.82), new Vec3(0.42, 0.58, -0.70),
            6.5f, 1.35f, 3.0f, 1.70f,
            58.0f, 0.93f, 0.90f, 0.20f,
            0.9f)),
    /** 幽匿深蓝星云。 */
    SCULK_SKY(new Style(
            new Vec3(0.006, 0.014, 0.022), new Vec3(0.010, 0.026, 0.040),
            new Vec3(0.10, 0.32, 0.44), new Vec3(0.06, 0.18, 0.36), new Vec3(0.16, 0.36, 0.42),
            new Vec3(0.20, 0.58, 0.72), new Vec3(0.42, 0.58, -0.70),
            7.0f, 1.15f, 3.4f, 1.45f,
            62.0f, 0.94f, 0.85f, 0.16f,
            0.6f)),
    /** 毒绿星云。 */
    POISON_CLOUD(new Style(
            new Vec3(0.014, 0.022, 0.008), new Vec3(0.020, 0.032, 0.012),
            new Vec3(0.30, 0.56, 0.14), new Vec3(0.48, 0.58, 0.18), new Vec3(0.16, 0.36, 0.22),
            new Vec3(0.42, 0.72, 0.26), new Vec3(0.42, 0.58, -0.70),
            6.5f, 1.25f, 3.4f, 1.55f,
            60.0f, 0.93f, 0.90f, 0.16f,
            0.6f)),
    /** 纯白天空（当作「没有天空」的遮罩用）。 */
    WHITE(new Style(
            new Vec3(0.82, 0.85, 0.90), new Vec3(0.94, 0.96, 1.00),
            Vec3.ZERO, Vec3.ZERO, Vec3.ZERO,
            new Vec3(1.0, 1.0, 1.0), new Vec3(0.42, 0.58, -0.70),
            7.5f, 0.0f, 3.6f, 0.0f,
            58.0f, 0.93f, 0.0f, 0.0f,
            0.0f)),
    /** 太极图：解析式绘制（把经典太极按等距柱状投影卷到球面上），不用任何贴图。 */
    YINYANG(new Style(
            new Vec3(0.02, 0.02, 0.03), new Vec3(0.96, 0.96, 0.96),
            Vec3.ZERO, Vec3.ZERO, Vec3.ZERO,
            new Vec3(1.0, 1.0, 1.0), new Vec3(0.42, 0.58, -0.70),
            7.5f, 0.0f, 3.6f, 0.0f,
            58.0f, 0.93f, 0.0f, 0.0f,
            0.0f, 1.7f, 4.0f)),
    /** 云隙光：黄昏时分的云层，低角度的暖光源照亮云海，云缝里露出星空。 */
    CLOUD_GLOW(new Style(
            new Vec3(0.055, 0.060, 0.078), new Vec3(0.016, 0.021, 0.038),
            new Vec3(0.050, 0.060, 0.080), new Vec3(0.78, 0.62, 0.34), new Vec3(0.10, 0.12, 0.18),
            new Vec3(0.60, 0.45, 0.22), new Vec3(0.80, 0.10, -0.59),
            5.0f, 1.15f, 3.2f, 1.05f,
            58.0f, 0.93f, 0.85f, 0.0f,
            0.0f, 0.0f, 1.0f)),
    /** 东方快车夜雪：雪原、极光、弯月，地平线上是远处列车/车站的暖光。 */
    ORIENT_EXPRESS(new Style(
            new Vec3(0.055, 0.070, 0.105), new Vec3(0.010, 0.016, 0.035),
            new Vec3(0.30, 0.95, 0.72), new Vec3(0.42, 0.55, 1.00), new Vec3(0.85, 0.55, 0.22),
            new Vec3(0.95, 0.93, 0.85), new Vec3(0.45, 0.42, -0.79),
            0.85f, 1.1f, 6.0f, 0.28f,
            62.0f, 0.92f, 1.15f, 0.75f,
            1.70f, 0.032f, 3.0f)),
    /** 黑洞：吸积盘 + 光子环 + 引力透镜，纯解析式计算（无贴图、无光线步进）。 */
    BLACK_HOLE(new Style(
            new Vec3(0.010, 0.014, 0.028), new Vec3(0.016, 0.024, 0.048),
            new Vec3(1.00, 0.95, 0.88), new Vec3(1.00, 0.52, 0.18), new Vec3(0.45, 0.60, 0.95),
            new Vec3(1.00, 0.93, 0.80), new Vec3(0.52, 0.30, -0.80),
            0.13f, 1.52f, 0.19f, 0.32f,
            85.0f, 0.95f, 0.80f, 0.0f,
            1.70f, 1.40f, 2.0f)),
    /** 空间站星空：主城那套深空银河（银河带、星云、流星），参数与主城完全一致。 */
    STATION_STARFIELD(new Style(
            new Vec3(0.010, 0.014, 0.032), new Vec3(0.020, 0.036, 0.078),
            new Vec3(0.11, 0.24, 0.44), new Vec3(0.24, 0.48, 0.72), new Vec3(0.22, 0.16, 0.46),
            new Vec3(0.32, 0.68, 0.96), new Vec3(0.42, 0.58, -0.70),
            7.5f, 1.0f, 3.6f, 1.0f,
            58.0f, 0.91f, 1.15f, 0.18f,
            1.0f)),
    /**
     * 江南山水宣纸画卷天空：熟宣底色、淡石青与松烟墨流云、朦胧孤月与烟雨地平线留白。
     *
     * <p>通用天空盒，任何地图都可选用；在江南水乡地图里会跟随远山一起在等待开局时提前绘制。
     */
    JIANGNAN_SHANSHUI(new Style(
            new Vec3(0.87, 0.88, 0.85), new Vec3(0.74, 0.80, 0.79),
            new Vec3(0.44, 0.57, 0.60), new Vec3(0.32, 0.36, 0.38), new Vec3(0.93, 0.90, 0.83),
            new Vec3(0.96, 0.93, 0.86), new Vec3(0.48, 0.34, -0.81),
            2.2f, 0.75f, 2.8f, 0.85f,
            40.0f, 0.99f, 0.0f, 0.45f,
            0.35f, 0.038f, 5.0f)),

    /** 青溪红日：独立于玩家水墨滤镜的动态山水画卷。 */
    QINGXI_RED_SUN(new Style(
            Vec3.ZERO, Vec3.ZERO, Vec3.ZERO, Vec3.ZERO, Vec3.ZERO,
            Vec3.ZERO, new Vec3(0.299844, 0.241922, -0.922806),
            0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 6.0f));

    /**
     * 程序化天空的参数。
     *
     * @param voidA      深空底色（地平线方向）
     * @param voidB      深空底色（天顶方向）
     * @param nebA       星云主色
     * @param nebB       星云辅色
     * @param nebC       星云第三色
     * @param haloColor  赤道微光晕的颜色
     * @param bandDir    银河带的方向
     * @param bandWidth  银河带宽度（越大越宽）
     * @param bandStr    银河带强度（0 = 没有银河带）
     * @param nebScale   星云噪声频率
     * @param nebStr     星云强度（0 = 没有星云）
     * @param starScale  星点噪声频率（越大星点越小越密）
     * @param starDens   星点密度
     * @param starBright 星点亮度（0 = 没有星点）
     * @param haloStr    赤道光晕强度
     * @param meteorStr  流星强度（0 = 没有流星）
     * @param taiji      太极图案缩放；0 = 不用太极（常规星空），&gt;0 则用解析式太极图案
     * @param mode       渲染模式：0 = 深空银河，1 = 云隙光（黄昏云层 + 暖光源）
     */
    public record Style(
            Vec3 voidA, Vec3 voidB,
            Vec3 nebA, Vec3 nebB, Vec3 nebC,
            Vec3 haloColor, Vec3 bandDir,
            float bandWidth, float bandStr, float nebScale, float nebStr,
            float starScale, float starDens, float starBright, float haloStr,
            float meteorStr, float taiji, float mode) {

        /** 常规星空（无太极图案）。 */
        public Style(Vec3 voidA, Vec3 voidB,
                Vec3 nebA, Vec3 nebB, Vec3 nebC,
                Vec3 haloColor, Vec3 bandDir,
                float bandWidth, float bandStr, float nebScale, float nebStr,
                float starScale, float starDens, float starBright, float haloStr,
                float meteorStr) {
            this(voidA, voidB, nebA, nebB, nebC, haloColor, bandDir,
                    bandWidth, bandStr, nebScale, nebStr,
                    starScale, starDens, starBright, haloStr, meteorStr, 0.0F, 0.0F);
        }

        /** 带太极图案的星空。 */
        public Style(Vec3 voidA, Vec3 voidB,
                Vec3 nebA, Vec3 nebB, Vec3 nebC,
                Vec3 haloColor, Vec3 bandDir,
                float bandWidth, float bandStr, float nebScale, float nebStr,
                float starScale, float starDens, float starBright, float haloStr,
                float meteorStr, float taiji) {
            this(voidA, voidB, nebA, nebB, nebC, haloColor, bandDir,
                    bandWidth, bandStr, nebScale, nebStr,
                    starScale, starDens, starBright, haloStr, meteorStr, taiji, 0.0F);
        }
    }

    /** 该类型的程序化天空参数；{@link #NONE} 为 null。 */
    private final Style style;

    SkyboxType(Style style) {
        this.style = style;
    }

    /** 该类型的程序化天空参数；{@link #NONE} 返回 null。 */
    @Nullable
    public Style getStyle() {
        return style;
    }
}
