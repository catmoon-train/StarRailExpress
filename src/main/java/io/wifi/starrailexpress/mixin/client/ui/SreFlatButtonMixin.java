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

package io.wifi.starrailexpress.mixin.client.ui;

import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 统一 SRE 自定义 GUI 里的普通按钮外观为「扁平黄铜 HUD 卡片按钮」
 * （深炭灰底 {@code #242424} + 1px 暗铜色描边 + 明亮黄铜文字）。
 *
 * <p>
 * 主菜单、暂停菜单以及所有原版 {@code net.minecraft.*} 界面保持原版按钮贴图不变；
 * 仅对 SRE 自身 GUI 屏幕内的标准 {@link Button} / {@link CycleButton} 生效，
 * 不干预带自定义渲染的按钮子类（如头像、图标、商店卡片等）。
 */
@Mixin(AbstractButton.class)
public abstract class SreFlatButtonMixin extends AbstractWidget {

    protected SreFlatButtonMixin(int x, int y, int width, int height, Component message) {
        super(x, y, width, height, message);
    }

    @Shadow
    public abstract void renderString(GuiGraphics guiGraphics, Font font, int color);

    @Inject(method = "renderWidget", at = @At("HEAD"), cancellable = true)
    private void sre$renderFlatHudButton(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick,
            CallbackInfo ci) {
        Class<?> selfClass = ((Object) this).getClass();
        if (selfClass != Button.class && selfClass != CycleButton.class) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null || !sre$isCustomSreGuiScreen(minecraft.screen)) {
            return;
        }

        boolean hovered = this.active && this.isHoveredOrFocused();
        int fill = !this.active ? SRETheme.SURFACE_TOP
                : (hovered ? SRETheme.CARD_BG_HOVER : SRETheme.CARD_BG);
        int border = !this.active ? SRETheme.CARD_BORDER
                : (hovered ? SRETheme.BRASS : SRETheme.BORDER);
        UiSurface.card(guiGraphics, this.getX(), this.getY(), this.getWidth(), this.getHeight(),
                fill, border, UiSurface.RADIUS_ROW);

        int textColor = !this.active ? SRETheme.MUTED
                : (hovered ? SRETheme.BRASS_BRIGHT : SRETheme.TEXT);
        this.renderString(guiGraphics, minecraft.font, textColor);
        ci.cancel();
    }

    @Unique
    private static boolean sre$isCustomSreGuiScreen(Screen screen) {
        if (screen == null || screen instanceof TitleScreen || screen instanceof PauseScreen) {
            return false;
        }
        String name = screen.getClass().getName();
        if (name.equals("net.exmo.sre.loading.StarRailExpressTitleScreen")) {
            return false;
        }
        return name.startsWith("io.wifi.")
                || name.startsWith("org.agmas.")
                || name.startsWith("net.exmo.")
                || name.startsWith("pro.fazeclan.")
                || name.startsWith("io.sre.");
    }
}
