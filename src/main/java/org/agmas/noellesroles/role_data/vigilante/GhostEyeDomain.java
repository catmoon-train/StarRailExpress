package org.agmas.noellesroles.role_data.vigilante;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.network.PacketTracker;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.instinct.DistantInstinctSync;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.packet.GhostEyeCenterS2CPacket;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 诡域按施放者隔离。只有服务端维护成员，跟踪关系不依赖客户端距离或其他玩家的药水同步。 */
public final class GhostEyeDomain {
    public static final int MARK_LEVEL = 7;
    public static final int RADIUS = 13;
    // 视野迷雾从 3 × 等级参数处开始，须比最远的对侧边界（直径）更远。
    private static final int FAR_FOG_AMPLIFIER = 2 * RADIUS / 3 + 1;
    private static final Map<ServerPlayer, GhostEyeDomain> MEMBERSHIP = new IdentityHashMap<>();

    private final ServerPlayer owner;
    private final ServerLevel level;
    private final long endsAt;
    private final Map<ServerPlayer, Member> members = new IdentityHashMap<>();

    private GhostEyeDomain(ServerPlayer owner, int duration) {
        this.owner = owner;
        level = owner.serverLevel();
        endsAt = level.getGameTime() + duration;
    }

    public static void register() {
        // 先于默认阶段的远端直觉同步更新成员，防止已停止跟踪的玩家被旧快照补画。
        var phase = Noellesroles.id("ghost_eye_domain");
        ServerTickEvents.END_WORLD_TICK.addPhaseOrdering(phase, Event.DEFAULT_PHASE);
        ServerTickEvents.END_WORLD_TICK.register(phase, level -> {
            if (MEMBERSHIP.isEmpty()) return;
            for (GhostEyeDomain domain : Set.copyOf(MEMBERSHIP.values())) {
                if (domain.level == level) domain.tick();
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            ServerPlayer player = handler.player;
            GhostEyeDomain domain = MEMBERSHIP.get(player);
            if (domain == null) return;
            if (player == domain.owner) domain.close();
            else domain.release(player);
        });
        OnGameEnd.EVENT.register((level, game) -> {
            for (GhostEyeDomain domain : Set.copyOf(MEMBERSHIP.values())) {
                if (domain.level == level) domain.close();
            }
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> MEMBERSHIP.clear());
    }

    public static boolean contains(ServerPlayer player) {
        return MEMBERSHIP.containsKey(player);
    }

    public static boolean separated(ServerPlayer viewer, ServerPlayer target) {
        return !MEMBERSHIP.isEmpty() && MEMBERSHIP.get(viewer) != MEMBERSHIP.get(target);
    }

    static boolean open(ServerPlayer owner, int duration) {
        if (duration <= 0 || !eligible(owner) || ModEffects.isInAnyDomain(owner)
                || SREGameWorldComponent.KEY.get(owner.level()).getGameStatus() != SREGameWorldComponent.GameStatus.ACTIVE)
            return false;
        GhostEyeDomain domain = new GhostEyeDomain(owner, duration);
        domain.captureAtCast();
        domain.tick();
        domain.refreshTracking(domain.members.keySet());
        PacketTracker.sendToClients(domain.members.keySet(), new GhostEyeCenterS2CPacket(owner.getId()));
        return contains(owner);
    }

    static void closeOwned(ServerPlayer player) {
        GhostEyeDomain domain = MEMBERSHIP.get(player);
        if (domain != null && domain.owner == player) domain.close();
    }

    private static boolean eligible(ServerPlayer player) {
        return player.isAlive() && !player.isRemoved() && !player.isSpectator() && GameUtils.isPlayerAliveAndSurvival(player);
    }

    /** 只在展开瞬间收人。之后杨间移动或有人走进球内，都不会改变内外归属。 */
    private void captureAtCast() {
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(owner) > RADIUS * RADIUS || !eligible(player)) continue;
            if (player != owner && (ModEffects.hasDomainSanctuary(player) || ModEffects.isInAnyDomain(player))) continue;
            MEMBERSHIP.put(player, this);
            members.put(player, new Member());
        }
    }

    private void tick() {
        int remaining = (int) (endsAt - level.getGameTime());
        var game = SREGameWorldComponent.KEY.get(level);
        if (remaining <= 0 || owner.level() != level || !eligible(owner) || !GhostEyeRoleData.isGhostEyeRole(game, owner)
                || game.getGameStatus() != SREGameWorldComponent.GameStatus.ACTIVE) {
            close();
            return;
        }

        List<ServerPlayer> changed = new ArrayList<>();
        for (var it = members.entrySet().iterator(); it.hasNext();) {
            var entry = it.next();
            ServerPlayer player = entry.getKey();
            Member member = entry.getValue();
            if (player.level() != level || !eligible(player)) {
                it.remove();
                MEMBERSHIP.remove(player);
                member.clear(player);
                changed.add(player);
                continue;
            }
            member.ensure(player, ModEffects.DOMAIN_MARK, MARK_LEVEL, remaining + 2);
            if (player == owner) continue;
            member.ensure(player, ModEffects.EERIE_DOMAIN, 0, remaining + 2);
            member.ensure(player, MobEffects.MOVEMENT_SLOWDOWN, 1, remaining + 2);
            // 原版黑暗在剩余时间小于混合期时就开始淡出，短药水每刻续期反而不会变暗。
            member.ensure(player, MobEffects.DARKNESS, 0, remaining + 25);
            member.ensure(player, MobEffects.BLINDNESS, 0, remaining + 25);
            // 普通失明雾会先截断远侧边界。相机雾只作远景兜底，实际雾面由客户端以杨间为球心绘制。
            if (!player.hasEffect(ModEffects.VISION_FOG)) {
                member.ensure(player, ModEffects.VISION_FOG, FAR_FOG_AMPLIFIER, remaining + 2);
            }
            member.trail.confine(player, owner.position());
        }
        refreshTracking(changed);
    }

    private void release(ServerPlayer player) {
        MEMBERSHIP.remove(player);
        members.remove(player).clear(player);
    }

    private void close() {
        List<ServerPlayer> leaving = List.copyOf(members.keySet());
        for (ServerPlayer player : leaving) release(player);
        refreshTracking(leaving);
    }

    private void refreshTracking(Collection<ServerPlayer> changed) {
        if (changed.isEmpty()) return;
        for (ServerPlayer player : changed) {
            if (player.level() == level && !player.isRemoved()) level.getChunkSource().move(player);
        }
        DistantInstinctSync.invalidate(level);
    }

    private static final class Member {
        final GhostEyeTrail trail = new GhostEyeTrail();
        final Map<Holder<MobEffect>, Applied> applied = new HashMap<>();

        void ensure(ServerPlayer player, Holder<MobEffect> type, int amplifier, int duration) {
            MobEffectInstance current = player.getEffect(type);
            if (current != null && current.getAmplifier() >= amplifier) return;
            // 原有低级缓慢由原版压入隐藏层，短暂覆盖，不能在清理时连同原效果一起删除。
            if (current != null) duration = Math.min(duration, 5);
            var effect = new MobEffectInstance(type, duration, amplifier, false, false, false);
            if (player.addEffect(effect) && current == null) {
                applied.put(type, new Applied(effect, amplifier, player.tickCount + duration));
            }
        }

        void clear(ServerPlayer player) {
            // 只撤销本次施放添加的实例，保留其他来源后来增强或延长的效果。
            applied.forEach((type, own) -> {
                MobEffectInstance current = player.getEffect(type);
                if (current == own.instance && current.getAmplifier() == own.amplifier
                        && current.endsWithin(own.expiresAt - player.tickCount + 1)) player.removeEffect(type);
            });
        }
    }

    private record Applied(MobEffectInstance instance, int amplifier, int expiresAt) {}
}
