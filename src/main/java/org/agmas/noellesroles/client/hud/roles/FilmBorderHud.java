package org.agmas.noellesroles.client.hud.roles;

import com.mojang.blaze3d.systems.RenderSystem;
import io.wifi.utils.client.betterrender.FakeGuiGraphics;
import io.wifi.utils.client.betterrender.FakeHudRenderCallback;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.client.DirectorClientScreens;

/**
 * 玩家处于导演银幕区域内满 5 秒后显示的胶片边框特效。
 */
public final class FilmBorderHud {

    public static final ResourceLocation TEXTURE = Noellesroles.id("textures/gui/film_border.png");
    private static final int TEX_WIDTH = 800;
    private static final int TEX_HEIGHT = 450;

    private FilmBorderHud() {
    }

    public static void register() {
        FakeHudRenderCallback.EVENT.register(FilmBorderHud::render);
    }

    private static void render(FakeGuiGraphics graphics, DeltaTracker deltaTracker) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.options.hideGui) {
            return;
        }
        float alpha = DirectorClientScreens.getFilmBorderAlpha(deltaTracker.getGameTimeDeltaPartialTick(true));
        if (alpha <= 0.01F) {
            return;
        }
        GuiGraphics real = graphics.getDefaultGuiGraphics();
        int width = real.guiWidth();
        int height = real.guiHeight();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        real.setColor(1.0F, 1.0F, 1.0F, alpha);
        real.blit(TEXTURE, 0, 0, width, height, 0.0F, 0.0F, TEX_WIDTH, TEX_HEIGHT, TEX_WIDTH, TEX_HEIGHT);
        real.setColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.disableBlend();
    }
}
