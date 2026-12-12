package io.wifi.starrailexpress.network.traffic;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class UiMessageCoalescerTest {

    @Test
    void coalescesActionbarAndDeliversLatestMessageWithoutDropping() {
        var coalescer = new UiMessageCoalescer();
        UUID player = UUID.randomUUID();
        List<String> sent = new ArrayList<>();

        coalescer.submitCore(player, UiMessageCoalescer.Channel.ACTIONBAR, "10%", 100L, 10, () -> sent.add("10%"));
        // 相同文案跳过
        coalescer.submitCore(player, UiMessageCoalescer.Channel.ACTIONBAR, "10%", 102L, 10, () -> sent.add("10%-dup"));
        assertEquals(0, coalescer.pendingSize());

        // 新文案在冷却期内被合并，保留最新一条
        coalescer.submitCore(player, UiMessageCoalescer.Channel.ACTIONBAR, "20%", 103L, 10, () -> sent.add("20%"));
        coalescer.submitCore(player, UiMessageCoalescer.Channel.ACTIONBAR, "100%", 105L, 10, () -> sent.add("100%"));
        assertEquals(1, coalescer.pendingSize());
        assertEquals(List.of("10%"), sent);

        coalescer.tickCore(110L, 10, 10, 10);
        assertEquals(List.of("10%", "100%"), sent);
        assertEquals(0, coalescer.pendingSize());
    }

    @Test
    void titleTimePairsWithDeferredTitleInOrder() {
        var coalescer = new UiMessageCoalescer();
        UUID player = UUID.randomUUID();
        List<String> sent = new ArrayList<>();

        coalescer.submitCore(player, UiMessageCoalescer.Channel.TITLE, "T1", 10L, 20, () -> sent.add("T1"));
        assertEquals(List.of("T1"), sent);

        // 冷却期内先发 TitleTime 再发 Title：动画时长包必须跟着新标题在尾沿成对发出
        coalescer.submitTitleTimeCore(player, 5, 30, 5, 15L, 20, () -> sent.add("TIME2"));
        coalescer.submitCore(player, UiMessageCoalescer.Channel.TITLE, "T2", 15L, 20, () -> sent.add("T2"));
        assertEquals(List.of("T1"), sent);

        coalescer.tickCore(30L, 20, 20, 20);
        assertEquals(List.of("T1", "TIME2", "T2"), sent);
    }

    @Test
    void standaloneTitleTimeStillFlushesAfterWindow() {
        var coalescer = new UiMessageCoalescer();
        UUID player = UUID.randomUUID();
        List<String> sent = new ArrayList<>();

        coalescer.submitCore(player, UiMessageCoalescer.Channel.TITLE, "T1", 10L, 20, () -> sent.add("T1"));
        coalescer.submitTitleTimeCore(player, 5, 30, 5, 12L, 20, () -> sent.add("TIME-SOLO"));
        assertEquals(List.of("T1"), sent);

        coalescer.tickCore(30L, 20, 20, 20);
        assertEquals(List.of("T1", "TIME-SOLO"), sent);
    }
}
