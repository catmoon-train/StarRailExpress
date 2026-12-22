package io.wifi.starrailexpress.util;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import org.junit.jupiter.api.Test;

import java.util.stream.LongStream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

class PendingChunkSetTest {
    @Test
    void bothSelectionPathsKeepTheirSnapshotAcrossResizeAndRemoval() {
        var pending = new PendingChunkSet(new LongOpenHashSet());
        LongStream.range(0, 96).forEach(pending::add);
        var primitive = pending.longStream();
        var boxed = pending.stream();
        pending.remove(0L);
        LongStream.range(96, 512).forEach(pending::add);
        long[] original = LongStream.range(0, 96).toArray();
        assertArrayEquals(original, primitive.sorted().toArray());
        assertArrayEquals(original, boxed.mapToLong(Long::longValue).sorted().toArray());
        assertEquals(511, pending.size());
    }
}
