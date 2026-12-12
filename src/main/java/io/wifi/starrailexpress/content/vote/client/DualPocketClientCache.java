package io.wifi.starrailexpress.content.vote.client;

import io.wifi.starrailexpress.network.packet.DualPocketSyncS2CPacket;

public final class DualPocketClientCache {

    private static DualPocketSyncS2CPacket state;

    private DualPocketClientCache() {
    }

    public static void update(DualPocketSyncS2CPacket packet) {
        state = packet.active() ? packet : null;
    }

    public static DualPocketSyncS2CPacket getState() {
        return state;
    }

    public static boolean isAvailable() {
        return state != null && state.active() && !state.locked() && state.remainingTicks() > 0;
    }

    public static void tickTimer() {
        if (state != null && state.active() && !state.locked() && state.remainingTicks() > 0) {
            state = new DualPocketSyncS2CPacket(
                    true, state.remainingTicks() - 1, state.totalWindowTicks(),
                    state.primaryRoleId(), state.secondaryRoleId(), state.locked());
        }
    }

    public static void clear() {
        state = null;
    }
}
