package io.wifi.starrailexpress.client.media;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BilibiliMediaTest {
    @Test
    void parsesSupportedIdsAndUrls() {
        var bv = BilibiliMedia.parse("BV1xx411c7mD?p=3&t=45").orElseThrow();
        assertEquals("BV1xx411c7mD", bv.bvid());
        assertEquals(3, bv.page());
        assertEquals(45, bv.startSeconds());
        assertFalse(bv.shortLink());
        assertEquals("https://player.bilibili.com/player.html?bvid=BV1xx411c7mD&p=3&t=45&high_quality=1&danmaku=0&as_wide=1&autoplay=1", bv.embedUrl());
        assertEquals("https://www.bilibili.com/video/BV1xx411c7mD?p=3&t=45", bv.watchUrl());

        var av = BilibiliMedia.parse("av170001?p=2").orElseThrow();
        assertNull(av.bvid());
        assertEquals(170001L, av.aid());
        assertEquals(2, av.page());
        assertEquals("https://player.bilibili.com/player.html?aid=170001&p=2&t=0&high_quality=1&danmaku=0&as_wide=1&autoplay=1", av.embedUrl());
        assertEquals("https://www.bilibili.com/video/av170001?p=2", av.watchUrl());

        var full = BilibiliMedia.parse("https://www.bilibili.com/video/BV1AB411c7mD/?p=4&t=1m30s").orElseThrow();
        assertEquals("BV1AB411c7mD", full.bvid());
        assertEquals(4, full.page());
        assertEquals(90, full.startSeconds());

        var mobile = BilibiliMedia.parse("https://m.bilibili.com/video/av123456").orElseThrow();
        assertEquals(123456L, mobile.aid());

        var player = BilibiliMedia.parse("https://player.bilibili.com/player.html?bvid=BV1xx411c7mD&p=2&t=12").orElseThrow();
        assertEquals("BV1xx411c7mD", player.bvid());
        assertEquals(2, player.page());
        assertEquals(12, player.startSeconds());

        var shortRef = BilibiliMedia.parse("https://b23.tv/abc_123").orElseThrow();
        assertTrue(shortRef.shortLink());
        assertEquals("b23.tv", shortRef.displayId());
    }

    @Test
    void rejectsNonVideoUrls() {
        assertTrue(BilibiliMedia.parse("https://www.bilibili.com/opus/1163710462466981894").isEmpty());
        assertTrue(BilibiliMedia.parse("https://example.com/video/BV1xx411c7mD").isEmpty());
        assertTrue(BilibiliMedia.parse("https://www.bilibili.com/read/cv12345").isEmpty());
        assertTrue(BilibiliMedia.parse("javascript:alert(1)").isEmpty());
        assertTrue(BilibiliMedia.parse("BV1short").isEmpty());
    }
}
