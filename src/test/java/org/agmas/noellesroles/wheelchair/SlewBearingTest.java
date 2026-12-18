package org.agmas.noellesroles.wheelchair;

import java.util.List;
import java.util.Optional;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.agmas.noellesroles.wheelchair.ChairData.*;
import static org.junit.jupiter.api.Assertions.*;

class SlewBearingTest {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static SlotSpec slot(double z) {
        var gate = new Gate(0, Optional.empty(), "");
        return new SlotSpec("mount", new Vec3(0, 0, z), 0, .34f, 32,
            List.of("*"), List.of(), gate, gate);
    }

    private static ModuleInstance bearing() {
        return new ModuleInstance(ResourceLocation.parse("noellesroles:slew_bearing"), 0, false, List.of());
    }

    @Test void dismountRetainsLocalAngleThroughNestedTreeAndReload() {
        var joints = new BearingKinematics();
        var joint = bearing();
        for (int tick = 0; tick < 23; tick++) {
            joints.begin();
            joints.resolve("a", slot(1), joint, "slew_bearing", 30, 0, 120);
            joints.resolve("a/body", slot(2), null, "", 30, 0, Float.NaN);
            joints.resolve("a/body/b", slot(3), joint, "slew_bearing", 30, 0, Float.NaN);
            var tip = joints.resolve("a/body/b/tip", slot(4), null, "", 30, 0, Float.NaN);
            assertEquals(Math.min(90, 4 * (tick + 1)), tip.yaw(), .001);
            joints.finish();
        }
        var restored = new BearingKinematics();
        restored.load(joints.save(), false);
        restored.begin();
        restored.resolve("a", slot(1), joint, "slew_bearing", -60, 0, Float.NaN);
        restored.resolve("a/body", slot(2), null, "", -60, 0, Float.NaN);
        var inner = restored.resolve("a/body/b", slot(3), joint, "slew_bearing", -60, 0, Float.NaN);
        var tip = restored.resolve("a/body/b/tip", slot(4), null, "", -60, 0, Float.NaN);
        assertEquals(90, tip.yaw(), .001);
        assertEquals(-2, inner.position().x, .001);
        assertEquals(-3, tip.position().x, .001);
        assertEquals(1, tip.position().z, .001);
        restored.finish();
    }

    @Test void legacyHeadingsConvertOnceAndNestedTorqueOnlyMovesInnerOutput() {
        var old = new CompoundTag();
        old.putFloat("a", 110);
        old.putFloat("a/b", 20);
        var joints = new BearingKinematics();
        joints.load(old, true);
        var joint = bearing();
        for (int tick = 0; tick < 2; tick++) {
            float yaw = 20 + 30 * tick;
            joints.begin();
            joints.resolve("a", slot(0), joint, "slew_bearing", yaw, 0, Float.NaN);
            var inner = joints.resolve("a/b", slot(1), joint, "slew_bearing", yaw, 0, Float.NaN);
            var tip = joints.resolve("a/b/tip", slot(2), null, "", yaw, 0, Float.NaN);
            assertEquals(-1, inner.position().x, .001);
            assertEquals(90, joints.heading("a"), .001);
            assertEquals(4 * tick, tip.yaw(), .001);
            joints.driveSlew("a/b", 15);
            joints.finish();
        }
    }
}
