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

class BicycleAssemblyTest {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static <T> T read(String file, Codec<T> codec) throws Exception {
        try (var reader = new InputStreamReader(Objects.requireNonNull(BicycleAssemblyTest.class.getResourceAsStream(
                "/data/noellesroles/wheelchair/" + file + ".json")), StandardCharsets.UTF_8)) {
            return codec.parse(JsonOps.INSTANCE, JsonParser.parseReader(reader)).getOrThrow();
        }
    }

    private static boolean fits(SlotSpec spec, String id) throws Exception {
        return spec.accepts(ResourceLocation.parse("noellesroles:" + id), read("modules/" + id, ModuleDefinition.CODEC));
    }

    @Test void acceptsCompleteBikeAndOnlyOneFrontWheel() throws Exception {
        var frame = read("chassis/bicycle", WheelchairAssembly.CODEC);
        var hub = read("modules/bicycle_hub", ModuleDefinition.CODEC);
        assertTrue(frame.modules().isEmpty());
        var slots = frame.slots();
        assertTrue(fits(slots.get("fork"), "bicycle_hub"));
        assertTrue(fits(slots.get("saddle"), "bicycle_seat"));
        assertTrue(fits(slots.get("motor"), "motor"));
        assertTrue(fits(slots.get("battery"), "battery"));
        assertTrue(fits(slots.get("rack"), "cargo"));
        assertTrue(fits(hub.slots().get("headlight"), "lamp"));
        for (String id : List.of("wheel", "4wd_wheel", "advanced_wheel", "budget_wheel")) {
            assertTrue(fits(slots.get("rear_wheel"), id));
            assertTrue(fits(hub.slots().get("wheel"), id));
            assertFalse(fits(hub.slots().get("headlight"), id));
        }
        assertFalse(fits(hub.slots().get("wheel"), "track"));
        assertFalse(fits(hub.slots().get("wheel"), "rigid_bearing"));
    }

    @Test void forkTurnsWheelAndLightThenCenters() throws Exception {
        var frame = read("chassis/bicycle", WheelchairAssembly.CODEC);
        var def = read("modules/bicycle_hub", ModuleDefinition.CODEC);
        var hub = new ModuleInstance(ResourceLocation.parse("noellesroles:bicycle_hub"), 0, false, List.of());
        var rest = frame.slots().get("fork");
        var front = ChairAssemblyState.atMount(def.slots().get("wheel"), rest, false);
        var light = ChairAssemblyState.atMount(def.slots().get("headlight"), rest, false);
        assertEquals(frame.slots().get("rear_wheel").position().y, front.position().y, 1e-6);
        var joints = new BearingKinematics();
        for (int tick = 0; tick < 40; tick++) {
            float input = tick < 10 ? 1 : tick < 30 ? -1 : 0;
            joints.begin();
            var handle = joints.resolve("fork", rest, hub, def.behavior(), 0, input, Float.NaN, null);
            var wheel = joints.resolve("fork/wheel", front, null, "", 0, input, Float.NaN, null);
            var lamp = joints.resolve("fork/headlight", light, null, "", 0, input, Float.NaN, null);
            assertEquals(handle.yaw(), wheel.yaw(), .001);
            assertEquals(handle.yaw(), lamp.yaw(), .001);
            assertTrue(Math.abs(handle.yaw()) <= 35);
            if (tick == 9) {
                assertEquals(35, wheel.yaw(), .001);
                assertTrue(lamp.position().x < 0);
                var drive = new GroundDrive();
                drive.contact(false, 1, .018f, wheel.yaw(), 0, front.position().z, 0, false, .34f);
                drive.contact(true, 1, .018f, 0, 0, frame.slots().get("rear_wheel").position().z, 0, false, .34f);
                assertTrue(drive.forward().z > 0);
            }
            if (tick == 29) assertEquals(-35, wheel.yaw(), .001);
            if (tick == 39) assertEquals(0, wheel.yaw(), .001);
            joints.finish();
        }
    }
}
