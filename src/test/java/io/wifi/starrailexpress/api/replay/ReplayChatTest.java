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
            assertEquals(Style.DEFAULT_FONT, tone.row().getStyle().getFont());
            assertEquals(name, tone.id);
            assertNotNull(tone.sprite);
            assertSame(tone, ReplayTone.fromRow(tone.row()));
        }
        assertSame(ReplayTone.KILL, ReplayTone.forEvent(kill(a, null, false)));
        assertSame(ReplayTone.KILL, ReplayTone.forEvent(kill(a, "round", false)));
        assertSame(ReplayTone.DEATH, ReplayTone.forEvent(kill(null, "inferno", false)));
        assertSame(ReplayTone.DEATH, ReplayTone.forEvent(kill(b, "storm", false)));
    }

    @Test
    void deathNoticeAndTimelineAgreeOnOrderAndStyle() {
        Component original = Component.translatable("sre.replay.event.kill", Component.literal("Aria"),
                Component.translatable("chat.square_brackets", Component.literal("Blade")),
                Component.literal("Leon").withColor(0xFF6868).append(" (Civilian)"));
        Component body = ReplayChat.killBody(ReplayTone.INFERNO, original);
        assertEquals("Aria [Blade] ⚔ Leon (Civilian)", body.getString());
        assertSame(ReplayTone.INFERNO, ReplayTone.fromRow(ReplayChat.deathNotice(body)));
        var struck = new StringBuilder();
        body.getVisualOrderText().accept((index, style, cp) -> {
            if (style.isStrikethrough()) {
                assertEquals(0xFF6868, style.getColor().getValue());
                struck.appendCodePoint(cp);
            }
            if (cp != '⚔') assertEquals(Style.DEFAULT_FONT, style.getFont());
            return true;
        });
        assertEquals("Leon", struck.toString());
        for (boolean live : List.of(true, false)) {
            Component msg = ReplayChat.event(kill(a, "inferno", false), 134900, original, live);
            assertTrue(msg.getString().startsWith(live ? "▸ 02:14" : "02:14"));
            assertTrue(msg.getString().endsWith(body.getString()));
            assertSame(ReplayTone.INFERNO, ReplayTone.fromRow(msg));
        }
    }

    @Test
    void oneBackgroundPerEventEvenWhenWrappedAndScrolled() {
        var row = ReplayTone.INFERNO.row().append("first");
        var report = Component.translatableWithFallback("sre.replay.report", "").append(row)
                .append("\n").append(ReplayTone.INFERNO.row().append("second"));
        var parts = List.of(FormattedCharSequence.forward("one", Style.EMPTY),
                FormattedCharSequence.forward("two", Style.EMPTY));
        var lines = io.wifi.starrailexpress.client.gui.ReplayChatLine.wrap(report, ignored -> parts);
        assertEquals(4, lines.size());
        int[] heights = new int[4];
        for (int i = 0; i < 4; i++) {
            var line = (io.wifi.starrailexpress.client.gui.ReplayChatLine) lines.get(3 - i);
            heights[i] = line.backdropRows(i, 4);
            assertEquals(1, line.backdropRows(0, 1));
        }
        assertArrayEquals(new int[]{2, 0, 2, 0}, heights);
        assertSame(parts, io.wifi.starrailexpress.client.gui.ReplayChatLine.wrap(Component.literal("02:14 击杀"), ignored -> parts));
    }

    @Test
    void survivedKillKeepsVictimNameUnstruckAndNotDead() {
        Component original = Component.translatable("sre.replay.event.kill", Component.literal("Aria"),
                Component.translatable("chat.square_brackets", Component.literal("Blade")),
                Component.literal("Leon").append(" (Civilian)"));
        for (boolean strike : List.of(true, false)) {
            Component body = ReplayChat.killBody(ReplayTone.KILL, original, strike);
            var struck = new StringBuilder();
            body.getVisualOrderText().accept((index, style, cp) -> {
                if (style.isStrikethrough()) struck.appendCodePoint(cp);
                return true;
            });
            assertEquals(strike ? "Leon" : "", struck.toString());
            assertEquals("Aria [Blade] ⚔ Leon (Civilian)", body.getString());
        }
        ReplayEvent survived = new ReplayEvent(EventType.PLAYER_KILL, a, b, "", "", false, Map.of(), null, true);
        Component msg = ReplayChat.event(survived, 0, original, false);
        assertTrue(msg.getString().endsWith("Aria [Blade] ⚔ Leon (Civilian)"));
        msg.getVisualOrderText().accept((index, style, cp) -> {
            assertFalse(style.isStrikethrough());
            return true;
        });
        assertEquals(Set.of(), ReplayChat.deadPlayers(List.of(survived), false));
        assertEquals(Set.of(b), ReplayChat.deadPlayers(List.of(kill(a, null, false)), false));
        Gson gson = new Gson();
        assertTrue(gson.fromJson(gson.toJson(survived), ReplayEvent.class).victimSurvived);
        assertFalse(gson.fromJson(gson.toJson(kill(a, null, false)), ReplayEvent.class).victimSurvived);
    }

    @Test
    void revivalShowsRoleOnlyOnce() {
        var event = new ReplayEvent(EventType.PLAYER_REVIVAL, b, null, "", "", false, Map.of());
        var body = Component.translatable("sre.replay.event.player_revival", Component.literal("Leon").append(" (Scout)"),
                Component.literal("Scout"));
        var msg = ReplayChat.event(event, 0, body, false);
        assertTrue(msg.getString().endsWith("Leon  ·  Scout"));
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
