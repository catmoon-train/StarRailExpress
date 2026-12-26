package io.wifi.starrailexpress.client.util;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ClientSkinFavoritesTest {

    @Test
    void normalizationAndFavoriteableRules() {
        assertEquals("knife", ClientSkinFavorites.normalizeSkinType("starrailexpress:knife"));
        assertEquals("bow", ClientSkinFavorites.normalizeSkinType("minecraft:bow"));
        assertEquals("hat", ClientSkinFavorites.normalizeSkinType("  HAT  "));
        assertEquals("", ClientSkinFavorites.normalizeSkinType(null));
        assertEquals("", ClientSkinFavorites.normalizeSkinType("   "));

        assertEquals("StarDust_V2", ClientSkinFavorites.normalizeSkinName("  StarDust_V2  "));
        assertEquals("", ClientSkinFavorites.normalizeSkinName(""));

        assertTrue(ClientSkinFavorites.isFavoriteable("starrailexpress:knife", "StarDust_V2"));
        assertFalse(ClientSkinFavorites.isFavoriteable("", "stardust"));
        assertFalse(ClientSkinFavorites.isFavoriteable("knife", " "));
        assertFalse(ClientSkinFavorites.isFavoriteable("knife", "default"));
        assertFalse(ClientSkinFavorites.isFavoriteable("knife", "random"));
    }

    @Test
    void toggledCopyAddsRemovesCleansEmptyBucketsAndIgnoresPseudoSkins() {
        Map<String, Set<String>> empty = Map.of();

        Map<String, Set<String>> added = ClientSkinFavorites.toggledCopy(empty, "starrailexpress:knife", "GoldBlade");
        assertEquals(Set.of("GoldBlade"), added.get("knife"));

        Map<String, Set<String>> unchanged = ClientSkinFavorites.toggledCopy(added, "knife", "default");
        assertEquals(added, unchanged);
        assertEquals(added, ClientSkinFavorites.toggledCopy(added, "knife", "random"));
        assertEquals(added, ClientSkinFavorites.toggledCopy(added, " ", "ValidSkin"));

        Map<String, Set<String>> removed = ClientSkinFavorites.toggledCopy(added, "KNIFE", "GoldBlade");
        assertTrue(removed.isEmpty());
        assertFalse(removed.containsKey("knife"));
    }

    @Test
    void saveAndLoadRoundTripPreservesOrderAndFiltersInvalidEntries(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("starrailexpress_favorite_skins.json");
        Map<String, List<String>> raw = new java.util.LinkedHashMap<>();
        raw.put("starrailexpress:knife", List.of("Second", "First", "default", "random", " "));
        raw.put("HAT", List.of("TopHat"));
        raw.put(" ", List.of("Ignored"));

        ClientSkinFavorites.saveTo(file, raw);
        assertTrue(Files.exists(file));

        Map<String, Set<String>> loaded = ClientSkinFavorites.loadFrom(file);
        assertEquals(List.of("knife", "hat"), List.copyOf(loaded.keySet()));
        assertEquals(List.of("Second", "First"), List.copyOf(loaded.get("knife")));
        assertEquals(List.of("TopHat"), List.copyOf(loaded.get("hat")));

        assertTrue(ClientSkinFavorites.loadFrom(dir.resolve("missing.json")).isEmpty());

        Path blank = dir.resolve("blank.json");
        Files.writeString(blank, "   ", StandardCharsets.UTF_8);
        assertTrue(ClientSkinFavorites.loadFrom(blank).isEmpty());

        Path corrupt = dir.resolve("corrupt.json");
        Files.writeString(corrupt, "{not valid json", StandardCharsets.UTF_8);
        assertTrue(ClientSkinFavorites.loadFrom(corrupt).isEmpty());
    }

    @Test
    void loadFromPreservesSkinNamesContainingColon(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("colon.json");
        String json = """
                {
                  "version": 1,
                  "favorites": {
                    "starrailexpress:knife": ["pack:Blade_One", "another:sub:Two"]
                  }
                }
                """;
        Files.writeString(file, json, StandardCharsets.UTF_8);

        Map<String, Set<String>> loaded = ClientSkinFavorites.loadFrom(file);
        assertEquals(List.of("pack:Blade_One", "another:sub:Two"), List.copyOf(loaded.get("knife")));
    }

    @Test
    void compareFavoriteFirstOrdersFavoritesBeforeOthers() {
        assertEquals(-1, ClientSkinFavorites.compareFavoriteFirst(true, false));
        assertEquals(1, ClientSkinFavorites.compareFavoriteFirst(false, true));
        assertEquals(0, ClientSkinFavorites.compareFavoriteFirst(true, true));
        assertEquals(0, ClientSkinFavorites.compareFavoriteFirst(false, false));
    }
}
