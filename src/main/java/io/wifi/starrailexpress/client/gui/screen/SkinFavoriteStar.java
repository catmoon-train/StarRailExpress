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
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

/**
 * 皮肤条目右上角收藏星标（点击与绘制共用同一尺寸）。
 */
@Environment(EnvType.CLIENT)
public final class SkinFavoriteStar {
    public static final int SIZE = 12;

    private static final int BG = 0xAA1A120C;
    private static final int BG_HOVER = 0xE0322010;
    private static final int BORDER = 0x996B522D;
    private static final int BORDER_HOVER = SRETheme.GOLD;
    private static final int UNFAV_COLOR = 0xFFC8B89A;
    private static final int GOLD_HOVER = 0xFFFFE082;

    private SkinFavoriteStar() {
    }

    public static boolean hit(double mouseX, double mouseY, int x, int y) {
        return mouseX >= x && mouseX < x + SIZE && mouseY >= y && mouseY < y + SIZE;
    }

    public static void render(GuiGraphics g, Font font, int x, int y, boolean favorited, boolean hovered) {
        g.fill(x, y, x + SIZE, y + SIZE, hovered ? BG_HOVER : BG);
        int border = (favorited || hovered) ? BORDER_HOVER : BORDER;
        g.renderOutline(x, y, SIZE, SIZE, border);
        String glyph = favorited ? "\u2605" : "\u2606";
        int color = favorited
                ? (hovered ? GOLD_HOVER : SRETheme.GOLD)
                : (hovered ? SRETheme.GOLD_DIM : UNFAV_COLOR);
        int gx = x + (SIZE - font.width(glyph)) / 2;
        int gy = y + (SIZE - font.lineHeight) / 2 + 1;
        g.drawString(font, glyph, gx, gy, color, false);
    }

    public static void playToggleSound(boolean nowFavorited) {
        Minecraft.getInstance().getSoundManager().play(
                SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, nowFavorited ? 1.2f : 0.8f));
    }
}
