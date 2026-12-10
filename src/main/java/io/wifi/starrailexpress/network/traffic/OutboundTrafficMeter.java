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

package io.wifi.starrailexpress.network.traffic;

import java.util.concurrent.atomic.AtomicLong;

/**
 * 服务器出站流量计量：滑动窗口统计出站包数与字节数。
 *
 * <p><b>用途单一</b>：只服务 {@link TrafficBudgetGuard} 的限流决策。
 * 它<b>不</b>展示、<b>不</b>导出、<b>不</b>落盘，也不参与
 * {@code /tmm:netstats} 的统计口径——那套统计面向的是"这次会话发了什么包"的诊断需求，
 * 与这里的"当前占多少带宽"是两件事。
 *
 * <p><b>口径</b>：自定义载荷的字节数取自真实的 {@code StreamCodec} 编码长度（精确）；
 * 原版包（粒子 / ActionBar / 标题 / 区块）在模组可控的发包点按「包数 × 估算字节」计入，
 * 属于近似值。近似值对"是否超预算"这种粗粒度判断足够，且完全不影响实际发包行为。
 */
public final class OutboundTrafficMeter {

    /** 滑动窗口桶数（秒）。 */
    private static final int WINDOW_BUCKETS = 10;

    /** 计算速率时使用的窗口长度（秒）。 */
    private static final int RATE_WINDOW_SECONDS = 5;

    /** 单个桶：属于哪一秒 + 该秒内的包数与字节数。 */
    private static final class Bucket {
        volatile long second = -1L;
        final AtomicLong packets = new AtomicLong();
        final AtomicLong bytes = new AtomicLong();
    }

    private final Bucket[] buckets = new Bucket[WINDOW_BUCKETS];

    public OutboundTrafficMeter() {
        for (int i = 0; i < WINDOW_BUCKETS; i++) {
            buckets[i] = new Bucket();
        }
    }

    /**
     * 记录一次出站（字节数已知，包数按 1 计）。
     */
    public void recordBytes(long bytes) {
        record(bytes, 1);
    }

    /**
     * 记录一次出站（字节数与包数都已知）。
     */
    public void record(long bytes, int packets) {
        if (bytes <= 0 && packets <= 0) {
            return;
        }
        long second = System.currentTimeMillis() / 1000L;
        Bucket bucket = buckets[(int) Math.floorMod(second, WINDOW_BUCKETS)];
        if (bucket.second != second) {
            // 跨秒：先清零旧桶再累加。清零与写入之间可能有一次竞争，
            // 造成的误差只影响统计精度，不影响发包行为。
            bucket.packets.set(0L);
            bucket.bytes.set(0L);
            bucket.second = second;
        }
        bucket.packets.addAndGet(packets);
        bucket.bytes.addAndGet(Math.max(0L, bytes));
    }

    /**
     * 记录一批原版包（字节数为估算值）。
     */
    public void recordVanillaPackets(int packets, int estimatedBytesPerPacket) {
        if (packets <= 0) {
            return;
        }
        record((long) packets * Math.max(0, estimatedBytesPerPacket), packets);
    }

    /**
     * 当前出站速率（Kbps），按最近 {@value #RATE_WINDOW_SECONDS} 秒的平均值计算。
     */
    public long currentKbps() {
        long now = System.currentTimeMillis() / 1000L;
        long totalBytes = 0L;
        for (Bucket bucket : buckets) {
            long second = bucket.second;
            if (second < 0L || now - second >= RATE_WINDOW_SECONDS) {
                continue;
            }
            totalBytes += bucket.bytes.get();
        }
        // bytes/s -> bit/s -> Kbps
        return totalBytes * 8L / (RATE_WINDOW_SECONDS * 1024L);
    }

    /**
     * 最近窗口内的出站包数（诊断用）。
     */
    public long currentPackets() {
        long now = System.currentTimeMillis() / 1000L;
        long total = 0L;
        for (Bucket bucket : buckets) {
            long second = bucket.second;
            if (second < 0L || now - second >= RATE_WINDOW_SECONDS) {
                continue;
            }
            total += bucket.packets.get();
        }
        return total;
    }

    /** 清空统计（服务器重载或关闭时用）。 */
    public void reset() {
        for (Bucket bucket : buckets) {
            bucket.second = -1L;
            bucket.packets.set(0L);
            bucket.bytes.set(0L);
        }
    }
}
