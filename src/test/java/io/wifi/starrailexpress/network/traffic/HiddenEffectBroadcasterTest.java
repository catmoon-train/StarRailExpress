package io.wifi.starrailexpress.network.traffic;

import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.jupiter.api.Assertions.*;

class HiddenEffectBroadcasterTest {

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static Holder<MobEffect> dummyEffect() {
        return Holder.direct(new MobEffect(MobEffectCategory.NEUTRAL, 0) {});
    }

    private static final class FakeSubject {
        final UUID uuid;
        int entityId;
        final Map<Holder<MobEffect>, MobEffectInstance> effects = new HashMap<>();

        FakeSubject(UUID uuid, int entityId) {
            this.uuid = uuid;
            this.entityId = entityId;
        }
    }

    private record PacketEvent(String type, UUID subjectUuid, Holder<MobEffect> effect, int entityId, int amplifier, int duration) {
    }

    private static final class RecordingAdapter implements HiddenEffectBroadcaster.SubjectAdapter<FakeSubject> {
        final List<PacketEvent> events = new ArrayList<>();

        @Override
        public UUID uuid(FakeSubject subject) {
            return subject.uuid;
        }

        @Override
        public int entityId(FakeSubject subject) {
            return subject.entityId;
        }

        @Override
        public MobEffectInstance getEffect(FakeSubject subject, Holder<MobEffect> effect) {
            return subject.effects.get(effect);
        }

        @Override
        public void broadcastUpdate(FakeSubject subject, Holder<MobEffect> effect, int entityId, int amplifier, int durationTicks) {
            events.add(new PacketEvent("UPDATE", subject.uuid, effect, entityId, amplifier, durationTicks));
        }

        @Override
        public void broadcastRemove(FakeSubject subject, Holder<MobEffect> effect, int entityId) {
            events.add(new PacketEvent("REMOVE", subject.uuid, effect, entityId, -1, -1));
        }
    }

    @Test
    void broadcastsOnAddAmplifierChangeEntityIdChangeKeepaliveAndRemove() {
        Holder<MobEffect> disguise = dummyEffect();
        Holder<MobEffect> voice = dummyEffect();
        Map<UUID, Boolean> legacyPresence = new ConcurrentHashMap<>();

        List<HiddenEffectBroadcaster.RegisteredEffect> registered = List.of(
                new HiddenEffectBroadcaster.RegisteredEffect(disguise, HiddenEffectBroadcaster.Category.GENERAL, legacyPresence),
                new HiddenEffectBroadcaster.RegisteredEffect(voice, HiddenEffectBroadcaster.Category.VOICE, null)
        );
        var tracker = new HiddenEffectBroadcaster.StateTracker();
        var adapter = new RecordingAdapter();
        UUID p1Id = UUID.randomUUID();
        FakeSubject p1 = new FakeSubject(p1Id, 101);

        // 首次获得两个效果：均立即广播
        p1.effects.put(disguise, new MobEffectInstance(disguise, 600, 1));
        p1.effects.put(voice, new MobEffectInstance(voice, 600, 0));
        tracker.tick(List.of(p1), registered, adapter, 100L, 40, 240, 15, 240);
        assertEquals(2, adapter.events.size());
        assertEquals("UPDATE", adapter.events.get(0).type());
        assertEquals("UPDATE", adapter.events.get(1).type());
        assertTrue(legacyPresence.getOrDefault(p1Id, false));

        // 稳态冷却期内（tick 110）：都不重发
        adapter.events.clear();
        tracker.tick(List.of(p1), registered, adapter, 110L, 40, 240, 15, 240);
        assertTrue(adapter.events.isEmpty());

        // voice 到期（115 - 100 >= 15），general 仍在窗口内：仅 voice 续发
        tracker.tick(List.of(p1), registered, adapter, 115L, 40, 240, 15, 240);
        assertEquals(1, adapter.events.size());
        assertEquals(voice, adapter.events.get(0).effect());

        // disguise amplifier 变化：立即突破冷却发包
        adapter.events.clear();
        p1.effects.put(disguise, new MobEffectInstance(disguise, 600, 2));
        tracker.tick(List.of(p1), registered, adapter, 116L, 40, 240, 15, 240);
        assertEquals(1, adapter.events.size());
        assertEquals(disguise, adapter.events.get(0).effect());
        assertEquals(2, adapter.events.get(0).amplifier());

        // entityId 变化（玩家重生/跨维重建实体）：两者都立即重发
        adapter.events.clear();
        p1.entityId = 202;
        tracker.tick(List.of(p1), registered, adapter, 117L, 40, 240, 15, 240);
        assertEquals(2, adapter.events.size());
        assertTrue(adapter.events.stream().allMatch(e -> e.entityId() == 202));

        // 效果消失：立即发 REMOVE 并清除 legacyPresence
        adapter.events.clear();
        p1.effects.remove(disguise);
        tracker.tick(List.of(p1), registered, adapter, 118L, 40, 240, 15, 240);
        assertEquals(1, adapter.events.size());
        assertEquals("REMOVE", adapter.events.get(0).type());
        assertEquals(disguise, adapter.events.get(0).effect());
        assertEquals(202, adapter.events.get(0).entityId());
        assertFalse(legacyPresence.containsKey(p1Id));

        // tick 回退（例如重载）：立即安全补发 keepalive
        adapter.events.clear();
        tracker.tick(List.of(p1), registered, adapter, 10L, 40, 240, 15, 240);
        assertEquals(1, adapter.events.size());
        assertEquals(voice, adapter.events.get(0).effect());
    }

    @Test
    void disconnectAndClearCleanUpPresenceMaps() {
        Holder<MobEffect> disguise = dummyEffect();
        Map<UUID, Boolean> legacyPresence = new ConcurrentHashMap<>();
        List<HiddenEffectBroadcaster.RegisteredEffect> registered = List.of(
                new HiddenEffectBroadcaster.RegisteredEffect(disguise, HiddenEffectBroadcaster.Category.GENERAL, legacyPresence)
        );
        var tracker = new HiddenEffectBroadcaster.StateTracker();
        var adapter = new RecordingAdapter();

        UUID u1 = UUID.randomUUID();
        FakeSubject p1 = new FakeSubject(u1, 1);
        p1.effects.put(disguise, new MobEffectInstance(disguise, 200, 0));
        tracker.tick(List.of(p1), registered, adapter, 50L, 40, 240, 40, 240);
        assertTrue(legacyPresence.containsKey(u1));

        tracker.onDisconnect(u1, registered);
        assertFalse(legacyPresence.containsKey(u1));

        // 重新上线后再次 tick 会重新视为新增立即同步
        adapter.events.clear();
        tracker.tick(List.of(p1), registered, adapter, 51L, 40, 240, 40, 240);
        assertEquals(1, adapter.events.size());

        tracker.clear(registered);
        assertTrue(legacyPresence.isEmpty());
    }

    @Test
    void startTrackingSnapshotOnlySendsRegisteredEffectsWithHiddenFlags() {
        Holder<MobEffect> disguise = dummyEffect();
        Holder<MobEffect> voice = dummyEffect();
        Holder<MobEffect> unrelated = dummyEffect();

        Map<Holder<MobEffect>, HiddenEffectBroadcaster.RegisteredEffect> registered = Map.of(
                disguise, new HiddenEffectBroadcaster.RegisteredEffect(disguise, HiddenEffectBroadcaster.Category.GENERAL, null),
                voice, new HiddenEffectBroadcaster.RegisteredEffect(voice, HiddenEffectBroadcaster.Category.VOICE, null)
        );
        Map<Holder<MobEffect>, MobEffectInstance> active = Map.of(
                disguise, new MobEffectInstance(disguise, 500, 2, false, true, true),
                voice, new MobEffectInstance(voice, 500, 1, false, true, true),
                unrelated, new MobEffectInstance(unrelated, 500, 0, false, true, true)
        );

        List<net.minecraft.network.protocol.Packet<?>> sent = new ArrayList<>();
        HiddenEffectBroadcaster.sendTrackingSnapshot(77, active, registered, 240, 360, sent::add);

        assertEquals(2, sent.size());
        for (var packet : sent) {
            assertInstanceOf(net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket.class, packet);
            var update = (net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket) packet;
            assertEquals(77, update.getEntityId());
            assertFalse(update.isEffectVisible());
            assertFalse(update.effectShowsIcon());
            if (update.getEffect().equals(disguise)) {
                assertEquals(2, update.getEffectAmplifier());
                assertEquals(240, update.getEffectDurationTicks());
            } else {
                assertEquals(voice, update.getEffect());
                assertEquals(1, update.getEffectAmplifier());
                assertEquals(360, update.getEffectDurationTicks());
            }
        }
    }
}
