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

package org.agmas.noellesroles.client.exposure;

import io.github.mortuusars.exposure.client.camera.CameraClient;
import io.github.mortuusars.exposure.client.camera.viewfinder.ViewfinderCameraControlsScreen;
import io.github.mortuusars.exposure.client.gui.screen.camera.CameraAttachmentsScreen;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.event.client.OnGameFinishedClient;
import io.wifi.starrailexpress.event.client.OnGameStartedClient;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;

/**
 * Exposure（拾光定影）相机页面的统一关闭工具。
 *
 * <p>SRE 的对局流程存在大量远距离传送（开局集结、会议结束回房、房间轮换、结算回大厅等）。
 * 玩家在传送瞬间如果正开着 exposure 的相机，取景器仍然停留在旧位置，表现为
 * 「画面卡在旧房间」「界面关不掉」「传送后还能偷看到远处」等问题。
 * 这里统一提供关闭入口，覆盖三类相机相关页面：</p>
 *
 * <ul>
 *   <li><b>相机视角</b>：取景器（exposure 的 active camera），关闭后恢复原本的视角渲染；</li>
 *   <li><b>相机界面</b>：相机控制界面（{@code ViewfinderCameraControlsScreen}）；</li>
 *   <li><b>相机 GUI</b>：相机配件界面（{@code CameraAttachmentsScreen}），它是容器界面，
 *       必须连同容器一起关闭，否则服务端会残留一个「幽灵容器」。</li>
 * </ul>
 *
 * <p>触发时机：</p>
 * <ol>
 *   <li><b>开局 / 结算</b>：通过 {@link OnGameStartedClient} 与 {@link OnGameFinishedClient} 主动关闭；</li>
 *   <li><b>远距离传送</b>：客户端每 tick 比对本地玩家位置，单 tick 内位移超过
 *       {@link #TELEPORT_DISTANCE} 格即视为跨房间传送，此时关闭所有相机页面。</li>
 * </ol>
 */
public final class ExposureCameraCleaner {

    /** 判定「远距离传送」的阈值（格）。单 tick 内位移超过该距离即认为被传送走。 */
    public static final double TELEPORT_DISTANCE = 100.0D;

    private static boolean hasLastPosition = false;
    private static double lastX = 0.0D;
    private static double lastY = 0.0D;
    private static double lastZ = 0.0D;

    private ExposureCameraCleaner() {
    }

    public static void register() {
        // 1) 开局 / 结算：强制收起所有相机页面。
        //    这两个客户端事件是在网络线程上派发的，真正的界面操作必须切回客户端主线程。
        OnGameStartedClient.EVENT.register(() -> runOnClientThread(ExposureCameraCleaner::closeAll));
        OnGameFinishedClient.EVENT.register(() -> runOnClientThread(ExposureCameraCleaner::closeAll));
        // 2) 远距离传送：被传送走时相机取景位置已经失效，必须一起关掉。
        ClientTickEvents.END_CLIENT_TICK.register(ExposureCameraCleaner::tick);
        // 3) 断线重连：重置位置追踪，避免用上一个世界的坐标做差。
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> resetTracking());
    }

    // ------------------------------------------------------------------ 对外入口

    /**
     * 关闭当前所有 exposure 相机页面（相机视角 + 相机界面 + 相机 GUI）。
     *
     * <p>可以在客户端主线程直接调用；内部对 exposure 的调用都做了保护，
     * 即使 exposure 的实现变化也不会把 SRE 的流程打断。</p>
     */
    public static void closeAll() {
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.player == null) {
            return;
        }
        LocalPlayer player = client.player;

        // 1) 相机视角（取景器）与相机控制界面。
        //    deactivate() 内部会移除 active camera → 移除取景器 → 关闭相机控制界面，
        //    同时通知服务端该玩家不再使用这台相机。
        try {
            if (CameraClient.isActive()) {
                CameraClient.deactivate();
            } else {
                CameraClient.removeViewfinder();
            }
        } catch (Throwable t) {
            SRE.LOGGER.warn("[SRE-Exposure] 关闭相机视角时出错", t);
        }

        // 2) 相机 GUI（相机配件界面）：容器界面要连同容器一起关闭。
        Screen screen = client.screen;
        if (screen instanceof CameraAttachmentsScreen) {
            try {
                if (player.containerMenu != player.inventoryMenu) {
                    // closeContainer() 会同步给服务端关闭容器，并把界面收回。
                    player.closeContainer();
                } else {
                    client.setScreen(null);
                }
            } catch (Throwable t) {
                SRE.LOGGER.warn("[SRE-Exposure] 关闭相机配件界面时出错", t);
                client.setScreen(null);
            }
        } else if (screen instanceof ViewfinderCameraControlsScreen) {
            // 走到这里说明取景器已经被移除了，但控制界面还开着，直接收掉。
            client.setScreen(null);
        }
    }

    /** 当前是否正开着 exposure 的相机页面（用于避免无谓的服务端通信）。 */
    public static boolean hasOpenCameraUi(Minecraft client) {
        if (client == null || client.player == null) {
            return false;
        }
        try {
            if (CameraClient.isActive()) {
                return true;
            }
        } catch (Throwable ignored) {
            // exposure 状态异常时按「没有开相机」处理
        }
        return isCameraScreen(client.screen);
    }

    // ------------------------------------------------------------------ 远距离传送

    private static void tick(Minecraft client) {
        LocalPlayer player = client.player;
        if (player == null || client.level == null) {
            resetTracking();
            return;
        }
        double x = player.getX();
        double y = player.getY();
        double z = player.getZ();
        if (!hasLastPosition) {
            hasLastPosition = true;
            lastX = x;
            lastY = y;
            lastZ = z;
            return;
        }
        double dx = x - lastX;
        double dy = y - lastY;
        double dz = z - lastZ;
        lastX = x;
        lastY = y;
        lastZ = z;
        // 单 tick 内位移超过阈值：只可能是传送（正常移动一 tick 最多零点几格）。
        double limit = TELEPORT_DISTANCE * TELEPORT_DISTANCE;
        if (dx * dx + dy * dy + dz * dz > limit && hasOpenCameraUi(client)) {
            closeAll();
        }
    }

    private static void resetTracking() {
        hasLastPosition = false;
        lastX = 0.0D;
        lastY = 0.0D;
        lastZ = 0.0D;
    }

    // ------------------------------------------------------------------ 辅助

    /** 是否是 exposure 的相机相关界面。 */
    private static boolean isCameraScreen(Screen screen) {
        return screen instanceof CameraAttachmentsScreen
                || screen instanceof ViewfinderCameraControlsScreen;
    }

    /** 把界面相关操作切回客户端主线程执行。 */
    private static void runOnClientThread(Runnable action) {
        Minecraft client = Minecraft.getInstance();
        if (client == null) {
            return;
        }
        client.execute(action);
    }
}
