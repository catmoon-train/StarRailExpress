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
import java.util.function.LongSupplier;

/** 滑动窗口出站带宽计量器，供 {@link TrafficBudgetGuard} 判断限流降级。 */
public final class OutboundTrafficMeter {

    private static final int WINDOW_BUCKETS = 10;
    private static final int RATE_WINDOW_SECONDS = 5;

    private static final class Bucket {
        volatile long second = -1L;
        final AtomicLong packets = new AtomicLong();
        final AtomicLong bytes = new AtomicLong();
    }

    private final Bucket[] buckets = new Bucket[WINDOW_BUCKETS];
    private final LongSupplier secondClock;

    public OutboundTrafficMeter() {
        this(() -> System.currentTimeMillis() / 1000L);
    }

    OutboundTrafficMeter(LongSupplier secondClock) {
        this.secondClock = secondClock;
        for (int i = 0; i < WINDOW_BUCKETS; i++) {
            buckets[i] = new Bucket();
        }
    }

    public void recordBytes(long bytes) {
        record(bytes, 1);
    }

    public void record(long bytes, int packets) {
        if (bytes <= 0 && packets <= 0) {
            return;
        }
        long second = secondClock.getAsLong();
        Bucket bucket = buckets[(int) Math.floorMod(second, WINDOW_BUCKETS)];
        if (bucket.second != second) {
            // 仅在跨秒边界加锁，防止多线程同时清零覆盖另一线程刚写入的计数
            synchronized (bucket) {
                if (bucket.second != second) {
                    bucket.packets.set(0L);
                    bucket.bytes.set(0L);
                    bucket.second = second;
                }
            }
        }
        if (packets > 0) {
            bucket.packets.addAndGet(packets);
        }
        if (bytes > 0) {
            bucket.bytes.addAndGet(bytes);
        }
    }

    public void recordVanillaPackets(int packets, int estimatedBytesPerPacket) {
        if (packets <= 0) {
            return;
        }
        record((long) packets * Math.max(0, estimatedBytesPerPacket), packets);
    }

    public long currentKbps() {
        long now = secondClock.getAsLong();
        long totalBytes = 0L;
        for (Bucket bucket : buckets) {
            long second = bucket.second;
            if (second < 0L || second > now || now - second >= RATE_WINDOW_SECONDS) {
                continue;
            }
            totalBytes += bucket.bytes.get();
        }
        return totalBytes * 8L / (RATE_WINDOW_SECONDS * 1000L);
    }

    public long currentPackets() {
        long now = secondClock.getAsLong();
        long total = 0L;
        for (Bucket bucket : buckets) {
            long second = bucket.second;
            if (second < 0L || second > now || now - second >= RATE_WINDOW_SECONDS) {
                continue;
            }
            total += bucket.packets.get();
        }
        return total;
    }

    public void reset() {
        for (Bucket bucket : buckets) {
            synchronized (bucket) {
                bucket.second = -1L;
                bucket.packets.set(0L);
                bucket.bytes.set(0L);
            }
        }
    }
}
