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

package io.wifi.starrailexpress.client.render.hud.stamina;

import org.agmas.noellesroles.Noellesroles;
import org.jetbrains.annotations.NotNull;

import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.api.ChargeableItemRegistry;
import io.wifi.starrailexpress.client.hud.TrainBottomHudLayout;
import io.wifi.starrailexpress.client.render.hud.stamina.utils.RedScreenRenderer;
import io.wifi.starrailexpress.util.ProgressProvider;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

public class StaminaDefaultRenderer {

    private static float chargeDisplayValue = 0f; // 蓄力状态条平滑显示值（逐帧过渡用）
    public static StaminaBarRenderer view = new StaminaBarRenderer();
    public static float offsetDelta = 0f;

    private static final ResourceLocation STAMINA_ICON = Noellesroles.id("stamina/stamina_icon");
    // 条宽 / 高度 / 图标尺寸统一由 TrainBottomHudLayout 提供，这里不再各写一份

    private static final long FLASH_DURATION_MS = 250L; // 闪光持续时间（毫秒）

    // 添加刀蓄满力的视觉效果相关变量
    private static boolean knifeFullyCharged = false;
    private static long flashStartTime = 0L; // 闪光开始时间（毫秒）

    public static void render(LocalPlayer player, ItemStack mainHandStack, GuiGraphics context, float delta,
            ProgressProvider staminaProvider,
            ProgressProvider itemChargeProvider, boolean isChargingWeapon) {
        float staminaPercent = -1;
        if (isChargingWeapon) {
            // 处理蓄力完成效果
            if (itemChargeProvider.getPercent() >= 1.0f && !knifeFullyCharged) { // 重用knifeFullyCharged变量作为通用蓄力完成标志
                knifeFullyCharged = true;
                flashStartTime = System.currentTimeMillis(); // 开始闪光效果
                RedScreenRenderer.screenRedEffectStartTime = System.currentTimeMillis(); // 触发屏幕红色效果
                // 调用蓄力完成回调
            } else if (itemChargeProvider.getPercent() < 1.0f) {
                knifeFullyCharged = false;
            }
            staminaPercent = itemChargeProvider.getPercent();
        } else {
            if (staminaProvider != null) {
                staminaPercent = staminaProvider.getPercent();
            }
        }
        if (staminaPercent < 0) // 无体力条时
            return;
        // 使用与TimeRenderer类似的颜色逻辑
        if (Math.abs(view.getTarget() - staminaPercent) > 0.1f) {
            offsetDelta = staminaPercent > view.getTarget() ? .6f : -.6f;
        }
        offsetDelta = Mth.lerp(delta / 16, offsetDelta, 0f);

        view.setTarget(staminaPercent);

        // 体力条颜色 - 黄色，低于1/5时变红
        boolean isLow = staminaPercent < 0.2f;
        int colour = isLow
                ? 0xFFFF5E5E // 亮红
                : 0xFFF7D560; // 亮金

        // 渲染体力条 - 位置由统一排版给出（物品栏上方，与地图状态条共用一根竖列）
        context.pose().pushPose();
        context.pose().translate(context.guiWidth() / 2f,
                TrainBottomHudLayout.barCenterY(context, TrainBottomHudLayout.staminaBarSlot()), 0);

        // 蓄力武器：应用"前慢后快"缓动曲线，并做逐帧平滑过渡
        if (isChargingWeapon) {
            float easedPercent = easeInCharge(staminaPercent);
            float displayValue;
            if (SREClientConfig.instance().disableStaminaBarSmoothing) {
                // 配置禁用平滑：直接显示缓动后的值
                displayValue = easedPercent;
                chargeDisplayValue = easedPercent;
            } else {
                // 逐帧向缓动目标平滑靠拢，消除按tick取值带来的阶梯跳变
                float lerpFactor = Mth.clamp(delta * 0.5f, 0f, 1f);
                chargeDisplayValue = Mth.lerp(lerpFactor, chargeDisplayValue, easedPercent);
                if (Math.abs(chargeDisplayValue - easedPercent) < 0.005f) {
                    chargeDisplayValue = easedPercent;
                }
                displayValue = chargeDisplayValue;
            }
            // 如果是刀且完全蓄力，则添加特殊效果
            if (ChargeableItemRegistry.hasSpecialVisualEffects(mainHandStack, player) && knifeFullyCharged
                    && isFlashActive()) {
                // 创建闪烁效果
                int flashColour = getFlashColor(); // 红白交替闪烁
                view.renderWithoutSmoothing(context, flashColour, displayValue, true);
            } else {
                view.renderWithoutSmoothing(context, colour, displayValue, isLow);
            }
        } else {
            view.render(context, colour, delta, isLow);
        }

        context.pose().popPose();

        // 绘制体力图标：默认只留 bar，按住 Shift 才显示图标
        if (!isChargingWeapon && TrainBottomHudLayout.showBarIcons()) {
            int iconX = TrainBottomHudLayout.barIconX(context);
            int iconY = TrainBottomHudLayout.barIconY(context, TrainBottomHudLayout.staminaBarSlot());
            TrainBottomHudLayout.drawBarIconBadge(context, STAMINA_ICON, iconX, iconY,
                    TrainBottomHudLayout.BAR_ICON_SIZE);
        }
    }

    public static void tick() {
        view.update();
        // 如果不在使用蓄力物品，重置蓄力状态
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null) {
            ItemStack mainHandStack = minecraft.player.getMainHandItem();
            // 检查是否不是蓄力物品
            if (!ChargeableItemRegistry.isChargeableStack(mainHandStack)) {
                knifeFullyCharged = false;
                flashStartTime = 0L;
                RedScreenRenderer.screenRedEffectStartTime = 0L;
                chargeDisplayValue = 0f; // 重置蓄力状态条平滑值，下次蓄力从 0 开始
            }
        }
    }

    /**
     * 蓄力状态条缓动曲线：前慢后快（二次缓入 ease-in）。
     * 输入为线性蓄力进度 0~1，输出为显示进度——前段增长慢、临近满蓄时加速冲满。
     */
    private static float easeInCharge(float t) {
        t = Mth.clamp(t, 0f, 1f);
        return t * t;
    }

    /**
     * 检查闪动效果是否仍然活跃
     */
    private static boolean isFlashActive() {
        if (flashStartTime == 0L) {
            return false;
        }
        long currentTime = System.currentTimeMillis();
        return (currentTime - flashStartTime) < FLASH_DURATION_MS;
    }

    /**
     * 获取当前闪动颜色
     */
    private static int getFlashColor() {
        if (flashStartTime == 0L) {
            return 0xFFFFFFFF; // 默认白色
        }
        long currentTime = System.currentTimeMillis();
        long elapsed = currentTime - flashStartTime;
        // 使用更长的周期让闪烁更明显
        long cycleDuration = 100L; // 100毫秒一个周期
        long cyclePosition = elapsed % cycleDuration;
        // 在周期的前半段显示红色，在后半段显示白色
        return (cyclePosition < cycleDuration / 2) ? 0xFFFF0000 : 0xFFFFFFFF;
    }

    public static class StaminaBarRenderer {
        private float target;
        private float currentValue;
        private float lastValue;

        public void setTarget(float target) {
            this.target = Mth.clamp(target, 0f, 1f);
        }

        public void update() {
            this.lastValue = this.currentValue;
            this.currentValue = Mth.lerp(0.15f, this.currentValue, this.target);
            if (Math.abs(this.currentValue - this.target) < 0.01f) {
                this.currentValue = this.target;
            }
        }

        public void render(@NotNull GuiGraphics context, int colour, float delta, boolean criticalPulse) {
            float value = Mth.lerp(delta, this.lastValue, this.currentValue);
            drawBar(context, colour, value, criticalPulse);
        }

        public void renderWithoutSmoothing(@NotNull GuiGraphics context, int colour, float value, boolean criticalPulse) {
            drawBar(context, colour, value, criticalPulse);
        }

        /** 统一黄铜槽底 + 双色渐变填充，尺寸统一取 {@link TrainBottomHudLayout}。 */
        private static void drawBar(@NotNull GuiGraphics context, int colour, float value, boolean criticalPulse) {
            int barWidth = TrainBottomHudLayout.BAR_WIDTH;
            int halfWidth = barWidth / 2;
            int top = -(TrainBottomHudLayout.BAR_HEIGHT / 2);
            int topCol = colour;
            int bottomCol = switch (colour) {
                case 0xFFF7D560 -> 0xFFD99B26;
                case 0xFFFF5E5E -> 0xFFC92A2A;
                case 0xFFFF0000 -> 0xFFB80000;
                case 0xFFFFFFFF -> 0xFFD8D8D8;
                default -> io.wifi.starrailexpress.client.ui.SRETheme.blendColors(colour, 0xFF000000, 0.25f);
            };
            TrainBottomHudLayout.drawStyledBar(context, -halfWidth, top, barWidth,
                    TrainBottomHudLayout.BAR_HEIGHT, value, topCol, bottomCol, criticalPulse);
        }

        public float getTarget() {
            return this.target;
        }
    }
}
