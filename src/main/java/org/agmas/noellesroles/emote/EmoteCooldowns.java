package org.agmas.noellesroles.emote;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** 切页、换装、重连或重生均不改变服务端冷却；客户端只在收到确认后用它显示倒计时。 */
public final class EmoteCooldowns {
    public enum Kind {
        ACTION(150), STICKER(30);

        public final int ticks;
        Kind(int ticks) { this.ticks = ticks; }
    }

    private record Key(UUID player, Kind kind) {}
    private final Map<Key, Long> deadlines = new HashMap<>();

    public long remaining(UUID player, Kind kind, long now) {
        return Math.max(0, deadlines.getOrDefault(new Key(player, kind), now) - now);
    }

    public boolean use(UUID player, Kind kind, long now) {
        if (remaining(player, kind, now) > 0) return false;
        deadlines.put(new Key(player, kind), now + kind.ticks);
        return true;
    }

    public void expire(long now) { deadlines.values().removeIf(end -> end <= now); }
    public void clear() { deadlines.clear(); }
}
