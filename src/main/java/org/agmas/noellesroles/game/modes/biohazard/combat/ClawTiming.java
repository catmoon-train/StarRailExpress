package org.agmas.noellesroles.game.modes.biohazard.combat;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** 每名感染者独立记录挥爪动作和各目标的下次受击时间。 */
public final class ClawTiming {
    public static final int SWING_TICKS = 5;
    private final Map<UUID, Long> nextHit = new HashMap<>();
    private long lastCheck = -1;
    private long nextSwing;

    public boolean beginCheck(long now) {
        if (now == lastCheck) return false;
        lastCheck = now;
        return true;
    }

    public boolean startSwing(long now) {
        if (now < nextSwing) return false;
        nextSwing = now + SWING_TICKS;
        return true;
    }

    public boolean canHit(UUID target, long now) {
        return now >= nextHit.getOrDefault(target, 0L);
    }

    public void recordHit(UUID target, long readyAt) {
        nextHit.put(target, readyAt);
    }
}
