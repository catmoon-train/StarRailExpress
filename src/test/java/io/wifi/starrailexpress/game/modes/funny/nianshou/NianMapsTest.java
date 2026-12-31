package io.wifi.starrailexpress.game.modes.funny.nianshou;

import com.google.gson.Gson;
import io.netty.buffer.Unpooled;
import io.wifi.starrailexpress.game.data.MapConfig;
import io.wifi.starrailexpress.game.data.MapConfig.MapEntry;
import io.wifi.starrailexpress.mapsystem.MapPackageCodec;
import io.wifi.starrailexpress.mapsystem.MapPackageManifest;
import io.wifi.starrailexpress.network.MapDisplayInfo;
import io.wifi.starrailexpress.network.MapIntroData;
import io.wifi.starrailexpress.network.NianRotationPayload;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class NianMapsTest {
    private static final Gson GSON = new Gson();

    private static MapEntry map(String id, String... modes) {
        var entry = new MapEntry();
        entry.id = id;
        entry.gameModes = List.of(modes);
        return entry;
    }

    @Test void oldMapsInheritBothListsAndAliasesWithoutChangingOtherModes() {
        MapEntry all = GSON.fromJson("{\"id\":\"all\"}", MapEntry.class);
        assertNull(all.nianSelectable);
        assertFalse(GSON.toJson(all).contains("nianSelectable"));
        assertTrue(NianMaps.allows(all, List.of(" ")));
        assertFalse(NianMaps.allows(all, List.of("murder")));
        assertFalse(NianMaps.allows(map("x", "murder"), List.of()));
        for (String id : List.of("sre:nianshou", "nianshou", NianMaps.MODE)) {
            assertTrue(NianMaps.isMode(id));
            assertTrue(NianMaps.allows(map("x", id), List.of("sre:nianshou")));
        }
        assertFalse(NianMaps.isMode("other:nianshou"));
        assertFalse(NianMaps.isMode(null));
        all.nianSelectable = false;
        assertFalse(all.isSupportedGameMode("nianshou"));
        assertTrue(all.isSupportedGameMode("other:nianshou"));
        assertTrue(all.isSupportedGameMode("murder"));
        assertTrue(all.isSupportedGameMode(null));
        assertTrue(all.gameModes.isEmpty());
    }

    @Test void overridesSurviveSaveAndPackageRefreshAndNeverLiftGlobalOrPlayerLimits() {
        var a = map("a", "murder");
        a.canSelect = false;
        a.probability = 4.5;
        a.minCount = 3;
        a.maxCount = 8;
        a.nianSelectable = true;
        var reloaded = GSON.fromJson(GSON.toJson(a), MapEntry.class);
        reloaded.mergeFrom(map("a", "volunteer"));
        assertTrue(NianMaps.allows(reloaded, List.of("volunteer")));
        assertTrue(reloaded.isSupportedGameMode("volunteer"));
        assertFalse(reloaded.isSupportedGameMode("murder"));
        assertEquals(4.5, reloaded.getProbability());
        assertFalse(reloaded.isSelectable(4));
        reloaded.canSelect = true;
        assertFalse(reloaded.isSelectable(2));
        assertTrue(reloaded.isSelectable(3));
        assertTrue(reloaded.isSelectable(8));
        assertFalse(reloaded.isSelectable(9));
        reloaded.nianSelectable = false;
        reloaded.mergeFrom(map("a", "nianshou"));
        assertFalse(NianMaps.allows(reloaded, List.of()));
        assertFalse(reloaded.isSupportedGameMode("murder"));
    }

    @Test void noMissingMapOrPlaceholderAndOnlyTheStillEligibleBallotCanWin() {
        var a = map("a");
        var b = map("b");
        var c = map("c");
        var hidden = map("hidden");
        hidden.nianSelectable = false;
        var missing = map("missing");
        missing.nianSelectable = true;
        var maps = List.of(a, b, c, missing, hidden, map("random"));
        Map<String, List<String>> files = Map.of("a", List.of(), "b", List.of("murder"), "c", List.of("nianshou"),
                "hidden", List.of(), "random", List.of());
        assertEquals(Set.of("a", "c"), NianMaps.rotation(maps, files));
        var ballot = Set.of("a", "c");
        var random = new Random(2);
        var results = Map.of("c", 3, "a", 1, "b", 500, "random", 600);
        assertEquals("c", NianMaps.winner(ballot, List.of(a, b, c), results, random));
        assertEquals("a", NianMaps.winner(ballot, List.of(a, b), results, random));
        assertEquals("a", NianMaps.winner(ballot, List.of(a, b), Map.of(), random));
        assertNull(NianMaps.winner(ballot, List.of(b), results, random));
        assertNull(NianMaps.winner(Set.of(), List.of(a, b), Map.of(), random));
    }

    @Test void onlyAnEnabledRandomOnlyConfigMayDrawUnlistedMaps() {
        var defaults = MapConfig.createDefaultConfig().getMaps();
        assertTrue(NianMaps.legacyRandom(defaults, true, 6));
        assertFalse(NianMaps.legacyRandom(defaults, false, 6));
        assertFalse(NianMaps.legacyRandom(List.of(), true, 6));
        var disabled = map("manual");
        disabled.canSelect = false;
        assertFalse(NianMaps.legacyRandom(List.of(defaults.getFirst(), disabled), true, 6));
        assertFalse(NianMaps.legacyRandom(List.of(disabled), true, 6));
        var placeholder = GSON.fromJson("{\"id\":\"random\",\"mincount\":3,\"maxcount\":8}", MapEntry.class);
        var pool = List.of(placeholder);
        assertFalse(NianMaps.legacyRandom(pool, true, 2));
        assertTrue(NianMaps.legacyRandom(pool, true, 3));
        assertTrue(NianMaps.legacyRandom(pool, true, 8));
        assertFalse(NianMaps.legacyRandom(pool, true, 9));
        placeholder.gameModes = List.of("murder");
        assertFalse(NianMaps.legacyRandom(pool, true, 4));
        placeholder.gameModes = List.of("sre:nianshou");
        assertTrue(NianMaps.legacyRandom(pool, true, 4));
        placeholder.nianSelectable = false;
        assertFalse(NianMaps.legacyRandom(pool, true, 4));
        placeholder.nianSelectable = true;
        placeholder.canSelect = false;
        assertFalse(NianMaps.legacyRandom(pool, true, 4));
    }

    @Test void randomDrawExcludesPlaceholdersBuiltinsAndUnsupportedOrDisabledMaps() {
        assertTrue(NianMaps.validRandomTarget("列车/客房"));
        for (String id : List.of("random", "RANDOM", "door_hotel", "DOOR_HOTEL.json", "../outside", ""))
            assertFalse(NianMaps.validRandomTarget(id), id);
        assertFalse(NianMaps.eligibleMetadata(null, 5));
        assertTrue(NianMaps.eligibleMetadata(map("all"), 5));
        assertTrue(NianMaps.eligibleMetadata(map("compatible", "sre:nianshou"), 5));
        assertFalse(NianMaps.eligibleMetadata(map("other", "murder"), 5));
        var restricted = GSON.fromJson("{\"gameModes\":[\"nianshou\"],\"mincount\":4,\"maxcount\":6}", MapEntry.class);
        assertTrue(NianMaps.eligibleMetadata(restricted, 4));
        assertFalse(NianMaps.eligibleMetadata(restricted, 3));
        assertFalse(NianMaps.eligibleMetadata(restricted, 7));
        restricted.nianSelectable = false;
        assertFalse(NianMaps.eligibleMetadata(restricted, 5));
        restricted.nianSelectable = true;
        restricted.canSelect = false;
        assertFalse(NianMaps.eligibleMetadata(restricted, 5));
    }

    @Test void unlistedFilesUseTheSamePackagePriorityAndRecheckLimitsBeforeDeparture(@TempDir Path dir) throws Exception {
        var json = dir.resolve("train.json");
        assertFalse(NianMaps.eligibleSource("train", null, json, 4));
        Files.writeString(json, "{\"gameModes\":[\"sre:nianshou\"],\"mincount\":4,\"maxcount\":10}");
        assertTrue(NianMaps.eligibleSource("train", null, json, 4));
        assertFalse(NianMaps.eligibleSource("train", null, json, 3));
        var manifest = new MapPackageManifest().ensureDefaults();
        manifest.id = "train";
        manifest.gameModes.add("murder");
        var pack = dir.resolve("train.sremap");
        Files.write(pack, MapPackageCodec.encode(manifest, null));
        assertFalse(NianMaps.eligibleSource("train", MapPackageCodec.readManifestOnly(pack).manifest(), json, 4));
        manifest.gameModes.clear();
        manifest.vote.maxCount = 6;
        Files.write(pack, MapPackageCodec.encode(manifest, null));
        var loaded = MapPackageCodec.readManifestOnly(pack).manifest();
        assertTrue(NianMaps.eligibleSource("train", loaded, json, 6));
        assertFalse(NianMaps.eligibleSource("train", loaded, json, 7));
        assertFalse(NianMaps.eligibleSource("other", loaded, json, 6));
        loaded.vote.canSelect = false;
        assertFalse(NianMaps.eligibleSource("train", loaded, json, 4));
        Files.writeString(json, "{\"canSelect\":false}");
        assertFalse(NianMaps.eligibleSource("train", null, json, 4));
    }

    @Test void randomBallotHasDisplayDataWithoutRegisteringAnyRealMap() {
        var entry = map("random");
        var option = MapIntroData.randomOption(entry);
        assertEquals("gui.sre.map_selector.random", option.displayName());
        assertFalse(option.hasVoteConfig());
        assertTrue(option.canSelect());
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            MapDisplayInfo.CODEC.encode(buf, option);
            assertEquals(option, MapDisplayInfo.CODEC.decode(buf));
        } finally {
            buf.release();
        }
        var candidates = Set.of(option.id());
        assertEquals("random", NianMaps.winner(candidates, List.of(entry), Map.of(), new Random(2)));
        assertEquals("random", NianMaps.winner(candidates, List.of(entry), Map.of("random", 2), new Random(2)));
        assertNull(NianMaps.winner(candidates, List.of(map("manual")), Map.of("random", 2), new Random(2)));
    }

    @Test void rotationPacketsRoundTripIndependentStatesAndRejectUnboundedLists() {
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            var toggle = new NianRotationPayload.Toggle("列车/客房", false);
            NianRotationPayload.Toggle.CODEC.encode(buf, toggle);
            assertEquals(toggle, NianRotationPayload.Toggle.CODEC.decode(buf));
            for (Set<String> ids : List.of(Set.of("列车/客房", "night"), Set.<String>of())) {
                var sync = new NianRotationPayload.Sync(ids);
                NianRotationPayload.Sync.CODEC.encode(buf, sync);
                assertEquals(sync, NianRotationPayload.Sync.CODEC.decode(buf));
                assertEquals(0, buf.readableBytes());
            }
            buf.writeVarInt(Integer.MAX_VALUE);
            assertThrows(RuntimeException.class, () -> NianRotationPayload.Sync.CODEC.decode(buf));
        } finally {
            buf.release();
        }
    }
}
