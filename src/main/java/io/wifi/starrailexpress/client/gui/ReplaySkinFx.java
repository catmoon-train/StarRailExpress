package io.wifi.starrailexpress.client.gui;

import io.wifi.starrailexpress.api.replay.ReplayTone;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;

public final class ReplaySkinFx {
    private ReplaySkinFx() {}

    public static void draw(GuiGraphics g, ReplayTone tone, int x, int y, int right, int bottom,
                            int alpha, int age, int seed) {
        int w = right - x, h = bottom - y;
        if (w < 24 || h < 6) return;
        // 消息年龄控制入场，连续时钟控制循环；翻历史和重新换行不会重播入场。
        double t = Util.getMillis() * 0.001 + (seed & 255) * 0.17;
        double burst = Math.max(0, 1 - Math.max(0, age) / 15.0);
        double pulse = 0.5 + 0.5 * Math.sin(t * 3);
        int edge = tint(tone.accent, alpha, 1.12 + pulse * 0.36 + burst);
        g.fillGradient(x, y, right, bottom, tint(0x080917, alpha, 0.48), tint(0x080917, alpha, 0.82));
        g.fill(x, y, right, y + 1, tint(tone.accent, alpha, 0.48 + burst));
        g.fill(x, bottom - 1, right, bottom, edge);
        g.fill(x, y, x + 2, bottom, edge);
        int hot = tint(0xfffaff, alpha, 1.65 + burst);
        int span = Math.min(44, w / 3);
        double phase = burst > 0 ? 1 - burst * burst : fract(t * 0.29);
        int head = x + (int) ((w + span) * phase);
        for (int i = 0; i < 6; i++) {
            int a = Math.max(x, head - span * (i + 1) / 6);
            int b = Math.min(right, head - span * i / 6);
            if (a >= b) continue;
            double light = (6 - i) / 6.0;
            g.fill(a, y, b, bottom, tint(tone.accent, alpha, light * (0.15 + burst * 0.35)));
            g.fill(a, y, b, y + 1, tint(0xffffff, alpha, light * 1.8));
        }
        int n = Math.min(10, w / 23 + 2);
        for (int i = 0; i < n; i++) {
            double p = fract(t * (0.43 + i % 3 * 0.09) + i * 0.618);
            int u = x + 5 + (int) ((w - 10) * fract(i * 0.381966 + t * 0.034));
            int v = y + 2 + (int) ((h - 4) * p);
            int c = tint(tone.accent, alpha, Math.sin(Math.PI * p) * (0.84 + burst));
            switch (tone) {
                case INFERNO -> {
                    int rise = bottom - (v - y);
                    g.fill(u, rise, u + 1, rise + 2, c);
                    g.fill(u + 1, rise - 1, u + 2, rise, tint(0xff5024, alpha, 1 - p));
                }
                case GLACIER -> {
                    g.fill(u - 1, v, u + 2, v + 1, c);
                    g.fill(u, v - 1, u + 1, v + 2, c);
                }
                case STORM -> {
                    int k = y + 1 + (int) ((h - 4) * fract(i * 0.37 + Math.floor(t * 4) * 0.21));
                    g.fill(u, k, u + 3, k + 1, c);
                    g.fill(u - 1, k + 1, u + 1, k + 2, c);
                    g.fill(u - 3, k + 2, u, k + 3, c);
                }
                case SAKURA -> {
                    int drift = u + (int) (3 * Math.sin(p * 6.28));
                    g.fill(drift, v, drift + 2, v + 1, c);
                    g.fill(drift + 1, v - 1, drift + 3, v, c);
                }
                case ECLIPSE -> {
                    int orbit = y + h / 2 + (int) ((h / 2 - 2) * Math.sin(t * 2 + i * 2.4));
                    g.fill(u - 2, orbit, u + 3, orbit + 1, c);
                    g.fill(u, orbit - 1, u + 1, orbit + 2, c);
                }
                default -> {}
            }
        }
        g.fill(right - 6, bottom - 2, right, bottom, hot);
    }

    private static double fract(double n) { return n - Math.floor(n); }

    private static int tint(int rgb, int alpha, double strength) {
        return Math.min(255, (int) (alpha * strength)) << 24 | rgb;
    }
}
