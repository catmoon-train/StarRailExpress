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

package org.agmas.noellesroles.client.screen;

import io.wifi.starrailexpress.client.gui.screen.MinigameUI;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import io.wifi.starrailexpress.client.ui.UiText;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import org.agmas.noellesroles.client.motion.ui.AnimatedScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.client.motion.Ease;
import org.agmas.noellesroles.client.motion.FloatTrack;
import org.agmas.noellesroles.client.motion.ui.UiFeedback;
import org.agmas.noellesroles.client.motion.ui.UiPanel;
import org.agmas.noellesroles.client.motion.ui.UiTimeline;
import org.agmas.noellesroles.client.motion.ui.UiTransform;
import org.agmas.noellesroles.packet.WeightliftingCompleteC2SPacket;
import org.agmas.noellesroles.packet.WeightliftingExitC2SPacket;
import org.lwjgl.glfw.GLFW;

/**
 * 举重小游戏界面：
 * <ul>
 *     <li>交替按下 A / D 键（或点击屏幕上的 A / D 按钮）举起杠铃。</li>
 *     <li>共 5 组，每组 8 次交替按键（总计 40 次），每次按键带 160ms 节拍间隔，正常完成约 10 秒。</li>
 *     <li>完成、按 ESC 关闭界面或按 Shift 时立刻退出并离开举重器材。</li>
 * </ul>
 */
public class WeightliftingMinigameScreen extends AnimatedScreen {
    private static final int W = 460;
    private static final int H = 310;
    private static final int HEADER_H = 30;
    private static final int KEY_W = 92, KEY_H = 44, KEY_Y = 204;

    private static final int TOTAL_REPS = 5;
    private static final int PRESSES_PER_REP = 8;
    private static final long MIN_PRESS_INTERVAL_MS = 160L;
    private static final long DECAY_DELAY_MS = 750L;

    private final BlockPos benchPos;
    private final boolean hasExerciseTask;

    private final UiFeedback keyA = new UiFeedback(), keyD = new UiFeedback();
    private UiFeedback heldKey;
    private int activeBorder;
    private final UiTimeline pulse = UiTimeline.color(new FloatTrack(0)
            .to(.35f, 1, Ease.SMOOTH).to(.7f, 0, Ease.SMOOTH),
            MinigameUI.GREEN, MinigameUI.TITLE, color -> activeBorder = color);

    private int successTicks = -1;
    private int completedReps;
    private float repProgress; // 0.0 -> 1.0 within current rep
    private float visualLift; // smoothly interpolated lift height
    private boolean expectD; // false = expect A, true = expect D
    private long startTimeMs;
    private long lastPressTimeMs;
    private int wrongFlashTicks;
    private int repFlashTicks;
    private boolean sentComplete;
    private boolean sentExit;

    public WeightliftingMinigameScreen(BlockPos benchPos, boolean hasExerciseTask) {
        super(Component.translatable("screen.noellesroles.weightlifting.title"), W, H);
        this.benchPos = benchPos;
        this.hasExerciseTask = hasExerciseTask;
    }

    @Override
    protected void init() {
        this.startTimeMs = System.currentTimeMillis();
        this.lastPressTimeMs = this.startTimeMs;
        heldKey = null;
    }

    private int left() {
        return (this.width - W) / 2;
    }

    private int top() {
        return (this.height - H) / 2;
    }

    private int keyX(boolean d) {
        return left() + W / 2 + (d ? 24 : -KEY_W - 24);
    }

    private boolean overKey(UiTransform.Point mouse, boolean d) {
        return mouse.inside(keyX(d), top() + KEY_Y, KEY_W, KEY_H);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void removed() {
        if (!this.sentComplete && !this.sentExit) {
            this.sentExit = true;
            ClientPlayNetworking.send(new WeightliftingExitC2SPacket(this.benchPos));
        }
        super.removed();
    }

    @Override
    public void tick() {
        if (this.wrongFlashTicks > 0) {
            this.wrongFlashTicks--;
        }
        if (this.repFlashTicks > 0) {
            this.repFlashTicks--;
        }
        if (this.successTicks >= 0) {
            this.successTicks++;
            if (this.successTicks > 16 && this.minecraft != null) {
                this.minecraft.setScreen(null);
            }
            return;
        }
        // 停顿超过 0.75 秒后，当前组的杠铃会缓慢下沉（不会掉已完成组数）
        long now = System.currentTimeMillis();
        if (this.repProgress > 0f && now - this.lastPressTimeMs > DECAY_DELAY_MS) {
            this.repProgress = Math.max(0f, this.repProgress - 0.018f);
        }
        float targetLift = this.repFlashTicks > 0 ? 1.0f : this.repProgress;
        this.visualLift += (targetLift - this.visualLift) * 0.35f;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE
                || keyCode == GLFW.GLFW_KEY_LEFT_SHIFT
                || keyCode == GLFW.GLFW_KEY_RIGHT_SHIFT) {
            this.onClose();
            return true;
        }
        if (this.successTicks >= 0) {
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_A) {
            handleInput(false);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_D) {
            handleInput(true);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && this.successTicks < 0) {
            var mouse = panel.local(mouseX, mouseY);
            boolean d = overKey(mouse, true);
            if (d || overKey(mouse, false)) {
                heldKey = d ? keyD : keyA;
                handleInput(d);
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0) heldKey = null;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    private void handleInput(boolean pressedD) {
        long now = System.currentTimeMillis();
        if (pressedD != this.expectD) {
            this.wrongFlashTicks = 6;
            playUiSound(SoundEvents.NOTE_BLOCK_BASS.value(), 0.45f, 0.7f);
            return;
        }
        if (now - this.lastPressTimeMs < MIN_PRESS_INTERVAL_MS) {
            return;
        }
        this.lastPressTimeMs = now;
        (pressedD ? keyD : keyA).hit();
        this.expectD = !this.expectD;
        this.repProgress += 1.0f / PRESSES_PER_REP;

        if (this.repProgress >= 0.999f) {
            this.completedReps++;
            this.repProgress = 0f;
            this.repFlashTicks = 8;
            if (this.completedReps >= TOTAL_REPS) {
                finishMinigame();
            } else {
                playUiSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.65f, 0.95f + this.completedReps * 0.08f);
            }
        } else {
            float pitch = 0.85f + this.repProgress * 0.55f;
            playUiSound(SoundEvents.UI_BUTTON_CLICK.value(), 0.5f, pitch);
        }
    }

    private void finishMinigame() {
        if (this.sentComplete) {
            return;
        }
        this.sentComplete = true;
        this.successTicks = 0;
        this.visualLift = 1.0f;
        playUiSound(SoundEvents.PLAYER_LEVELUP, 0.7f, 1.15f);
        ClientPlayNetworking.send(new WeightliftingCompleteC2SPacket(this.benchPos));
    }

    private void playUiSound(net.minecraft.sounds.SoundEvent sound, float volume, float pitch) {
        if (this.minecraft != null) {
            this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
        }
    }

    @Override
    protected void drawBackdrop(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        MinigameUI.dim(g, this.width, this.height);
        // 仅使用成功提示最后五刻退场，手动退出与发包不等待动画。
        if (successTicks >= 12 && !panel.reducedMotion()) panel.close();
    }

    @Override
    protected void drawPanel(GuiGraphics g, UiTransform.Point mouse, float partialTick) {
        int l = left();
        int t = top();
        MinigameUI.panel(g, l, t, l + W, t + H, HEADER_H);
        UiText.drawCentered(g, this.font, this.title, this.width / 2, t + 11, MinigameUI.TITLE);

        // 任务状态标签
        Component statusText = Component.translatable(this.hasExerciseTask
                ? "screen.noellesroles.weightlifting.status_task"
                : "screen.noellesroles.weightlifting.status_practice");
        int statusColor = this.hasExerciseTask ? MinigameUI.GOLD : MinigameUI.MUTED;
        UiText.drawCentered(g, this.font, statusText, this.width / 2, t + 39, statusColor);

        // 杠铃动画区（扁平暗底卡片 + 古铜/绿描边）
        int stageX1 = l + 34;
        int stageY1 = t + 56;
        int stageX2 = l + W - 34;
        int stageY2 = t + 184;
        UiSurface.card(g, stageX1, stageY1, stageX2 - stageX1, stageY2 - stageY1,
                MinigameUI.SUB_CARD, this.repFlashTicks > 0 ? MinigameUI.GREEN : MinigameUI.CARD_BORDER);

        renderBarbellStage(g, stageX1, stageY1, stageX2, stageY2);

        // 提示文字
        Component hint = Component.translatable("screen.noellesroles.weightlifting.hint");
        UiText.drawCentered(g, this.font, hint, this.width / 2, t + 190, MinigameUI.MUTED);

        // A / D 按键指示按钮
        pulse.loop(panel.reducedMotion() ? 0 : panel.seconds());
        renderKeyCap(g, mouse, false);
        renderKeyCap(g, mouse, true);

        // 总进度条与计时
        float totalProgress = this.successTicks >= 0
                ? 1.0f
                : Mth.clamp((this.completedReps + this.repProgress) / TOTAL_REPS, 0f, 1f);
        int barX = l + 40;
        int barY = t + 262;
        int barW = W - 80;
        MinigameUI.progressBar(g, barX, barY, barW, 15, totalProgress,
                this.successTicks >= 0 ? MinigameUI.GREEN : MinigameUI.GOLD);

        float elapsedSec = (System.currentTimeMillis() - this.startTimeMs) / 1000.0f;
        Component footer = Component.translatable("screen.noellesroles.weightlifting.progress",
                this.completedReps, TOTAL_REPS, String.format("%.1f", elapsedSec));
        UiText.drawCentered(g, this.font, footer, this.width / 2, t + 286, MinigameUI.BODY);

        if (this.successTicks >= 0) {
            UiSurface.card(g, l + 90, t + 102, W - 180, 48, SRETheme.SURFACE_TOP, MinigameUI.GREEN);
            UiText.drawCentered(g, this.font,
                    Component.translatable("screen.noellesroles.weightlifting.complete_banner"),
                    this.width / 2, t + 122, MinigameUI.GREEN);
        }
    }

    private void renderBarbellStage(GuiGraphics g, int x1, int y1, int x2, int y2) {
        int midX = (x1 + x2) / 2;
        int shakeX = !panel.reducedMotion() && wrongFlashTicks > 0 ? (wrongFlashTicks % 2 == 0 ? -4 : 4) : 0;

        // 地面线与卧推架立柱（古铜金属）
        int floorY = y2 - 14;
        g.fill(x1 + 18, floorY, x2 - 18, floorY + 2, MinigameUI.CARD_BORDER);
        g.fill(midX - 74, y1 + 18, midX - 66, floorY, MinigameUI.BORDER);
        g.fill(midX + 66, y1 + 18, midX + 74, floorY, MinigameUI.BORDER);
        // 顶格目标虚线
        int targetY = y1 + 28;
        int targetDashColor = MinigameUI.withAlpha(MinigameUI.GREEN, 0.5f);
        for (int sx = x1 + 32; sx < x2 - 32; sx += 12) {
            g.fill(sx, targetY, sx + 6, targetY + 1, targetDashColor);
        }

        // 杠铃当前高度（随 visualLift 从下往上抬起）
        int bottomY = floorY - 18;
        int barY = Math.round(Mth.lerp(this.visualLift, bottomY, targetY));

        // 杠铃杆
        int barColor = this.repFlashTicks > 0 ? MinigameUI.GREEN : 0xFFE0D5C2;
        g.fill(midX - 134 + shakeX, barY - 3, midX + 134 + shakeX, barY + 3, barColor);
        // 握把纹理
        g.fill(midX - 54 + shakeX, barY - 3, midX - 30 + shakeX, barY + 3, SRETheme.GOLD_DIM);
        g.fill(midX + 30 + shakeX, barY - 3, midX + 54 + shakeX, barY + 3, SRETheme.GOLD_DIM);

        // 左右配重片
        int plateColorOuter = 0xFF2E241C;
        int plateColorInner = 0xFF463520;
        int collarColor = MinigameUI.RED;
        // 左配重片
        MinigameUI.roundRect(g, midX - 124 + shakeX, barY - 24, midX - 108 + shakeX, barY + 24, 3, plateColorOuter);
        MinigameUI.roundRect(g, midX - 105 + shakeX, barY - 19, midX - 93 + shakeX, barY + 19, 2, plateColorInner);
        g.fill(midX - 92 + shakeX, barY - 6, midX - 86 + shakeX, barY + 6, collarColor);
        // 右配重片
        MinigameUI.roundRect(g, midX + 108 + shakeX, barY - 24, midX + 124 + shakeX, barY + 24, 3, plateColorOuter);
        MinigameUI.roundRect(g, midX + 93 + shakeX, barY - 19, midX + 105 + shakeX, barY + 19, 2, plateColorInner);
        g.fill(midX + 86 + shakeX, barY - 6, midX + 92 + shakeX, barY + 6, collarColor);

        // 组数指示点
        int dotStartX = midX - (TOTAL_REPS - 1) * 18 / 2;
        int dotY = y1 + 10;
        for (int i = 0; i < TOTAL_REPS; i++) {
            int dotColor = i < this.completedReps ? MinigameUI.GREEN
                    : (i == this.completedReps ? MinigameUI.GOLD : MinigameUI.CARD_BORDER);
            MinigameUI.filledCircle(g, dotStartX + i * 18, dotY, 4, dotColor);
        }
    }

    private void renderKeyCap(GuiGraphics g, UiTransform.Point mouse, boolean d) {
        int x = keyX(d), y = top() + KEY_Y;
        UiFeedback key = d ? keyD : keyA;
        boolean enabled = successTicks < 0;
        var state = panel.feedback(key, enabled && overKey(mouse, d), enabled && heldKey == key);
        boolean active = enabled && expectD == d;
        boolean wrong = wrongFlashTicks > 0 && !active;
        int bg = wrong ? 0xFF3D1E1C : active ? SRETheme.CARD_BG_HOVER
                : state.tint(MinigameUI.SUB_CARD, SRETheme.CARD_BG_HOVER);
        int border = wrong ? MinigameUI.RED : active ? activeBorder
                : state.tint(MinigameUI.CARD_BORDER, MinigameUI.GOLD);
        UiSurface.buttonCard(g, x, y, KEY_W, KEY_H, bg, border, active ? 1 : state.emphasis(),
                active || wrong || state.emphasis() > 0);

        // 只让字面下沉、回弹，外框与点击区域始终重合。
        int text = wrong ? MinigameUI.RED : active ? MinigameUI.TITLE : state.tint(MinigameUI.MUTED, MinigameUI.TITLE);
        int cx = x + KEY_W / 2, cy = y + KEY_H / 2;
        var label = UiTransform.around(cx, cy);
        if (!panel.reducedMotion()) {
            label = label.translate(0, 2 * state.press()).scale(1 + .1f * state.hover() + .25f * state.hit());
        }
        UiPanel.draw(g, label, () -> UiText.drawCentered(g, font, UiText.literal(d ? "D" : "A"), cx, cy - 4, text));
    }
}
