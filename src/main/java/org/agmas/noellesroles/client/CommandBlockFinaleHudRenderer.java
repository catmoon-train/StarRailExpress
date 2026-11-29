package org.agmas.noellesroles.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * 命令方块结局演出的影院级极简 2D 终端与字效 HUD（对齐 360t 破碎 / 420t 获胜时间轴）。
 *
 * <p>刻意克制遮罩与杂乱装饰：纤细黑边、通透矢量准星、仅在关键节点出现的利落大字，
 * 确保整张 3D 地图、6 尊传说巨神与错乱地面板块始终清晰呈现。</p>
 */
@Environment(EnvType.CLIENT)
public final class CommandBlockFinaleHudRenderer {
    private static final String[] HEX_BYTES = {
            "C8", "BA", "45", "C1", "13", "D4", "BF", "76",
            "8E", "F5", "1F", "6E", "A2", "AB", "0C", "7A",
            "5F", "27", "70", "6C", "0F", "AA", "5C", "4D"
    };

    private static final String[] LOG_LINES = {
            "EXEC /override --world=*",
            "AUTH: 0xC8BA45C1 [ROOT]",
            "ENTITY_POOL -> LOCKED",
            "REALITY_ANCHOR: OVERRIDE",
            "CHUNK_GRID: ACTIVE",
            "SYS.KERNEL: GRANTED"
    };

    private CommandBlockFinaleHudRenderer() {
    }

    public static void render(GuiGraphics graphics, float partialTick) {
        if (!CommandBlockFinaleClient.isActive()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui) {
            return;
        }
        float t = CommandBlockFinaleClient.elapsed(partialTick);
        int w = graphics.guiWidth();
        int h = graphics.guiHeight();
        Font font = mc.font;

        renderLetterbox(graphics, w, h, t);

        if (CommandBlockFinaleClient.isVictory()) {
            renderVictoryHud(graphics, font, w, h, t);
        } else {
            renderDestroyedHud(graphics, font, w, h, t);
        }
    }

    private static void renderLetterbox(GuiGraphics graphics, int w, int h, float t) {
        float dur = CommandBlockFinaleClient.durationTicks();
        float enter = CommandBlockFinaleClient.smooth(t / 14.0F);
        // 纤细 7.5% 影院遮幅，给 3D 地图留出更大通透视野
        int barH = Math.max(14, Math.round(h * 0.075F * enter));
        int barColor = 0xE8000000;
        graphics.fill(0, 0, w, barH, barColor);
        graphics.fill(0, h - barH, w, h, barColor);

        int lineColor = CommandBlockFinaleClient.isVictory() ? 0x88FF1E42 : 0x88C84BFF;
        if (t < dur - 36.0F) {
            graphics.fill(0, barH, w, barH + 1, lineColor);
            graphics.fill(0, h - barH - 1, w, h - barH, lineColor);
        }
    }

    // ==================== 1. 命令方块破碎 HUD（360 tick / 18.0 秒） ====================

    private static void renderDestroyedHud(GuiGraphics graphics, Font font, int w, int h, float t) {
        int cx = w / 2;
        int cy = h / 2;

        if (t < 90.0F) {
            float p = t / 90.0F;
            boolean blink = ((int) (t * 0.50F) % 2) == 0;
            int barW = Math.min(200, w - 60);
            int barX = cx - barW / 2;
            int barY = h - Math.max(38, Math.round(h * 0.145F));

            String header = Component.translatable("hud.noellesroles.command_block.finale.overload").getString();
            graphics.drawCenteredString(font, header, cx, barY - 13, blink ? 0xFFFF66FF : 0xFFFF3868);
            graphics.fill(barX - 1, barY - 1, barX + barW + 1, barY + 6, 0x99160824);
            int remain = Math.max(0, Math.round(barW * (1.0F - p)));
            if (remain > 0) {
                graphics.fill(barX, barY, barX + remain, barY + 5, 0xFFE24CFF);
            }
            String pct = p > 0.90F ? "ERR // 000%" : String.format("%03d%%", Math.max(0, Math.round((1.0F - p) * 24.0F)));
            graphics.drawCenteredString(font, pct, cx, barY + 9, 0xFFE7D4FF);
            drawCornerTelemetry(graphics, font, w, h, t, false);
        } else if (t < 124.0F) {
            // 90..124: 利落爆碎砸屏大字（112 起平滑淡出，绝不遮挡下一镜头的错乱地图）
            float age = t - 90.0F;
            float fade = t < 112.0F ? 1.0F : 1.0F - CommandBlockFinaleClient.smooth((t - 112.0F) / 12.0F);
            if (fade > 0.03F) {
                float slam = 1.0F + (1.0F - CommandBlockFinaleClient.smooth(age / 7.0F)) * 0.55F;
                String title = Component.translatable("hud.noellesroles.command_block.finale.shattered").getString();
                String sub = Component.translatable("hud.noellesroles.command_block.finale.shattered_sub").getString();
                drawGlitchSlamTitle(graphics, font, title, sub, cx, Math.round(h * 0.18F), slam * 0.85F, age,
                        0xFFCC38FF, 0xFF38F0FF, fade, true);
            }
        } else if (t < 304.0F) {
            drawCornerTelemetry(graphics, font, w, h, t, false);
            if (t >= 216.0F && t < 264.0F) {
                float fade = Math.min(CommandBlockFinaleClient.smooth((t - 216.0F) / 8.0F),
                        1.0F - CommandBlockFinaleClient.smooth((t - 252.0F) / 12.0F));
                if (fade > 0.03F) {
                    String title = Component.translatable("hud.noellesroles.command_block.finale.annihilating").getString();
                    drawWideGlitchBanner(graphics, font, title, cx, Math.round(h * 0.16F), 2.3F, t, 0xFFDC44FF, fade);
                }
            }
        } else {
            float fadeIn = CommandBlockFinaleClient.smooth((t - 322.0F) / 14.0F);
            if (fadeIn > 0.02F) {
                int alpha = Math.round(fadeIn * 255.0F);
                String endTitle = Component.translatable("hud.noellesroles.command_block.finale.destroyed_end").getString();
                String endSub = Component.translatable("hud.noellesroles.command_block.finale.destroyed_end_sub").getString();
                graphics.pose().pushPose();
                graphics.pose().translate(cx, cy - 14, 0);
                graphics.pose().scale(2.1F, 2.1F, 1.0F);
                graphics.drawCenteredString(font, endTitle, 0, 0, (alpha << 24) | 0xE7D4FF);
                graphics.pose().popPose();
                graphics.drawCenteredString(font, endSub, cx, cy + 14, (alpha << 24) | 0xB878FF);
            }
        }
    }

    // ==================== 2. 命令方块获胜 HUD（420 tick / 21.0 秒） ====================

    private static void renderVictoryHud(GuiGraphics graphics, Font font, int w, int h, float t) {
        int cx = w / 2;
        int cy = h / 2;

        if (t < 70.0F) {
            // Shot 1 (0..70): 通透纤细身份校验圆环 + 左右仅 2 个精致日志框，整张地图一目了然
            float p = Mth.clamp(t / 70.0F, 0.0F, 1.0F);
            renderVerificationReticle(graphics, font, w, h, cx, cy, t, p);
            renderMinimalSideTerminals(graphics, font, w, h, t, p);
            if (t >= 34.0F) {
                float hexP = CommandBlockFinaleClient.smooth((t - 34.0F) / 12.0F);
                renderCrimsonHexRing(graphics, font, cx, cy, Math.min(w, h) * 0.34F, t, hexP);
            }
        } else if (t < 164.0F) {
            // Shot 2 (70..164): 六神依次砸地阶段——大字放在上方 15% 处并在 36 tick 后淡出，绝不挡巨人与地图！
            float age = t - 70.0F;
            if (age < 38.0F) {
                float fade = age < 26.0F ? 1.0F : 1.0F - CommandBlockFinaleClient.smooth((age - 26.0F) / 12.0F);
                float slam = 1.0F + (1.0F - CommandBlockFinaleClient.smooth(age / 6.0F)) * 0.50F;
                String title = Component.translatable("hud.noellesroles.command_block.finale.access_granted").getString();
                String sub = Component.translatable("hud.noellesroles.command_block.finale.access_granted_sub").getString();
                drawGlitchSlamTitle(graphics, font, title, sub, cx, Math.round(h * 0.14F), slam * 0.80F, age,
                        0xFFFF1830, 0xFFFF7088, fade, false);
            }
            drawCornerTelemetry(graphics, font, w, h, t, true);
        } else if (t < 210.0F) {
            // Shot 3 (164..210): 仰视命令方块——干净醒目宽字标，不再糊暗整屏！
            float fade = Math.min(CommandBlockFinaleClient.smooth((t - 166.0F) / 8.0F),
                    1.0F - CommandBlockFinaleClient.smooth((t - 198.0F) / 12.0F));
            if (fade > 0.03F) {
                String title = Component.translatable("hud.noellesroles.command_block.finale.command_wide").getString();
                drawWideGlitchBanner(graphics, font, title, cx, Math.round(h * 0.16F), 3.1F, t, 0xFFFF1A2E, fade);
            }
            drawCornerTelemetry(graphics, font, w, h, t, true);
        } else if (t < 372.0F) {
            // Shot 4-5: 地面错乱板块展示 + 深渊塌陷（极简干净 HUD，视野全部留给 3D 奇观）
            drawCornerTelemetry(graphics, font, w, h, t, true);
            if (t >= 292.0F && t < 336.0F) {
                float age = t - 292.0F;
                float fade = age < 32.0F ? 1.0F : 1.0F - CommandBlockFinaleClient.smooth((age - 32.0F) / 12.0F);
                float slam = 1.0F + (1.0F - CommandBlockFinaleClient.smooth(age / 6.0F)) * 0.42F;
                String title = Component.translatable("hud.noellesroles.command_block.finale.overwrite_title").getString();
                String sub = Component.translatable("hud.noellesroles.command_block.finale.overwrite_sub").getString();
                drawGlitchSlamTitle(graphics, font, title, sub, cx, Math.round(h * 0.15F), slam * 0.82F, age,
                        0xFFFF1834, 0xFF32F2FF, fade, true);
            }
        } else {
            // Shot 6: 终末覆写黑屏落版
            float fadeIn = CommandBlockFinaleClient.smooth((t - 386.0F) / 14.0F);
            if (fadeIn > 0.02F) {
                int alpha = Math.round(fadeIn * 255.0F);
                String endTitle = Component.translatable("hud.noellesroles.command_block.finale.victory_end").getString();
                String endSub = Component.translatable("hud.noellesroles.command_block.finale.victory_end_sub").getString();
                graphics.pose().pushPose();
                graphics.pose().translate(cx, cy - 14, 0);
                graphics.pose().scale(2.2F, 2.2F, 1.0F);
                graphics.drawCenteredString(font, endTitle, 1, 1, (alpha << 24) | 0xAA0818);
                graphics.drawCenteredString(font, endTitle, 0, 0, (alpha << 24) | 0xFF334A);
                graphics.pose().popPose();
                graphics.drawCenteredString(font, endSub, cx, cy + 16, (alpha << 24) | 0xFF9EA8);
            }
        }
    }

    // ==================== 精致通透的矢量与字效组件 ====================

    private static void renderVerificationReticle(GuiGraphics graphics, Font font, int w, int h,
            int cx, int cy, float t, float progress) {
        float baseR = Math.min(w, h) * 0.21F;
        Matrix4f mat = graphics.pose().last().pose();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        int cyanBright = 0xB844F0FF;
        int cyanMid = 0x7730C8E8;
        int crimsonHint = progress > 0.65F ? 0xC0FF2244 : 0x6636E0FF;

        drawSegmentedRing(mat, cx, cy, baseR * 0.97F, baseR * 1.02F, 24, t * 1.8F, cyanBright);
        drawSegmentedRing(mat, cx, cy, baseR * 0.74F, baseR * 0.78F, 16, -t * 2.8F, crimsonHint);
        drawSegmentedRing(mat, cx, cy, baseR * 1.15F, baseR * 1.18F, 36, t * 0.8F, cyanMid);
        RenderSystem.disableBlend();

        String verifyTitle = Component.translatable("hud.noellesroles.command_block.finale.verifying").getString();
        graphics.drawCenteredString(font, verifyTitle, cx, Math.round(cy - baseR - 16), 0xE8F2FFFF);

        int barW = Math.round(baseR * 1.35F);
        int barX = cx - barW / 2;
        int barY = Math.round(cy + baseR + 12);
        int pct = Mth.clamp(Math.round(progress * 100.0F), 0, 100);
        String barLabel = Component.translatable("hud.noellesroles.command_block.finale.protocol_load",
                String.format("%03d%%", pct)).getString();
        graphics.drawCenteredString(font, barLabel, cx, barY - 10, 0xD8D8FFFF);
        graphics.fill(barX - 1, barY - 1, barX + barW + 1, barY + 5, 0x990A222E);
        int filled = Math.round(barW * progress);
        if (filled > 0) {
            graphics.fill(barX, barY, barX + filled, barY + 4, progress > 0.78F ? 0xFFFF2848 : 0xFF44F2FF);
        }
    }

    private static void renderMinimalSideTerminals(GuiGraphics graphics, Font font, int w, int h, float t, float p) {
        int[][] boxes = {
                {14, Math.round(h * 0.16F), 118, 42},
                {w - 134, Math.round(h * 0.16F), 120, 42}
        };
        int showCount = p > 0.18F ? 2 : 1;
        int scroll = (int) (t * 0.45F);
        for (int i = 0; i < showCount; i++) {
            int bx = boxes[i][0];
            int by = boxes[i][1];
            int bw = boxes[i][2];
            int bh = boxes[i][3];
            if (bx + bw > w - 4 || bx < 4) {
                continue;
            }
            graphics.fill(bx, by, bx + bw, by + bh, 0x6606141E);
            int border = (i == 0) ? 0x993BE8FF : 0x99FF2A52;
            graphics.fill(bx, by, bx + bw, by + 1, border);
            graphics.fill(bx, by + bh - 1, bx + bw, by + bh, border);
            graphics.fill(bx, by, bx + 1, by + bh, border);
            graphics.fill(bx + bw - 1, by, bx + bw, by + bh, border);

            graphics.pose().pushPose();
            graphics.pose().translate(bx + 5, by + 5, 0);
            graphics.pose().scale(0.66F, 0.66F, 1.0F);
            for (int line = 0; line < 3; line++) {
                String txt = LOG_LINES[(scroll + i * 2 + line) % LOG_LINES.length];
                graphics.drawString(font, txt, 0, line * 11, 0xCC98F6FF, false);
            }
            graphics.pose().popPose();
        }
    }

    private static void renderCrimsonHexRing(GuiGraphics graphics, Font font, int cx, int cy,
            float radius, float t, float alpha) {
        int a = Mth.clamp(Math.round(alpha * 185.0F), 0, 255);
        if (a < 8) {
            return;
        }
        int col = (a << 24) | 0xFF2A3E;
        int count = 20;
        for (int i = 0; i < count; i++) {
            double ang = (i / (double) count) * Math.PI * 2.0D + t * 0.036D;
            int x = cx + Math.round((float) Math.cos(ang) * radius) - 6;
            int y = cy + Math.round((float) Math.sin(ang) * radius) - 4;
            String hex = HEX_BYTES[(i + (int) (t * 0.40F)) % HEX_BYTES.length];
            graphics.drawString(font, hex, x, y, col, false);
        }
    }

    private static void drawGlitchSlamTitle(GuiGraphics graphics, Font font, String title, String sub,
            int cx, int cy, float scaleMul, float age, int shadowColor, int altColor, float fade, boolean sliceJitter) {
        int alpha = Mth.clamp(Math.round(fade * 255.0F), 0, 255);
        if (alpha < 6) {
            return;
        }
        int rawW = Math.max(1, font.width(title));
        float baseScale = Math.min(3.8F, (graphics.guiWidth() - 48.0F) / rawW) * scaleMul;
        float jitterX = sliceJitter && age < 12.0F ? Mth.sin(age * 8.5F) * 2.2F : 0.0F;
        float jitterY = sliceJitter && age < 12.0F ? Mth.cos(age * 10.2F) * 1.0F : 0.0F;

        int mainCol = (alpha << 24) | 0xFFFFFF;
        int shadCol = (alpha << 24) | (shadowColor & 0x00FFFFFF);
        int altCol = (Math.round(alpha * 0.65F) << 24) | (altColor & 0x00FFFFFF);

        graphics.pose().pushPose();
        graphics.pose().translate(cx + jitterX, cy + jitterY, 0);
        graphics.pose().scale(baseScale, baseScale, 1.0F);
        graphics.drawCenteredString(font, title, 2, 1, shadCol);
        graphics.drawCenteredString(font, title, -2, -1, altCol);
        graphics.drawCenteredString(font, title, 0, 0, mainCol);
        graphics.pose().popPose();

        int lineHalf = Math.min(graphics.guiWidth() / 2 - 24, Math.round(rawW * baseScale * 0.52F) + 16);
        int lineY = cy + Math.round(font.lineHeight * baseScale) + 5;
        graphics.fill(cx - lineHalf, lineY, cx + lineHalf, lineY + 1, shadCol);

        if (sub != null && !sub.isEmpty()) {
            graphics.drawCenteredString(font, sub, cx, lineY + 6, (alpha << 24) | 0xE8E8F0);
        }
    }

    private static void drawWideGlitchBanner(GuiGraphics graphics, Font font, String title,
            int cx, int cy, float targetScale, float t, int accentColor, float fade) {
        int alpha = Mth.clamp(Math.round(fade * 255.0F), 0, 255);
        if (alpha < 6) {
            return;
        }
        int rawW = Math.max(1, font.width(title));
        float scale = Math.min(targetScale, (graphics.guiWidth() - 40.0F) / rawW);
        int sliceShift = (((int) (t * 5.0F)) % 6 == 0) ? Math.round(Mth.sin(t * 14.0F) * 3.0F) : 0;

        int acc = (alpha << 24) | (accentColor & 0x00FFFFFF);
        int cyan = (Math.round(alpha * 0.55F) << 24) | 0x32F0FF;
        int white = (alpha << 24) | 0xFFFFFF;

        graphics.pose().pushPose();
        graphics.pose().translate(cx + sliceShift, cy, 0);
        graphics.pose().scale(scale, scale, 1.0F);
        graphics.drawCenteredString(font, title, 2, 1, acc);
        graphics.drawCenteredString(font, title, -2, 0, cyan);
        graphics.drawCenteredString(font, title, 0, 0, white);
        graphics.pose().popPose();
    }

    private static void drawCornerTelemetry(GuiGraphics graphics, Font font, int w, int h, float t, boolean victory) {
        int topY = Math.max(18, Math.round(h * 0.092F));
        int accent = victory ? 0xB8FF3250 : 0xB8CF66FF;
        String left = victory
                ? String.format("SYS://OVERWRITE  HEX:0x%02X%02X", ((int) (t * 15)) & 0xFF, ((int) (t * 29)) & 0xFF)
                : String.format("ERR://REALITY_FAIL  SYNC:%02d%%", Math.max(0, 99 - (int) (t * 0.35F)));
        String right = victory ? "CHUNK_GRID: LOCKED" : "CORE_STATUS: SHATTERED";
        graphics.drawString(font, left, 14, topY, accent, false);
        graphics.drawString(font, right, w - font.width(right) - 14, topY, accent, false);
    }

    private static void drawSegmentedRing(Matrix4f matrix, float cx, float cy, float inner, float outer,
            int segments, float angleOffsetDeg, int argb) {
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        boolean wrote = false;
        float step = 360.0F / segments;
        for (int i = 0; i < segments; i++) {
            if (i % 3 == 2) {
                continue;
            }
            float a0 = (angleOffsetDeg + i * step) * Mth.DEG_TO_RAD;
            float a1 = (angleOffsetDeg + (i + 0.72F) * step) * Mth.DEG_TO_RAD;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            buf.addVertex(matrix, cx + c0 * inner, cy + s0 * inner, 0.0F).setColor(argb);
            buf.addVertex(matrix, cx + c0 * outer, cy + s0 * outer, 0.0F).setColor(argb);
            buf.addVertex(matrix, cx + c1 * outer, cy + s1 * outer, 0.0F).setColor(argb);
            buf.addVertex(matrix, cx + c1 * inner, cy + s1 * inner, 0.0F).setColor(argb);
            wrote = true;
        }
        if (wrote) {
            MeshData mesh = buf.build();
            if (mesh != null) {
                BufferUploader.drawWithShader(mesh);
            }
        }
    }
}
