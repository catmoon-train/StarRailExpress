package org.agmas.noellesroles.wheelchair;

import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import net.minecraft.SharedConstants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;

import static org.agmas.noellesroles.wheelchair.ChairData.*;
import static org.junit.jupiter.api.Assertions.*;

class VehicleBodyTest {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static <T> T read(String file, Codec<T> codec) throws Exception {
        try (var reader = new InputStreamReader(Objects.requireNonNull(VehicleBodyTest.class.getResourceAsStream(
                "/data/noellesroles/wheelchair/" + file + ".json")), StandardCharsets.UTF_8)) {
            return codec.parse(JsonOps.INSTANCE, JsonParser.parseReader(reader)).getOrThrow();
        }
    }

    private static boolean fits(SlotSpec spec, String id) throws Exception {
        return spec.accepts(ResourceLocation.parse("noellesroles:" + id), read("modules/" + id, ModuleDefinition.CODEC));
    }

    @Test void frameAndEngineBayHaveUsableMounts() throws Exception {
        var body = read("modules/four_seat_body", ModuleDefinition.CODEC);
        var frame = read("modules/body_frame", ModuleDefinition.CODEC);
        var bay = read("modules/engine_bay", ModuleDefinition.CODEC);
        var nose = body.slots().get("nose");
        assertTrue(fits(nose, "body_frame"));
        assertTrue(fits(nose, "bumper"));
        assertTrue(fits(nose, "engine_bay"));
        assertFalse(fits(nose, "motor"));
        assertTrue(fits(bay.slots().get("safe"), "bumper"));
        assertTrue(fits(frame.slots().get("panel"), "engine_bay"));
        assertTrue(fits(frame.slots().get("panel"), "vehicle_door"));
        assertEquals(5, bay.slots().size());
        for (int i = 1; i <= 4; i++) {
            var slot = bay.slots().get("power_" + i);
            assertTrue(fits(slot, "battery"));
            assertTrue(fits(slot, "creative_battery"));
            assertTrue(fits(slot, "motor"));
            assertFalse(fits(slot, "cargo"));
        }
        assertTrue(fits(bay.slots().get("safe"), "4wd_cargo"));
        assertEquals(12, read("modules/4wd_cargo", ModuleDefinition.CODEC).capacity());
    }

    @Test void doorsSwingOutOnBothSidesAndReturnToRest() throws Exception {
        var body = read("modules/four_seat_body", ModuleDefinition.CODEC);
        var joint = new BearingKinematics();
        var door = new ModuleInstance(ResourceLocation.parse("noellesroles:vehicle_door"), 0, true, List.of());
        for (var row : List.of("front", "rear")) {
            for (var side : List.of("left", "right")) {
                String id = row + "_" + side + "_door";
                var slot = body.slots().get(id);
                assertTrue(fits(slot, "vehicle_door"));
                assertTrue(fits(slot, "body_frame"));
                assertTrue(fits(slot, "lamp"));
                joint.begin();
                var open = joint.resolve(id, slot, door, "vehicle_door", 0, 0, Float.NaN);
                assertTrue(Math.abs(open.position().x) > Math.abs(slot.position().x));
                assertTrue(open.position().z > slot.position().z);
                assertEquals(75, Math.abs(open.yaw() - slot.yaw()), .001);
                joint.finish();
                joint.begin();
                var closed = joint.resolve(id, slot, door.enabled(false), "vehicle_door", 0, 0, Float.NaN);
                assertEquals(slot.position(), closed.position());
                assertEquals(slot.yaw(), closed.yaw(), .001);
                joint.finish();
            }
        }
    }

    @Test void upgradeKeepsCustomizedMountsAndDoesNotRestoreLaterDeletions() throws Exception {
        var body = read("modules/four_seat_body", ModuleDefinition.CODEC);
        var custom = body.slots().get("trunk");
        var mounts = java.util.Map.of("nose", custom);
        var old = new ModuleInstance(ResourceLocation.parse("noellesroles:four_seat_body"), 0, false,
            List.of(), java.util.Optional.empty(), java.util.Optional.of(mounts), 2, java.util.Optional.empty());
        assertEquals(5, old.layout(body).slots().size());
        assertEquals(custom, old.layout(body).slots().get("nose"));
        assertEquals(mounts, old.withMounts(mounts).layout(body).slots());
    }
}
