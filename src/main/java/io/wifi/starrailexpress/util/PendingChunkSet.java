package io.wifi.starrailexpress.util;

import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.longs.LongSets;

import java.util.Arrays;
import java.util.stream.LongStream;
import java.util.stream.Stream;

/** 区块排队和异步发送可能并发增删；两条选块路径都遍历快照，避免在查询区块时持锁。 */
public final class PendingChunkSet extends LongSets.SynchronizedSet {
    public PendingChunkSet(LongSet pending) {
        super(pending);
    }

    @Override
    public LongStream longStream() {
        return Arrays.stream(toLongArray());
    }

    @Override
    public Stream<Long> stream() {
        return longStream().boxed();
    }
}
