package org.agmas.noellesroles.game.instinct;

import io.netty.buffer.Unpooled;
import io.wifi.starrailexpress.api.ExtendedPlayerSight;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class InstinctRangeTest {
    @Test
    void serverChunksSetHorizontalRadius() {
        double radius = InstinctRange.radius(4, 1.5);
        assertEquals(96, radius);
        assertTrue(InstinctRange.contains(radius, 0, -96));
        assertTrue(InstinctRange.contains(radius, 80, 48));
        assertFalse(InstinctRange.contains(radius, 96.01, 0));
        assertFalse(InstinctRange.contains(radius, 80, 80));
        assertEquals(200, InstinctRange.radius(5, 2.5));
    }

    @Test
    void invalidConfigurationAndRevocation() {
        assertEquals(32, InstinctRange.radius(2, -1));
        assertEquals(48, InstinctRange.radius(2, Double.NaN));
        assertEquals(48, InstinctRange.radius(2, Double.POSITIVE_INFINITY));
        assertFalse(InstinctRange.contains(0, 0, 0));
    }

    @Test
    void onlyToggleAndPositionsCrossTheWire() {
        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            for (boolean enabled : new boolean[]{true, false}) {
                var toggle = new InstinctPositions.Toggle(enabled);
                InstinctPositions.Toggle.CODEC.encode(buffer, toggle);
                assertEquals(1, buffer.readableBytes());
                assertEquals(toggle, InstinctPositions.Toggle.CODEC.decode(buffer));
            }
            var targets = List.of(new InstinctPositions.Entry(UUID.randomUUID(), new Vec3(52.125, 64, -18.25)),
                    new InstinctPositions.Entry(UUID.randomUUID(), new Vec3(-85, -12.5, 1)));
            for (var packet : List.of(new InstinctPositions(96, targets), new InstinctPositions(96, List.of()),
                    new InstinctPositions(0, List.of()))) {
                InstinctPositions.CODEC.encode(buffer, packet);
                assertEquals(8 + 1 + packet.entries().size() * (16 + 3 * 8), buffer.readableBytes());
                assertEquals(packet, InstinctPositions.CODEC.decode(buffer));
                assertFalse(buffer.isReadable());
            }
        } finally {
            buffer.release();
        }
    }

    @Test
    void sightRequiresTheRegisteredRoleId() {
        var id = ResourceLocation.fromNamespaceAndPath("test", "swast");
        ExtendedPlayerSight.register(id);
        ExtendedPlayerSight.register(id);
        assertTrue(ExtendedPlayerSight.isRegistered(ResourceLocation.parse("test:swast")));
        assertFalse(ExtendedPlayerSight.isRegistered(ResourceLocation.parse("test:civilian")));
        assertFalse(ExtendedPlayerSight.isRegistered(ResourceLocation.parse("other:swast")));
    }

    @Test
    void distantSightChecksWallsAndMissingChunks() {
        var from = new Vec3(.5, 65.62, .5);
        var to = new Vec3(80.5, 64.9, .5);
        assertTrue(InstinctAccess.clearSight(from, to, pos -> Shapes.empty()));
        assertFalse(InstinctAccess.clearSight(from, to, pos -> pos.getX() == 72 ? Shapes.block() : Shapes.empty()));
        assertFalse(InstinctAccess.clearSight(from, to, pos -> pos.getX() == 64 ? null : Shapes.empty()));
        assertTrue(InstinctAccess.clearSight(from, to, pos -> pos.getX() == 72
                ? Shapes.box(0, 0, 0, 1, .5, 1) : Shapes.empty()));
    }

    @Test
    void passiveSightHasSeparatePositionOnlyChannel() {
        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            var snapshot = new InstinctPositions(96, List.of(new InstinctPositions.Entry(UUID.randomUUID(), Vec3.ZERO)));
            var packet = new InstinctPositions.Visible(snapshot);
            assertNotEquals(snapshot.type().id(), packet.type().id());
            InstinctPositions.Visible.CODEC.encode(buffer, packet);
            assertEquals(8 + 1 + 16 + 3 * 8, buffer.readableBytes());
            assertEquals(packet, InstinctPositions.Visible.CODEC.decode(buffer));
            assertFalse(buffer.isReadable());
        } finally {
            buffer.release();
        }
    }
}
