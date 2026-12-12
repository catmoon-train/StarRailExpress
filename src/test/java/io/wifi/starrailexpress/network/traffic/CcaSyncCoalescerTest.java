package io.wifi.starrailexpress.network.traffic;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class CcaSyncCoalescerTest {

    @Test
    void coalescesSameKeyProviderAndFlushesLatestStateAtInterval() {
        var coalescer = new CcaSyncCoalescer();
        Object key = new Object();
        Object provider = new Object();
        UUID receiver = UUID.randomUUID();
        List<String> sent = new ArrayList<>();

        // tick 100: 首次同步立即放行
        assertFalse(coalescer.shouldDeferCore(key, provider, receiver, 100L, 10, () -> sent.add("v1")));
        sent.add("direct-v1");

        // tick 102, 105: 冷却期内被合并，保留最后一次 flushAction
        assertTrue(coalescer.shouldDeferCore(key, provider, receiver, 102L, 10, () -> sent.add("flush-v2")));
        assertTrue(coalescer.shouldDeferCore(key, provider, receiver, 105L, 10, () -> sent.add("flush-v3")));
        assertEquals(1, coalescer.pendingSize());

        // tick 109: 尚未到 110，不刷出
        coalescer.tickCore(109L, 10);
        assertEquals(List.of("direct-v1"), sent);

        // tick 110: 尾沿补发最新一条
        coalescer.tickCore(110L, 10);
        assertEquals(List.of("direct-v1", "flush-v3"), sent);
        assertEquals(0, coalescer.pendingSize());

        // tick 112: 刚在 110 补发过，仍在冷却期内，继续合并而不是立刻穿透
        assertTrue(coalescer.shouldDeferCore(key, provider, receiver, 112L, 10, () -> sent.add("flush-v4")));
        coalescer.tickCore(120L, 10);
        assertEquals(List.of("direct-v1", "flush-v3", "flush-v4"), sent);
    }

    @Test
    void differentProvidersForSameReceiverDoNotCollideOrDrop() {
        var coalescer = new CcaSyncCoalescer();
        Object componentKey = new Object();
        Object playerAProvider = new Object();
        Object playerBProvider = new Object();
        UUID observer = UUID.randomUUID();

        // 同 tick 给同一观察者同步两名不同玩家的属性组件，绝不互相覆盖吞包
        assertFalse(coalescer.shouldDeferCore(componentKey, playerAProvider, observer, 50L, 10, () -> {}));
        assertFalse(coalescer.shouldDeferCore(componentKey, playerBProvider, observer, 50L, 10, () -> {}));
    }

    @Test
    void tickRollbackAndHotDisableFlushPendingImmediately() {
        var coalescer = new CcaSyncCoalescer();
        Object key = new Object();
        Object provider = new Object();
        UUID receiver = UUID.randomUUID();
        List<String> sent = new ArrayList<>();

        assertFalse(coalescer.shouldDeferCore(key, provider, receiver, 5000L, 20, () -> {}));
        assertTrue(coalescer.shouldDeferCore(key, provider, receiver, 5005L, 20, () -> sent.add("late")));

        // 模拟配置热重载为关闭（interval <= 0）：立即把积压刷出，不丢状态
        coalescer.tickCore(5006L, 0);
        assertEquals(List.of("late"), sent);
        assertEquals(0, coalescer.pendingSize());

        // 模拟服务器 tick 回退：不能永久锁死
        assertFalse(coalescer.shouldDeferCore(key, provider, receiver, 10L, 20, () -> {}));
    }

    @Test
    void disconnectAndPurgeCleanUpStaleEntries() {
        var coalescer = new CcaSyncCoalescer();
        Object key = new Object();
        Object provider = new Object();
        UUID r1 = UUID.randomUUID();
        UUID r2 = UUID.randomUUID();

        assertFalse(coalescer.shouldDeferCore(key, provider, r1, 10L, 10, () -> {}));
        assertTrue(coalescer.shouldDeferCore(key, provider, r1, 11L, 10, () -> {}));
        assertFalse(coalescer.shouldDeferCore(key, provider, r2, 10L, 10, () -> {}));

        coalescer.onPlayerDisconnect(r1);
        assertEquals(0, coalescer.pendingSize());
        assertEquals(1, coalescer.lastSentSize());

        // 超过保留窗口后触发 purge
        coalescer.tickCore(1000L, 10);
        assertEquals(0, coalescer.lastSentSize());
    }
}
