package io.wifi.starrailexpress.game.data;

import com.google.gson.Gson;
import io.wifi.starrailexpress.game.data.MapConfig.MapEntry;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ServerMapConfigWeightTest {
    private static final Gson GSON = new Gson();

    private static MapEntry map(String id, double probability) {
        MapEntry entry = new MapEntry();
        entry.id = id;
        entry.probability = probability;
        return entry;
    }

    @Test
    void probabilityDefaultsToOneHundredAndKeepsOneDecimal() {
        assertEquals(100.0D, new MapEntry().getProbability());
        assertEquals(100.0D, new MapEntry("random", "随机", "", "0xFFFFFFFF", 16).getProbability());

        MapEntry missing = GSON.fromJson("{\"id\":\"a\"}", MapEntry.class);
        assertEquals(100.0D, missing.getProbability());

        MapEntry decimal = GSON.fromJson("{\"id\":\"b\",\"probability\":12.34}", MapEntry.class);
        assertEquals(12.3D, decimal.getProbability());

        MapEntry invalid = GSON.fromJson("{\"id\":\"c\",\"probability\":-5}", MapEntry.class);
        assertEquals(0.0D, invalid.getProbability());
    }

    @Test
    void weightedDrawUsesProbabilityAndRemovesPickedMaps() {
        List<MapEntry> pool = List.of(map("a", 100.0D), map("b", 100.0D), map("c", 0.1D));
        Random fixed = fixedRoll(0.2D);
        assertEquals("a", ServerMapConfig.selectWeightedMaps(pool, 1, fixed).getFirst().id);
        assertEquals("b", ServerMapConfig.selectWeightedMaps(pool, 1, fixedRoll(0.7D)).getFirst().id);
        assertEquals("c", ServerMapConfig.selectWeightedMaps(pool, 1, fixedRoll(0.9999D)).getFirst().id);

        List<MapEntry> two = ServerMapConfig.selectWeightedMaps(pool, 2, fixedRoll(0.2D, 0.9999D));
        assertEquals(2, two.size());
        assertEquals("a", two.get(0).id);
        assertEquals("c", two.get(1).id);
    }

    @Test
    void allZeroWeightsFallBackToUniformDraw() {
        List<MapEntry> pool = List.of(map("a", 0.0D), map("b", 0.0D));
        List<MapEntry> picked = ServerMapConfig.selectWeightedMaps(pool, 1, new Random(42));
        assertEquals(1, picked.size());
        assertTrue(picked.getFirst().id.equals("a") || picked.getFirst().id.equals("b"));
        assertTrue(ServerMapConfig.selectWeightedMaps(pool, 5, new Random(1)).size() <= 2);
    }

    private static Random fixedRoll(double... rolls) {
        return new Random() {
            private int index;

            @Override
            public double nextDouble() {
                return rolls[index++ % rolls.length];
            }
        };
    }
}
