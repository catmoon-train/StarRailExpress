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

package io.wifi.starrailexpress.anticheat;

import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.network.ClickLockoutPayload;
import io.wifi.starrailexpress.network.PacketTracker;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayDeque;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 点击频率反作弊：左右键合计 CPS 超过阈值后锁定左右键一段时间。
 * 对空左键只能从挥手包统计，因此检测挂在数据包层。
 * 玩家状态仅由服务端主线程读写；数据包 HEAD 注入在 Netty 首次进入时必须让原版完成调度，
 * 避免两个线程同时修改 ArrayDeque，导致 peekFirst() 的空值被拆箱。
 */
public final class ClickAntiCheat {
    /** Default CPS ceiling; servers and mods can raise it for legitimate high-rate input devices. */
    public static final int CPS_LIMIT = 24;
    public static final int LOCKOUT_MILLIS = 5_000;

    /**
     * 与反作弊兼容相关的调试开关：设为 true 的玩家不会被点击反作弊拦截。
     * 用于截图/录像、辅助工具（如 IMBlocker 的输入法切换宏）或自动化测试；默认不豁免任何人，
     * 避免用文件名做隐式特判而产生“装了某模组就不检测”的漏洞。
     */
    private static final java.util.Set<UUID> EXEMPT = java.util.concurrent.ConcurrentHashMap.newKeySet();

    public enum ClickType {
        LEFT,
        RIGHT
    }

    private static final Map<UUID, PlayerClickState> STATES = new ConcurrentHashMap<>();

    private ClickAntiCheat() {
    }

    public static boolean isEnabled() {
        return SREConfig.instance().enableClickAc;
    }

    /** 点击上限；服务端可用 {@code clickAcCpsLimit} 覆盖默认值。 */
    public static int cpsLimit() {
        final int configured = SREConfig.instance().clickAcCpsLimit;
        return configured > 0 ? configured : CPS_LIMIT;
    }

    /** 锁定时间；服务端可用 {@code clickAcLockoutMillis} 覆盖默认值。 */
    public static int lockoutMillis() {
        final int configured = SREConfig.instance().clickAcLockoutMillis;
        return configured > 0 ? configured : LOCKOUT_MILLIS;
    }

    /** 显式豁免（不检测）该玩家，返回是否新增。 */
    public static boolean exempt(UUID playerId) {
        return playerId != null && EXEMPT.add(playerId);
    }

    public static boolean revokeExemption(UUID playerId) {
        return playerId != null && EXEMPT.remove(playerId);
    }

    public static boolean isExempt(UUID playerId) {
        return playerId != null && EXEMPT.contains(playerId);
    }

    public static boolean isLocked(ServerPlayer player) {
        if (player == null || !player.server.isSameThread() || !isEnabled()) {
            return false;
        }
        PlayerClickState state = STATES.get(player.getUUID());
        return state != null && state.isLocked();
    }

    /**
     * @return {@code true} 时应取消本次左右键相关数据包
     */
    public static boolean onClick(ServerPlayer player, ClickType type) {
        if (player == null || !player.server.isSameThread() || !isEnabled()
                || player.isCreative() || player.isSpectator() || player.hasPermissions(1)
                || isExempt(player.getUUID())) {
            return false;
        }
        PlayerClickState state = STATES.computeIfAbsent(player.getUUID(), unused -> new PlayerClickState());
        if (state.isLocked()) {
            return true;
        }

        long now = System.currentTimeMillis();
        long tick = player.serverLevel().getGameTime();
        if (!state.tryRecord(type, tick, now)) {
            return false;
        }
        if (state.clickTimes.size() > cpsLimit()) {
            final int lockout = lockoutMillis();
            state.lockUntilMs = now + lockout;
            state.clickTimes.clear();
            player.displayClientMessage(
                    Component.translatable("message.starrailexpress.click_ac.locked", Math.max(1, lockout / 1000))
                            .withStyle(ChatFormatting.RED),
                    true);
            PacketTracker.sendToClient(player, new ClickLockoutPayload(lockout));
            return true;
        }
        return false;
    }

    public static void onPlayerDisconnect(UUID playerId) {
        STATES.remove(playerId);
        // Exemptions are per-session: a reconnect starts clean so a stale entry cannot persist.
        EXEMPT.remove(playerId);
    }

    private static final class PlayerClickState {
        private final ArrayDeque<Long> clickTimes = new ArrayDeque<>();
        private long lockUntilMs;
        private long lastLeftTick = Long.MIN_VALUE;
        private long lastRightTick = Long.MIN_VALUE;

        private boolean isLocked() {
            return lockUntilMs > 0 && System.currentTimeMillis() < lockUntilMs;
        }

        /**
         * @return {@code true} 表示这是一次新的点击（同一 tick 同侧只计一次）
         */
        private boolean tryRecord(ClickType type, long tick, long nowMs) {
            if (type == ClickType.LEFT) {
                if (lastLeftTick == tick) {
                    return false;
                }
                lastLeftTick = tick;
            } else {
                if (lastRightTick == tick) {
                    return false;
                }
                lastRightTick = tick;
            }
            clickTimes.addLast(nowMs);
            while (!clickTimes.isEmpty() && nowMs - clickTimes.peekFirst() >= 1000L) {
                clickTimes.removeFirst();
            }
            return true;
        }
    }
}
