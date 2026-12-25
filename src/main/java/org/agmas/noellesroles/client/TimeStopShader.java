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

package org.agmas.noellesroles.client;

import io.wifi.starrailexpress.client.PostProcessor;
import io.wifi.starrailexpress.client.post.ShaderRegistry.Program;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import org.agmas.noellesroles.init.ModEffects;

import java.util.function.BooleanSupplier;

public class TimeStopShader {
    public static TimeStopShader instance = new TimeStopShader();
    private PostProcessor m_post;

    // 时间停止状态
    private float timeStopProgress = 0.0f; // 时间停止动画强度 (0~1)，仅前 1.5 秒有效
    private float stopAmount = 0.0f; // 时间停止灰白程度 (0~1)
    private float totalTime = 0.0f; // 累计时间，用于着色器脉动
    private float effectStartTime = 0; // 本次效果开始时的 totalTime

    // 黑屏状态
    private float blackScreenStrength = 0.0f; // 黑屏强度 (0~1)
    @SuppressWarnings("unused")
    private boolean hasBlackMonitorEffect = false;// 是否有黑屏监控效果

    // 水墨风状态
    private float inkStrength = 0.0f; // 水墨风强度 (0~1)

    // 时间回溯恍惚滤镜强度 (0~1)
    private float rewindStrength = 0.0f;

    // 怀旧者里世界灰白滤镜强度 (0~1)
    private float nostalgistGray = 0.0f;

    // 上一次的状态（用于检测效果开始或刷新）
    private boolean lastHasTimeStop = false;
    private int lastDuration = 0;

    private boolean lastHasBlackMonitor = false; // 上一次是否有黑屏监控效果
    private boolean mirrorBlack = false;

    // 常量
    private static final float ANIMATION_DURATION = 1.95f; // 动画总时长（秒），延长 30%
    private static final float RECOVER_ADVANCE = 1.4f; // 提前恢复时间（秒），加快 30%
    private static final float STOP_TRANSITION_SPEED = 0.4f; // stopAmount 过渡速度，加快 30%

    // 水墨风淡入淡出速度
    private static final float INK_FADE_IN_SPEED = 0.03f;
    private static final float INK_FADE_OUT_SPEED = 0.05f;

    public void initPostProcessor() {
        if (m_post != null)
            return;
        m_post = new PostProcessor();
        initSanityPostProcess();
    }

    public void resize(int w, int h) {
        if (m_post == null)
            return;
        m_post.resize(w, h);
    }

    private boolean processPlayer(LocalPlayer player, BooleanSupplier action) {
        return player != null && action.getAsBoolean();
    }

    private void initSanityPostProcess() {
        Minecraft mc = Minecraft.getInstance();

        // 时间停止着色器
        m_post.addLazySinglePassEntry(Program.TIMESTOP.path,
                () -> mc.player != null && (mc.player.hasEffect(ModEffects.TIME_STOP)
                        || mc.player.hasEffect(ModEffects.TIME_STOP_FILTER)
                        || timeStopProgress > 0.01f || stopAmount > 0.01f),
                null,
                pass -> processPlayer(mc.player, () -> {
            // 真·时停 或 纯视觉的时停滤镜（滞时鬼回溯）任一存在都渲染同款灰白滤镜
            if (!mc.player.hasEffect(ModEffects.TIME_STOP) && !mc.player.hasEffect(ModEffects.TIME_STOP_FILTER))
                return false;
            var effect = pass.getEffect();
            if (effect == null)
                return false;

            // 更新时间（近似 60fps）
            totalTime += 0.016f;

            MobEffectInstance timeStopEffect = mc.player.getEffect(ModEffects.TIME_STOP);
            if (timeStopEffect == null) {
                timeStopEffect = mc.player.getEffect(ModEffects.TIME_STOP_FILTER);
            }
            boolean hasTimeStop = timeStopEffect != null;
            int currentDuration = hasTimeStop ? timeStopEffect.getDuration() : 0;

            // 检测效果开始或刷新：从无到有，或持续时间增加（例如药水刷新）
            boolean effectStarted = false;
            if (hasTimeStop) {
                if (!lastHasTimeStop) {
                    effectStarted = true;
                } else if (currentDuration > lastDuration) {
                    effectStarted = true;
                }
            }

            if (effectStarted) {
                effectStartTime = totalTime; // 重置动画开始时间
            }

            lastHasTimeStop = hasTimeStop;
            lastDuration = currentDuration;

            // 效果已持续时间（秒）
            float effectTime = hasTimeStop ? totalTime - effectStartTime : 0.0f;

            // ========== 1. 计算动画强度 timeStopProgress ==========
            if (hasTimeStop && effectTime < ANIMATION_DURATION) {
                // 分段：0-0.65s 上升，0.65-1.3s 保持，1.3-1.95s 下降（延长 30%）
                if (effectTime < 0.65f) {
                    timeStopProgress = (effectTime / 0.65f) * 0.7f; // 0 → 0.7（幅度减少 30%）
                } else if (effectTime < 1.3f) {
                    timeStopProgress = 0.7f; // 保持 0.7
                } else {
                    timeStopProgress = 0.7f - (effectTime - 1.3f) / 0.65f * 0.7f; // 0.7 → 0
                }
                timeStopProgress = Mth.clamp(timeStopProgress, 0.0f, 1.0f);
            } else {
                timeStopProgress = 0.0f;
            }

            // ========== 2. 计算灰白目标值 stopAmount ==========
            float targetStop = 0.0f;
            if (hasTimeStop) {
                if (currentDuration == -1) { // 无限效果
                    targetStop = 1.0f;
                } else {
                    float remainingSec = currentDuration / 20.0f;
                    if (remainingSec <= RECOVER_ADVANCE) {
                        // 剩余 ≤ 2 秒，线性减小
                        targetStop = Math.max(0.0f, remainingSec / RECOVER_ADVANCE);
                    } else {
                        targetStop = 1.0f; // 保持灰白
                    }
                }
            }
            // 平滑过渡（加快速度）
            stopAmount += (targetStop - stopAmount) * STOP_TRANSITION_SPEED;
            stopAmount = Mth.clamp(stopAmount, 0.0f, 1.0f);

            // ========== 3. 设置 Uniform 参数 ==========
            var timeProgressUniform = effect.safeGetUniform("TimeProgress");
            if (timeProgressUniform != null) {
                timeProgressUniform.set(timeStopProgress);
            }

            var stopAmountUniform = effect.safeGetUniform("StopAmount");
            if (stopAmountUniform != null) {
                stopAmountUniform.set(stopAmount);
            }

            var timeTotalUniform = effect.safeGetUniform("TimeTotal");
            if (timeTotalUniform != null) {
                timeTotalUniform.set(totalTime);
            }

            var effectTimeUniform = effect.safeGetUniform("EffectTime");
            if (effectTimeUniform != null) {
                effectTimeUniform.set(effectTime);
            }

            // 只要动画或灰白还可见，就继续渲染
            return timeStopProgress > 0.01f || stopAmount > 0.01f;
        }));

        // 黑屏监控着色器
        m_post.addLazySinglePassEntry(Program.BLACK.path,
                () -> mc.player != null && (mc.player.hasEffect(ModEffects.BLACK_MONITOR)
                        || MirrorReunionSceneManager.INSTANCE.wantsBlackMonitor()
                        || blackScreenStrength > 0.01f),
                null,
                pass -> processPlayer(mc.player, () -> {
            boolean want = mc.player.hasEffect(ModEffects.BLACK_MONITOR)
                    || MirrorReunionSceneManager.INSTANCE.wantsBlackMonitor();
            if (MirrorReunionSceneManager.INSTANCE.wantsBlackMonitor()) {
                mirrorBlack = true;
            }
            if (!want) {
                float step = mirrorBlack ? 0.01f : 0.05f;
                if (blackScreenStrength > 0) {
                    blackScreenStrength = Math.max(0, blackScreenStrength - step);
                }
                if (blackScreenStrength <= 0.01f) {
                    mirrorBlack = false;
                    lastHasBlackMonitor = false;
                    return false;
                }
                var fading = pass.getEffect();
                if (fading != null) {
                    var blackStrengthUniform = fading.safeGetUniform("BlackStrength");
                    if (blackStrengthUniform != null) {
                        blackStrengthUniform.set(blackScreenStrength);
                    }
                }
                return true;
            }

            var effect = pass.getEffect();
            if (effect == null)
                return false;

            boolean effectStarted = !lastHasBlackMonitor;
            lastHasBlackMonitor = true;

            if (effectStarted) {
                blackScreenStrength = 0.0f;
            }

            if (blackScreenStrength < 1.0f) {
                blackScreenStrength += 0.02f;
                blackScreenStrength = Math.min(1.0f, blackScreenStrength);
            }

            var blackStrengthUniform = effect.safeGetUniform("BlackStrength");
            if (blackStrengthUniform != null) {
                blackStrengthUniform.set(blackScreenStrength);
            }

            var timeUniform = effect.safeGetUniform("Time");
            if (timeUniform != null) {
                timeUniform.set(totalTime);
            }

            return blackScreenStrength > 0.01f;
        }));

        // 黑白滤镜：按药水效果判定，持有该效果的玩家都会看到黑白画面
        m_post.addLazySinglePassEntry(Program.MONOKUMA_INK.path,
                () -> mc.player != null && (mc.player.hasEffect(ModEffects.MONOKUMA_INK_FILTER) || inkStrength > 0.01f),
                null,
                pass -> processPlayer(mc.player, () -> {
            if (mc.player == null)
                return false;

            totalTime += 0.016f;

            // 客户端只按效果判定，不判断职业：有没有这个效果决定是否显示黑白滤镜。
            boolean isActive = mc.player.hasEffect(ModEffects.MONOKUMA_INK_FILTER);

            if (isActive) {
                inkStrength = Math.min(1.0f, inkStrength + INK_FADE_IN_SPEED);
            } else {
                inkStrength = Math.max(0.0f, inkStrength - INK_FADE_OUT_SPEED);
            }

            if (inkStrength <= 0.01f)
                return false;

            var effect = pass.getEffect();
            if (effect == null)
                return false;

            var strengthUniform = effect.safeGetUniform("Strength");
            if (strengthUniform != null) {
                strengthUniform.set(inkStrength);
            }

            var timeUniform = effect.safeGetUniform("Time");
            if (timeUniform != null) {
                timeUniform.set(totalTime);
            }

            return true;
        }));

        // 时间回溯恍惚滤镜（滞时鬼回溯时全场触发）
        m_post.addLazySinglePassEntry(Program.TIME_REWIND.path,
                () -> mc.player != null && (TimeRewindClientEffect.isActive()
                        || mc.player.hasEffect(ModEffects.TIME_REWIND_DAZE)
                        || rewindStrength > 0.01f),
                null,
                pass -> processPlayer(mc.player, () -> {
            if (mc.player == null)
                return false;

            totalTime += 0.016f;

            boolean packetActive = TimeRewindClientEffect.isActive();
            boolean isActive = packetActive || mc.player.hasEffect(ModEffects.TIME_REWIND_DAZE);
            if (packetActive) {
                // 真正的回溯由服务器发包驱动；不依赖药水同步，单人回溯也能看到特效。
                rewindStrength = TimeRewindClientEffect.strength(0.0f);
            } else if (isActive) {
                rewindStrength = Math.min(1.0f, rewindStrength + 0.08f); // 快速淡入
            } else {
                rewindStrength = Math.max(0.0f, rewindStrength - 0.04f); // 缓慢淡出
            }
            if (rewindStrength <= 0.01f)
                return false;

            var effect = pass.getEffect();
            if (effect == null)
                return false;

            var strengthUniform = effect.safeGetUniform("Strength");
            if (strengthUniform != null) {
                strengthUniform.set(rewindStrength);
            }
            var timeUniform = effect.safeGetUniform("Time");
            if (timeUniform != null) {
                timeUniform.set(totalTime);
            }
            return true;
        }));

        // 怀旧者里世界灰白滤镜（由 NOSTALGIST_BACKWORLD 药水效果驱动的独立着色器）
        m_post.addLazySinglePassEntry(Program.NOSTALGIST_GRAY.path,
                () -> mc.player != null && (mc.player.hasEffect(ModEffects.NOSTALGIST_BACKWORLD)
                        || YouluFreeCamClient.isActive()
                        || nostalgistGray > 0.01f),
                null,
                pass -> processPlayer(mc.player, () -> {
            totalTime += 0.016f;

            boolean active = mc.player.hasEffect(ModEffects.NOSTALGIST_BACKWORLD) || YouluFreeCamClient.isActive();
            if (active) {
                nostalgistGray = Math.min(1.0f, nostalgistGray + 0.05f);
            } else {
                nostalgistGray = Math.max(0.0f, nostalgistGray - 0.08f);
            }
            if (nostalgistGray <= 0.01f)
                return false;

            var effect = pass.getEffect();
            if (effect == null)
                return false;

            var strengthUniform = effect.safeGetUniform("Strength");
            if (strengthUniform != null) {
                strengthUniform.set(nostalgistGray);
            }
            var timeTotalUniform = effect.safeGetUniform("TimeTotal");
            if (timeTotalUniform != null) {
                timeTotalUniform.set(totalTime);
            }
            return true;
        }));
    }

    public boolean renderPostProcess(float partialTicks) {
        initPostProcessor();
        if (m_post == null)
            return false;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && (mc.player.hasEffect(ModEffects.BLACK_MONITOR)
                || MirrorReunionSceneManager.INSTANCE.wantsBlackMonitor()
                || blackScreenStrength > 0.01f)) {
            return m_post.renderAndReportAllowCreative(partialTicks);
        }
        return m_post.renderAndReport(partialTicks);
    }

    public void clearPostProcessor() {
        if (m_post != null) {
            m_post.close();
        }
    }

    public void reset() {
        timeStopProgress = 0.0f;
        stopAmount = 0.0f;
        totalTime = 0.0f;
        effectStartTime = 0;
        lastHasTimeStop = false;
        lastDuration = 0;
        blackScreenStrength = 0.0f;
        hasBlackMonitorEffect = false;
        lastHasBlackMonitor = false;
        mirrorBlack = false;
        inkStrength = 0.0f;
        rewindStrength = 0.0f;
        nostalgistGray = 0.0f;
    }

    public void forceStart() {
        // 仅用于测试
    }

    public void forceStop() {
        // 仅用于测试
    }
}
