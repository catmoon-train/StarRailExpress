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

package io.wifi.starrailexpress.client.gui;

import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.cca.SREMonitorWorldComponent;
import io.wifi.starrailexpress.client.ReporterTerminalClient;
import io.wifi.starrailexpress.client.SecurityCameraClientState;
import io.wifi.starrailexpress.content.block_entity.CameraBlockEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.player.Player;

public class SecurityCameraHUD {
    // private static final ResourceLocation SECURITY_MONITOR_TEXTURE =
    // ResourceLocation.fromNamespaceAndPath("starrailexpress",
    // "textures/gui/security_monitor.png");
    private static final int HUD_WIDTH = 160;
    private static long lastBlinkSwitchTime = System.currentTimeMillis();
    private static boolean shouldBlink = false;

    public static void render(GuiGraphics guiGraphics, int screenWidth, int screenHeight) {
        boolean reporterMode = ReporterTerminalClient.isActive();
        if (!(SecurityCameraClientState.isInSecurityMode() || reporterMode)
                || !SREClientConfig.instance().enableSecurityCameraHUD) {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        Player player = minecraft.player;
        if (player == null) {
            return;
        }
        BlockPos cameraPos = SecurityCameraClientState.getCurrentCameraPos();
        boolean isBroken = false;

        // 记者终端看的是玩家视角，与监控器的损坏状态无关
        if (!reporterMode && !SecurityCameraClientState.isArenaViewer()) {
            if (SREMonitorWorldComponent.KEY.get(minecraft.level).isBroken()) {
                renderRawColorBackground(guiGraphics, screenWidth, screenHeight, java.awt.Color.BLACK.getRGB());
                isBroken = true;
            } else {
                if (cameraPos == null)
                    isBroken = true;
                if (!isBroken) {
                    if (minecraft.level.getBlockEntity(cameraPos) instanceof CameraBlockEntity cbe) {
                        // SRE.LOGGER.info("brokenTime: "+cbe.getBrokenTime());
                        if (cbe.isBroken()) {
                            isBroken = true;
                        }
                    }
                }
                if (isBroken) {
                    renderRawColorBackground(guiGraphics, screenWidth, screenHeight, java.awt.Color.BLACK.getRGB());
                }
            }
        }
        // 更新闪烁效果
        updateBlinkEffect();

        // 渲染摄像头信息
        renderCameraInfo(guiGraphics, screenWidth, screenHeight);

        // 渲染退出提示
        renderExitHint(guiGraphics, screenWidth, screenHeight);

        // 渲染状态指示器
        renderStatusIndicator(guiGraphics, screenWidth, screenHeight, isBroken);
    }

    private static void renderRawColorBackground(GuiGraphics guiGraphics, int screenWidth, int screenHeight,
            int color) {
        guiGraphics.fill(0, 0, screenWidth, screenHeight, color);
    }

    private static void renderCameraInfo(GuiGraphics guiGraphics, int screenWidth, int screenHeight) {
        Minecraft minecraft = Minecraft.getInstance();
        Font font = minecraft.font;
        Component cameraInfo;
        if (ReporterTerminalClient.isActive()) {
            String targetName = ReporterTerminalClient.currentTargetName();
            if (targetName.isEmpty()) return;
            cameraInfo = Component.literal("TARGET: " + targetName);
        } else if (SecurityCameraClientState.isArenaViewer()) {
            cameraInfo = Component.translatable("hud.noellesroles.rival_blades.viewer.angle",
                    SecurityCameraClientState.getArenaAngle() + 1);
        } else if (SecurityCameraClientState.isPortableCamera()) {
            BlockPos cameraPos = SecurityCameraClientState.getCurrentCameraPos();
            if (cameraPos == null) return;
            cameraInfo = Component.translatable("hud.noellesroles.portable_camera.info",
                    cameraPos.getX(), cameraPos.getY(), cameraPos.getZ());
        } else {
            BlockPos cameraPos = SecurityCameraClientState.getCurrentCameraPos();
            if (cameraPos == null) return;
            cameraInfo = Component.literal("CAM: X=" + cameraPos.getX() + " Y=" + cameraPos.getY() + " Z=" + cameraPos.getZ());
        }

        int x = (screenWidth - font.width(cameraInfo)) / 2;
        guiGraphics.drawString(font, cameraInfo.copy().withStyle(ChatFormatting.GOLD), x, 18, 0xFFFFFFFF, false);

        // 绘制一个简单的摄像头图标
        renderCameraIcon(guiGraphics, screenWidth / 2 + HUD_WIDTH / 2 - 15, 15);
    }

    private static void renderCameraIcon(GuiGraphics guiGraphics, int x, int y) {
        // 简单绘制一个摄像头图标
        guiGraphics.fill(x, y, x + 10, y + 6, 0xFF00FF00); // 矩形摄像头本体
        guiGraphics.fill(x + 10, y + 1, x + 14, y + 5, 0xFF008800); // 镜头部分
        // 绘制摄像头指示灯
        guiGraphics.fill(x + 14, y + 2, x + 16, y + 4, shouldBlink ? 0xFFFF0000 : 0xFF00FF00); // 红色/绿色指示灯
    }

    private static void renderExitHint(GuiGraphics guiGraphics, int screenWidth, int screenHeight) {
        Minecraft minecraft = Minecraft.getInstance();
        Font font = minecraft.font;

        MutableComponent exitHint = ReporterTerminalClient.isActive()
                ? Component.translatable("screen.starrailexpress.reporter_terminal.exit")
                : SecurityCameraClientState.isArenaViewer()
                        ? Component.translatable("hud.noellesroles.rival_blades.viewer.controls",
                                Component.keybind("key.attack"), Component.keybind("key.use"), Component.keybind("key.sneak"))
                : Component.translatable("screen.starrailexpress.security_monitor.exit",
                        Component.keybind("key.sneak"));
        int textWidth = font.width(exitHint);
        int x = (screenWidth - textWidth) / 2;
        int y = screenHeight - 36; // 屏幕底部

        guiGraphics.drawString(font, exitHint.withStyle(ChatFormatting.GRAY), x, y, 0xFFFFFFFF,
                true);
    }

    public static void renderCameraFeed(GuiGraphics guiGraphics, int screenWidth, int screenHeight) {
        boolean reporterMode = ReporterTerminalClient.isActive();
        if (!reporterMode && (SecurityCameraClientState.isArenaViewer() || !SecurityCameraClientState.hasMonitorFeed())) return;
        if (!(SecurityCameraClientState.isInSecurityMode() || reporterMode)
                || !SREClientConfig.instance().enableSecurityCameraHUD) {
            return;
        }
        int feedWidth = screenWidth / 4;
        int feedHeight = screenHeight / 4;
        int x = 10; // 左上角
        int y = 10;

        // 绘制摄像头画面区域的边框
        int borderColor = shouldBlink ? 0xFFFF0000 : 0xFF00FF00;
        guiGraphics.fill(x, y, x + feedWidth, y + 2, borderColor); // 顶边框
        guiGraphics.fill(x, y, x + 2, y + feedHeight, borderColor); // 左边框
        guiGraphics.fill(x, y + feedHeight - 2, x + feedWidth, y + feedHeight, borderColor); // 底边框
        guiGraphics.fill(x + feedWidth - 2, y, x + feedWidth, y + feedHeight, borderColor); // 右边框

        // 正在观察的实时画面；离屏帧还没准备好时退回深色底。
        if (!SecurityMonitorFeedRenderer.draw(guiGraphics, x + 2, y + 2, feedWidth - 4, feedHeight - 4)) {
            guiGraphics.fill(x + 2, y + 2, x + feedWidth - 2, y + feedHeight - 2, 0xFF111111);
        }

        // 绘制画面标题
        Minecraft minecraft = Minecraft.getInstance();
        Font font = minecraft.font;
        String feedTitle = reporterMode ? "REPORTER FEED" : "SECURITY MONITOR";
        int titleWidth = font.width(feedTitle);
        int titleX = x + (feedWidth - titleWidth) / 2;
        int titleY = y + 8;

        guiGraphics.drawString(font, Component.literal(feedTitle).withStyle(ChatFormatting.GREEN), titleX, titleY,
                0xFFFFFFFF, false);

        // 绘制摄像头编号 / 目标序号
        String camId;
        if (reporterMode) {
            int count = ReporterTerminalClient.targetCount();
            camId = count > 0 ? (ReporterTerminalClient.targetNumber() + "/" + count) : "-";
        } else {
            camId = "UNKNOWN";
            if (SecurityCameraClientState.lastCameraId >= 0) {
                camId = String.valueOf(SecurityCameraClientState.lastCameraId + 1);
            }
        }
        String camNumber = "CAM " + camId;
        int numberWidth = font.width(camNumber);
        int numberX = x + (feedWidth - numberWidth) / 2;
        int numberY = y + 20;

        guiGraphics.drawString(font, Component.literal(camNumber).withStyle(ChatFormatting.AQUA), numberX, numberY,
                0xFFFFFFFF, false);

        // 绘制时间戳
        String timeString = getCurrentTimeString();
        int timeWidth = font.width(timeString);
        int timeX = x + (feedWidth - timeWidth) / 2;
        int timeY = y + feedHeight - 15;

        guiGraphics.drawString(font, Component.literal(timeString).withStyle(ChatFormatting.GRAY), timeX, timeY,
                0xFFFFFFFF, false);
    }

    private static void renderStatusIndicator(GuiGraphics guiGraphics, int screenWidth, int screenHeight,
            boolean isBroken) {
        Minecraft minecraft = Minecraft.getInstance();
        Font font = minecraft.font;

        String status = isBroken ? "BROKEN" : "STREAMING";
        int y = 35; // 在摄像头信息下方
        Component indicatorTag = Component.literal(status)
                .withStyle(isBroken ? ChatFormatting.RED : ChatFormatting.GREEN);
        int textWidth = font.width(indicatorTag);
        int x = (screenWidth - textWidth) / 2;
        // 绘制状态背景
        guiGraphics.fill(x - 5, y - 2, x + textWidth + 5, y + font.lineHeight + 2, 0x88000000); // 半透明黑色背景
        guiGraphics.drawString(font, indicatorTag, x, y, 0xFFFFFFFF, false);
    }

    private static String getCurrentTimeString() {
        // 简单的时间戳，实际实现可能需要更精确的时间
        long gameTime = System.currentTimeMillis() / 50;
        long seconds = (gameTime / 20) % 60;
        long minutes = (gameTime / (20 * 60)) % 60;
        long hours = (gameTime / (20 * 60 * 60)) % 24;
        return String.format("%02d:%02d:%02d", (int) hours, (int) minutes, (int) seconds);
    }

    private static void updateBlinkEffect() {
        long currentTime = System.currentTimeMillis();
        if (currentTime - lastBlinkSwitchTime > 500) { // 每0.5秒切换一次
            shouldBlink = !shouldBlink;
            lastBlinkSwitchTime = currentTime;
        }
    }

    public static void onCameraSwitch() {
        lastBlinkSwitchTime = System.currentTimeMillis();
        shouldBlink = true;
    }
}
