package org.agmas.noellesroles.content.effects;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class TrueDreamPolicyTest {
    private static final Gson GSON = new Gson();

    @Test
    void scheduleCapsAtNinetySecondsAndHandlesReduction() {
        assertFalse(TrueDreamPolicy.normalDreamCoolingDown(Long.MIN_VALUE, 0));
        assertTrue(TrueDreamPolicy.normalDreamCoolingDown(100, 1299));
        assertFalse(TrueDreamPolicy.normalDreamCoolingDown(100, 1300));
        assertEquals(15, TrueDreamPolicy.initialDelayTicks(160, 0, 17));
        int longDelay = TrueDreamPolicy.initialDelayTicks(1200, 0, 5);
        assertTrue(longDelay >= 40 && longDelay <= 80, "long delay out of range: " + longDelay);

        assertEquals(15, TrueDreamPolicy.drowsyDurationTicks(40));
        assertEquals(TrueDreamPolicy.DEFAULT_DROWSY_TICKS, TrueDreamPolicy.drowsyDurationTicks(600));

        int maxBoosted = TrueDreamPolicy.immersedDurationTicks(5000, 10, 42);
        assertTrue(maxBoosted <= TrueDreamPolicy.MAX_DREAM_DURATION_TICKS);
        assertEquals(1800, TrueDreamPolicy.MAX_DREAM_DURATION_TICKS);

        int dreamerBed = TrueDreamPolicy.dreamerBedDurationTicks(77);
        assertTrue(dreamerBed >= 1200 && dreamerBed <= TrueDreamPolicy.MAX_DREAM_DURATION_TICKS);

        assertEquals(1800, TrueDreamPolicy.applyTimeReduction(1800, TrueDreamPolicy.STIMULUS_MILD_REDUCTION_TICKS));
        assertEquals(1740, TrueDreamPolicy.applyTimeReduction(1800, TrueDreamPolicy.STIMULUS_SEVERE_REDUCTION_TICKS));
        assertEquals(1560, TrueDreamPolicy.applyTimeReduction(1800, TrueDreamPolicy.FLAW_FOUND_REDUCTION_TICKS));
        assertEquals(TrueDreamPolicy.SHATTER_PHASE_TICKS,
                TrueDreamPolicy.applyTimeReduction(320, TrueDreamPolicy.FLAW_FOUND_REDUCTION_TICKS));
        assertEquals(90, TrueDreamPolicy.applyTimeReduction(90, TrueDreamPolicy.STIMULUS_MILD_REDUCTION_TICKS));

        // 梦者修饰符默认启用概率按 0~1000 计（500 = 概率减半）
        assertEquals(500, TrueDreamPolicy.DREAMER_MODIFIER_CHANCE);
        assertEquals(1, java.util.stream.IntStream.range(0, 100).filter(TrueDreamPolicy::orbAfterDeath).count());
        assertFalse(TrueDreamPolicy.orbAfterDeath(-1));
        assertFalse(TrueDreamPolicy.orbAfterDeath(100));
    }

    @Test
    void visualShatterAndWakeGaspCurvesStayBounded() {
        assertEquals(0.0F, TrueDreamPolicy.drowsyBlinkAlpha(0.0F), 1.0E-4F);
        float midBlink = TrueDreamPolicy.drowsyBlinkAlpha(0.21F);
        assertTrue(midBlink > 0.5F && midBlink <= 0.96F);
        float endBlink = TrueDreamPolicy.drowsyBlinkAlpha(1.0F);
        assertTrue(endBlink >= 0.9F && endBlink <= 0.96F);

        assertEquals(0.0F, TrueDreamPolicy.shatterTinnitusGain(0.0F), 1.0E-4F);
        assertTrue(TrueDreamPolicy.shatterTinnitusGain(1.0F) > TrueDreamPolicy.shatterTinnitusGain(0.5F));
        assertEquals(0.96F, TrueDreamPolicy.shatterMuffleStrength(1.0F), 1.0E-4F);
        assertEquals(1.0F, TrueDreamPolicy.shatterBlurStrength(1.0F), 1.0E-4F);
        assertEquals(0.35F, TrueDreamPolicy.shatterBlurFocusBlocks(1.0F), 1.0E-4F);

        assertEquals(1.0F, TrueDreamPolicy.wakeGaspEyelidDarkness(0.0F), 1.0E-4F);
        assertTrue(TrueDreamPolicy.wakeGaspEyelidDarkness(0.18F) < 0.2F);
        assertTrue(TrueDreamPolicy.wakeGaspEyelidDarkness(0.26F) > TrueDreamPolicy.wakeGaspEyelidDarkness(0.18F));
        assertEquals(0.0F, TrueDreamPolicy.wakeGaspEyelidDarkness(1.0F), 1.0E-4F);
        assertTrue(TrueDreamPolicy.wakeBreathPitchOffset(0.24F) < -4.0F);

        double v0 = TrueDreamPolicy.abyssFallVelocity(0);
        double v20 = TrueDreamPolicy.abyssFallVelocity(20);
        double v100 = TrueDreamPolicy.abyssFallVelocity(100);
        assertTrue(v0 < 0.0D && v20 < v0 && v100 >= -1.15D);

        assertEquals(90.0F, TrueDreamPolicy.bedSleepYaw(Direction.SOUTH));
        assertEquals(0.0F, TrueDreamPolicy.bedSleepYaw(Direction.WEST));
        assertEquals(270.0F, TrueDreamPolicy.bedSleepYaw(Direction.NORTH));
        assertEquals(180.0F, TrueDreamPolicy.bedSleepYaw(Direction.EAST));
    }

    @Test
    void shuffledIdentityIndicesFormsValidPermutationWithoutFixedPoints() {
        for (int size : List.of(2, 3, 5, 8, 12)) {
            int[] perm = TrueDreamPolicy.shuffledIdentityIndices(size, 42L + size);
            assertEquals(size, perm.length);
            Set<Integer> seen = new HashSet<>();
            for (int i = 0; i < size; i++) {
                assertTrue(perm[i] >= 0 && perm[i] < size);
                assertTrue(seen.add(perm[i]));
                assertNotEquals(i, perm[i], "expected derangement for size " + size);
            }
        }
        assertArrayEquals(new int[]{0}, TrueDreamPolicy.shuffledIdentityIndices(1, 1L));
    }

    @Test
    void translationsAndMixinEntriesArePresentAndValid() throws IOException {
        List<String> expectedNrKeys = List.of(
                "effect.noellesroles.true_dream",
                "mob_effect.noellesroles.true_dream",
                "entity.noellesroles.true_dream.stranger.1",
                "entity.noellesroles.true_dream.stranger.4",
                "message.noellesroles.true_dream.chat_format",
                "message.noellesroles.true_dream.line.1",
                "message.noellesroles.true_dream.line.12",
                "message.noellesroles.true_dream.murder.help",
                "message.noellesroles.true_dream.murder.killer",
                "command.noellesroles.true_dream.no_bed",
                "command.noellesroles.true_dream.orb",
                "command.noellesroles.true_dream.wake",
                "command.noellesroles.true_dream.unavailable",
                "message.noellesroles.true_dream.revive_light",
                "message.noellesroles.true_dream.wake_light",
                "command.noellesroles.true_dream.started"
        );
        for (String lang : List.of("zh_cn", "zh_tw", "en_us")) {
            Path nrPath = Path.of("src/main/resources/assets/noellesroles/lang/" + lang + ".json");
            JsonObject nrObj = GSON.fromJson(Files.readString(nrPath, StandardCharsets.UTF_8), JsonObject.class);
            for (String key : expectedNrKeys) {
                assertTrue(nrObj.has(key), "Missing " + key + " in noellesroles " + lang);
            }
            assertEquals("<%s> %s", nrObj.get("message.noellesroles.true_dream.chat_format").getAsString());

            Path eiPath = Path.of("src/main/resources/assets/effect_intro/lang/" + lang + ".json");
            JsonObject eiObj = GSON.fromJson(Files.readString(eiPath, StandardCharsets.UTF_8), JsonObject.class);
            assertTrue(eiObj.has("effect.noellesroles.true_dream.desc"), "Missing desc in effect_intro " + lang);

            Path rngPath = Path.of("src/main/resources/assets/role_name_goals/lang/" + lang + ".json");
            JsonObject rngObj = GSON.fromJson(Files.readString(rngPath, StandardCharsets.UTF_8), JsonObject.class);
            assertTrue(rngObj.has("announcement.star.modifier.dreamer"));
            assertTrue(rngObj.has("announcement.star.modifier.noellesroles.dreamer"));

            Path rmiPath = Path.of("src/main/resources/assets/role_modifier_intro/lang/" + lang + ".json");
            JsonObject rmiObj = GSON.fromJson(Files.readString(rmiPath, StandardCharsets.UTF_8), JsonObject.class);
            assertTrue(rmiObj.has("info.screen.modifier.dreamer"));
            assertTrue(rmiObj.has("info.screen.modifier.dreamer.simple"));
        }

        Path iconPath = Path.of("src/main/resources/assets/noellesroles/textures/mob_effect/true_dream.png");
        assertTrue(Files.isRegularFile(iconPath), "Missing mob_effect icon true_dream.png");

        Path mixinsPath = Path.of("src/main/resources/noellesroles.mixins.json");
        JsonObject mixinsJson = GSON.fromJson(Files.readString(mixinsPath, StandardCharsets.UTF_8), JsonObject.class);
        verifyMixinsExist(mixinsJson.getAsJsonArray("mixins"), List.of("effects.TrueDreamPoseMixin",
                "effects.DreamDeathCameraMixin", "effects.TrueDreamChunkMapMixin"));
        verifyMixinsExist(mixinsJson.getAsJsonArray("client"), List.of(
                "client.general.TrueDreamInputMixin",
                "client.general.TrueDreamTurnMixin",
                "client.general.TrueDreamCameraMixin",
                "client.general.TrueDreamBodyMixin",
                "client.general.TrueDreamHandMixin",
                "client.general.DreamSpectatorArmMixin",
                "client.general.DreamArmModelMixin",
                "client.general.DreamChatMixin",
                "client.general.DreamParticleMixin",
                "client.general.TrueDreamChannelMixin",
                "client.general.TrueDreamTalkBubblesMixin",
                "client.general.TrueDreamLivingRenderMixin",
                "client.general.TrueDreamMinecraftMixin",
                "client.general.TrueDreamDoorSyncMixin",
                "client.general.TrueDreamEffectHideMixin"
        ));

        Path fabricModPath = Path.of("src/main/resources/fabric.mod.json");
        JsonObject fabricModJson = GSON.fromJson(Files.readString(fabricModPath, StandardCharsets.UTF_8), JsonObject.class);
        JsonArray vcEntries = fabricModJson.getAsJsonObject("entrypoints").getAsJsonArray("voicechat");
        Set<String> vcPlugins = new HashSet<>();
        for (JsonElement element : vcEntries) {
            vcPlugins.add(element.getAsString());
        }
        assertTrue(vcPlugins.contains("org.agmas.noellesroles.voice.DreamerVoicechatPlugin"),
                "Missing DreamerVoicechatPlugin in fabric.mod.json voicechat entrypoints");
    }

    @Test
    void hallucinationAudioRingBufferDspAndApparitionDissolveWork() {
        UUID hallId = DreamHallucinationAudio.createHallucinationChannelId(42L);
        assertTrue(DreamHallucinationAudio.isHallucinationChannel(hallId));
        assertFalse(DreamHallucinationAudio.isHallucinationChannel(UUID.randomUUID()));

        DreamHallucinationAudio.ClipRingBuffer buffer = new DreamHallucinationAudio.ClipRingBuffer();
        short[] silence = new short[DreamHallucinationAudio.FRAME_SAMPLES];
        short[] voiceFrame = new short[DreamHallucinationAudio.FRAME_SAMPLES];
        for (int i = 0; i < voiceFrame.length; i++) {
            voiceFrame[i] = (short) Math.round(Math.sin(2.0D * Math.PI * 220.0D * i / DreamHallucinationAudio.SAMPLE_RATE) * 4500.0D);
        }

        UUID selfId = UUID.randomUUID();
        UUID otherId = UUID.randomUUID();
        long t = 1_000_000_000L;

        // 纯静音与自己的幻听频道回环都不会入库。
        for (int i = 0; i < 40; i++) {
            buffer.appendFrame(otherId, false, silence, t + i * 20_000_000L);
            buffer.appendFrame(hallId, false, voiceFrame, t + i * 20_000_000L);
        }
        assertTrue(buffer.isEmpty());

        // 连续人声中间允许短暂停顿（5 帧静音 < 14），空闲 350ms 后落盘为一条完整片段。
        for (int i = 0; i < 20; i++) {
            buffer.appendFrame(otherId, false, voiceFrame, t + i * 20_000_000L);
        }
        for (int i = 0; i < 5; i++) {
            buffer.appendFrame(otherId, false, silence, t + (20 + i) * 20_000_000L);
        }
        for (int i = 0; i < 18; i++) {
            buffer.appendFrame(otherId, false, voiceFrame, t + (25 + i) * 20_000_000L);
        }
        buffer.flushIdleSpeakers(t + 43 * 20_000_000L + 400_000_000L, 350_000_000L);
        assertEquals(1, buffer.size());

        // 写入自麦片段并验证优先选择开关与 16 条环形覆盖上限。
        for (int i = 0; i < 32; i++) {
            buffer.appendFrame(selfId, true, voiceFrame, t + 2_000_000_000L + i * 20_000_000L);
        }
        buffer.flushIdleSpeakers(t + 4_000_000_000L, 350_000_000L);
        assertEquals(2, buffer.size());
        assertTrue(buffer.pickClip(true, 0).selfVoice());
        assertFalse(buffer.pickClip(false, 0).selfVoice());

        for (int k = 0; k < 20; k++) {
            long base = t + 10_000_000_000L + k * 2_000_000_000L;
            for (int i = 0; i < 30; i++) {
                buffer.appendFrame(otherId, false, voiceFrame, base + i * 20_000_000L);
            }
            buffer.flushIdleSpeakers(base + 1_500_000_000L, 350_000_000L);
        }
        assertEquals(DreamHallucinationAudio.MAX_SAVED_CLIPS, buffer.size());

        short[] sampleClip = buffer.pickClip(false, 3).pcm();
        short[] deceptive = DreamHallucinationAudio.processHallucinationPcm(
                sampleClip, DreamHallucinationAudio.Style.DECEPTIVE, 123L);
        short[] whisper = DreamHallucinationAudio.processHallucinationPcm(
                sampleClip, DreamHallucinationAudio.Style.EERIE_WHISPER, 123L);
        assertTrue(deceptive.length > 0);
        assertEquals(sampleClip.length + DreamHallucinationAudio.WHISPER_TAIL_SAMPLES, whisper.length);

        buffer.clear();
        assertTrue(buffer.isEmpty());

        assertFalse(DreamHallucinationAudio.shouldDissolveApparition(36.0D, 0.95D, 4, 20, 80));
        assertTrue(DreamHallucinationAudio.shouldDissolveApparition(36.0D, 0.95D, 8, 20, 80));
        assertTrue(DreamHallucinationAudio.shouldDissolveApparition(4.5D, 0.0D, 0, 10, 80));
        assertTrue(DreamHallucinationAudio.shouldDissolveApparition(64.0D, 0.0D, 0, 80, 80));
    }

    private static void verifyMixinsExist(JsonArray array, List<String> expected) {
        Set<String> names = new HashSet<>();
        for (JsonElement element : array) {
            names.add(element.getAsString());
        }
        for (String entry : expected) {
            assertTrue(names.contains(entry), "Missing mixin entry: " + entry);
            Path source = Path.of("src/main/java/org/agmas/noellesroles/mixin/" + entry.replace('.', '/') + ".java");
            assertTrue(Files.isRegularFile(source), "Missing mixin source: " + source);
        }
    }
}
