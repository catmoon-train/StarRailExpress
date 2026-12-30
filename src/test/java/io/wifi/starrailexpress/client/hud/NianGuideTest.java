package io.wifi.starrailexpress.client.hud;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class NianGuideTest {
    @Test
    void hunterCardClearsTheInventoryAndBeastGuideFitsOnSmallScreens() {
        for (int w : new int[]{240, 320, 427, 640, 800, 960}) {
            for (int h : new int[]{160, 240, 270, 360, 500, 540}) {
                var card = NianGuide.layout(w, h, false);
                assertTrue(card.scale() > 0 && card.scale() <= 1);
                if (w >= 320 && h >= 240) assertEquals(1f, card.scale());
                assertTrue(card.x() + card.width() < w / 2);
                assertTrue(card.y() + card.height() < (h - 32) / 2);
                assertTrue(card.hovered(card.x(), card.y()));
                assertFalse(card.hovered(card.x() + card.width(), card.y()));
                var panel = NianGuide.layout(w, h, true);
                assertTrue(panel.x() >= 8 && panel.y() >= 8);
                assertTrue(panel.x() + panel.width() <= w - 8 && panel.y() + panel.height() <= h - 8);
            }
        }
    }

    @Test
    void translationsKeepTheSameBindings() throws IOException {
        var zh = placeholders("zh_cn");
        assertEquals(2, zh.get("upgrade"));
        assertEquals(1, zh.get("vision"));
        assertEquals(1, zh.get("cast"));
        assertEquals(zh, placeholders("zh_tw"));
        assertEquals(zh, placeholders("en_us"));
    }

    private static Map<String, Integer> placeholders(String language) throws IOException {
        var keys = new HashMap<String, Integer>();
        String prefix = "screen.sre.nianguide.";
        try (var file = NianGuideTest.class.getResourceAsStream("/assets/starrailexpress/lang/" + language + ".json")) {
            assertNotNull(file);
            var json = JsonParser.parseReader(new InputStreamReader(file, StandardCharsets.UTF_8)).getAsJsonObject();
            json.entrySet().forEach(entry -> {
                if (entry.getKey().startsWith(prefix)) {
                    String text = entry.getValue().getAsString();
                    assertFalse(text.isBlank());
                    keys.put(entry.getKey().substring(prefix.length()), text.split("%s", -1).length - 1);
                }
            });
        }
        return keys;
    }
}
