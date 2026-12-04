package org.agmas.noellesroles.game.roles.neutral.rival_blades.client;

import io.wifi.starrailexpress.client.StaminaRenderer;

/**
 * 「对立双刀」受击 / 振刀 / 决胜的画面反馈入口。
 *
 * <p>统一复用护盾破损那套 {@code RedScreenRenderer}：四条边逐列 / 逐行渐变叠加，边缘最浓、向屏幕中心
 * 自然散开，而不是一整块矩形蒙版。颜色取 <b>0xRRGGBB</b>（不带 alpha），透明度与时长由调用方给出。</p>
 */
final class ScreenEdgeFeedback {
    private ScreenEdgeFeedback() {
    }

    /**
     * 触发一次屏幕边缘泛光。
     *
     * @param rgb        颜色 0xRRGGBB
     * @param durationMs 持续时间（毫秒）
     * @param intensity  起始强度 0~1
     */
    static void flash(int rgb, long durationMs, float intensity) {
        StaminaRenderer.triggerScreenEdgeEffect(rgb & 0xFFFFFF, Math.max(80L, durationMs),
                Math.max(0.0F, Math.min(1.0F, intensity)));
    }
}
