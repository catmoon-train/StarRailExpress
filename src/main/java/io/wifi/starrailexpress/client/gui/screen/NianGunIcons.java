package io.wifi.starrailexpress.client.gui.screen;

import io.wifi.starrailexpress.game.modes.funny.nianshou.NianGunState;
import net.minecraft.client.gui.GuiGraphics;

/** 改装台的 24×16 像素零件图。按整数倍绘制，极矮窗口只保留数值和按钮。 */
final class NianGunIcons {
    private static final int INK = 0xFF20172A, RED = 0xFFB32C32, VERMILION = 0xFFFF6443;
    private static final int BRASS = 0xFF9E5028, GOLD = 0xFFFFB443, LIGHT = 0xFFFFEC9A;
    private static final int JADE = 0xFF58DBB6, TEAL = 0xFF267572;

    private NianGunIcons() {}

    @SuppressWarnings("deprecation")
    static void draw(GuiGraphics g, int module, int cx, int top, int bottom, int width) {
        int unit = Math.min(width / 24, (bottom - top) / 16);
        if (unit <= 0) return;
        g.pose().pushPose();
        g.pose().translate(cx - 12 * unit, (top + bottom) / 2 - 8 * unit, 0);
        g.pose().scale(unit, unit, 1);
        g.drawManaged(() -> {
            switch (module) {
                case NianGunState.CHAMBER -> chamber(g);
                case NianGunState.FUSE -> fuse(g);
                case NianGunState.BARREL -> barrel(g);
            }
        });
        g.pose().popPose();
    }

    private static void chamber(GuiGraphics g) {
        g.fill(2, 4, 22, 12, INK);
        g.fill(4, 2, 20, 14, INK);
        g.fill(5, 3, 17, 13, RED);
        g.fill(5, 4, 16, 6, VERMILION);
        g.fill(5, 10, 16, 12, 0xFF792034);
        band(g, 3, 4, 8);
        band(g, 6, 3, 10);
        g.fill(12, 4, 21, 12, BRASS);
        g.fill(14, 3, 19, 13, GOLD);
        g.fill(13, 5, 20, 11, GOLD);
        g.fill(14, 3, 19, 4, LIGHT);
        g.fill(13, 5, 15, 7, INK);
        g.fill(18, 5, 20, 7, INK);
        g.fill(13, 9, 15, 11, INK);
        g.fill(18, 9, 20, 11, INK);
        g.fill(15, 7, 18, 9, RED);
        g.fill(16, 7, 17, 8, LIGHT);
    }

    private static void fuse(GuiGraphics g) {
        g.fill(2, 9, 9, 16, INK);
        g.fill(3, 10, 8, 15, RED);
        g.fill(4, 11, 5, 15, VERMILION);
        g.fill(3, 10, 8, 12, GOLD);
        g.fill(4, 6, 7, 10, BRASS);
        g.fill(5, 4, 11, 7, BRASS);
        g.fill(9, 5, 12, 10, BRASS);
        g.fill(11, 8, 16, 11, BRASS);
        g.fill(15, 5, 18, 10, BRASS);
        g.fill(5, 6, 6, 10, LIGHT);
        g.fill(6, 4, 10, 6, GOLD);
        g.fill(10, 6, 11, 9, LIGHT);
        g.fill(11, 8, 15, 10, GOLD);
        g.fill(15, 6, 17, 9, LIGHT);
        g.fill(13, 3, 22, 6, VERMILION);
        g.fill(16, 0, 19, 9, VERMILION);
        g.fill(15, 2, 20, 7, GOLD);
        g.fill(17, 1, 18, 8, LIGHT);
        g.fill(14, 4, 21, 5, LIGHT);
        g.fill(12, 0, 14, 2, GOLD);
        g.fill(21, 8, 23, 10, GOLD);
        g.fill(22, 1, 23, 2, LIGHT);
        g.fill(17, 12, 18, 14, VERMILION);
    }

    private static void barrel(GuiGraphics g) {
        g.fill(1, 5, 23, 11, INK);
        g.fill(2, 3, 7, 13, INK);
        g.fill(17, 3, 22, 13, INK);
        g.fill(2, 6, 22, 10, TEAL);
        g.fill(3, 6, 19, 7, JADE);
        g.fill(3, 9, 19, 10, 0xFF15434E);
        g.fill(3, 4, 6, 12, RED);
        g.fill(4, 5, 6, 7, VERMILION);
        band(g, 6, 4, 8);
        band(g, 10, 5, 6);
        band(g, 17, 4, 8);
        g.fill(20, 4, 21, 12, BRASS);
        g.fill(20, 5, 22, 11, GOLD);
        g.fill(21, 6, 22, 10, INK);
        g.fill(12, 3, 14, 5, VERMILION);
        g.fill(12, 2, 15, 3, GOLD);
        g.fill(9, 11, 12, 13, BRASS);
        g.fill(9, 12, 11, 14, GOLD);
    }

    private static void band(GuiGraphics g, int x, int y, int h) {
        g.fill(x, y, x + 2, y + h, GOLD);
        g.fill(x, y, x + 2, y + 2, LIGHT);
        g.fill(x, y + h - 2, x + 2, y + h, BRASS);
    }
}
