package io.wifi.starrailexpress.mapsystem;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MapTerrainTest {
    @Test
    void createsInclusiveBoundsForPositiveAndNegativeOrigins() {
        BoundingBox positive = MapTerrain.bounds(new BlockPos(505, 32, 200), 36, 85, 110);
        assertEquals(new BlockPos(505, 32, 200), new BlockPos(positive.minX(), positive.minY(), positive.minZ()));
        assertEquals(new BlockPos(540, 116, 309), new BlockPos(positive.maxX(), positive.maxY(), positive.maxZ()));
        assertEquals(36, positive.getXSpan());
        assertEquals(85, positive.getYSpan());
        assertEquals(110, positive.getZSpan());

        BoundingBox negative = MapTerrain.bounds(new BlockPos(-1000, -64, -3000), 36, 16, 101);
        assertEquals(-965, negative.maxX());
        assertEquals(-49, negative.maxY());
        assertEquals(-2900, negative.maxZ());
    }

    @Test
    void packageManifestBlockSizeIsIndependentFromPlayArea() {
        MapPackageManifest manifest = new MapPackageManifest().ensureDefaults();
        manifest.blockSize = new MapPackageManifest.IntPos(36, 85, 110);
        manifest.playArea = new MapPackageManifest.BoxData(500, 30, 200, 540, 110, 300);
        BoundingBox actual = MapTerrain.bounds(manifest, new BlockPos(505, 32, 200));
        assertEquals(505, actual.minX());
        assertEquals(540, actual.maxX());
        assertEquals(32, actual.minY());
        assertEquals(116, actual.maxY());
    }

    @Test
    void normalizesReversedAabbAndRejectsInvalidOrOversizedTerrain() {
        BoundingBox normalized = MapTerrain.box(new AABB(12, 70, 30, -4, 40, -8));
        assertEquals(-4, normalized.minX());
        assertEquals(12, normalized.maxX());
        assertEquals(-8, normalized.minZ());
        assertEquals(30, normalized.maxZ());
        assertThrows(IllegalArgumentException.class, () -> MapTerrain.bounds(BlockPos.ZERO, 0, 1, 1));
        assertThrows(IllegalArgumentException.class, () -> MapTerrain.bounds(BlockPos.ZERO, 4096, 4096, 4096));
        assertThrows(ArithmeticException.class, () -> MapTerrain.bounds(new BlockPos(Integer.MAX_VALUE, 0, 0), 2, 1, 1));
    }
    @Test
    void draftRoundTripKeepsCaptureAnchorSeparateFromEditorOrigin(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
        var origin = new BlockPos(8445, -44, 357);
        var manifest = new MapPackageManifest().resolveToWorld(origin);
        var draft = new io.wifi.starrailexpress.mapsystem.editor.MapEditSession("areas13", origin, manifest);
        var terrain = MapTerrain.bounds(origin, 247, 30, 22);
        draft.bindTerrain("minecraft:overworld", terrain);
        draft.origin = BlockPos.ZERO;
        var file = dir.resolve("areas13.draft.json");
        draft.saveDraftTo(file);
        var restored = io.wifi.starrailexpress.mapsystem.editor.MapEditSession.loadDraftFrom(file);
        assertEquals(terrain, restored.terrainBox("minecraft:overworld"));
        assertThrows(IllegalStateException.class, () -> restored.terrainBox("minecraft:the_nether"));
        int revision = restored.revision;
        restored.markBlockDirty(1);
        assertFalse(restored.acknowledgeSave(revision));
        assertTrue(restored.dirtyBlocks);
    }

    @Test
    void precisePlacementSurvivesPersistenceWithoutUsingTheConflictEnvelope(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
        var origin = new BlockPos(8445, -44, 357);
        var terrain = MapTerrain.bounds(origin, 247, 30, 22);
        try {
            MapPlacementRegistry.register(null, "minecraft:overworld", "old", origin, AABB.of(terrain), false, true);
            MapPlacementRegistry.registerExact(null, "minecraft:overworld", "areas13", origin,
                    new AABB(0, -64, 0, 9000, 80, 600), terrain, false, true);
            var file = dir.resolve("placements.json");
            MapPlacementRegistry.saveTo(file);
            MapPlacementRegistry.loadFrom(file);
            assertNull(MapPlacementRegistry.get("minecraft:overworld", "old").exactBox());
            assertEquals(terrain, MapPlacementRegistry.get("minecraft:overworld", "areas13").exactBox());
        } finally { MapPlacementRegistry.clearInMemory(); }
    }

    @Test
    void rewriteReusesTerrainFrameAndRejectsTamperedPackage(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
        var manifest = new MapPackageManifest();
        manifest.id = "areas13";
        var builder = new MapBlockPayload.Builder(247, 30, 22);
        builder.setBlock(246, 29, 21, "minecraft:stone");
        var file = dir.resolve("source.sremap");
        var encoded = MapPackageCodec.encodeWithHash(manifest, builder.build());
        java.nio.file.Files.write(file, encoded.bytes());
        var original = MapPackageCodec.readImportFrames(file);
        assertEquals(encoded.sha256(), original.pkg().sha256());
        var moved = original.pkg().manifest().copy();
        moved.id = "relocated";
        moved.defaultOrigin = new MapPackageManifest.IntPos(-300, -20, 200);
        var rewritten = original.encodeManifest(moved).bytes();
        var target = dir.resolve("target.sremap");
        java.nio.file.Files.write(target, rewritten);
        var reopened = MapPackageCodec.readImportFrames(target);
        assertArrayEquals(original.compressedBlocks(), reopened.compressedBlocks());
        assertEquals(moved.defaultOrigin, reopened.pkg().manifest().defaultOrigin);
        assertEquals("relocated", reopened.pkg().manifest().id);
        rewritten[rewritten.length - 1] ^= 1;
        assertThrows(java.io.IOException.class, () -> MapPackageCodec.decode(rewritten));
    }

    @Test
    void expandedTerrainBoundsPersistInSessionAndRegistry(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
        var initialOrigin = new BlockPos(100, 64, 100);
        var manifest = new MapPackageManifest().ensureDefaults();
        var session = new io.wifi.starrailexpress.mapsystem.editor.MapEditSession(
                "expand_test", initialOrigin, manifest.resolveToWorld(initialOrigin));
        session.bindTerrain("minecraft:overworld", MapTerrain.bounds(initialOrigin, 32, 16, 32));

        var expanded = BoundingBox.fromCorners(new BlockPos(80, 50, 90), new BlockPos(160, 100, 170));
        session.bindTerrain("minecraft:overworld", expanded);
        session.origin = new BlockPos(expanded.minX(), expanded.minY(), expanded.minZ());
        session.draft.defaultOrigin = MapPackageManifest.IntPos.from(session.origin);
        session.draft.blockSize = new MapPackageManifest.IntPos(expanded.getXSpan(), expanded.getYSpan(), expanded.getZSpan());
        session.draft.resetPasteArea = new MapPackageManifest.BoxData(
                expanded.minX(), expanded.minY(), expanded.minZ(), expanded.maxX(), expanded.maxY(), expanded.maxZ());
        session.draft.playArea = session.draft.resetPasteArea.copy();
        session.draft.resetTemplateArea = session.draft.resetPasteArea.copy();

        var draftFile = dir.resolve("expand_test.draft.json");
        session.saveDraftTo(draftFile);
        var restored = io.wifi.starrailexpress.mapsystem.editor.MapEditSession.loadDraftFrom(draftFile);
        assertEquals(expanded, restored.terrainBox("minecraft:overworld"));
        assertEquals(session.origin, restored.origin);

        try {
            var bounds = MapPlacementRegistry.computeWorldBounds(restored.draft, restored.origin).minmax(AABB.of(expanded));
            MapPlacementRegistry.registerExact(null, "minecraft:overworld", "expand_test",
                    restored.origin, bounds, expanded, true, false);
            var rec = MapPlacementRegistry.get("minecraft:overworld", "expand_test");
            assertNotNull(rec);
            assertEquals(expanded, rec.exactBox());
        } finally {
            MapPlacementRegistry.clearInMemory();
        }
    }
}
