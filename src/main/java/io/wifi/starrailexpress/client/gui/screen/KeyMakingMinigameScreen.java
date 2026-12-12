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

package io.wifi.starrailexpress.client.gui.screen;

import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import io.wifi.starrailexpress.client.ui.UiText;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.Random;

/**
 * 任务点判定
 * 参考锁匠的配钥匙游戏，仅保留游戏内容
 * 判定成功所需次数固定为5，失败后无惩罚
 */
public class KeyMakingMinigameScreen extends Screen {

    private static final int REQUIRED_HITS = 5;
    private static final float ZONE_HALF_WIDTH = 0.14f;
    private static final float MARKER_SPEED = 0.045f;

    private final Runnable onSuccess;
    private final Random rng = new Random();

    private static final int INTRO_TICKS = 7;

    private int hitCount = 0;
    private float markerPos = 0f;
    private float markerVelocity = MARKER_SPEED;
    private float targetCenter = 0.5f;
    private int uiTicks = 0;
    private int introTicks = 0;
    private int flashTicks = 0;

    public KeyMakingMinigameScreen(BlockPos questPos, Runnable onSuccess) {
        super(Component.translatable("screen.starrailexpress.key_making_minigame"));
        this.onSuccess = onSuccess;
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override
    protected void init() {
        super.init();
        hitCount = 0;
        markerPos = 0f;
        markerVelocity = MARKER_SPEED;
        introTicks = 0;
        flashTicks = 0;
        randomizeTarget();
    }

    @Override
    public void tick() {
        super.tick();
        uiTicks++;
        if (introTicks < INTRO_TICKS) introTicks++;
        if (flashTicks > 0) flashTicks--;
        markerPos += markerVelocity;
        if (markerPos >= 1f) {
            markerPos = 1f;
            markerVelocity = -Math.abs(markerVelocity);
        } else if (markerPos <= 0f) {
            markerPos = 0f;
            markerVelocity = Math.abs(markerVelocity);
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_SPACE) {
            float distance = Math.abs(markerPos - targetCenter);
            if (distance <= ZONE_HALF_WIDTH) {
                hitCount++;
                flashTicks = 6;
                if (hitCount >= REQUIRED_HITS) {
                    onSuccess.run();
                    onClose();
                    return true;
                }
            }
            randomizeTarget();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void randomizeTarget() {
        targetCenter = 0.15f + rng.nextFloat() * 0.70f;
    }

    @Override
    public void renderBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        // 透明背景
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.render(guiGraphics, mouseX, mouseY, partialTick);

        int centerX = this.width / 2;
        int centerY = this.height / 2;
        int panelLeft = centerX - 165;
        int panelRight = centerX + 165;
        int panelTop = centerY - 85;
        int panelBottom = centerY + 85;

        // 入场弹出动画
        float intro = MinigameUI.easeOut((introTicks + partialTick) / INTRO_TICKS);
        float scale = 0.82f + 0.18f * intro;
        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(centerX, centerY, 0);
        guiGraphics.pose().scale(scale, scale, 1f);
        guiGraphics.pose().translate(-centerX, -centerY, 0);

        MinigameUI.panel(guiGraphics, panelLeft, panelTop, panelRight, panelBottom, 22);
        UiText.drawCentered(guiGraphics, this.font, this.title, centerX, panelTop + 7, MinigameUI.TITLE);
        UiText.drawCentered(guiGraphics, this.font,
                Component.translatable("screen.starrailexpress.key_making_progress", hitCount, REQUIRED_HITS),
                centerX, centerY - 40, MinigameUI.BODY);

        int barWidth = 230;
        int barHeight = 12;
        int barX = centerX - barWidth / 2;
        int barY = centerY - 6;

        MinigameUI.subCard(guiGraphics, barX - 3, barY - 3, barX + barWidth + 3, barY + barHeight + 3);
        UiSurface.roundRect(guiGraphics, barX, barY, barX + barWidth, barY + barHeight,
                UiSurface.RADIUS_ROW, SRETheme.SCREEN_BOTTOM);

        // 命中区：成功瞬间高亮闪一下，平时轻微呼吸
        float zoneGlow = flashTicks > 0 ? 1f : 0.65f + 0.25f * MinigameUI.pulse(uiTicks, 0.2f);
        int zoneStart = barX + Math.round((targetCenter - ZONE_HALF_WIDTH) * barWidth);
        int zoneEnd = barX + Math.round((targetCenter + ZONE_HALF_WIDTH) * barWidth);
        MinigameUI.roundRect(guiGraphics, zoneStart, barY, zoneEnd, barY + barHeight,
                UiSurface.RADIUS_ROW, MinigameUI.withAlpha(MinigameUI.GREEN, zoneGlow));

        // 指针 + 发光头
        int markerX = barX + Math.round(markerPos * barWidth);
        MinigameUI.filledCircle(guiGraphics, markerX, barY - 9, 4, MinigameUI.withAlpha(MinigameUI.RED, 0.35f));
        guiGraphics.fill(markerX - 1, barY - 7, markerX + 1, barY + barHeight + 6, MinigameUI.RED);
        MinigameUI.filledCircle(guiGraphics, markerX, barY - 8, 3, MinigameUI.RED);

        // 进度圆点指示
        int dotStartX = centerX - (REQUIRED_HITS - 1) * 14 / 2;
        int dotY = centerY + 20;
        for (int i = 0; i < REQUIRED_HITS; i++) {
            int dotColor = i < hitCount ? MinigameUI.GREEN
                    : (i == hitCount ? MinigameUI.GOLD : MinigameUI.CARD_BORDER);
            MinigameUI.filledCircle(guiGraphics, dotStartX + i * 14, dotY, 3, dotColor);
        }

        UiText.drawCentered(guiGraphics, this.font,
                Component.translatable("screen.starrailexpress.key_making_hint"),
                centerX, centerY + 38, MinigameUI.MUTED);
        guiGraphics.pose().popPose();
    }
}
