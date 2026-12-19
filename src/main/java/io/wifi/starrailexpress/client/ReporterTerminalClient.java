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

import io.wifi.starrailexpress.client.gui.SecurityMonitorFeedRenderer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.packet.ReporterTerminalWatchC2SPacket;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 记者终端的客户端状态：谁戴了摄像头盔、当前看的是第几个人、相机怎么摆。
 *
 * <p>目标列表直接取客户端世界里的玩家实体（装备槽是同步过来的）；
 * 目标走出同步范围 / 死亡 / 换维度时会在取用阶段被过滤掉。
 *
 * <p>
 * 画面朝向用佩戴者自己上报的第一人称视角（服务端转发），和佩戴者看到的完全一致；
 * 还没收到上报时（例如刚打开终端）退回用实体自带的头部朝向兜底。
 * 上报之间的插值按真实时间推进（见 {@link #lookAlpha()}），不能用原版的 {@code partialTick}：
 * 网络包是在帧边界被主线程处理的，和 tick 边界不同相，用 {@code partialTick} 插值会让画面抖动。
 */
public final class ReporterTerminalClient {

    /** 「不观察任何人」时占位用的 UUID。 */
    private static final UUID NO_TARGET = new UUID(0L, 0L);

    private static final List<UUID> targets = new ArrayList<>();
    private static int index = 0;
    private static boolean active = false;

    /** 已向服务端登记的观察目标。 */
    private static UUID watchedTarget = null;
    /** 服务端同步过来的目标视角：prev 是上一份，cur 是最新一份。 */
    private static float prevYaw = 0.0F;
    private static float prevPitch = 0.0F;
    private static float curYaw = 0.0F;
    private static float curPitch = 0.0F;
    /** 是否已经收到过佩戴者的网络视角。 */
    private static boolean hasLook = false;

    /** 两份上报之间的默认间隔（一个游戏 tick 的毫秒数）。 */
    private static final float DEFAULT_LOOK_GAP_MS = 50.0F;
    /** 实测间隔的平滑上下限：过小会把网络抖动放大，过大会让画面明显滞后。 */
    private static final float MIN_LOOK_GAP_MS = 30.0F;
    private static final float MAX_LOOK_GAP_MS = 300.0F;
    /** 间隔小于这个值就当作「同一帧里挤进多个包」，不推进上一份样本。 */
    private static final float MIN_SAMPLE_SPAN_MS = 5.0F;
    /** 上一份 / 最新一份上报的到达时刻（纳秒，单调时钟）。 */
    private static long prevLookNanos = 0L;
    private static long curLookNanos = 0L;
    /** 平滑后的上报间隔（纳秒）：画面按真实时间比数据晚这么多来插值。 */
    private static long lookGapNanos = msToNanos(DEFAULT_LOOK_GAP_MS);

    private ReporterTerminalClient() {
    }

    public static boolean isActive() {
        return active;
    }

    public static int targetCount() {
        return targets.size();
    }

    /** 当前目标是列表里的第几个（从 1 开始），没有目标时返回 0。 */
    public static int targetNumber() {
        return targets.isEmpty() ? 0 : index + 1;
    }

    /**
     * 右键记者终端：扫描戴摄像头盔的玩家。无人穿戴时提示并保持关闭。
     *
     * @return 是否成功打开页面
     */
    public static boolean open(Player player) {
        Minecraft minecraft = Minecraft.getInstance();
        List<UUID> found = collectTargets(minecraft);
        if (found.isEmpty()) {
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.reporter_terminal.no_wearer")
                            .withStyle(ChatFormatting.RED),
                    true);
            return false;
        }
        targets.clear();
        targets.addAll(found);
        index = 0;
        active = true;
        // 与监控台一致：切到第三人称，避免目标视角里出现自己的手。
        minecraft.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        // 向服务端登记「我在看谁」，佩戴者才会开始上报自己的第一人称视角。
        syncWatchTarget(currentTarget());
        return true;
    }

    /** 左键 / 右键在多个戴盔玩家之间切换。 */
    public static void switchTarget(int delta) {
        if (!active) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        UUID current = currentTargetUuid();
        List<UUID> found = collectTargets(minecraft);
        if (found.isEmpty()) {
            stop();
            return;
        }
        int base = current == null ? 0 : Math.max(0, found.indexOf(current));
        targets.clear();
        targets.addAll(found);
        index = Math.floorMod(base + delta, found.size());
        syncWatchTarget(currentTarget());
    }

    public static void stop() {
        if (!active) {
            return;
        }
        active = false;
        targets.clear();
        index = 0;
        // 告诉服务端不再观察，佩戴者那边就会停止上报视角。
        watchedTarget = null;
        resetLook();
        sendWatch(false, NO_TARGET);
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.options != null) {
            minecraft.options.setCameraType(CameraType.FIRST_PERSON);
        }
        SecurityMonitorFeedRenderer.reset();
    }

    /**
     * 相机接管。主画面取当前目标的眼位与视角；小窗的离屏渲染取记者本人的眼位与视角。
     *
     * @return 是否接管了相机
     */
    public static boolean setupCamera(Camera camera, float partialTick) {
        if (!active) {
            return false;
        }
        Minecraft minecraft = Minecraft.getInstance();
        // 小窗的离屏渲染：换成记者自己的第一人称视角，主画面继续看目标玩家。
        if (SecurityMonitorFeedRenderer.isCapturing()) {
            Player self = minecraft.player;
            if (self == null) {
                return false;
            }
            camera.setRotation(self.getViewYRot(partialTick), self.getViewXRot(partialTick));
            camera.setPosition(self.getEyePosition(partialTick));
            return true;
        }
        Player target = currentTarget();
        if (target == null) {
            stop();
            return false;
        }
        // 目标可能因为掉盔 / 掉线被自动换成下一个，这里同步一次观察关系。
        syncWatchTarget(target);
        if (hasLook) {
            // 用佩戴者上报的第一人称视角：和佩戴者自己看到的完全一致。
            // 插值进度按真实时间推进（见 lookAlpha），偏航角按角度回绕插值、越过 ±180° 也不会打转。
            float alpha = lookAlpha();
            camera.setRotation(Mth.rotLerp(alpha, prevYaw, curYaw), Mth.lerp(alpha, prevPitch, curPitch));
        } else {
            // 还没收到佩戴者的上报（刚打开终端 / 对方客户端还没发）时，
            // 退回用实体自带的头部朝向兜底。
            camera.setRotation(viewYaw(target, partialTick), target.getViewXRot(partialTick));
        }
        camera.setPosition(target.getEyePosition(partialTick));
        return true;
    }

    /**
     * 收到佩戴者上报的第一人称视角。
     *
     * <p>只接受当前目标的数据：切换目标前到达的旧数据会被丢弃，
     * 免得新目标刚接上就显示上一个人的画面。
     */
    public static void applyLook(UUID wearerId, float yaw, float pitch) {
        UUID current = currentTargetUuid();
        if (current == null || !current.equals(wearerId)) {
            return;
        }
        long now = System.nanoTime();
        if (!hasLook) {
            // 第一份数据：直接落到该角度，不要从 0 度插值过去
            prevYaw = yaw;
            prevPitch = pitch;
            prevLookNanos = now;
        } else {
            long gap = now - curLookNanos;
            if (gap >= msToNanos(MIN_SAMPLE_SPAN_MS)) {
                // 用实测间隔平滑出「画面比数据晚多少」：慢服务器导致上报变稀时自动放宽，
                // 这样插值区间总能覆盖到下一次上报，不会插到一半就卡住等新包。
                // 间隔超过上限时当作「佩戴者视角没动、暂时停报」，不参与平滑，
                // 免得恢复转动后画面白白滞后好几百毫秒。
                if (gap <= msToNanos(MAX_LOOK_GAP_MS)) {
                    long clamped = Math.max(msToNanos(MIN_LOOK_GAP_MS), gap);
                    lookGapNanos = (long) ((double) lookGapNanos * 0.7D + (double) clamped * 0.3D);
                }
                prevYaw = curYaw;
                prevPitch = curPitch;
                prevLookNanos = curLookNanos;
            }
            // 间隔小于 MIN_SAMPLE_SPAN_MS 说明同一帧里挤进了多个包：只换掉下面的插值终点，
            // 不推进上一份样本，否则两个端点的时间差会退化成 0，插值直接变成瞬移。
        }
        curYaw = yaw;
        curPitch = pitch;
        curLookNanos = now;
        hasLook = true;
    }

    /** 把观察目标登记到服务端；目标没变时不发包。 */
    private static void syncWatchTarget(Player target) {
        UUID id = target == null ? null : target.getUUID();
        if (id != null && id.equals(watchedTarget)) {
            return;
        }
        watchedTarget = id;
        resetLook();
        sendWatch(id != null, id == null ? NO_TARGET : id);
    }

    /** 向服务端登记 / 取消观察关系。 */
    private static void sendWatch(boolean watching, UUID targetId) {
        if (!ClientPlayNetworking.canSend(ReporterTerminalWatchC2SPacket.ID)) {
            return;
        }
        ClientPlayNetworking.send(new ReporterTerminalWatchC2SPacket(watching, targetId));
    }

    /** 清掉缓存的网络视角，回到「用实体头部朝向兜底」的状态。 */
    private static void resetLook() {
        hasLook = false;
        prevYaw = 0.0F;
        prevPitch = 0.0F;
        curYaw = 0.0F;
        curPitch = 0.0F;
        prevLookNanos = 0L;
        curLookNanos = 0L;
        lookGapNanos = msToNanos(DEFAULT_LOOK_GAP_MS);
    }

    /** 毫秒转纳秒。 */
    private static long msToNanos(float ms) {
        return (long) ((double) ms * 1_000_000.0D);
    }

    /**
     * 计算「上一份 → 最新一份」上报之间的插值进度。
     *
     * <p>这里用真实时间驱动，而不是原版相机的 {@code partialTick}：{@code partialTick} 每个 tick
     * 归零一次，而网络包是在主线程任务队列里被处理的（帧边界，和 tick 边界并不同相）。
     * 一旦两者相位对不上，插值就会在每个 tick 边界往回弹一格、收到新包时又往前跳一格，
     * 快速转视角时表现为终端画面明显抖动（插值端点对应的采样时刻并不是 {@code partialTick} 的两端）。
     *
     * <p>改成「画面按真实时间比数据晚一个上报间隔」来插值后，插值进度随真实时间单调推进，
     * 与 tick / 帧的相位无关，也不会因为两帧之间多收到或晚收到一个包而倒退。
     *
     * @return 0 表示画面停在上一份上报，1 表示已追到最新一份
     */
    private static float lookAlpha() {
        long span = curLookNanos - prevLookNanos;
        if (span <= 0L) {
            return 1.0F;
        }
        // 长时间没有新上报（佩戴者视角没动，或中途停报）：把插值区间压到上限，
        // 让画面直接落到最新一份，避免慢慢磨过去。
        long maxSpan = msToNanos(MAX_LOOK_GAP_MS);
        if (span > maxSpan) {
            span = maxSpan;
        }
        long renderTime = System.nanoTime() - lookGapNanos;
        float alpha = (float) ((double) (renderTime - prevLookNanos) / (double) span);
        return Mth.clamp(alpha, 0.0F, 1.0F);
    }

    /**
     * 取被观察者当前的视线偏航角（单位：度）。
     *
     * <p>这里不能直接用 {@link net.minecraft.world.entity.LivingEntity#getViewYRot(float)}：
     * 它内部是 {@code Mth.lerp} 的「直线插值」，而同步过来的偏航角被压在 [-180, 180) 之间
     * （原版 {@code ClientboundRotateHeadPacket} 只带一个字节的角度）。
     * 佩戴者的视线一旦越过 ±180°（例如从南转向北），两个插值端点就会分居零点的两侧，
     * 直线插值会横穿 0，终端画面于是原地转满一整圈。
     *
     * <p>这里改用带角度回绕的 {@link net.minecraft.util.Mth#rotLerp(float, float, float)}，
     * 插值永远走「近路」，越界时画面会自然地接上，不会打转。
     */
    private static float viewYaw(Player target, float partialTick) {
        return Mth.rotLerp(partialTick, target.yHeadRotO, target.getYHeadRot());
    }

    /** 当前目标的显示名，HUD 顶部信息用；没有目标时返回空串。 */
    public static String currentTargetName() {
        Player target = currentTarget();
        return target == null ? "" : target.getName().getString();
    }

    /** 当前被观察的玩家实体；没有可用目标时返回 null。 */
    public static Player currentTargetPlayer() {
        return currentTarget();
    }

    /** ESC / 潜行退出页面。 */
    public static boolean onKeyPress(int key, int action) {
        if (!active || action != GLFW.GLFW_PRESS) {
            return false;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_LEFT_SHIFT) {
            stop();
            return true;
        }
        return false;
    }

    private static UUID currentTargetUuid() {
        Player target = currentTarget();
        return target == null ? null : target.getUUID();
    }

    /** 取出当前目标；顺带跳过已经离开同步范围或死亡的目标。 */
    private static Player currentTarget() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || targets.isEmpty()) {
            return null;
        }
        for (int offset = 0; offset < targets.size(); offset++) {
            int candidate = Math.floorMod(index + offset, targets.size());
            Player player = minecraft.level.getPlayerByUUID(targets.get(candidate));
            if (player != null && player.isAlive()
                    && player.getItemBySlot(EquipmentSlot.HEAD).is(ModItems.CAMERA_HELMET)) {
                index = candidate;
                return player;
            }
        }
        return null;
    }

    private static List<UUID> collectTargets(Minecraft minecraft) {
        List<UUID> found = new ArrayList<>();
        if (minecraft.level == null || minecraft.player == null) {
            return found;
        }
        for (Player player : minecraft.level.players()) {
            if (player == minecraft.player || !player.isAlive()) {
                continue;
            }
            if (player.getItemBySlot(EquipmentSlot.HEAD).is(ModItems.CAMERA_HELMET)) {
                found.add(player.getUUID());
            }
        }
        return found;
    }
}
