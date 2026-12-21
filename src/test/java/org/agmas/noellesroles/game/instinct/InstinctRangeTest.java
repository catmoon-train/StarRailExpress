package org.agmas.noellesroles.game.instinct;

import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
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
}
