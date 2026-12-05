package org.agmas.noellesroles.game.roles.neutral.rival_blades.client;

import net.minecraft.util.Mth;

/**
 * 「对立双刀」翻滚表现曲线，与「回声站」的 {@code EchoRollAnim} 保持一致：
 * <ul>
 * <li>{@link #turn(float)} 整周前滚（360°），用 smoothstep 让起势与收势更顺；</li>
 * <li>{@link #curl(float)} 起落收身（收臂屈膝），两端为 0，动作结束不会残留姿势；</li>
 * <li>{@link #cameraDrop(float)} 本机翻滚时镜头轻微下沉再抬起，制造「翻身」体感；</li>
 * <li>{@link #cameraTilt(float)} 沿翻滚方向的轻微侧倾，强化位移方向感。</li>
 * </ul>
 * 所有方法都对输入做钳制，非法进度一律回落到 0。
 */
public final class RivalBladeRollAnim {
    private RivalBladeRollAnim() {
    }

    /** 收身强度（0~1），两端归零。 */
    public static float curl(float progress) {
        return Mth.sin((float) (Math.PI * clamp(progress)));
    }

    /** 绕体旋转角度（0~360）。 */
    public static float turn(float progress) {
        float p = clamp(progress);
        return 360.0F * p * p * (3.0F - 2.0F * p);
    }

    /**
     * 本机镜头下沉量（单位：格）。
     *
     * <p>回声站刻意不转动第一人称镜头以免眩晕，这里同样只用「下沉 + 轻微后拉」表达翻身，
     * 翻滚全程不大于 0.35 格，不会让准星飘出屏幕中心太多。</p>
     */
    public static float cameraDrop(float progress) {
        return -0.35F * curl(progress);
    }

    /** 本机镜头侧倾角度（度），配合翻滚方向让位移更有指向感。 */
    public static float cameraTilt(float progress) {
        return 8.0F * curl(progress);
    }

    /** 第一人称收手用的屈身量（0~1）。 */
    public static float handRetract(float progress) {
        return curl(progress);
    }

    private static float clamp(float value) {
        return Float.isFinite(value) ? Mth.clamp(value, 0.0F, 1.0F) : 0.0F;
    }
}
