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

package io.wifi.starrailexpress.mapsystem.client;
import io.wifi.utils.SreI18n;

import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import io.wifi.utils.client.betterrender.FakeGuiGraphics;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 编辑模式常驻 HUD 工具状态栏（遵循 {@code docs/ui_style.md} 复古列车深棕 + 棕金风格）。
 */
@Environment(EnvType.CLIENT)
public final class MapEditorHud {

    private MapEditorHud() {
    }

    public static void render(FakeGuiGraphics g) {
        if (!MapEditorClient.isActive()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || mc.screen instanceof MapEditorWorkbenchScreen) return;

        var st = MapEditorClient.state();
        var m = MapEditorClient.manifest();
        Font font = mc.font;

        List<Line> lines = new ArrayList<>();
        String dirtyTag = (st.dirtyMeta() || st.dirtyBlocks())
                ? (SreI18n.tr("sre.auto.dfd56c876d3c") + (st.dirtyBlocks() ? SreI18n.tr("sre.auto.ce9703170a88") + st.dirtyBlockCount() + ")" : ""))
                : SreI18n.tr("sre.auto.d06e79cedc53");
        lines.add(new Line(SreI18n.tr("sre.auto.c19e052ab6c0") + st.mapId() + "  " + dirtyTag,
                (st.dirtyMeta() || st.dirtyBlocks()) ? 0xFFFFCC55 : SRETheme.GREEN));

        lines.add(new Line(String.format(Locale.ROOT, SreI18n.tr("sre.auto.de039f02678a"),
                st.origin().getX(), st.origin().getY(), st.origin().getZ(), st.undoCount(), st.redoCount()),
                SRETheme.TEXT));

        lines.add(new Line(SreI18n.tr("sre.auto.2812c36cd76e") + MapEditorClient.toolMode().fallbackName + SreI18n.tr("sre.auto.6e4220d27c4f")
                + MapEditorClient.axisLock().label + SreI18n.tr("sre.auto.99d42aea72c3") + MapEditorClient.snapStep(),
                SRETheme.BLUE));

        String selName = MapEditorClient.friendlyObjectName(st.selectedId());
        Vec3 anchor = MapEditorClient.getObjectAnchor(m, st.selectedId());
        String coord = anchor == null ? "" : String.format(Locale.ROOT, " (%.1f, %.1f, %.1f)", anchor.x, anchor.y, anchor.z);
        lines.add(new Line(SreI18n.tr("sre.auto.b5b58f752799") + selName + coord, SRETheme.GOLD));

        if (MapEditorClient.isGrabbing()) {
            Vec3 d = MapEditorClient.grabCurrentDelta();
            lines.add(new Line(String.format(Locale.ROOT, SreI18n.tr("sre.auto.aacc7a26362a"), d.x, d.y, d.z),
                    0xFFFFFF55));
        } else {
            lines.add(new Line(SreI18n.tr("sre.auto.4b32598bf7e3"), SRETheme.MUTED));
        }

        String banner = MapEditorClient.statusBanner();
        if (!banner.isEmpty()) {
            lines.add(new Line(banner, 0xFFFFB070));
        }

        int maxW = 240;
        for (Line line : lines) {
            maxW = Math.max(maxW, font.width(line.text) + 14);
        }
        int pw = Math.min(maxW, g.guiWidth() - 16);
        int px = 8;
        int py = 8;
        int ph = lines.size() * 11 + 12;

        UiSurface.card(g, px, py, pw, ph, SRETheme.SURFACE_TOP_SOFT, SRETheme.BORDER, UiSurface.RADIUS_CARD);
        if (lines.size() > 1) {
            UiSurface.divider(g, px + 6, py + 16, pw - 12);
        }

        int y = py + 6;
        for (int i = 0; i < lines.size(); i++) {
            Line line = lines.get(i);
            g.enableScissor(px + 6, y, px + pw - 6, y + 11);
            g.drawString(font, line.text, px + 6, y, line.color, false);
            g.disableScissor();
            y += (i == 0 && lines.size() > 1) ? 13 : 11;
        }
    }

    private record Line(String text, int color) {
    }
}
