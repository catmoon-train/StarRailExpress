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

import io.wifi.starrailexpress.client.ui.UiText;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 任务点烹饪小游戏
 * 无时间限制，接住N个目标食材，食材使用原版材质图标
 */
public class CookingMinigameScreen extends Screen {

    private static final int PAN_WIDTH = 80;
    private static final int FOOD_SIZE = 24;
    private static final int TARGET_COUNT = 5;

    // 食材类型对应的 buff 纹理 (来自 noellesroles:textures/gui/cooking/buff{id}.png)
    private static final int[] FOOD_BUFF_IDS = { 1, 4, -1, 7, 6 };
    private static final int[] FOOD_COLORS = {
            MinigameUI.GREEN, MinigameUI.BLUE, MinigameUI.RED, MinigameUI.GOLD, 0xFFB078E0
    };

    private static final ResourceLocation PAN_TEXTURE = ResourceLocation.fromNamespaceAndPath(
            "noellesroles", "textures/gui/cooking/pan.png");

    private final Runnable onSuccess;
    private final Random rng = new Random();

    private ResourceLocation[] foodTextures;
    private float panX;
    private boolean movingLeft, movingRight;

    private final List<FoodItem> foods = new ArrayList<>();
    private int spawnTimer;

    private int targetType;
    private int caughtCount;
    private int spawnCount;
    private int uiTicks;

    public CookingMinigameScreen(BlockPos questPos, Runnable onSuccess) {
        super(Component.translatable("screen.starrailexpress.cooking_minigame"));
        this.onSuccess = onSuccess;
    }

    @Override
    protected void init() {
        super.init();
        panX = (this.width - PAN_WIDTH) / 2f;
        foods.clear();
        caughtCount = 0;
        spawnCount = 0;
        spawnTimer = 30;

        foodTextures = new ResourceLocation[FOOD_BUFF_IDS.length];
        for (int i = 0; i < FOOD_BUFF_IDS.length; i++) {
            foodTextures[i] = ResourceLocation.fromNamespaceAndPath(
                    "noellesroles", "textures/gui/cooking/buff" + FOOD_BUFF_IDS[i] + ".png");
        }
        pickTarget();
    }

    private void pickTarget() {
        targetType = rng.nextInt(foodTextures.length);
    }

    @Override
    public void tick() {
        super.tick();
        uiTicks++;
        if (foodTextures == null) return;
        if (movingLeft && panX > 0) panX -= 8;
        if (movingRight && panX + PAN_WIDTH < this.width) panX += 8;

        if (--spawnTimer <= 0) {
            spawnTimer = 18 + rng.nextInt(25);
            spawnCount++;
            int type;
            if (spawnCount % 5 == 0) {
                type = targetType;
            } else {
                type = rng.nextInt(foodTextures.length);
            }
            foods.add(new FoodItem(30 + rng.nextFloat() * (this.width - 60), -FOOD_SIZE, type));
        }

        for (FoodItem food : foods) food.y += 6.5f;

        List<FoodItem> toRemove = new ArrayList<>();
        for (FoodItem food : foods) {
            int panY = this.height - 42;
            if (food.y + FOOD_SIZE >= panY
                    && food.y + FOOD_SIZE <= panY + 20
                    && food.x + FOOD_SIZE > panX
                    && food.x < panX + PAN_WIDTH) {
                if (food.type == targetType) {
                    caughtCount++;
                    if (caughtCount >= TARGET_COUNT) {
                        onSuccess.run();
                        onClose();
                        return;
                    }
                }
                toRemove.add(food);
            } else if (food.y > this.height) {
                toRemove.add(food);
            }
        }
        foods.removeAll(toRemove);
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.render(guiGraphics, mouseX, mouseY, partialTick);

        if (foodTextures == null) return;

        // 顶部目标 HUD 卡片：目标图标 + 进度
        int cardW = 140;
        int cardH = FOOD_SIZE + 16;
        int cardX = this.width / 2 - cardW / 2;
        int cardY = 8;
        MinigameUI.panel(guiGraphics, cardX, cardY, cardX + cardW, cardY + cardH, 0);
        MinigameUI.subCard(guiGraphics, cardX + 6, cardY + 5, cardX + 6 + FOOD_SIZE + 6, cardY + 5 + FOOD_SIZE + 6);
        int iconX = cardX + 9;
        int iconY = cardY + 8;
        guiGraphics.blit(foodTextures[targetType], iconX, iconY, 0, 0, FOOD_SIZE, FOOD_SIZE, FOOD_SIZE, FOOD_SIZE);
        int textX = iconX + FOOD_SIZE + 9;
        UiText.draw(guiGraphics, this.font,
                Component.translatable("screen.starrailexpress.cooking_count", caughtCount, TARGET_COUNT),
                textX, iconY + 2, FOOD_COLORS[targetType]);
        MinigameUI.progressBar(guiGraphics, textX, iconY + 15, cardW - FOOD_SIZE - 26, 6,
                caughtCount / (float) TARGET_COUNT, FOOD_COLORS[targetType]);

        // 掉落食材
        for (FoodItem food : foods) {
            guiGraphics.blit(foodTextures[food.type],
                    (int) food.x, (int) food.y, 0, 0, FOOD_SIZE, FOOD_SIZE, FOOD_SIZE, FOOD_SIZE);
        }

        // 平底锅（带柔和黄铜接住高亮）
        int panY = this.height - 42;
        float glow = MinigameUI.pulse(uiTicks, 0.18f);
        MinigameUI.roundRect(guiGraphics, (int) panX, panY - 3, (int) panX + PAN_WIDTH, panY,
                2, MinigameUI.withAlpha(MinigameUI.AMBER, 0.25f + 0.2f * glow));
        guiGraphics.blit(PAN_TEXTURE, (int) panX, panY, 0, 0,
                PAN_WIDTH, 14, PAN_WIDTH, 14);

        // 操作提示
        UiText.drawCentered(guiGraphics, this.font,
                Component.translatable("screen.starrailexpress.cooking_hint"),
                this.width / 2, this.height - 15, MinigameUI.MUTED);
    }

    @Override
    public void renderBackground(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        MinigameUI.dim(guiGraphics, width, height);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) { onClose(); return true; }
        if (keyCode == GLFW.GLFW_KEY_A || keyCode == GLFW.GLFW_KEY_LEFT) { movingLeft = true; return true; }
        if (keyCode == GLFW.GLFW_KEY_D || keyCode == GLFW.GLFW_KEY_RIGHT) { movingRight = true; return true; }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_A || keyCode == GLFW.GLFW_KEY_LEFT) { movingLeft = false; return true; }
        if (keyCode == GLFW.GLFW_KEY_D || keyCode == GLFW.GLFW_KEY_RIGHT) { movingRight = false; return true; }
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean isPauseScreen() { return false; }

    private static class FoodItem {
        float x, y;
        int type;
        FoodItem(float x, float y, int type) { this.x = x; this.y = y; this.type = type; }
    }
}
