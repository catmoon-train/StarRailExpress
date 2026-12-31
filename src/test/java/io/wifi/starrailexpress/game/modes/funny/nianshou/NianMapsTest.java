package io.wifi.starrailexpress.game.modes.funny.nianshou;

import com.google.gson.Gson;
import io.netty.buffer.Unpooled;
import io.wifi.starrailexpress.game.data.MapConfig.MapEntry;
import io.wifi.starrailexpress.network.NianRotationPayload;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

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
