package org.agmas.noellesroles.game.instinct;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.modes.funny.nianshou.NianSight;
import io.wifi.starrailexpress.network.PacketTracker;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 按连接记录开关；重生不沿用旧玩家对象，重连不继承订阅。只在服务端线程使用。 */
public final class DistantInstinctSync {
    private static final Map<ServerGamePacketListenerImpl, Boolean> subscriptions = new HashMap<>();
    private static final Set<ServerGamePacketListenerImpl> sightViewers = new HashSet<>();
    private static final Set<ServerLevel> invalidated = new HashSet<>();
    private static final Map<ServerLevel, Set<ServerPlayer>> sentTargets = new HashMap<>();
    private static final InstinctPositions CLEAR = new InstinctPositions(0, List.of());

    private DistantInstinctSync() {}

    public static void register() {
        PayloadTypeRegistry.playC2S().register(InstinctPositions.Toggle.ID, InstinctPositions.Toggle.CODEC);
        PayloadTypeRegistry.playS2C().register(InstinctPositions.ID, InstinctPositions.CODEC);
        PayloadTypeRegistry.playS2C().register(InstinctPositions.Visible.ID, InstinctPositions.Visible.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(InstinctPositions.Toggle.ID, (packet, context) -> {
            ServerPlayer viewer = context.player();
            if (packet.enabled() && ServerPlayNetworking.canSend(viewer, InstinctPositions.ID)) {
                subscriptions.putIfAbsent(viewer.connection, false);
            } else {
                subscriptions.remove(viewer.connection);
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            subscriptions.remove(handler);
            sightViewers.remove(handler);
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            subscriptions.clear();
            sightViewers.clear();
            invalidated.clear();
            sentTargets.clear();
        });
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents.UNLOAD.register((server, level) -> {
            sentTargets.remove(level);
            invalidated.remove(level);
        });
        ServerTickEvents.END_WORLD_TICK.register(DistantInstinctSync::tick);
    }

    /** 跟踪权限突变时，下一次世界 tick 立即替换旧快照，同一世界只刷新一次。 */
    public static void invalidate(ServerLevel level) {
        invalidated.add(level);
    }

    private static void tick(ServerLevel level) {
        var previous = sentTargets.get(level);
        boolean scheduled = invalidated.remove(level) || level.getServer().getTickCount() % InstinctRange.UPDATE_TICKS == 0;
        if (!scheduled && previous == null) return;
        var game = SREGameWorldComponent.KEY.get(level);
        // 仅复查已发出的目标。刚隐身时立即替换快照，不等下一次常规位置更新。
        if (!scheduled && previous.stream().allMatch(target -> !target.isRemoved() && target.level() == level
                && InstinctAccess.isTarget(game, target))) return;
        sentTargets.remove(level);
        var config = SREConfig.instance();
        boolean enabled = config.widerEntityRange && !SRE.isLobby
                && game.getGameStatus() == SREGameWorldComponent.GameStatus.ACTIVE;
        double radius = InstinctRange.radius(level.getServer().getPlayerList().getViewDistance(),
                config.widerEntityRangeMultiplier);
        Map<ServerPlayer, InstinctPositions> snapshots = new HashMap<>();
        Map<ServerPlayer, List<InstinctPositions.Entry>> visible = new HashMap<>();
        for (ServerPlayer viewer : level.players()) {
            // 常驻视距由服务器主动授权，与客户端直觉开关无关。
            if (enabled && InstinctAccess.canReceiveSight(game, viewer)
                    && ServerPlayNetworking.canSend(viewer, InstinctPositions.Visible.ID)) {
                visible.put(viewer, new ArrayList<>());
                sightViewers.add(viewer.connection);
            } else if (sightViewers.remove(viewer.connection)) {
                PacketTracker.sendToClient(viewer, new InstinctPositions.Visible(CLEAR));
            }
            Boolean wasActive = subscriptions.get(viewer.connection);
            if (wasActive == null) continue;
            boolean active = enabled && InstinctAccess.canReceive(game, viewer);
            if (active) {
                double range = radius;
                if (NianSight.participant(game, viewer)) {
                    var area = AreasWorldComponent.KEY.get(level).getPlayArea();
                    range = Math.max(range, Math.hypot(area.getXsize(), area.getZsize()));
                }
                snapshots.put(viewer, new InstinctPositions(range, new ArrayList<>()));
            } else if (wasActive) PacketTracker.sendToClient(viewer, CLEAR);
            subscriptions.put(viewer.connection, active);
        }
        if (snapshots.isEmpty() && visible.isEmpty()) return;

        Set<ServerPlayer> sent = new HashSet<>();
        // 每个目标只查询一次跟踪集合。低客户端视距也可能在服务端视距以内失去原版跟踪。
        for (ServerPlayer target : level.players()) {
            if (!InstinctAccess.isTarget(game, target)) continue;
            var tracking = PlayerLookup.tracking(target);
            var entry = new InstinctPositions.Entry(target.getUUID(), target.position());
            for (var snapshot : snapshots.entrySet()) {
                ServerPlayer viewer = snapshot.getKey();
                var packet = snapshot.getValue();
                if (viewer == target || tracking.contains(viewer)
                        || !InstinctRange.contains(packet.radius(), viewer.getX() - target.getX(), viewer.getZ() - target.getZ())) continue;
                if (InstinctAccess.canSee(game, viewer, target)) {
                    packet.entries().add(entry);
                    sent.add(target);
                }
            }
            for (var snapshot : visible.entrySet()) {
                ServerPlayer viewer = snapshot.getKey();
                if (viewer == target || tracking.contains(viewer)
                        || !InstinctRange.contains(radius, viewer.getX() - target.getX(), viewer.getZ() - target.getZ())) continue;
                if (InstinctAccess.visible(viewer, target)) {
                    snapshot.getValue().add(entry);
                    sent.add(target);
                }
            }
        }
        if (!sent.isEmpty()) sentTargets.put(level, sent);
        // 空快照也用于清除离开范围的目标，并授权本地补画已跟踪但被客户端裁剪的玩家。
        snapshots.forEach((viewer, packet) -> PacketTracker.sendToClient(viewer, packet));
        visible.forEach((viewer, entries) -> PacketTracker.sendToClient(viewer,
                new InstinctPositions.Visible(new InstinctPositions(radius, entries))));
    }
}
