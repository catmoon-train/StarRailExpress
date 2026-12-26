package io.wifi.starrailexpress.client.media;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MediaUrlSafetyTest {
    @Test
    void acceptsPublicHttpAndHttpsUrls() {
        assertTrue(MediaUrlSafety.normalizeHttpUrl("https://example.com/image.png").isPresent());
        assertTrue(MediaUrlSafety.normalizeHttpUrl("http://i0.hdslb.com/bfs/archive/test.jpg").isPresent());
        assertTrue(MediaUrlSafety.normalizeHttpUrl("  https://www.bilibili.com/video/BV1xx411c7mD  ").isPresent());
    }

    @Test
    void rejectsNonHttpAndLocalOrPrivateAddresses() {
        assertTrue(MediaUrlSafety.normalizeHttpUrl("file:///C:/Windows/win.ini").isEmpty());
        assertTrue(MediaUrlSafety.normalizeHttpUrl("javascript:alert(1)").isEmpty());
        assertTrue(MediaUrlSafety.normalizeHttpUrl("data:image/png;base64,AAAA").isEmpty());
        assertTrue(MediaUrlSafety.normalizeHttpUrl("http://localhost:8080/a.png").isEmpty());
        assertTrue(MediaUrlSafety.normalizeHttpUrl("http://foo.local/a.png").isEmpty());
        assertTrue(MediaUrlSafety.normalizeHttpUrl("http://127.0.0.1/a.png").isEmpty());
        assertTrue(MediaUrlSafety.normalizeHttpUrl("http://0.0.0.0/a.png").isEmpty());
        assertTrue(MediaUrlSafety.normalizeHttpUrl("http://10.0.0.1/a.png").isEmpty());
        assertTrue(MediaUrlSafety.normalizeHttpUrl("http://192.168.1.5/a.png").isEmpty());
        assertTrue(MediaUrlSafety.normalizeHttpUrl("http://172.16.0.1/a.png").isEmpty());
        assertTrue(MediaUrlSafety.normalizeHttpUrl("http://169.254.169.254/latest/meta-data").isEmpty());
        assertTrue(MediaUrlSafety.normalizeHttpUrl("http://[::1]/a.png").isEmpty());
        assertTrue(MediaUrlSafety.normalizeHttpUrl("http://[::ffff:127.0.0.1]/a.png").isEmpty());
    }

    @Test
    void escapesHtmlSpecialCharacters() {
        assertEquals("&lt;img src=&quot;x&quot; onerror=&#39;a&amp;b&#39;&gt;",
                MediaUrlSafety.escapeHtml("<img src=\"x\" onerror='a&b'>"));
    }
}
