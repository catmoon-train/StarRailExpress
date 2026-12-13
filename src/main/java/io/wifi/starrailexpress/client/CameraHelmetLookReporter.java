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

package io.wifi.starrailexpress.client;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.packet.CameraHelmetLookC2SPacket;

/**
 * 摄像头盔佩戴者：按需把自己的第一人称视角上报给服务端。
 *
 * <p>
 * 只有服务端通知「有人在通过记者终端看你」时才上报，而且：
 * <ul>
 *   <li>一 tick 最多发一次（20Hz 足够让观察端插值出流畅画面）；</li>
 *   <li>视角没变（变化小于 {@link #MIN_DELTA} 度）就不发。</li>
 * </ul>
 * 因此没人观察时这条链路的带宽占用为 0，转头时才产生少量小包。
 */
public final class CameraHelmetLookReporter {

    /** 视角变化小于这个角度就不发包（单位：度）。 */
    private static final float MIN_DELTA = 0.01F;

    /** 服务端是否告知「有人在看你」。 */
    private static boolean watched;
    /** 上一 tick 是否还戴着摄像头盔（用来识别戴上 / 摘下的瞬间）。 */
    private static boolean helmetOn = false;
    /** 上一次上报的视角。 */
    private static float lastYaw = Float.NaN;
    private static float lastPitch = Float.NaN;

    private CameraHelmetLookReporter() {
    }

    /** 注册客户端 tick 钩子（由客户端初始化调用一次）。 */
    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(CameraHelmetLookReporter::tick);
    }

    /** 服务端通知「有人在看你 / 没人看你了」。 */
    public static void setWatched(boolean value) {
        if (watched == value) {
            return;
        }
        watched = value;
        // 状态翻转后强制重发一次当前视角，观察端不用等下一次转头
        lastYaw = Float.NaN;
        lastPitch = Float.NaN;
    }

    /** 当前是否正在被观察。 */
    public static boolean isWatched() {
        return watched;
    }

    private static void tick(Minecraft client) {
        if (!watched) {
            return;
        }
        LocalPlayer player = client.player;
        if (player == null || client.level == null) {
            return;
        }
        if (!player.getItemBySlot(EquipmentSlot.HEAD).is(ModItems.CAMERA_HELMET)) {
            // 摘下头盔：暂时停止上报，但保留「有人在看你」的状态，
            // 重新戴上后自动恢复，不用记者重新打开终端。
            if (helmetOn) {
                helmetOn = false;
                lastYaw = Float.NaN;
                lastPitch = Float.NaN;
            }
            return;
        }
        if (!helmetOn) {
            // 刚戴上头盔：强制重发一次当前视角
            helmetOn = true;
            lastYaw = Float.NaN;
            lastPitch = Float.NaN;
        }
        // 第一人称朝向：和原版相机用的是同一个值（LocalPlayer#getViewYRot 就是 getYRot）
        float yaw = player.getYRot();
        float pitch = player.getXRot();
        if (!Float.isNaN(lastYaw)
                && Math.abs(Mth.wrapDegrees(yaw - lastYaw)) < MIN_DELTA
                && Math.abs(pitch - lastPitch) < MIN_DELTA) {
            return;
        }
        lastYaw = yaw;
        lastPitch = pitch;
        if (!ClientPlayNetworking.canSend(CameraHelmetLookC2SPacket.ID)) {
            return;
        }
        ClientPlayNetworking.send(new CameraHelmetLookC2SPacket(Mth.wrapDegrees(yaw), pitch));
    }
}
