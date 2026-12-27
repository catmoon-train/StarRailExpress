package org.agmas.noellesroles.wheelchair;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.agmas.noellesroles.wheelchair.ChairData.*;

class ChairDataTest {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }
    private WheelchairAssembly chassis() throws Exception {
        try (var reader = new InputStreamReader(Objects.requireNonNull(getClass().getResourceAsStream(
                "/data/noellesroles/wheelchair/chassis/default.json")), StandardCharsets.UTF_8)) {
            return WheelchairAssembly.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseReader(reader)).getOrThrow();
        }
    }
    @Test void repeatedPackingPreservesStoredItemsAndRemainingCharge() throws Exception {
        var slots = chassis().slots();
        var charge = new ModuleInstance(ResourceLocation.parse("noellesroles:battery"), 37, false, List.of());
        var cargo = new ModuleInstance(ResourceLocation.parse("noellesroles:cargo"), 0, false, List.of(new ItemStack(Items.APPLE, 11)));
        var assembly = new WheelchairAssembly(slots, Map.of("rear", charge, "left", cargo), 1);
        for (int i = 0; i < 2; i++) {
            var tag = WheelchairAssembly.CODEC.encodeStart(NbtOps.INSTANCE, assembly).getOrThrow();
            assembly = WheelchairAssembly.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();
        }
        assertEquals(slots, assembly.slots());
        assertEquals(1, assembly.layoutVersion());
        assertEquals(charge, assembly.modules().get("rear"));
        var contents = assembly.modules().get("left").cargo();
        assertEquals(1, contents.size());
        assertTrue(ItemStack.matches(cargo.cargo().getFirst(), contents.getFirst()));
    }
    @Test void tracksFitBothWheelMountsAndUseAThreeDimensionalModel() throws Exception {
        var slots = chassis().slots();
        var trackId = ResourceLocation.parse("noellesroles:track");
        try (var definition = new InputStreamReader(Objects.requireNonNull(getClass().getResourceAsStream(
                    "/data/noellesroles/wheelchair/modules/track.json")), StandardCharsets.UTF_8)) {
            var track = ModuleDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseReader(definition)).getOrThrow();
            assertTrue(chassis().modules().isEmpty());
            assertFalse(slots.get("axle").accepts(trackId,track));
            for (String name : List.of("rigid_bearing","differential_bearing")) {
                try (var reader = new InputStreamReader(Objects.requireNonNull(getClass().getResourceAsStream(
                        "/data/noellesroles/wheelchair/modules/"+name+".json")),StandardCharsets.UTF_8)) {
                    var axle=ModuleDefinition.CODEC.parse(JsonOps.INSTANCE,JsonParser.parseReader(reader)).getOrThrow();
                    assertTrue(slots.get("axle").accepts(ResourceLocation.parse("noellesroles:"+name),axle));
                    var left=axle.slots().get("left");
                    var right=axle.slots().get("right");
                    assertTrue(left.accepts(trackId,track) && right.accepts(trackId,track));
                    assertEquals(left.position().x,-right.position().x);
                    assertEquals(0,left.position().y);
                }
            }
            assertFalse(slots.get("front").accepts(trackId,track));
            var modelPath = "/assets/" + track.icon().getNamespace() + "/models/item/" + track.icon().getPath() + ".json";
            try (var model = new InputStreamReader(Objects.requireNonNull(getClass().getResourceAsStream(modelPath)), StandardCharsets.UTF_8)) {
                assertTrue(JsonParser.parseReader(model).getAsJsonObject().getAsJsonArray("elements").size() > 1);
            }
        }
    }
    @Test void newTaggedTypeFitsWithoutAddingAnItemOrSlotInCode() throws Exception {
        var slots = chassis().slots();
        var id = ResourceLocation.parse("example:running_light");
        var def = new ModuleDefinition("lamp", ResourceLocation.parse("minecraft:torch"), List.of("light"), 1, 0);
        assertTrue(slots.get("front").accepts(id, def));
        assertFalse(slots.get("body").accepts(id, def));
        var front = slots.get("front");
        var denied = new SlotSpec(front.name(), front.position(), front.yaw(), front.size(), front.load(),
                List.of("*"), List.of("#light"), front.install(), front.remove());
        assertFalse(denied.accepts(id, def));
        assertFalse(front.accepts(id, new ModuleDefinition("lamp", def.icon(), def.tags(), 100, 0)));
    }

    private ModuleDefinition wheel(String name) throws Exception {
        try (var reader = new InputStreamReader(Objects.requireNonNull(getClass().getResourceAsStream(
                "/data/noellesroles/wheelchair/modules/" + name + ".json")), StandardCharsets.UTF_8)) {
            return ModuleDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseReader(reader)).getOrThrow();
        }
    }

    @Test void tiltedBodyKeepsFeetAtEntityBase() throws Exception {
        var small = wheel("wheel");
        var medium = wheel("4wd_wheel");
        var base = new Vec3(3, 64, -2);
        for (double step : new double[]{0, .0625, .5}) {
            var support = new ChairGroundSupport();
            support.add("left", new Vec3(-.5, 0, 0), small, -step);
            support.add("right", new Vec3(.5, 0, 0), step == 0 ? medium : small, 0);
            var pose = support.solve();
            assertTrue(pose.side() > 0);
            var bounds = new ChairCollisionBounds(pose, 30);
            bounds.add(Vec3.ZERO, 0, .4, .4, .56);
            for (boolean supported : new boolean[]{true, false}) {
                var box = ChairCollisionBounds.box(base, bounds.size(supported));
                assertEquals(base.y, box.minY);
                assertTrue(box.maxY + 1e-6 >= base.y + pose.transform(new Vec3(.4, .56, 0)).y);
            }
        }
    }

    @Test void blockedExpansionKeepsSafeDimensionsAndRetries() {
        var previous = new Vector3f(.8f, .685f, .8f);
        var target = new Vector3f(1.2f, 1.5f, 1);
        var wall = ChairCollisionBounds.fit(previous, target, size -> size.x <= 1);
        assertEquals(new Vector3f(.8f, 1.5f, .8f), wall);
        var ceiling = ChairCollisionBounds.fit(previous, target, size -> size.y <= 1);
        assertEquals(new Vector3f(1.2f, .685f, 1), ceiling);
        assertEquals(previous, ChairCollisionBounds.fit(previous, target, size -> false));
        assertEquals(target, ChairCollisionBounds.fit(wall, target, size -> true));
    }

    @Test void mixedAxlesPitchWithoutLosingContact() throws Exception {
        var support = new ChairGroundSupport();
        var small = wheel("wheel");
        var medium = wheel("4wd_wheel");
        for (int side : new int[]{-1, 1}) {
            support.add("front" + side, new Vec3(.67 * side, 0, .72), small, 0);
            support.add("rear" + side, new Vec3(.67 * side, 0, -.72), medium, 0);
        }
        var pose = support.solve();
        assertEquals(0, pose.side(), .001);
        assertEquals(-.10 / 1.44, pose.forward(), .001);
        for (int side : new int[]{-1, 1}) {
            assertTrue(support.grounded("front" + side));
            assertTrue(support.grounded("rear" + side));
        }
    }

    @Test void threeLargeWheelsLeaveSmallCornerUnsupported() throws Exception {
        var support = new ChairGroundSupport();
        var medium = wheel("4wd_wheel");
        support.add("small", new Vec3(.67, 0, .72), wheel("wheel"), 0);
        support.add("left", new Vec3(.67, 0, -.72), medium, 0);
        support.add("right", new Vec3(-.67, 0, -.72), medium, 0);
        support.add("front", new Vec3(-.67, 0, .72), medium, 0);
        var pose = support.solve();
        assertEquals(.10, pose.height(), .001);
        assertFalse(support.grounded("small"));
        assertEquals(0f, support.loadFactor("small"));
        for (String id : List.of("left", "right", "front")) assertTrue(support.grounded(id));
    }

    @Test void centerBumpUsesChassisClearanceBeforeWheelTravel() throws Exception {
        for (var type : List.of("wheel", "4wd_wheel")) {
            var def = wheel(type);
            var support = new ChairGroundSupport();
            for (int side : new int[]{-1, 1}) {
                support.add("wheel" + side, new Vec3(.67 * side, 0, 0), def, -.125);
            }
            var pose = support.solve();
            assertEquals(def.radius() - .20 - .125, pose.height(), .0001);
            for (int side : new int[]{-1, 1}) {
                assertEquals(1, support.loadFactor("wheel" + side), .001);
                assertEquals(0, support.travel("wheel" + side), .001);
            }
        }
    }

    @Test void clearanceDoesNotExtendEachSpringOrCreateGripOverDrops() throws Exception {
        var small = wheel("wheel");
        var support = new ChairGroundSupport();
        support.add("left", new Vec3(.67, 0, 0), small, -.1875);
        support.add("right", new Vec3(-.67, 0, 0), small, -.1875);
        support.add("raised", new Vec3(0, .1, 0), small, -.1875);
        assertEquals(-.16, support.solve().height(), .001);
        assertEquals(-.0275, support.travel("left"), .001);
        assertTrue(support.grounded("right"));
        assertFalse(support.grounded("raised"));

        var drop = new ChairGroundSupport();
        drop.add("wheel", Vec3.ZERO, small, -.5);
        assertEquals(ChairBodyPose.LEVEL, drop.solve());
        assertEquals(0f, drop.loadFactor("wheel"));

        var raised = new ChairGroundSupport();
        raised.add("wheel", new Vec3(0, .1, 0), small, 0);
        raised.solve();
        assertFalse(raised.grounded("wheel"));
    }

    @Test void highCenterAllowsAssistedMovementOnlyWithRoadOnBothSides() throws Exception {
        var def = wheel("4wd_wheel");
        for (double height : new double[]{.5, 9.0 / 16}) {
            var support = new ChairGroundSupport();
            support.add("left", new Vec3(.67, 0, 0), def, -height);
            support.solve();
            assertFalse(support.canRock(id -> true));
            support.add("right", new Vec3(-.67, 0, 0), def, -height);
            support.solve();
            assertFalse(support.grounded("left"));
            assertFalse(support.grounded("right"));
            assertTrue(support.canRock("left"::equals));
            assertFalse(support.canRock(id -> false));
        }
        var edge = new ChairGroundSupport();
        edge.add("left", new Vec3(.67, 0, 0), def, -.5);
        edge.add("right", new Vec3(-.67, 0, 0), def, -1);
        edge.solve();
        assertFalse(edge.canRock(id -> true));
    }

    @Test void sparseSupportsBalanceAndRespectSuspensionTravel() throws Exception {
        var support = new ChairGroundSupport();
        assertEquals(ChairBodyPose.LEVEL, support.solve());
        var medium = wheel("4wd_wheel");
        support.add("left", new Vec3(.67, 0, 0), medium, 0);
        var single = support.solve();
        assertEquals(0f, single.side());
        assertEquals(.10, single.height(), .001);
        support.add("right", new Vec3(-.67, 0, 0), wheel("wheel"), 0);
        var pair = support.solve();
        assertEquals(.10 / 1.34, pair.side(), .001);
        assertEquals(0f, pair.forward(), .0001f);

        var uneven = new ChairGroundSupport();
        uneven.add("left", new Vec3(.67, 0, 0), medium, 0);
        uneven.add("right", new Vec3(-.67, 0, 0), medium, 0);
        uneven.add("center", Vec3.ZERO, medium, -.03);
        uneven.solve();
        assertTrue(uneven.grounded("center"));
        assertEquals(-.03, uneven.travel("center"), .001);
        assertTrue(uneven.loadFactor("center") < uneven.loadFactor("left"));
    }
}
