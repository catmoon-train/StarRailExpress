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
 * 命令方块结局演出的 2D 赛博终端 / 故障字效 HUD 渲染器（对齐 260t 破碎 / 300t 获胜时间轴）。
 *
 * <p>缺失贴图故障块仅克制地点缀在屏幕四角与边栏附近，确保主体 3D 世界始终清晰可见。</p>
 */
@Environment(EnvType.CLIENT)
public final class CommandBlockFinaleHudRenderer {
    private static final String[] HEX_BYTES = {
            "C8", "BA", "45", "C1", "13", "D4", "BF", "76",
            "8E", "F5", "1F", "6E", "A2", "AB", "0C", "7A",
            "5F", "27", "70", "6C", "0F", "AA", "5C", "4D"
    };

    private static final String[] LOG_LINES = {
            "EXEC /override --force --world=*",
            "AUTH_TOKEN: 0xC8BA45C1 [ROOT]",
            "ENTITY_POOL -> LOCKED (100%)",
            "REALITY_ANCHOR: CORRUPTED",
            "PURGING CHUNKS [0x00..0xFF]...",
            "SYS.KERNEL: OVERWRITE GRANTED",
            "ERR_VOID_BREACH // DEPTH=-INF"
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
        float enter = CommandBlockFinaleClient.smooth(t / 12.0F);
        int barH = Math.max(18, Math.round(h * 0.105F * enter));
        int barColor = 0xEC000000;
        graphics.fill(0, 0, w, barH, barColor);
        graphics.fill(0, h - barH, w, h, barColor);

        int lineColor = CommandBlockFinaleClient.isVictory() ? 0x99FF1E42 : 0x99C84BFF;
        if (t < dur - 28.0F) {
            graphics.fill(0, barH, w, barH + 1, lineColor);
            graphics.fill(0, h - barH - 1, w, h - barH, lineColor);
        }
    }

    // ==================== 1. 命令方块破碎 HUD（260 tick / 13.0 秒） ====================

    private static void renderDestroyedHud(GuiGraphics graphics, Font font, int w, int h, float t) {
        int cx = w / 2;
        int cy = h / 2;

        if (t < 64.0F) {
            // Shot 1-2: 核心过载警告 + 完整度归零
            float p = t / 64.0F;
            boolean blink = ((int) (t * 0.55F) % 2) == 0;
            int barW = Math.min(220, w - 60);
            int barX = cx - barW / 2;
            int barY = h - Math.max(46, Math.round(h * 0.175F));

            String header = Component.translatable("hud.noellesroles.command_block.finale.overload").getString();
            graphics.drawCenteredString(font, header, cx, barY - 14, blink ? 0xFFFF66FF : 0xFFFF3868);
            graphics.fill(barX - 2, barY - 2, barX + barW + 2, barY + 8, 0xAA160824);
            graphics.fill(barX, barY, barX + barW, barY + 6, 0x66401860);
            int remain = Math.max(0, Math.round(barW * (1.0F - p)));
            if (remain > 0) {
                graphics.fill(barX, barY, barX + remain, barY + 6, 0xFFE24CFF);
            }
            String pct = p > 0.90F ? "ERR // 000%" : String.format("%03d%%", Math.max(0, Math.round((1.0F - p) * 24.0F)));
            graphics.drawCenteredString(font, pct, cx, barY + 11, 0xFFE7D4FF);
            drawCornerTelemetry(graphics, font, w, h, t, false);
        } else if (t < 118.0F) {
            // 爆碎砸屏大字：核心破碎
            float age = t - 64.0F;
            float slam = 1.0F + (1.0F - CommandBlockFinaleClient.smooth(age / 7.0F)) * 0.65F;
            String title = Component.translatable("hud.noellesroles.command_block.finale.shattered").getString();
            String sub = Component.translatable("hud.noellesroles.command_block.finale.shattered_sub").getString();
            drawGlitchSlamTitle(graphics, font, title, sub, cx, cy - 10, slam, age, 0xFFCC38FF, 0xFF38F0FF, true);
            drawEdgeMissingSquares(graphics, w, h, t, 4);
        } else if (t < 224.0F) {
            // 世界碎裂与穿行阶段的克制边角点缀
            drawEdgeMissingSquares(graphics, w, h, t, 5);
            drawCornerTelemetry(graphics, font, w, h, t, false);
            if (t >= 134.0F && t < 178.0F) {
                String title = Component.translatable("hud.noellesroles.command_block.finale.annihilating").getString();
                drawWideGlitchBanner(graphics, font, title, cx, Math.round(h * 0.22F), 2.4F, t, 0xFFDC44FF);
            }
        } else {
            // 终末清除落版
            float fadeIn = CommandBlockFinaleClient.smooth((t - 234.0F) / 12.0F);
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

    // ==================== 2. 命令方块获胜 HUD（300 tick / 15.0 秒） ====================

    private static void renderVictoryHud(GuiGraphics graphics, Font font, int w, int h, float t) {
        int cx = w / 2;
        int cy = h / 2;

        if (t < 54.0F) {
            // Shot 1 (0..54): 旋转青色身份校验圆环 + 5 个漂浮代码框 + 环形猩红十六进制矩阵
            float p = Mth.clamp(t / 54.0F, 0.0F, 1.0F);
            renderVerificationReticle(graphics, font, w, h, cx, cy, t, p);
            renderFloatingTerminalBoxes(graphics, font, w, h, t, p);
            if (t >= 26.0F) {
                float hexP = CommandBlockFinaleClient.smooth((t - 26.0F) / 10.0F);
                renderCrimsonHexRing(graphics, font, cx, cy, Math.min(w, h) * 0.34F, t, hexP);
            }
        } else if (t < 96.0F) {
            // Shot 2 (54..96): 6 尊传说巨人依次降临 + 终末许可大字
            float age = t - 54.0F;
            if (age < 26.0F) {
                float slam = 1.0F + (1.0F - CommandBlockFinaleClient.smooth(age / 5.0F)) * 0.62F;
                String title = Component.translatable("hud.noellesroles.command_block.finale.access_granted").getString();
                String sub = Component.translatable("hud.noellesroles.command_block.finale.access_granted_sub").getString();
                drawGlitchSlamTitle(graphics, font, title, sub, cx, Math.round(h * 0.20F), slam * 0.85F, age,
                        0xFFFF1830, 0xFFFF7088, false);
            }
            drawCornerTelemetry(graphics, font, w, h, t, true);
        } else if (t < 126.0F) {
            // Shot 3 (96..126): 极仰角直视天穹巨块 + 超宽字距水平撕裂巨字
            String title = Component.translatable("hud.noellesroles.command_block.finale.command_wide").getString();
            graphics.fill(0, 0, w, h, 0x44000000);
            drawWideGlitchBanner(graphics, font, title, cx, cy - 14, 4.2F, t, 0xFFFF1A2E);
        } else if (t < 266.0F) {
            // Shot 4-6: 猩红苍穹大爆发 / 区块网格扫描 / 深渊塌陷
            drawEdgeMissingSquares(graphics, w, h, t, t >= 214.0F ? 6 : 4);
            drawCornerTelemetry(graphics, font, w, h, t, true);
            if (t < 164.0F) {
                float age = t - 126.0F;
                float slam = 1.0F + (1.0F - CommandBlockFinaleClient.smooth(age / 6.0F)) * 0.42F;
                String title = Component.translatable("hud.noellesroles.command_block.finale.overwrite_title").getString();
                String sub = Component.translatable("hud.noellesroles.command_block.finale.overwrite_sub").getString();
                drawGlitchSlamTitle(graphics, font, title, sub, cx, cy - 6, slam * 0.88F, age,
                        0xFFFF1834, 0xFF32F2FF, true);
            } else if (t >= 218.0F && t < 258.0F) {
                String purge = Component.translatable("hud.noellesroles.command_block.finale.chunk_purge").getString();
                drawWideGlitchBanner(graphics, font, purge, cx, Math.round(h * 0.21F), 2.1F, t, 0xFFFF1E42);
            }
        } else {
            // Shot 7: 终末覆写黑屏落版
            float fadeIn = CommandBlockFinaleClient.smooth((t - 274.0F) / 12.0F);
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

    // ==================== 赛博矢量与故障字效组件 ====================

    private static void renderVerificationReticle(GuiGraphics graphics, Font font, int w, int h,
            int cx, int cy, float t, float progress) {
        float baseR = Math.min(w, h) * 0.21F;
        Matrix4f mat = graphics.pose().last().pose();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        int cyanBright = 0xE044F0FF;
        int cyanMid = 0x9930C8E8;
        int crimsonHint = progress > 0.65F ? 0xD8FF2244 : 0x7736E0FF;

        drawSegmentedRing(mat, cx, cy, baseR * 0.96F, baseR * 1.04F, 24, t * 2.0F, cyanBright);
        drawSegmentedRing(mat, cx, cy, baseR * 0.72F, baseR * 0.78F, 16, -t * 3.2F, crimsonHint);
        drawSegmentedRing(mat, cx, cy, baseR * 1.15F, baseR * 1.19F, 36, t * 0.9F, cyanMid);
        RenderSystem.disableBlend();

        graphics.pose().pushPose();
        graphics.pose().translate(cx, cy - 6, 0);
        graphics.pose().scale(2.2F, 2.2F, 1.0F);
        graphics.drawCenteredString(font, "[  ]", 0, 0, 0xFFF0FFFF);
        graphics.pose().popPose();

        String verifyTitle = Component.translatable("hud.noellesroles.command_block.finale.verifying").getString();
        graphics.drawCenteredString(font, "IDENTITY VERIFICATION", cx, Math.round(cy - baseR - 26), 0xAA66F2FF);
        graphics.drawCenteredString(font, verifyTitle, cx, Math.round(cy - baseR - 14), 0xFFF2FFFF);

        int barW = Math.round(baseR * 1.45F);
        int barX = cx - barW / 2;
        int barY = Math.round(cy + baseR + 14);
        int pct = Mth.clamp(Math.round(progress * 100.0F), 0, 100);
        String barLabel = Component.translatable("hud.noellesroles.command_block.finale.protocol_load",
                String.format("%03d%%", pct)).getString();
        graphics.drawCenteredString(font, barLabel, cx, barY - 11, 0xFFD8FFFF);
        graphics.fill(barX - 1, barY - 1, barX + barW + 1, barY + 6, 0xCC0A222E);
        int filled = Math.round(barW * progress);
        if (filled > 0) {
            graphics.fill(barX, barY, barX + filled, barY + 5, progress > 0.78F ? 0xFFFF2848 : 0xFF44F2FF);
        }
    }

    private static void renderFloatingTerminalBoxes(GuiGraphics graphics, Font font, int w, int h, float t, float p) {
        int[][] boxes = {
                {16, Math.round(h * 0.20F), 132, 46},
                {w - 152, Math.round(h * 0.22F), 136, 48},
                {24, Math.round(h * 0.62F), 144, 44},
                {w - 160, Math.round(h * 0.60F), 142, 46},
                {Math.round(w * 0.14F), Math.round(h * 0.42F), 118, 36}
        };
        int showCount = Math.min(boxes.length, 1 + (int) (p * boxes.length * 1.4F));
        int scroll = (int) (t * 0.55F);
        for (int i = 0; i < showCount; i++) {
            int bx = boxes[i][0];
            int by = boxes[i][1];
            int bw = boxes[i][2];
            int bh = boxes[i][3];
            if (bx + bw > w - 4 || bx < 4) {
                continue;
            }
            graphics.fill(bx, by, bx + bw, by + bh, 0x8806141E);
            int border = (i % 2 == 0) ? 0xBB3BE8FF : 0xBBFF2A52;
            graphics.fill(bx, by, bx + bw, by + 1, border);
            graphics.fill(bx, by + bh - 1, bx + bw, by + bh, border);
            graphics.fill(bx, by, bx + 1, by + bh, border);
            graphics.fill(bx + bw - 1, by, bx + bw, by + bh, border);

            graphics.pose().pushPose();
            graphics.pose().translate(bx + 5, by + 5, 0);
            graphics.pose().scale(0.68F, 0.68F, 1.0F);
            for (int line = 0; line < 3; line++) {
                String txt = LOG_LINES[(scroll + i * 2 + line) % LOG_LINES.length];
                graphics.drawString(font, txt, 0, line * 12, 0xCC98F6FF, false);
            }
            graphics.pose().popPose();
        }
    }

    private static void renderCrimsonHexRing(GuiGraphics graphics, Font font, int cx, int cy,
            float radius, float t, float alpha) {
        int a = Mth.clamp(Math.round(alpha * 220.0F), 0, 255);
        if (a < 8) {
            return;
        }
        int col = (a << 24) | 0xFF2A3E;
        int count = 24;
        for (int i = 0; i < count; i++) {
            double ang = (i / (double) count) * Math.PI * 2.0D + t * 0.042D;
            int x = cx + Math.round((float) Math.cos(ang) * radius) - 6;
            int y = cy + Math.round((float) Math.sin(ang) * radius) - 4;
            String hex = HEX_BYTES[(i + (int) (t * 0.45F)) % HEX_BYTES.length];
            graphics.drawString(font, hex, x, y, col, false);
        }
    }

    private static void drawGlitchSlamTitle(GuiGraphics graphics, Font font, String title, String sub,
            int cx, int cy, float scaleMul, float age, int shadowColor, int altColor, boolean sliceJitter) {
        int rawW = Math.max(1, font.width(title));
        float baseScale = Math.min(4.2F, (graphics.guiWidth() - 48.0F) / rawW) * scaleMul;
        float jitterX = sliceJitter && age < 14.0F ? Mth.sin(age * 9.3F) * 2.8F : 0.0F;
        float jitterY = sliceJitter && age < 14.0F ? Mth.cos(age * 11.1F) * 1.4F : 0.0F;

        graphics.pose().pushPose();
        graphics.pose().translate(cx + jitterX, cy + jitterY, 0);
        graphics.pose().scale(baseScale, baseScale, 1.0F);
        graphics.drawCenteredString(font, title, 2, 1, shadowColor);
        graphics.drawCenteredString(font, title, -2, -1, (altColor & 0x00FFFFFF) | 0xAA000000);
        graphics.drawCenteredString(font, title, 0, 0, 0xFFFFFFFF);
        graphics.pose().popPose();

        int lineHalf = Math.min(graphics.guiWidth() / 2 - 24, Math.round(rawW * baseScale * 0.56F) + 20);
        int lineY = cy + Math.round(font.lineHeight * baseScale) + 6;
        graphics.fill(cx - lineHalf, lineY, cx + lineHalf, lineY + 2, shadowColor);

        if (sub != null && !sub.isEmpty()) {
            graphics.drawCenteredString(font, sub, cx, lineY + 7, 0xFFE8E8F0);
        }
    }

    private static void drawWideGlitchBanner(GuiGraphics graphics, Font font, String title,
            int cx, int cy, float targetScale, float t, int accentColor) {
        int rawW = Math.max(1, font.width(title));
        float scale = Math.min(targetScale, (graphics.guiWidth() - 36.0F) / rawW);
        int sliceShift = (((int) (t * 6.0F)) % 4 == 0) ? Math.round(Mth.sin(t * 15.0F) * 4.5F) : 0;

        graphics.pose().pushPose();
        graphics.pose().translate(cx + sliceShift, cy, 0);
        graphics.pose().scale(scale, scale, 1.0F);
        graphics.drawCenteredString(font, title, 2, 1, accentColor);
        graphics.drawCenteredString(font, title, -2, 0, 0x9932F0FF);
        graphics.drawCenteredString(font, title, 0, 0, 0xFFFFFFFF);
        graphics.pose().popPose();

        int stripW = Math.round(rawW * scale) + 22;
        for (int i = 0; i < 3; i++) {
            float hash = Mth.sin(t * 11.7F + i * 19.3F);
            if (hash > 0.45F) {
                int sy = cy + Math.round((i * 0.30F) * font.lineHeight * scale);
                int sx = cx - stripW / 2 + Math.round(Mth.cos(t * 8.1F + i * 7.0F) * 18.0F);
                graphics.fill(sx, sy, sx + stripW, sy + 2,
                        (i % 2 == 0) ? 0xCC050208 : (accentColor & 0x00FFFFFF) | 0x99000000);
            }
        }
    }

    /** 仅在屏幕左右边缘点缀少量紫黑缺失贴图块，绝不遮挡画面中央的 3D 世界。 */
    private static void drawEdgeMissingSquares(GuiGraphics graphics, int w, int h, float t, int count) {
        int step = (int) (t * 0.42F);
        int marginX = Math.max(24, Math.round(w * 0.16F));
        int topSafe = Math.max(24, Math.round(h * 0.13F));
        int spanY = Math.max(24, h - topSafe * 2 - 24);
        for (int i = 0; i < count; i++) {
            int hash = (step * 73856093) ^ (i * 19349663);
            hash = (hash ^ (hash >>> 13)) * 1274126177;
            boolean rightSide = (hash & 1) != 0;
            int size = 10 + Math.abs((hash >>> 16) % 14);
            int rx = rightSide
                    ? w - marginX + Math.abs((hash >>> 2) % Math.max(1, marginX - size - 6))
                    : 6 + Math.abs((hash >>> 2) % Math.max(1, marginX - size - 6));
            int ry = topSafe + Math.abs((hash >>> 8) % spanY);
            int half = size / 2;
            graphics.fill(rx, ry, rx + half, ry + half, 0xCCFF00FF);
            graphics.fill(rx + half, ry, rx + size, ry + half, 0xCC08040C);
            graphics.fill(rx, ry + half, rx + half, ry + size, 0xCC08040C);
            graphics.fill(rx + half, ry + half, rx + size, ry + size, 0xCCFF00FF);
        }
    }

    private static void drawCornerTelemetry(GuiGraphics graphics, Font font, int w, int h, float t, boolean victory) {
        int topY = Math.max(22, Math.round(h * 0.12F));
        int accent = victory ? 0xCCFF3250 : 0xCCCF66FF;
        String left = victory
                ? String.format("SYS://OVERWRITE  HEX:0x%02X%02X", ((int) (t * 17)) & 0xFF, ((int) (t * 31)) & 0xFF)
                : String.format("ERR://REALITY_FAIL  SYNC:%02d%%", Math.max(0, 99 - (int) (t * 0.5F)));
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
