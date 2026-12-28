package io.wifi.starrailexpress.content.vote.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import io.wifi.starrailexpress.client.gui.screen.mapui.MapIntroClientCache;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import static io.wifi.starrailexpress.content.vote.client.SpringFestival.*;
import static io.wifi.starrailexpress.content.vote.client.VoteFlowFrame.withAlpha;

/** 新春发车只绘制幕布内的景物。是否交接仍由开场协调器和实际渲染的遮盖帧决定。 */
public final class SpringDeparture {
    private static final ResourceLocation TRAIN = art("express");
    private static final ResourceLocation BRIDGE = art("viaduct");
    private static final ResourceLocation STEAM = art("steam");
    private static final ResourceLocation WHEEL = art("wheel");
    private static final ResourceLocation ROD = art("connecting_rod");
    private static final ResourceLocation PIN = art("crank_pin");
    private static final int[] BOGIES = {38, 242, 359, 563, 680, 884, 985, 1287};
    private static final float BRIDGE_SPEED = 112F;

    private SpringDeparture() {}

    public static void render(GuiGraphics g, String mapId, float seconds, float opacity) {
        if (opacity < .025F) return;
        int w = g.guiWidth(), h = g.guiHeight();
        backdrop(g, w, h, seconds, true, opacity);
        // 江桥向后平移，车头驶入后镜头随车；无论等多久都不重播入场或预估进度。
        float scale = h / 885F;
        float track = h * .735F;
        float travel = seconds * BRIDGE_SPEED;
        float entry = w * .29F * (1 - (float) Math.exp(-seconds * .78F));
        float front = w * .48F + entry;
        float origin = front - 1340 * scale;
        try {
            float offset = travel % 512;
            for (float x = -offset; x * scale < w; x += 512) {
                layer(g, BRIDGE, x * scale, track, 512 * scale, 300 * scale, opacity);
            }
            for (int i = 0; i < 8; i++) {
                float age = (seconds * .48F + i / 8F) % 1;
                float size = scale * (36 + 225 * age);
                float x = origin + (1277 - age * 428) * scale;
                float y = track - scale * (146 + 114 * age + 11 * Mth.sin(age * 8 + i));
                layer(g, STEAM, x - size / 2, y - size * .3125F, size, size * .625F, opacity * .72F * (1 - age));
            }
            g.pose().pushPose();
            try {
                g.pose().translate(origin, track - 160 * scale, 0);
                g.pose().scale(scale, scale, 1);
                layer(g, TRAIN, 0, 0, 1500, 160, opacity);
                runningGear(g, travel + entry / scale, opacity);
            } finally {
                g.pose().popPose();
            }
            float light = 148 * scale;
            layer(g, GLOW, front - light / 2, track - 77 * scale - light / 2, light, light,
                    opacity * (.57F + .09F * Mth.sin(seconds * 6)));
        } finally {
            RenderSystem.setShaderColor(1, 1, 1, 1);
            RenderSystem.disableBlend();
        }
        var font = Minecraft.getInstance().font;
        int cx = w / 2, y = Math.round(h * .185F);
        int alpha = Math.round(255 * opacity);
        var map = MapIntroClientCache.get(mapId);
        String name = map == null ? mapId : map.displayName();
        if (name == null || name.isBlank()) name = mapId;
        float em = Math.clamp(h / 360F, 1F, 2.4F);
        if (name != null && !name.isBlank()) {
            var title = Component.translatableWithFallback(name, name).withStyle(ChatFormatting.BOLD);
            var next = Component.translatable("gui.sre.spring.next_stop");
            int span = Math.round((font.width(next) / 2F + 10) * em);
            for (int sign : new int[]{-1, 1}) {
                int x = cx + sign * span;
                g.fill(x, y, x + sign * Math.round(em * 32), y + 1, withAlpha(BRASS, alpha * 2 / 3));
                diamond(g, x, y, 2, withAlpha(GOLD, alpha));
            }
            text(g, font, next, cx, y, w / 2, em, withAlpha(CREAM, alpha), true);
            text(g, font, title, cx, Math.round(h * .301F), w * 2 / 3, 3.1F * em, withAlpha(GOLD, alpha), true);
        }
        int baseline = Math.round(h * .92F);
        int shade = withAlpha(0xFF090916, alpha * 7 / 8);
        g.fillGradient(0, Math.round(h * .80F), w, baseline, 0x00120E21, shade);
        g.fill(0, baseline, w, h, shade);
        text(g, font, Component.translatable("gui.sre.spring.loading"), cx, baseline, w / 2, em * 1.16F,
                withAlpha(CREAM, alpha), true);
        for (int i = -1; i <= 1; i++) {
            int glow = Math.round(alpha * (.63F + .37F * Mth.cos(seconds * 5 - i * 1.6F)));
            diamond(g, cx + Math.round(i * 12 * em), baseline + Math.round(12 * em), 2, withAlpha(GOLD, glow));
        }
    }

    /** 轮径和轴距使用车身原画坐标。路程包含桥的后退和车头的入场，不随桥面贴图循环归零。 */
    private static void runningGear(GuiGraphics g, float distance, float opacity) {
        float driver = distance / 30F, carriage = distance / 15F;
        for (int x : BOGIES) {
            wheel(g, x, 145, 16, carriage, opacity);
            wheel(g, x + 32, 145, 16, carriage, opacity);
        }
        for (int i = 0; i < 3; i++) wheel(g, 1086 + 66 * i, 130, 32, driver, opacity);

        // 三只主动轮的偏心销同相转动，主连杆另一端沿汽缸的水平滑道往复。
        float x = 1086 + 15 * Mth.cos(driver), y = 130 + 15 * Mth.sin(driver);
        layer(g, ROD, x - 2, y - 5, 136, 10, opacity);
        float tilt = (float) Math.asin((126 - y) / 116F);
        g.pose().pushPose();
        g.pose().translate(x + 66, y, 0);
        g.pose().mulPose(Axis.ZP.rotation(tilt));
        layer(g, ROD, -2, -4, 120, 8, opacity);
        layer(g, PIN, 110, -6, 12, 12, opacity);
        g.pose().popPose();
        for (int i = 0; i < 3; i++) layer(g, PIN, x + 66 * i - 8, y - 8, 16, 16, opacity);
    }

    private static void wheel(GuiGraphics g, int x, int y, int radius, float angle, float opacity) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().mulPose(Axis.ZP.rotation(angle));
        layer(g, WHEEL, -radius, -radius, 2 * radius, 2 * radius, opacity);
        g.pose().popPose();
    }

    private static void layer(GuiGraphics g, ResourceLocation texture, float x, float y, float w, float h, float alpha) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(w, h, 1);
        RenderSystem.setShaderColor(1, 1, 1, alpha);
        sprite(g, texture, 0, 0, 1, 1, 1, 1);
        g.pose().popPose();
    }
}
