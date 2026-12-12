/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package io.wifi.starrailexpress.mixin.client.ui;

import io.wifi.starrailexpress.client.gui.anim.GuiAnim;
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
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 将游戏界面中的标准按钮统一为扁平黄铜主题，并以同一缓动呈现悬停状态。 */
@Mixin(AbstractButton.class)
public abstract class SreFlatButtonMixin extends AbstractWidget {

    protected SreFlatButtonMixin(int x, int y, int width, int height, Component message) {
        super(x, y, width, height, message);
    }

    @Shadow
    public abstract void renderString(GuiGraphics guiGraphics, Font font, int color);

    @Unique
    private float sre$hoverProgress;

    @Inject(method = "renderWidget", at = @At("HEAD"), cancellable = true)
    private void sre$renderFlatHudButton(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick,
            CallbackInfo ci) {
        Class<?> selfClass = ((Object) this).getClass();
        if (selfClass != Button.class && selfClass != CycleButton.class) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null || !sre$isStyledScreen(minecraft.screen)) {
            return;
        }

        boolean hovered = this.active && this.isHoveredOrFocused();
        sre$hoverProgress = GuiAnim.toggle(sre$hoverProgress, hovered, 12f, GuiAnim.frameDeltaSeconds());
        int fill = !this.active ? SRETheme.SURFACE_TOP
                : SRETheme.blendColors(SRETheme.CARD_BG, SRETheme.CARD_BG_HOVER, sre$hoverProgress);
        int border = !this.active ? SRETheme.CARD_BORDER
                : SRETheme.blendColors(SRETheme.BORDER, SRETheme.BRASS, sre$hoverProgress);
        UiSurface.buttonCard(guiGraphics, this.getX(), this.getY(), this.getWidth(), this.getHeight(),
                fill, border, sre$hoverProgress, this.active);
        int textColor = !this.active ? SRETheme.MUTED
                : SRETheme.blendColors(SRETheme.TEXT, SRETheme.BRASS_BRIGHT, sre$hoverProgress);
        this.renderString(guiGraphics, minecraft.font, textColor);
        ci.cancel();
    }

    @Unique
    private static boolean sre$isStyledScreen(Screen screen) {
        if (screen == null || screen instanceof TitleScreen || screen instanceof PauseScreen) {
            return false;
        }
        if (screen instanceof InventoryScreen) {
            return true;
        }
        String name = screen.getClass().getName();
        if (name.equals("net.exmo.sre.loading.StarRailExpressTitleScreen")
                || name.equals("io.wifi.ConfigCompact.ui.SettingMenuScreen")
                || name.equals("io.wifi.ConfigCompact.ui.ClientUtilScreen")
                || name.equals("io.wifi.starrailexpress.client.gui.screen.WithParentScreenPauseScreen$FeedbackSubScreen")) {
            return false;
        }
        return name.startsWith("io.wifi.")
                || name.startsWith("org.agmas.")
                || name.startsWith("net.exmo.")
                || name.startsWith("pro.fazeclan.")
                || name.startsWith("io.sre.");
    }
}
