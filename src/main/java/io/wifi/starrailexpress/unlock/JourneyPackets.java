package io.wifi.starrailexpress.unlock;

import java.util.List;
import java.util.Set;
import io.wifi.starrailexpress.SRE;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public final class JourneyPackets {
    private JourneyPackets() {}

    public static void register() {
        PayloadTypeRegistry.playC2S().register(Change.TYPE, Change.CODEC);
        PayloadTypeRegistry.playS2C().register(Sync.TYPE, Sync.CODEC);
    }

    enum Action { SETTINGS, SAVE, RESET, SET_VOTABLE }

    record Change(Action action, boolean enabled, int interval, boolean forceVote, boolean includeBase,
                  String id, String name, List<String> paths) implements CustomPacketPayload {
        static final Type<Change> TYPE = new Type<>(SRE.id("role_journey_edit"));
        static final StreamCodec<RegistryFriendlyByteBuf, Change> CODEC = StreamCodec.of((buf, p) -> {
            buf.writeEnum(p.action);
            buf.writeBoolean(p.enabled);
            buf.writeVarInt(p.interval);
            buf.writeBoolean(p.forceVote);
            buf.writeBoolean(p.includeBase);
            buf.writeUtf(p.id, 128);
            buf.writeUtf(p.name, 128);
            buf.writeCollection(p.paths, (b, path) -> b.writeUtf(path, 256));
        }, buf -> new Change(buf.readEnum(Action.class), buf.readBoolean(), buf.readVarInt(), buf.readBoolean(),
                buf.readBoolean(), buf.readUtf(128), buf.readUtf(128), readPaths(buf)));

        private static List<String> readPaths(RegistryFriendlyByteBuf buf) {
            int size = buf.readVarInt();
            if (size < 0 || size > 1024) throw new IllegalArgumentException("Invalid role pool size: " + size);
            var paths = new java.util.ArrayList<String>(size);
            for (int i = 0; i < size; i++) paths.add(buf.readUtf(256));
            return List.copyOf(paths);
        }
        @Override public Type<Change> type() { return TYPE; }
    }

    /** 仅参赛者的结算包携带 showReward；普通同步或重新登录不播放。 */
    record Sync(JourneyState state, boolean showReward, String reward) implements CustomPacketPayload {
        static final Type<Sync> TYPE = new Type<>(SRE.id("role_journey_sync"));
        static final StreamCodec<RegistryFriendlyByteBuf, Sync> CODEC = StreamCodec.of((buf, p) -> {
            var s = p.state;
            buf.writeBoolean(s.enabled());
            buf.writeVarInt(s.games());
            buf.writeVarInt(s.interval());
            buf.writeVarInt(s.progress());
            buf.writeBoolean(s.forceVote());
            buf.writeBoolean(s.includeBase());
            buf.writeBoolean(s.voteEnabled());
            buf.writeCollection(s.locked(), (b, id) -> b.writeUtf(id));
            buf.writeCollection(s.disabled(), (b, id) -> b.writeUtf(id));
            buf.writeCollection(s.eligible(), (b, id) -> b.writeUtf(id));
            buf.writeCollection(s.excludedPools(), (b, id) -> b.writeUtf(id));
            buf.writeBoolean(s.canEdit());
            buf.writeUtf(s.latest());
            buf.writeBoolean(p.showReward);
            buf.writeUtf(p.reward);
        }, buf -> new Sync(new JourneyState(buf.readBoolean(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
                buf.readBoolean(), buf.readBoolean(), buf.readBoolean(), ids(buf), ids(buf), ids(buf), ids(buf),
                buf.readBoolean(), buf.readUtf()), buf.readBoolean(), buf.readUtf()));
        private static Set<String> ids(RegistryFriendlyByteBuf buf) {
            return Set.copyOf(buf.readList(b -> b.readUtf()));
        }
        @Override public Type<Sync> type() { return TYPE; }
    }
}
