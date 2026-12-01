package io.wifi.starrailexpress.plush;

import io.netty.buffer.Unpooled;
import io.wifi.starrailexpress.client.plush.ClientPlushPoseCache;
import io.wifi.starrailexpress.client.plush.ClientPlushPoseStorage;
import io.wifi.starrailexpress.network.PlushPoseSyncS2CPayload;
import io.wifi.starrailexpress.network.UpdatePlushPoseC2SPayload;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class PlushPoseTest {

    @Test
    void mountSlotParsingAndBodyMountChecks() {
        assertEquals(PlushMountSlot.HAND, PlushMountSlot.fromId(null));
        assertEquals(PlushMountSlot.HAND, PlushMountSlot.fromId("unknown"));
        assertEquals(PlushMountSlot.HEAD, PlushMountSlot.fromId("HEAD"));
        assertEquals(PlushMountSlot.LEFT_SHOULDER, PlushMountSlot.fromId("left_shoulder"));
        assertEquals(PlushMountSlot.RIGHT_SHOULDER, PlushMountSlot.fromOrdinal(3));
        assertEquals(PlushMountSlot.HAND, PlushMountSlot.fromOrdinal(99));

        assertFalse(PlushMountSlot.HAND.isBodyMounted());
        assertTrue(PlushMountSlot.HEAD.isBodyMounted());
        assertTrue(PlushMountSlot.LEFT_SHOULDER.isBodyMounted());
        assertTrue(PlushMountSlot.RIGHT_SHOULDER.isBodyMounted());
    }

    @Test
    void poseSanitizationClampsOutOfRangeAndNonFiniteValues() {
        PlushPoseConfig dirty = new PlushPoseConfig(
                null,
                Float.NaN, 99.0F, -99.0F,
                Float.POSITIVE_INFINITY, -999.0F, 999.0F,
                Float.NEGATIVE_INFINITY,
                200.0F, -200.0F, -0.0F,
                500.0F, -500.0F, 500.0F, -500.0F,
                500.0F, -500.0F, 500.0F, -500.0F);
        PlushPoseConfig clean = dirty.sanitize();

        assertEquals(PlushMountSlot.HAND, clean.slot());
        assertEquals(0.0F, clean.offsetX());
        assertEquals(PlushPoseConfig.MAX_OFFSET, clean.offsetY());
        assertEquals(PlushPoseConfig.MIN_OFFSET, clean.offsetZ());
        assertEquals(0.0F, clean.rotX());
        assertEquals(PlushPoseConfig.MIN_ROT, clean.rotY());
        assertEquals(PlushPoseConfig.MAX_ROT, clean.rotZ());
        assertEquals(1.0F, clean.scale());
        assertEquals(PlushPoseConfig.MAX_HEAD, clean.headPitch());
        assertEquals(PlushPoseConfig.MIN_HEAD, clean.headYaw());
        assertEquals(0.0F, clean.headRoll());
        assertEquals(PlushPoseConfig.MAX_ARM_RAISE, clean.leftArmRaise());
        assertEquals(PlushPoseConfig.MIN_ARM_FORWARD, clean.leftArmForward());
        assertEquals(PlushPoseConfig.MAX_LEG_LIFT, clean.rightLegLift());
        assertEquals(PlushPoseConfig.MIN_LEG_SPLAY, clean.rightLegSplay());
    }

    @Test
    void networkPayloadsRoundTripLosslessly() {
        PlushPoseConfig sample = new PlushPoseConfig(
                PlushMountSlot.LEFT_SHOULDER,
                0.15F, -0.25F, 0.30F,
                15.0F, -45.0F, 12.5F,
                1.25F,
                -10.0F, 22.0F, 18.0F,
                95.0F, 30.0F, -20.0F, -15.0F,
                25.0F, 12.0F, -18.0F, -8.0F);

        FriendlyByteBuf c2sBuf = new FriendlyByteBuf(Unpooled.buffer());
        new UpdatePlushPoseC2SPayload(sample).encode(c2sBuf);
        UpdatePlushPoseC2SPayload c2sDecoded = UpdatePlushPoseC2SPayload.decode(c2sBuf);
        assertEquals(sample, c2sDecoded.pose());

        UUID alice = UUID.randomUUID();
        UUID bob = UUID.randomUUID();
        PlushPoseConfig bobPose = PlushPoseConfig.Preset.CHEER.applyTo(PlushMountSlot.HEAD);

        FriendlyByteBuf s2cBuf = new FriendlyByteBuf(Unpooled.buffer());
        PlushPoseSyncS2CPayload.full(Map.of(alice, sample, bob, bobPose)).encode(s2cBuf);
        PlushPoseSyncS2CPayload s2cDecoded = PlushPoseSyncS2CPayload.decode(s2cBuf);

        assertTrue(s2cDecoded.fullSync());
        assertEquals(2, s2cDecoded.entries().size());
        assertEquals(sample, s2cDecoded.entries().get(alice));
        assertEquals(bobPose, s2cDecoded.entries().get(bob));
    }

    @Test
    void clientStorageRoundTripsJsonAndHandlesCorruptFile(@TempDir Path tempDir) throws Exception {
        Path file = tempDir.resolve("fumo_pose.json");
        assertEquals(PlushPoseConfig.DEFAULT, ClientPlushPoseStorage.loadFrom(file));

        PlushPoseConfig saved = PlushPoseConfig.Preset.WAVE.applyTo(PlushMountSlot.RIGHT_SHOULDER);
        ClientPlushPoseStorage.saveTo(file, saved);
        assertTrue(Files.exists(file));
        assertEquals(saved, ClientPlushPoseStorage.loadFrom(file));

        Path corrupt = tempDir.resolve("corrupt.json");
        Files.writeString(corrupt, "{ not valid json");
        assertEquals(PlushPoseConfig.DEFAULT, ClientPlushPoseStorage.loadFrom(corrupt));
    }

    @Test
    void clientCacheTracksFullAndIncrementalUpdates() {
        ClientPlushPoseCache.clear();
        UUID alice = UUID.randomUUID();
        UUID bob = UUID.randomUUID();
        PlushPoseConfig headPose = PlushPoseConfig.Preset.SHY.applyTo(PlushMountSlot.HEAD);
        PlushPoseConfig handPose = PlushPoseConfig.Preset.WAVE.applyTo(PlushMountSlot.HAND);

        ClientPlushPoseCache.applySync(PlushPoseSyncS2CPayload.full(Map.of(alice, headPose, bob, handPose)));
        assertEquals(headPose, ClientPlushPoseCache.getPose(alice));
        assertEquals(handPose, ClientPlushPoseCache.getPose(bob));
        assertTrue(ClientPlushPoseCache.hasAnyBodyMounted());

        ClientPlushPoseCache.applySync(PlushPoseSyncS2CPayload.incremental(Map.of(alice, PlushPoseConfig.DEFAULT)));
        assertEquals(PlushPoseConfig.DEFAULT, ClientPlushPoseCache.getPose(alice));
        assertEquals(handPose, ClientPlushPoseCache.getPose(bob));
        ClientPlushPoseCache.clear();
    }
}
