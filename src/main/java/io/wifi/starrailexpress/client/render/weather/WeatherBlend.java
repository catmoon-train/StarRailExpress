/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package io.wifi.starrailexpress.client.render.weather;

/**
 * 天气表现（雪/沙尘的粒子率、飘带层不透明度、列车震动幅度）共用的「室内/室外」过渡系数。
 *
 * <p>直接用布尔切换会让内外景的强度硬跳变，列车抖动、粒子密度、飘带层会同时闪一下。
 * 这里统一改用指数逼近（{@code 1 - exp(-dt / tau)}）：过渡时长与帧率、tick 抖动无关，
 * 卡顿时也不会突然跨一大步。相机每帧调用用秒为单位的重载，逐 tick 的粒子用 tick 为单位的重载。
 */
public final class WeatherBlend {
    /** 0 = 完全室内，1 = 完全室外（能看到天空）。 */
    private static float outdoor;

    private WeatherBlend() {
    }

    public static float outdoor() {
        return outdoor;
    }

    /** 室内强度：1 - 室外强度。 */
    public static float inside() {
        return 1.0F - outdoor;
    }

    public static void reset() {
        outdoor = 0.0F;
    }

    /** 逐 tick 调用：{@code transitionTicks} 为大致过渡时长（tick）。 */
    public static void tick(boolean isOutside, int transitionTicks) {
        float tau = Math.max(1.0F, (float) transitionTicks);
        outdoor = approachTicks(outdoor, isOutside ? 1.0F : 0.0F, tau);
    }

    /** 逐 tick 的指数逼近：一 tick 内走 {@code 1 - exp(-1/tau)}。 */
    public static float approachTicks(float current, float target, float tauTicks) {
        if (tauTicks <= 0.0F) {
            return target;
        }
        return settle(current, target, 1.0F - (float) Math.exp(-1.0D / tauTicks), 1.0E-4F);
    }

    /**
     * 逐帧的指数逼近。
     *
     * @param deltaSeconds 距上一次调用的秒数（调用方应钳到 0.25s 以内，避免卡顿后一步到位）
     * @param tauSeconds   时间常数，过渡时长约等于 3 × tau
     */
    public static float approachSeconds(float current, float target, float deltaSeconds, float tauSeconds) {
        if (tauSeconds <= 0.0F || deltaSeconds <= 0.0F) {
            return deltaSeconds <= 0.0F ? current : target;
        }
        return settle(current, target, 1.0F - (float) Math.exp(-deltaSeconds / tauSeconds), 1.0E-3F);
    }

    private static float settle(float current, float target, float factor, float epsilon) {
        float next = current + (target - current) * factor;
        return Math.abs(target - next) < epsilon ? target : next;
    }
}
