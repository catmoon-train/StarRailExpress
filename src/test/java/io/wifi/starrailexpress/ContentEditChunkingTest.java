package io.wifi.starrailexpress;

import io.wifi.starrailexpress.synccontent.ContentEditC2SPayload;
import io.wifi.starrailexpress.synccontent.SyncCodec;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ContentEditChunkingTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void largePayloadDeflatesSplitsUnder24KiBAndReassemblesLosslessly() throws Exception {
        StringBuilder sb = new StringBuilder("{\"items\":[");
        for (int i = 0; i < 4000; i++) {
            if (i > 0) sb.append(',');
            sb.append("{\"id\":\"item_").append(i)
                    .append("\",\"displayName\":\"Item #").append(i).append('_').append(i * 31)
                    .append("\",\"commands\":[\"tellraw @s {\\\"text\\\":\\\"").append(i).append("\\\"}\"]}");
        }
        sb.append("]}");
        String largeJson = sb.toString();
        assertTrue(largeJson.length() > 150_000);

        byte[] compressed = SyncCodec.deflate(largeJson);
        List<byte[]> chunks = ContentEditC2SPayload.splitChunks(compressed);
        assertFalse(chunks.isEmpty());
        for (byte[] part : chunks) {
            assertTrue(part.length <= ContentEditC2SPayload.MAX_C2S_CHUNK_BYTES);
        }

        byte[] merged = ContentEditC2SPayload.mergeChunks(chunks.toArray(new byte[0][]));
        String restored = SyncCodec.inflateToString(merged);
        assertEquals(largeJson, restored);
    }
}
