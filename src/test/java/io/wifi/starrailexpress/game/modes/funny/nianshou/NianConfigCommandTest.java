package io.wifi.starrailexpress.game.modes.funny.nianshou;

import com.mojang.brigadier.CommandDispatcher;
import io.netty.buffer.Unpooled;
import io.wifi.starrailexpress.game.modes.funny.nianshou.NianConfigPackets.Panel;
import io.wifi.starrailexpress.game.modes.funny.nianshou.NianConfigPackets.Result;
import io.wifi.starrailexpress.game.modes.funny.nianshou.NianConfigPackets.Save;
import net.minecraft.SharedConstants;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.world.level.storage.DimensionDataStorage;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class NianConfigCommandTest {
    private static final UUID WINDOW = UUID.randomUUID();
    private static final NianSettings CUSTOM = new NianSettings(900, 45, new NianGunDamage(6, 9, 15), 8,
            List.of(new NianSettings.Band(8, 15, 2, 450, 35), new NianSettings.Band(20, 27, 4, 0, 0)));

    @Test
    void commandRequiresOpAndDoesNotExposeAWriteSubcommand() {
        var dispatcher = new CommandDispatcher<CommandSourceStack>();
        NianConfigCommand.register(dispatcher);
        var source = new CommandSourceStack(CommandSource.NULL, Vec3.ZERO, Vec2.ZERO, null,
                2, "op", Component.empty(), null, null);
        assertNotNull(dispatcher.parse("sre:nianconfig", source).getContext().getCommand());
        assertNull(dispatcher.parse("sre:nianconfig", source.withPermission(1)).getContext().getCommand());
        assertTrue(dispatcher.parse("sre:nianconfig save", source).getReader().canRead());
    }

    @Test
    void rechecksPermissionWindowSafetyAndLoadingBeforeChangingAnything() {
        var data = new NianConfigData();
        var rev = data.revision();
        var request = new Save(WINDOW, rev, CUSTOM);
        assertEquals(Result.DENIED, NianConfigCommand.apply(data, request, WINDOW, false, false, 30));
        assertEquals(Result.DENIED, NianConfigCommand.apply(data, request, UUID.randomUUID(), true, false, 30));
        assertEquals(Result.DENIED, NianConfigCommand.apply(data, request, null, true, false, 30));
        assertEquals(Result.BUSY, NianConfigCommand.apply(data, request, WINDOW, true, true, 30));
        assertEquals(Result.SAFETY, NianConfigCommand.apply(data, request, WINDOW, true, false, 480));
        assertEquals(Result.INVALID, NianConfigCommand.apply(data, new Save(WINDOW, rev, null), WINDOW, true, false, 30));
        assertFalse(data.isDirty());
        assertEquals(rev, data.revision());
        assertEquals(NianSettings.DEFAULT, data.settings());
    }

    @Test
    void savedChangesAreIsolatedFromActiveRoundAndConflictingEditors() {
        var data = new NianConfigData();
        var rev = data.revision();
        var ids = IntStream.range(0, 10).mapToObj(i -> new UUID(0, i)).toList();
        var current = new NianShouRules(ids, data.settings());
        var currentGun = new NianGun(data.settings().damage());
        assertEquals(Result.APPLIED, NianConfigCommand.apply(data, new Save(WINDOW, rev, CUSTOM), WINDOW, true, false, 30));
        assertTrue(data.isDirty());
        var other = UUID.randomUUID();
        assertEquals(Result.STALE, NianConfigCommand.apply(data, new Save(other, rev, NianSettings.DEFAULT), other, true, false, 30));
        assertEquals(1, current.beasts.size());
        assertEquals(600, current.maxBeastHealth);
        assertEquals(30, current.hunterHealth);
        assertEquals(4, currentGun.damage());
        var next = new NianShouRules(ids, data.settings());
        assertEquals(2, next.beasts.size());
        assertEquals(450, next.maxBeastHealth);
        assertEquals(35, next.hunterHealth);
        assertEquals(6, new NianGun(data.settings().damage()).damage());
        var restored = NianConfigData.load(data.save(new CompoundTag(), null), null);
        assertEquals(CUSTOM, restored.settings());
        assertNotEquals(data.revision(), restored.revision());
        assertEquals(NianSettings.DEFAULT, new NianConfigData().settings());
    }

    @Test
    void vanillaStorageLoadsTheSavedFileWithoutThePreviousInMemoryCache(@TempDir Path dir) {
        SharedConstants.tryDetectVersion();
        var storage = new DimensionDataStorage(dir.toFile(), DataFixers.getDataFixer(), RegistryAccess.EMPTY);
        var data = NianConfigData.get(storage);
        assertTrue(data.update(data.revision(), CUSTOM));
        storage.save();
        assertTrue(Files.isRegularFile(dir.resolve("sre_nianshou.dat")));
        var reopened = new DimensionDataStorage(dir.toFile(), DataFixers.getDataFixer(), RegistryAccess.EMPTY);
        assertEquals(CUSTOM, NianConfigData.get(reopened).settings());
    }

    @Test
    void malformedSavedDataFallsBackAsOneUnit() {
        var data = new NianConfigData();
        assertTrue(data.update(data.revision(), CUSTOM));
        var tag = data.save(new CompoundTag(), null);
        tag.putIntArray("Damage", new int[]{6, 9});
        assertEquals(NianSettings.DEFAULT, NianConfigData.load(tag, null).settings());
        tag = data.save(new CompoundTag(), null);
        tag.putInt("HunterHealth", -1);
        assertEquals(NianSettings.DEFAULT, NianConfigData.load(tag, null).settings());
    }

    @Test
    void managementPacketsRoundTripAllValuesAndBoundTheListBeforeAllocation() {
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            var rev = UUID.randomUUID();
            var panel = new Panel(WINDOW, rev, Result.OPEN, 30, -1, CUSTOM);
            Panel.CODEC.encode(buf, panel);
            assertEquals(panel, Panel.CODEC.decode(buf));
            var save = new Save(WINDOW, rev, CUSTOM);
            Save.CODEC.encode(buf, save);
            assertEquals(save, Save.CODEC.decode(buf));
            buf.writeUUID(WINDOW).writeUUID(rev);
            for (int n : new int[]{0, 30, 4, 0, 6, 5, 0}) buf.writeVarInt(n);
            assertNull(Save.CODEC.decode(buf).settings());
            buf.writeUUID(WINDOW).writeUUID(rev);
            for (int n : new int[]{0, 30, 4, 5, 6, 5, Integer.MAX_VALUE}) buf.writeVarInt(n);
            assertThrows(IllegalArgumentException.class, () -> Save.CODEC.decode(buf));
        } finally {
            buf.release();
        }
    }
}
