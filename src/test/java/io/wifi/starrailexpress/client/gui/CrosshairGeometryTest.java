package io.wifi.starrailexpress.client.gui;

import io.wifi.starrailexpress.client.gui.DynamicCrosshairState.TargetKind;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CrosshairGeometryTest {
    private final int[][] pixels = new int[21][21];

    private void fill(int x0, int y0, int x1, int y1, int color) {
        for (int y = y0; y < y1; y++) {
            for (int x = x0; x < x1; x++) {
                pixels[y][x] = color;
            }
        }
    }

    @Test
    void solidCrossHasNoGapAndKeepsCustomColor() {
        int color = 0xA0B5FFFF;
        CrosshairGeometry.solidCross(this::fill, 8, 11, color);
        for (int y = 0; y < 21; y++) {
            for (int x = 0; x < 21; x++) {
                boolean arm = (x == 8 && Math.abs(y - 11) <= 3) || (y == 11 && Math.abs(x - 8) <= 3);
                assertEquals(arm ? color : 0, pixels[y][x]);
            }
        }
    }

    @Test
    void focusIsSymmetricAndFullChargeNeverAddsAnUnderline() {
        var state = new DynamicCrosshairState();
        long now = 0;
        for (TargetKind kind : TargetKind.values()) {
            fill(0, 0, 21, 21, 0);
            for (int i = 1; i <= 60; i++) {
                now += 16_000_000L;
                state.update(0.016f, kind, false, now);
            }
            CrosshairGeometry.focus(this::fill, 10, 10, -1, state.getExpand(), state.getTargetWeight());
            CrosshairGeometry.cooldown(this::fill, 10, 10, 1.0f, 1.0f);
            int count = 0;
            for (int y = 0; y < 21; y++) {
                for (int x = 0; x < 21; x++) {
                    assertEquals(pixels[y][x], pixels[y][20 - x]);
                    assertEquals(pixels[y][x], pixels[20 - y][x]);
                    if (pixels[y][x] != 0) {
                        count++;
                    }
                }
            }
            int expected = switch (kind) {
                case NONE -> 0;
                case COMBAT -> 4;
                case INTERACTABLE -> 12;
            };
            assertEquals(expected, count);
        }
    }

    @Test
    void postAttackBarKeepsItsFourteenPixelTrackAndChargeProgress() {
        CrosshairGeometry.cooldown(this::fill, 10, 10, 0.5f, 1.0f);
        assertEquals(0x78080A10, pixels[18][2]);
        assertEquals(0x78080A10, pixels[18][17]);
        for (int x = 3; x < 17; x++) {
            assertEquals(x < 10 ? 0xE8FFFFFF : 0x883A342C, pixels[18][x]);
        }
    }
}
