package org.agmas.noellesroles.game.christmas;

import com.google.gson.Gson;
import net.minecraft.core.BlockPos;
import org.agmas.noellesroles.game.christmas.gift.CoalBombTracker;
import org.agmas.noellesroles.game.christmas.gift.GiftLootRules;
import org.agmas.noellesroles.game.christmas.role.SantaProgress;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class ChristmasRulesTest {
    @Test void tierBoundaries() {
        for (int n : new int[]{12,16}) assertEquals(ChristmasTier.T12, ChristmasTier.forPlayers(n));
        for (int n : new int[]{17,24,27}) assertEquals(ChristmasTier.T24, ChristmasTier.forPlayers(n));
        for (int n : new int[]{28,32}) assertEquals(ChristmasTier.T32, ChristmasTier.forPlayers(n));
        var config = new ChristmasConfig();
        assertEquals(80, config.tier(16).goblinCoalBombFuseTicks);
        assertEquals(70, config.tier(17).goblinCoalBombFuseTicks);
        assertEquals(64, config.tier(28).goblinCoalBombFuseTicks);
        assertEquals(90, config.tier(32).bellRoundCap);
    }

    @Test void configValidationAndMapOverrides() {
        var config = new Gson().fromJson("""
                {"small":{"chimeGiftSpawnCount":-1,"publicGiftCooldownTicks":0,"reindeerSenseRadius":200,"goblinCoalBombFuseTicks":-1,"activeTrees":0},
                 "medium":null,"treePositions":[{"x":2,"y":3,"z":4},null,{"x":2,"y":3,"z":4}],
                 "maps":{"station":{"treePositions":[{"x":5,"y":6,"z":7}]}}}
                """, ChristmasConfig.class);
        var defaults = new ChristmasConfig();
        List<String> warnings = new ArrayList<>();
        config.validate(warnings::add);
        assertEquals(defaults.small.chimeGiftSpawnCount, config.small.chimeGiftSpawnCount);
        assertEquals(defaults.small.publicGiftCooldownTicks, config.small.publicGiftCooldownTicks);
        assertEquals(defaults.small.reindeerSenseRadius, config.small.reindeerSenseRadius);
        assertEquals(defaults.small.goblinCoalBombFuseTicks, config.small.goblinCoalBombFuseTicks);
        assertEquals(defaults.small.activeTrees, config.small.activeTrees);
        assertEquals(defaults.medium.chimeGiftSpawnCount, config.medium.chimeGiftSpawnCount);
        assertEquals(List.of(new ChristmasConfig.Position(2,3,4)), config.trees("other"));
        assertEquals(List.of(new ChristmasConfig.Position(5,6,7)), config.trees("station"));
        assertFalse(warnings.isEmpty());
    }

    @Test void configCreatesDefaultsAndPreservesBadFile(@TempDir Path directory) throws Exception {
        Path file = directory.resolve("christmas.json");
        var config = ChristmasConfig.load(file);
        assertTrue(Files.exists(file));
        assertEquals(config.large.chimeGiftSpawnCount, ChristmasConfig.load(file).large.chimeGiftSpawnCount);
        Files.writeString(file, "{\"large\":{\"chimeGiftSpawnCount\":12}}");
        var partial = ChristmasConfig.load(file);
        assertEquals(12, partial.large.chimeGiftSpawnCount);
        assertEquals(config.large.publicGiftCooldownTicks, partial.large.publicGiftCooldownTicks);
        Files.writeString(file, "broken json");
        assertEquals(config.large.chimeGiftSpawnCount, ChristmasConfig.load(file).large.chimeGiftSpawnCount);
        assertEquals("broken json", Files.readString(file));
    }

    @Test void lootDistribution() {
        var counts = new EnumMap<GiftLootRules.Loot,Integer>(GiftLootRules.Loot.class);
        for (int i = 0; i < 100; i++) counts.merge(GiftLootRules.roll(i), 1, Integer::sum);
        assertEquals(30, counts.get(GiftLootRules.Loot.ORNAMENT));
        assertEquals(30, counts.get(GiftLootRules.Loot.CANDY));
        assertEquals(20, counts.get(GiftLootRules.Loot.DEFUSER));
        assertEquals(10, counts.get(GiftLootRules.Loot.BELL));
        assertEquals(10, counts.get(GiftLootRules.Loot.TICKET));
        assertThrows(IllegalArgumentException.class, () -> GiftLootRules.roll(-1));
        assertThrows(IllegalArgumentException.class, () -> GiftLootRules.roll(100));
    }

    @Test void treePartOffsetsAreUniqueAndReversible() {
        Set<BlockPos> seen = new HashSet<>();
        BlockPos anchor = new BlockPos(10, 65, -4);
        for (int part = 0; part < ChristmasTreeLogBlock.PART_COUNT; part++) {
            BlockPos offset = ChristmasTreeLogBlock.partOffset(part);
            assertTrue(seen.add(offset), "Duplicate tree part offset at part=" + part);
            assertEquals(anchor, anchor.offset(offset).subtract(offset));
        }
        assertEquals(ChristmasTreeLogBlock.PART_COUNT, seen.size());
        assertEquals(BlockPos.ZERO, ChristmasTreeLogBlock.partOffset(0));
        assertEquals(BlockPos.ZERO, ChristmasTreeLogBlock.partOffset(-1));
        assertEquals(BlockPos.ZERO, ChristmasTreeLogBlock.partOffset(99));
    }

    @Test void santaCheerAndMiracleFlow() {
        var progress = new SantaProgress();
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        UUID c = UUID.randomUUID();
        UUID d = UUID.randomUUID();
        progress.initialize(List.of(a, b, c, d), 4, 100);

        assertFalse(progress.won());
        assertFalse(progress.canLightMiracle());

        assertTrue(progress.deliver(a));
        progress.addCheer(30);
        assertFalse(progress.deliver(a));
        assertTrue(progress.hasGifted(a));
        assertFalse(progress.deliverSurprise(a));

        assertTrue(progress.deliverSurprise(b));
        progress.addCheer(20);
        assertTrue(progress.deliver(c));
        progress.addCheer(30);
        assertTrue(progress.deliverSurprise(d));
        progress.addCheer(20);

        assertEquals(100, progress.cheer());
        assertTrue(progress.canLightMiracle());
        assertTrue(progress.won());
        assertTrue(progress.lightMiracle());
        assertTrue(progress.miracleLit());
        assertFalse(progress.canLightMiracle());
        assertFalse(progress.lightMiracle());
    }

    @Test void bombCountdownIsIndependentAndExpiresOnce() {
        var countdown = new CoalBombTracker.Countdown();
        UUID a = UUID.randomUUID(), b = UUID.randomUUID();
        assertTrue(countdown.arm(a, 2));
        assertTrue(countdown.arm(b, 3));
        assertTrue(countdown.tick().isEmpty());
        assertEquals(1, countdown.remaining(a));
        assertFalse(countdown.arm(a, 9));
        assertEquals(1, countdown.remaining(a));
        assertEquals(List.of(a), countdown.tick());
        assertFalse(countdown.disarm(a));
        assertTrue(countdown.disarm(b));
        assertTrue(countdown.tick().isEmpty());
        assertTrue(countdown.arm(a, 2));
        countdown.clear();
        assertEquals(0, countdown.remaining(a));
        assertTrue(countdown.ids().isEmpty());
    }
}
