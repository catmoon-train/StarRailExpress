package io.wifi.starrailexpress.api.replay;

import com.google.gson.Gson;
import io.wifi.starrailexpress.api.replay.GameReplayData.EventType;
import io.wifi.starrailexpress.api.replay.GameReplayData.ReplayEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ReplayChatTest {
    private final UUID a = UUID.randomUUID(), b = UUID.randomUUID();

    private ReplayEvent kill(UUID killer, String skin, boolean hidden) {
        return new ReplayEvent(EventType.PLAYER_KILL, killer, b, "", "", hidden, Map.of(), skin);
    }

    @Test
    void skinSnapshotAndOldReplayFallback() {
        Gson gson = new Gson();
        for (String name : List.of("inferno", "glacier", "storm", "sakura", "eclipse")) {
            ReplayEvent saved = gson.fromJson(gson.toJson(kill(a, name, false)), ReplayEvent.class);
            ReplayTone tone = ReplayTone.forEvent(saved);
            assertEquals(name, tone.id);
            assertNotNull(tone.sprite);
            assertSame(tone, ReplayTone.fromFont(tone.font));
        }
        assertSame(ReplayTone.KILL, ReplayTone.forEvent(kill(a, null, false)));
        assertSame(ReplayTone.KILL, ReplayTone.forEvent(kill(a, "round", false)));
        assertSame(ReplayTone.DEATH, ReplayTone.forEvent(kill(null, "inferno", false)));
        assertSame(ReplayTone.DEATH, ReplayTone.forEvent(kill(b, "storm", false)));
    }

    @Test
    void deathNoticeAndTimelineAgreeOnOrderAndStyle() {
        Component original = Component.translatable("sre.replay.event.kill", Component.literal("Aria"),
                Component.literal("Blade"), Component.literal("Leon"));
        Component body = ReplayChat.killBody(ReplayTone.INFERNO, original);
        assertEquals("Aria ➜ Leon  ·  Blade", body.getString());
        assertEquals(ReplayTone.INFERNO.font, ReplayChat.deathNotice(body).getStyle().getFont());
        for (boolean live : List.of(true, false)) {
            Component msg = ReplayChat.event(kill(a, "inferno", false), 134900, original, live);
            assertTrue(msg.getString().startsWith(live ? "▶ 02:14" : "02:14"));
            assertTrue(msg.getString().endsWith(body.getString()));
            assertSame(ReplayTone.INFERNO, ReplayTone.fromLine(msg.getVisualOrderText()));
        }
    }

    @Test
    void wrappedLinesSkipIndentAndPlainChatIsUntouched() {
        var indent = FormattedCharSequence.forward("  ", Style.EMPTY);
        var content = FormattedCharSequence.forward("text", Style.EMPTY.withFont(ReplayTone.ROLE.font));
        assertSame(ReplayTone.ROLE, ReplayTone.fromLine(FormattedCharSequence.composite(indent, content)));
        assertNull(ReplayTone.fromLine(FormattedCharSequence.forward("02:14 击杀", Style.EMPTY)));
        assertNull(ReplayTone.fromLine(indent));
    }

    @Test
    void rosterUsesLastVisibleDeathOrRevival() {
        var revival = new ReplayEvent(EventType.PLAYER_REVIVAL, b, null, "", "", false, Map.of());
        var timeline = List.of(kill(a, null, false), revival, kill(a, null, true));
        assertEquals(Set.of(), ReplayChat.deadPlayers(timeline, false));
        assertEquals(Set.of(b), ReplayChat.deadPlayers(timeline, true));
        assertSame(ReplayTone.REVIVE, ReplayTone.forEvent(revival));
    }
}
