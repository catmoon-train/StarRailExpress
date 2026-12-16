package io.wifi.starrailexpress.content.vote.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.Font;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import java.util.Random;

/** 投票页共用冬至森林，雪花和灯光绘制在车票下方。 */
public final class ChristmasVoteBackdrop {
    private static final int CREAM = 0xFFFFF1D3;
    private static final int GOLD = 0xFFFFCE76;
    private static final int BRASS = 0xFFBC945B;
    private static final int MINT = 0xFFC5DFD1;

    private static final ResourceLocation FOREST = texture("station"); // 沿用旧资源路径，兼容资源包
    private static final ResourceLocation MOON = texture("moon");
    private static final ResourceLocation GLOBES = texture("globes");
    private static final ResourceLocation PHASES = texture("station_phases");
    private final Flake[] flakes = new Flake[120];

    private record Flake(float x, float y, float speed, float phase) {}

    public ChristmasVoteBackdrop() {
        Random random = new Random(2512);
        for (int i = 0; i < flakes.length; i++) {
            flakes[i] = new Flake(random.nextFloat(), random.nextFloat(), 0.6F + random.nextFloat(),
                    random.nextFloat() * Mth.TWO_PI);
        }
    }

    private static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath("starrailexpress", "textures/gui/vote/christmas/" + name + ".png");
    }

    public static void globe(GuiGraphics g, int index, int x, int y, int size) {
        g.blit(GLOBES, x, y, size, size, (index % 6) * 80, 0, 80, 80, 480, 80);
    }

    public static void renderHeader(GuiGraphics g, Font font, int width, int h, int stage) {
        int cx = width / 2;
        Component title = Component.translatable("gui.sre.vote_flow.christmas").copy().withStyle(ChatFormatting.BOLD);
        float scale = Math.min(h >= 78 ? 2F : 1.5F, (width - 100F) / font.width(title));
        int y = h / 2 - 9;
        int wing = (int) (font.width(title) * scale / 2) + 13;
        for (int side : new int[]{-1, 1}) {
            int x = cx + side * wing;
            g.fill(x + side * 7, y + 7, x + side * 28, y + 8, BRASS);
            star(g, x, y + 7, 4);
        }
        g.pose().pushPose();
        g.pose().translate(cx, y, 0);
        g.pose().scale(scale, scale, 1);
        g.drawString(font, title, -font.width(title) / 2, 0, CREAM, true);
        g.pose().popPose();
        Component[] steps = {
                Component.translatable("gui.sre.vote_flow.mode"), Component.translatable("gui.sre.vote_flow.role_pool"),
                Component.translatable("gui.sre.vote_flow.map"), Component.translatable("gui.sre.vote_flow.start")
        };
        int span = 22 * (steps.length - 1);
        for (Component step : steps) span += font.width(step);
        float stepScale = Math.min(1F, (width - 16F) / (span + 18));
        g.pose().pushPose();
        g.pose().translate(cx, 0, 0);
        g.pose().scale(stepScale, 1, 1);
        int left = -span / 2;
        int lineY = h - 19;
        g.fill(left - 9, lineY - 4, left + span + 9, lineY + 12, 0xDC0A1D29);
        for (int i = 0; i < steps.length; i++) {
            if (i > 0) {
                g.drawString(font, ">", left + 8, lineY, BRASS, false);
                left += 22;
            }
            g.drawString(font, steps[i], left, lineY, i == stage ? GOLD : MINT, false);
            if (i == stage) g.fill(left, lineY + 10, left + font.width(steps[i]), lineY + 11, GOLD);
            left += font.width(steps[i]);
        }
        g.pose().popPose();
    }

    private static void star(GuiGraphics g, int x, int y, int r) {
        g.fill(x - r, y, x + r + 1, y + 1, GOLD);
        g.fill(x, y - r, x + 1, y + r + 1, GOLD);
        g.fill(x - 1, y - 1, x + 2, y + 2, CREAM);
    }

    public void render(GuiGraphics g, int width, int height, float seconds) {
        // 四张原画共约 3.52 MiB (RGBA8)。只混合相邻两帧，不逐列绘制光幕。
        float phase = Math.max(0F, seconds) * 0.5F % 4F;
        int frame = (int) phase;
        float t = phase - frame;
        drawFrame(g, width, height, frame);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        try {
            RenderSystem.setShaderColor(1F, 1F, 1F, t * t * (3F - 2F * t));
            drawFrame(g, width, height, (frame + 1) % 4);
        } finally {
            RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
            RenderSystem.disableBlend();
        }

        // 夜空铺满视口，月盘独立等比缩放，避免窄屏和超宽屏拉伸。
        int diameter = Math.min(width * 3 / 40, height * 2 / 15);
        int moonX = Math.round(width * 464F / 640F) - diameter / 2;
        int moonY = Math.round(height * 51F / 360F) - diameter / 2;
        RenderSystem.enableBlend();
        g.blit(MOON, moonX, moonY, diameter, diameter, 0, 0, 48, 48, 48, 48);
        RenderSystem.disableBlend();

        // 流星沿银河左侧滑过，尾迹在标题之前收住。
        float comet = (seconds % 8F - 3.2F) / 1.15F;
        if (comet > 0 && comet < 1) {
            int x = Math.round(width * (0.36F - 0.21F * comet));
            int y = Math.round(height * (0.024F + 0.16F * comet));
            float light = Mth.sin(comet * Mth.PI);
            int length = Mth.clamp(Math.round(width * 0.064F), 16, 68);
            for (int i = 0; i < length; i++) {
                float fade = 1 - i / (float) length;
                int sy = y - Math.round(i * 0.16F * height / (0.21F * width));
                int alpha = Math.round(220 * light * fade * fade);
                g.fill(x + i, sy, x + i + 1, sy + 1, alpha << 24 | 0xC6E8FF);
            }
            int glow = Math.round(light * 86) << 24 | 0xFFE9BC;
            g.fill(x - 2, y, x + 3, y + 1, glow);
            g.fill(x, y - 2, x + 1, y + 3, glow);
            g.fill(x, y, x + 1, y + 1, Math.round(255 * light) << 24 | 0xFFFFED);
        }

        int count = Mth.clamp(width * height / 1800, 38, flakes.length);
        for (int i = 0; i < count; i++) {
            Flake f = flakes[i];
            boolean near = i % 4 == 0;
            float sway = Mth.sin(seconds * (near ? 0.72F : 0.45F) + f.phase);
            int x = Math.round(f.x * width + (near ? 11 : 5) * sway);
            int y = Math.round((f.y * height + seconds * (near ? 17 : 8) * f.speed) % (height + 6)) - 3;
            float fade = x > width / 4 && x < width * 3 / 4 ? Mth.clamp(y * 4F / height, 0.16F, 1F) : 1F;
            int alpha = Math.round(((near ? 178 : 92) + 25 * sway) * fade);
            if (near) {
                int halo = (alpha / 4 << 24) | 0xD5EDFF;
                g.fill(x - 1, y, x + 2, y + 1, halo);
                g.fill(x, y - 1, x + 1, y + 2, halo);
            }
            g.fill(x, y, x + 1, y + 1, (alpha << 24) | (near ? 0xFFFFFF : 0xC2DCFF));
        }
    }

    private static void drawFrame(GuiGraphics g, int width, int height, int frame) {
        if (frame == 0) {
            g.blit(FOREST, 0, 0, width, height, 0, 0, 640, 360, 640, 360);
        } else {
            g.blit(PHASES, 0, 0, width, height, 0, (frame - 1) * 360, 640, 360, 640, 1080);
        }
    }
}
