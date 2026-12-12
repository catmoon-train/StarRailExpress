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

import io.wifi.starrailexpress.client.gui.widget.SreButton;
import io.wifi.starrailexpress.client.ui.UiText;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.utils.MathProblemsManager;
import org.agmas.noellesroles.utils.MathProblemsManager.MathProblem;
import org.lwjgl.glfw.GLFW;

/**
 * 任务点数学题小游戏
 * 与习题集一致，算对5道题，算错跳过，错误超5次失败可重试
 */
public class MathMinigameScreen extends Screen {

    private static final int REQUIRED_CORRECT = 5;
    private static final int MAX_WRONG = 5;
    private static final int CARD_W = 276;
    private static final int CARD_H = 180;
    private static final int BUTTON_WIDTH = 104;
    private static final int BUTTON_HEIGHT = 20;

    private final Runnable onSuccess;
    private final MathProblemsManager manager = new MathProblemsManager();

    private int correctCount = 0;
    private int wrongCount = 0;
    private boolean failed = false;
    private MathProblem currentProblem;

    public MathMinigameScreen(BlockPos questPos, Runnable onSuccess) {
        super(Component.translatable("screen.math_solver.title"));
        this.onSuccess = onSuccess;
    }

    private int cardLeft() {
        return this.width / 2 - CARD_W / 2;
    }

    private int cardTop() {
        return this.height / 2 - CARD_H / 2;
    }

    @Override
    protected void init() {
        super.init();
        correctCount = 0;
        wrongCount = 0;
        failed = false;
        nextProblem();
    }

    private void restart() {
        correctCount = 0;
        wrongCount = 0;
        failed = false;
        nextProblem();
    }

    private void nextProblem() {
        if (correctCount >= REQUIRED_CORRECT) {
            onSuccess.run();
            onClose();
            return;
        }
        currentProblem = manager.generateProblem(2);
        rebuildButtons();
    }

    private void rebuildButtons() {
        clearWidgets();
        if (currentProblem == null || failed) return;

        int buttonX = this.width / 2;
        int buttonY = cardTop() + 88;
        var opts = currentProblem.getOptions();

        for (int i = 0; i < opts.size(); i++) {
            final int idx = i + 1;
            addRenderableWidget(SreButton.create(Component.literal(opts.get(i)), b -> onSelect(idx))
                    .bounds(buttonX + (i % 2 == 1 ? 8 : -BUTTON_WIDTH - 8),
                            buttonY + (BUTTON_HEIGHT + 6) * (i / 2),
                            BUTTON_WIDTH, BUTTON_HEIGHT)
                    .build());
        }
    }

    private void onSelect(int selectionIndex) {
        if (currentProblem == null || failed) return;
        if (currentProblem.getCorrectIndex() + 1 == selectionIndex) {
            correctCount++;
        } else {
            wrongCount++;
            if (wrongCount >= MAX_WRONG) {
                failed = true;
                showFailed();
                return;
            }
        }
        nextProblem();
    }

    private void showFailed() {
        clearWidgets();
        int cx = this.width / 2;
        int top = cardTop();

        addRenderableWidget(SreButton.create(
                Component.translatable("screen.math_solver.try_again"),
                b -> restart())
                .bounds(cx - BUTTON_WIDTH / 2, top + 86, BUTTON_WIDTH, BUTTON_HEIGHT)
                .build());

        addRenderableWidget(SreButton.create(
                Component.translatable("screen.math_solver.failed_close"),
                b -> onClose())
                .bounds(cx - BUTTON_WIDTH / 2, top + 114, BUTTON_WIDTH, BUTTON_HEIGHT)
                .build());
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.render(guiGraphics, mouseX, mouseY, partialTick);

        int cardX = cardLeft();
        int cardY = cardTop();
        UiText.drawCentered(guiGraphics, this.font, this.title, this.width / 2, cardY + 8, MinigameUI.TITLE);

        if (failed) {
            UiText.drawCentered(guiGraphics, this.font,
                    Component.translatable("screen.math_solver.failed"),
                    this.width / 2, cardY + 52, MinigameUI.RED);
        } else {
            if (currentProblem != null) {
                UiText.drawCentered(guiGraphics, this.font,
                        Component.literal(currentProblem.getQuestion()),
                        this.width / 2, cardY + 52, MinigameUI.TITLE);
            }
            MinigameUI.progressBar(guiGraphics, cardX + 18, cardY + 144, CARD_W - 36, 7,
                    correctCount / (float) REQUIRED_CORRECT, MinigameUI.GREEN);
            UiText.draw(guiGraphics, this.font,
                    Component.translatable("screen.starrailexpress.math_progress", correctCount, REQUIRED_CORRECT),
                    cardX + 18, cardY + 157, MinigameUI.GOLD);
            UiText.drawRight(guiGraphics, this.font,
                    Component.translatable("screen.starrailexpress.math_wrong", wrongCount, MAX_WRONG),
                    cardX + CARD_W - 18, cardY + 157, wrongCount > 0 ? MinigameUI.RED : MinigameUI.MUTED);
        }
    }

    @Override
    public void renderBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        int cardX = cardLeft();
        int cardY = cardTop();
        MinigameUI.panel(guiGraphics, cardX, cardY, cardX + CARD_W, cardY + CARD_H, 24);
        if (!failed) {
            MinigameUI.subCard(guiGraphics, cardX + 14, cardY + 34, cardX + CARD_W - 14, cardY + 78);
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) { onClose(); return true; }
        if (failed) return super.keyPressed(keyCode, scanCode, modifiers);
        return switch (keyCode) {
            case GLFW.GLFW_KEY_1 -> { onSelect(1); yield true; }
            case GLFW.GLFW_KEY_2 -> { onSelect(2); yield true; }
            case GLFW.GLFW_KEY_3 -> { onSelect(3); yield true; }
            case GLFW.GLFW_KEY_4 -> { onSelect(4); yield true; }
            default -> super.keyPressed(keyCode, scanCode, modifiers);
        };
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
