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

package pro.fazeclan.river.stupid_express.client.modifier.split_personality;

import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.player.Player;
import pro.fazeclan.river.stupid_express.client.gui.widget.SplitPersonalityChoiceWidget;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SplitPersonalityComponent;

/**
 * 双重人格（modifier）背包界面扩展：在背包界面（{@link LimitedInventoryScreen}）显示
 * "献祭/背叛"选择按钮与提示文本。
 *
 * <p>当当前职业也拥有页面技能选人控件时，自动停靠到居中快捷栏右侧的独立黄铜卡片中，避免任何重叠。
 */
public final class SplitPersonalityInventoryScreenExtension {

    public static final SplitPersonalityInventoryScreenExtension INSTANCE = new SplitPersonalityInventoryScreenExtension();

    private Button sacrificeButton;
    private Button betrayButton;
    private Button hiddenButton;

    private SplitPersonalityComponent component;
    private boolean hiddenText = false;

    private SplitPersonalityInventoryScreenExtension() {
    }

    /** {@code init()} 开头：创建双重人格选择按钮。 */
    public void onInit(LimitedInventoryScreen screen) {
        Player player = screen.player;
        this.component = SplitPersonalityComponent.KEY.get(player);

        if (component != null && component.getMainPersonality() != null && component.getSecondPersonality() != null
                && !component.isDeath()) {
            SplitPersonalityChoiceWidget widgetFactory = new SplitPersonalityChoiceWidget(player);

            this.sacrificeButton = widgetFactory.createSacrificeButton(0, 0);
            this.betrayButton = widgetFactory.createBetrayButton(0, 0);
            this.hiddenButton = Button
                    .builder(Component.translatable("hud.stupid_express.split_personality.hidden"), (b) -> {
                        this.hiddenText = true;
                        this.betrayButton.visible = false;
                        this.sacrificeButton.visible = false;
                        this.hiddenButton.visible = false;
                    }).bounds(0, 0, 100, 20).build();

            layoutButtons(screen);
            screen.addRoleWidget(this.sacrificeButton);
            screen.addRoleWidget(this.betrayButton);
            screen.addRoleWidget(this.hiddenButton);
        }
    }

    private void layoutButtons(LimitedInventoryScreen screen) {
        if (this.sacrificeButton == null || this.betrayButton == null || this.hiddenButton == null) {
            return;
        }
        if (this.hiddenText) {
            this.sacrificeButton.visible = false;
            this.betrayButton.visible = false;
            this.hiddenButton.visible = false;
            return;
        }
        if (screen.hasRoleExtension()) {
            // 有职业技能选人控件时停靠在居中快捷栏右侧
            int panelX = Math.min(screen.width - 114, screen.width / 2 + 96);
            int panelY = Math.max(40, screen.height / 2 - 44);
            this.sacrificeButton.setPosition(panelX + 6, panelY + 28);
            this.betrayButton.setPosition(panelX + 6, panelY + 51);
            this.hiddenButton.setPosition(panelX + 6, panelY + 86);
        } else {
            int buttonX = screen.width / 2 - 104;
            int buttonY = screen.height / 2 + 60;
            this.sacrificeButton.setPosition(buttonX, buttonY);
            this.betrayButton.setPosition(buttonX + 108, buttonY);
            this.hiddenButton.setPosition(screen.width / 2 - 50, buttonY + 42);
        }
    }

    /** {@code render()} 末尾：显示选择提示文本与当前选择状态。 */
    public void onRenderTail(LimitedInventoryScreen screen, GuiGraphics guiGraphics, int mouseX, int mouseY,
            float delta) {
        if (this.hiddenText)
            return;
        Player player = screen.player;
        if (component == null) {
            component = SplitPersonalityComponent.KEY.get(player);
        }

        if (component != null && component.getMainPersonality() != null && !component.isDeath()) {
            layoutButtons(screen);
            Minecraft client = Minecraft.getInstance();
            MutableComponent titleText = Component
                    .translatable("screen.stupid_express.split_personality.inventory.choice.title")
                    .withStyle(ChatFormatting.GOLD);
            MutableComponent currentChoice = currentChoiceComponent();

            if (screen.hasRoleExtension()) {
                int panelX = Math.min(screen.width - 114, screen.width / 2 + 96);
                int panelY = Math.max(40, screen.height / 2 - 44);
                int panelW = 112;
                int panelH = 112;
                UiSurface.card(guiGraphics, panelX, panelY, panelW, panelH,
                        SRETheme.withAlpha(SRETheme.SURFACE_TOP, 0xD8), SRETheme.BORDER, UiSurface.RADIUS_CARD);
                guiGraphics.fill(panelX + 1, panelY + 3, panelX + 3, panelY + panelH - 3, SRETheme.GOLD);
                guiGraphics.drawCenteredString(client.font, titleText, panelX + panelW / 2, panelY + 8, SRETheme.GOLD);
                guiGraphics.fill(panelX + 6, panelY + 21, panelX + panelW - 6, panelY + 22, SRETheme.ROW_SEPARATOR);
                guiGraphics.drawCenteredString(client.font, currentChoice, panelX + panelW / 2, panelY + 74, 0xFFFFFF);
            } else {
                int centerX = screen.width / 2;
                int centerY = screen.height / 2;
                UiSurface.card(guiGraphics, centerX - 114, centerY + 24, 228, 104,
                        SRETheme.withAlpha(SRETheme.SURFACE_TOP, 0xC8), SRETheme.BORDER, UiSurface.RADIUS_CARD);
                guiGraphics.drawCenteredString(client.font, titleText, centerX, centerY + 30, 0xFFFF00);

                MutableComponent hintText = Component.translatable("or_2_argu",
                        Component.translatable("hud.stupid_express.split_personality.sacrifice")
                                .withStyle(ChatFormatting.GREEN),
                        Component.translatable("hud.stupid_express.split_personality.betray")
                                .withStyle(ChatFormatting.GOLD))
                        .withStyle(ChatFormatting.GRAY);
                guiGraphics.drawCenteredString(client.font, hintText, centerX, centerY + 45, 0xAAAAAA);
                guiGraphics.drawCenteredString(client.font, currentChoice, centerX, centerY + 84, 0xFFFFFF);
            }
        }
    }

    private MutableComponent currentChoiceComponent() {
        boolean isSacrifice = component.isMainPersonality()
                ? component.getMainPersonalityChoice() == SplitPersonalityComponent.ChoiceType.SACRIFICE
                : component.getSecondPersonalityChoice() == SplitPersonalityComponent.ChoiceType.SACRIFICE;
        return isSacrifice
                ? Component.translatable("hud.stupid_express.split_personality.choice_now",
                        Component.translatable("hud.stupid_express.split_personality.sacrifice")
                                .withStyle(ChatFormatting.DARK_GREEN))
                        .withStyle(ChatFormatting.WHITE)
                : Component.translatable("hud.stupid_express.split_personality.choice_now",
                        Component.translatable("hud.stupid_express.split_personality.betray")
                                .withStyle(ChatFormatting.DARK_RED))
                        .withStyle(ChatFormatting.WHITE);
    }
}
