package org.agmas.noellesroles.content.effects;

import io.wifi.starrailexpress.content.item.SleepingBagManager;
import io.wifi.starrailexpress.event.OnGameEnd;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.packet.TrueDreamActionC2SPacket;
import org.agmas.noellesroles.packet.TrueDreamStateS2CPacket;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/**
 * 真实梦境服务端状态机、外界躯体躺卧同步、刺激缩时与区块追踪管理。
 */
public final class TrueDreamManager {
    private static final double TELEPORT_AWAY_DISTANCE_SQR = 9.0D;
    private static final double SNAP_DISTANCE_SQR = 0.0625D;
    private static final double BED_RETURN_DISTANCE_SQR = 4.0D;
    private static final Set<RelativeMovement> RELATIVE_ROTATION = EnumSet.of(
            RelativeMovement.Y_ROT, RelativeMovement.X_ROT);

    private static final List<Holder<MobEffect>> IMMERSED_ISOLATION_EFFECTS = List.of(
            ModEffects.PLAYER_VOICE_ISOLATION,
            ModEffects.VOICE_SILENCE,
            ModEffects.CHAT_BAN,
            ModEffects.USED_BANED,
            ModEffects.SKILL_BANED,
            ModEffects.INVENTORY_BANED
    );

    public static volatile Predicate<Player> clientLyingPredicate = player -> false;

    private static final Map<UUID, DreamSession> SESSIONS = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> LAST_WAKE_TICK = new ConcurrentHashMap<>();
    private static final Set<UUID> SUPPRESS_EFFECT_ENDED = ConcurrentHashMap.newKeySet();
    private static boolean registered;

    private TrueDreamManager() {
    }

    private enum Phase {
        IDLE,
        DROWSY,
        IMMERSED
    }

    private static final class DreamSession {
        Phase phase = Phase.IDLE;
        int remainingTicks;
        int amplifier;
        long seed;
        ResourceKey<Level> dimension;
        Vec3 wakePos = Vec3.ZERO;
        Vec3 liePos = Vec3.ZERO;
        float lockedYaw;
        boolean usedBed;
        boolean wasNoGravity;
        boolean singleEpisode;
        boolean shatteringSent;
        long lastSevereStimulusTick = -1000L;
        long lastFlawTick = -1000L;
        final List<Holder<MobEffect>> addedEffects = new ArrayList<>();
    }

    public static boolean isLying(Player player) {
        if (player == null) {
            return false;
        }
        if (player.level().isClientSide) {
            return clientLyingPredicate.test(player);
        }
        DreamSession session = SESSIONS.get(player.getUUID());
        return session != null && session.phase == Phase.IMMERSED;
    }

    public static boolean isImmersed(ServerPlayer player) {
        if (player == null) {
            return false;
        }
        DreamSession session = SESSIONS.get(player.getUUID());
        return session != null && session.phase == Phase.IMMERSED;
    }

    public static boolean normalDreamCoolingDown(ServerPlayer player) {
        return TrueDreamPolicy.normalDreamCoolingDown(getLastWakeGameTime(player.getUUID()), player.level().getGameTime());
    }

    public static long getLastWakeGameTime(UUID playerId) {
        return LAST_WAKE_TICK.getOrDefault(playerId, Long.MIN_VALUE);
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        ServerTickEvents.END_SERVER_TICK.register(TrueDreamManager::tickServer);
        io.wifi.starrailexpress.event.OnPlayerDeathWithKiller.EVENT.register((victim, killer, reason) -> {
            if (victim instanceof ServerPlayer player) DreamLoopManager.onDeath(player, killer);
        });
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
                !(entity instanceof ServerPlayer player && isImmersed(player)));
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> syncActiveSleepersTo(handler.player));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            DreamLoopManager.disconnect(handler.player);
            cleanupPlayer(handler.player);
            LAST_WAKE_TICK.remove(handler.player.getUUID());
        });
        OnGameEnd.EVENT.register((level, game) -> clearAll(level.getServer()));
        ServerWorldEvents.UNLOAD.register((server, level) -> clearLevel(level));
        ServerLifecycleEvents.SERVER_STOPPING.register(TrueDreamManager::clearAll);
    }

    public static void onEffectEnded(ServerPlayer player) {
        if (player == null || SUPPRESS_EFFECT_ENDED.contains(player.getUUID())) {
            return;
        }
        if (DreamLoopManager.active(player)) return;
        cleanupPlayer(player);
    }

    private static void removeTrueDreamSilently(ServerPlayer player) {
        UUID id = player.getUUID();
        SUPPRESS_EFFECT_ENDED.add(id);
        try {
            player.removeEffect(ModEffects.TRUE_DREAM);
        } finally {
            SUPPRESS_EFFECT_ENDED.remove(id);
        }
    }

    public static boolean hasNearbyFreeBed(ServerPlayer player) {
        if (player == null) {
            return false;
        }
        return findNearbyFreeBed(player.serverLevel(), player, 3) != null;
    }

    /**
     * 指令入梦：要求目标玩家旁必须有未占用的床铺，上限 90 秒。
     */
    public static boolean startCommandBedDream(ServerPlayer player, int durationTicks) {
        if (player == null || !player.isAlive() || player.isSpectator() || ModEffects.isInAnyDomain(player)) {
            return false;
        }
        BedSpot bed = findNearbyFreeBed(player.serverLevel(), player, 3);
        if (bed == null) {
            return false;
        }
        return startImmediateEpisode(player, bed, player.position(), durationTicks);
    }

    /**
     * 「梦者」修饰符起床瞬间无缝入梦：客户端以为已正常下床，外界本体仍躺在该床上。
     */
    public static boolean startSeamlessBedDream(ServerPlayer player, @Nullable BlockPos bedPos,
                                                Vec3 wakeStandPos, int durationTicks) {
        if (player == null || !player.isAlive() || player.isSpectator() || normalDreamCoolingDown(player) || ModEffects.isInAnyDomain(player)) {
            return false;
        }
        ServerLevel level = player.serverLevel();
        BedSpot bed = bedPos == null ? null : inspectBedAt(level, bedPos, player.getUUID());
        if (bed == null) {
            bed = findNearbyFreeBed(level, player, 3);
        }
        if (bed == null) {
            return false;
        }
        return startImmediateEpisode(player, bed, wakeStandPos, durationTicks);
    }

    public static void startWalkingDream(ServerPlayer player, int durationTicks) {
        if (!normalDreamCoolingDown(player) && !player.hasEffect(ModEffects.TRUE_DREAM) && !isImmersed(player) && !ModEffects.isInAnyDomain(player)) {
            startImmediateEpisode(player, null, player.position(), durationTicks);
        }
    }

    private static boolean startImmediateEpisode(ServerPlayer player, @Nullable BedSpot bed,
                                                    Vec3 startViewPos, int rawDurationTicks) {
        // 不接管其它技能正在控制的失重身体，否则技能在梦中结束后会恢复过时的失重快照。
        if (player.isNoGravity() && !isImmersed(player) && !SleepingBagManager.isSleeping(player.getUUID())) return false;
        cleanupPlayer(player);
        int dreamTicks = Mth.clamp(rawDurationTicks, 100, TrueDreamPolicy.MAX_DREAM_DURATION_TICKS);
        removeTrueDreamSilently(player);
        player.addEffect(new MobEffectInstance(ModEffects.TRUE_DREAM, dreamTicks + 20, 0, true, false, false));

        DreamSession session = new DreamSession();
        session.dimension = player.level().dimension();
        session.seed = player.getRandom().nextLong();
        session.singleEpisode = true;
        SESSIONS.put(player.getUUID(), session);

        enterImmersedWithBed(player, session, bed, startViewPos, dreamTicks, true);
        return true;
    }

    static void endEpisode(ServerPlayer player) {
        cleanupPlayer(player);
        removeTrueDreamSilently(player);
    }

    public static void handleClientAction(ServerPlayer player, TrueDreamActionC2SPacket packet) {
        if (player == null || packet == null) {
            return;
        }
        if (DreamLoopManager.handle(player, packet)) return;
        DreamSession session = SESSIONS.get(player.getUUID());
        if (session == null || session.phase != Phase.IMMERSED) {
            return;
        }
        long now = player.serverLevel().getGameTime();
        switch (packet.action()) {
            case TrueDreamActionC2SPacket.ACTION_REPORT_CHUNK ->
                    TrueDreamChunkLoader.updateFocus(player.serverLevel(), player,
                            new net.minecraft.world.level.ChunkPos(packet.chunkX(), packet.chunkZ()));
            // 被动事件不再削减时长，主动接近惊吓事件最多每 20 秒扣 3 秒。
            case TrueDreamActionC2SPacket.ACTION_STIMULUS_SEVERE -> {
                if (!session.shatteringSent && now - session.lastSevereStimulusTick >= 400L) {
                    session.lastSevereStimulusTick = now;
                    session.remainingTicks = TrueDreamPolicy.applyTimeReduction(
                            session.remainingTicks, TrueDreamPolicy.STIMULUS_SEVERE_REDUCTION_TICKS);
                }
            }
            case TrueDreamActionC2SPacket.ACTION_FLAW_FOUND -> {
                if (!session.shatteringSent && now - session.lastFlawTick >= 50L) {
                    session.lastFlawTick = now;
                    session.remainingTicks = TrueDreamPolicy.applyTimeReduction(
                            session.remainingTicks, TrueDreamPolicy.FLAW_FOUND_REDUCTION_TICKS);
                }
            }
            default -> {
            }
        }
    }

    private static void syncActiveSleepersTo(ServerPlayer viewer) {
        for (Map.Entry<UUID, DreamSession> entry : SESSIONS.entrySet()) {
            DreamSession session = entry.getValue();
            if (session.phase == Phase.IMMERSED && viewer.level().dimension() == session.dimension) {
                ServerPlayNetworking.send(viewer, new TrueDreamStateS2CPacket(
                        entry.getKey(),
                        TrueDreamPolicy.STAGE_IMMERSED,
                        session.lockedYaw,
                        0,
                        session.seed,
                        false,
                        session.liePos.x,
                        session.liePos.y,
                        session.liePos.z
                ));
            }
        }
    }

    private static void clearLevel(ServerLevel level) {
        DreamLoopManager.unload(level);
        ResourceKey<Level> dim = level.dimension();
        for (ServerPlayer player : level.players()) {
            DreamSession session = SESSIONS.get(player.getUUID());
            if (session != null && session.dimension == dim) {
                cleanupPlayer(player);
            }
        }
        SESSIONS.entrySet().removeIf(entry -> entry.getValue().dimension == dim);
        TrueDreamChunkLoader.releaseLevel(level);
    }

    private static void clearAll(MinecraftServer server) {
        DreamLoopManager.clear(server);
        if (server != null) {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                cleanupPlayer(player);
            }
        }
        SESSIONS.clear();
        LAST_WAKE_TICK.clear();
        TrueDreamChunkLoader.releaseAll(server);
    }

    private static void cleanupPlayer(ServerPlayer player) {
        if (player == null) {
            return;
        }
        TrueDreamChunkLoader.untrackPlayer(player);
        DreamSession session = SESSIONS.remove(player.getUUID());
        if (session == null) {
            return;
        }
        if (session.phase == Phase.IMMERSED) {
            LAST_WAKE_TICK.put(player.getUUID(), player.serverLevel().getGameTime());
            restoreBody(player, session, !player.hasDisconnected());
        } else if (session.phase == Phase.DROWSY) {
            sendAwake(player, false);
        }
    }

    private static void tickServer(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (DreamLoopManager.tick(player)) continue;
            tickPlayer(player);
        }
        SESSIONS.keySet().removeIf(id -> server.getPlayerList().getPlayer(id) == null);
    }

    private static void tickPlayer(ServerPlayer player) {
        MobEffectInstance effect = player.getEffect(ModEffects.TRUE_DREAM);
        if (effect == null || !player.isAlive() || player.isSpectator()) {
            cleanupPlayer(player);
            return;
        }

        DreamSession session = SESSIONS.get(player.getUUID());
        int maxAllowed = (session != null && session.singleEpisode)
                ? TrueDreamPolicy.MAX_DREAM_DURATION_TICKS + 20
                : TrueDreamPolicy.MAX_DREAM_DURATION_TICKS;

        // 隐藏客户端药水图标与剩余时间，并强制任何方式授予的梦境持续上限不超过 90 秒。
        if (effect.showIcon() || effect.isVisible() || effect.isInfiniteDuration()
                || effect.getDuration() > maxAllowed) {
            int capped = effect.isInfiniteDuration()
                    ? maxAllowed
                    : Math.min(effect.getDuration(), maxAllowed);
            int amp = effect.getAmplifier();
            removeTrueDreamSilently(player);
            effect = new MobEffectInstance(ModEffects.TRUE_DREAM, capped, amp, true, false, false);
            player.addEffect(effect);
        }

        if (session == null) {
            session = new DreamSession();
            session.dimension = player.level().dimension();
            session.amplifier = effect.getAmplifier();
            session.remainingTicks = TrueDreamPolicy.initialDelayTicks(
                    effect.getDuration(), effect.getAmplifier(), player.getRandom().nextInt());
            SESSIONS.put(player.getUUID(), session);
            return;
        }
        session.amplifier = effect.getAmplifier();

        switch (session.phase) {
            case IDLE -> tickIdle(player, session, effect);
            case DROWSY -> tickDrowsy(player, session, effect);
            case IMMERSED -> tickImmersed(player, session);
        }
    }

    private static void tickIdle(ServerPlayer player, DreamSession session, MobEffectInstance effect) {
        if (normalDreamCoolingDown(player) || ModEffects.isInAnyDomain(player)) {
            return;
        }
        if (player.isSleeping() || SleepingBagManager.isSleeping(player.getUUID())) {
            session.remainingTicks = Math.min(session.remainingTicks, 20);
        }
        session.remainingTicks--;
        if (session.remainingTicks <= 0) {
            int rem = effect.getDuration();
            if (rem > 0 && rem < 60) {
                session.remainingTicks = 40;
                return;
            }
            session.phase = Phase.DROWSY;
            session.dimension = player.level().dimension();
            session.seed = player.getRandom().nextLong();
            session.remainingTicks = TrueDreamPolicy.drowsyDurationTicks(rem);
            ServerPlayNetworking.send(player, new TrueDreamStateS2CPacket(
                    player.getUUID(),
                    TrueDreamPolicy.STAGE_DROWSY,
                    player.getYRot(),
                    session.remainingTicks,
                    session.seed,
                    false,
                    0.0D,
                    0.0D,
                    0.0D
            ));
        }
    }

    private static void tickDrowsy(ServerPlayer player, DreamSession session, MobEffectInstance effect) {
        if (ModEffects.isInAnyDomain(player) || player.level().dimension() != session.dimension
                || (player.isNoGravity() && !SleepingBagManager.isSleeping(player.getUUID()))) {
            session.phase = Phase.IDLE;
            session.remainingTicks = 60;
            sendAwake(player, false);
            return;
        }
        if (player.hurtTime > 0) {
            session.phase = Phase.IDLE;
            session.remainingTicks = 120;
            sendAwake(player, false);
            return;
        }
        session.remainingTicks--;
        if (session.remainingTicks <= 0) {
            int dreamTicks = TrueDreamPolicy.immersedDurationTicks(
                    effect.getDuration(), effect.getAmplifier(), player.getRandom().nextInt());
            BedSpot bed = findNearbyFreeBed(player.serverLevel(), player, 2);
            enterImmersedWithBed(player, session, bed, player.position(), dreamTicks, false);
        }
    }

    private static void enterImmersedWithBed(ServerPlayer player, DreamSession session, @Nullable BedSpot bed,
                                             Vec3 startViewPos, int dreamTicks, boolean seamlessStart) {
        if (SleepingBagManager.isSleeping(player.getUUID())) {
            SleepingBagManager.stopSleeping(player, null);
        }
        if (player.isSleeping()) {
            player.stopSleeping();
        }
        if (player.getVehicle() != null) {
            player.stopRiding();
        }

        session.phase = Phase.IMMERSED;
        session.dimension = player.level().dimension();
        session.remainingTicks = Math.min(dreamTicks, TrueDreamPolicy.MAX_DREAM_DURATION_TICKS);
        session.wakePos = startViewPos;
        session.wasNoGravity = player.isNoGravity();
        session.shatteringSent = false;
        session.addedEffects.clear();

        if (bed != null) {
            session.usedBed = true;
            session.liePos = bed.liePos();
            session.lockedYaw = bed.yaw();
        } else {
            session.usedBed = false;
            session.liePos = player.position();
            session.lockedYaw = player.getYRot();
        }

        // 不调用原版 startSleeping，避免客户端弹 InBedChatScreen 锁死视角。
        player.setNoGravity(true);
        player.setDeltaMovement(Vec3.ZERO);
        player.fallDistance = 0.0F;
        if (player.position().distanceToSqr(session.liePos) > 0.01D) {
            player.teleportTo(player.serverLevel(), session.liePos.x, session.liePos.y, session.liePos.z,
                    RELATIVE_ROTATION, 0.0F, 0.0F);
        }
        applyLyingPose(player, session.lockedYaw);

        int effectDur = session.remainingTicks + 40;
        for (Holder<MobEffect> holder : IMMERSED_ISOLATION_EFFECTS) {
            if (!player.hasEffect(holder)) {
                player.addEffect(new MobEffectInstance(holder, effectDur, 0, true, false, false));
                session.addedEffects.add(holder);
            }
        }

        TrueDreamChunkLoader.updateFocus(player.serverLevel(), player,
                new net.minecraft.world.level.ChunkPos(BlockPos.containing(startViewPos)));

        // 向做梦者本人发送完整入梦起点（不含总剩余时间，只携带必要状态）。
        ServerPlayNetworking.send(player, new TrueDreamStateS2CPacket(
                player.getUUID(),
                TrueDreamPolicy.STAGE_IMMERSED,
                session.lockedYaw,
                0,
                session.seed,
                seamlessStart,
                startViewPos.x,
                startViewPos.y,
                startViewPos.z
        ));

        // 向旁观者同步外界躺卧姿态。
        TrueDreamStateS2CPacket observerPacket = new TrueDreamStateS2CPacket(
                player.getUUID(),
                TrueDreamPolicy.STAGE_IMMERSED,
                session.lockedYaw,
                0,
                session.seed,
                false,
                session.liePos.x,
                session.liePos.y,
                session.liePos.z
        );
        for (ServerPlayer viewer : player.serverLevel().players()) {
            if (viewer != player) {
                ServerPlayNetworking.send(viewer, observerPacket);
            }
        }
    }

    private static void tickImmersed(ServerPlayer player, DreamSession session) {
        if (player.level().dimension() != session.dimension
                || ModEffects.isInAnyDomain(player)
                || player.getVehicle() != null
                || player.position().distanceToSqr(session.liePos) > TELEPORT_AWAY_DISTANCE_SQR) {
            wakeToIdle(player, session);
            return;
        }

        player.setNoGravity(true);
        player.setDeltaMovement(Vec3.ZERO);
        player.fallDistance = 0.0F;
        if (player.position().distanceToSqr(session.liePos) > SNAP_DISTANCE_SQR) {
            player.teleportTo(player.serverLevel(), session.liePos.x, session.liePos.y, session.liePos.z,
                    RELATIVE_ROTATION, 0.0F, 0.0F);
        }
        applyLyingPose(player, session.lockedYaw);

        session.remainingTicks--;
        if (!session.shatteringSent && session.remainingTicks <= TrueDreamPolicy.SHATTER_PHASE_TICKS) {
            session.shatteringSent = true;
            ServerPlayNetworking.send(player, new TrueDreamStateS2CPacket(
                    player.getUUID(),
                    TrueDreamPolicy.STAGE_SHATTERING,
                    session.lockedYaw,
                    Math.max(15, session.remainingTicks),
                    session.seed,
                    false,
                    0.0D,
                    0.0D,
                    0.0D
            ));
        }

        if (session.remainingTicks <= 0) {
            wakeToIdle(player, session);
            return;
        }
        if (session.remainingTicks % TrueDreamPolicy.REBROADCAST_INTERVAL_TICKS == 0) {
            broadcastToLevel(player.serverLevel(), new TrueDreamStateS2CPacket(
                    player.getUUID(),
                    TrueDreamPolicy.STAGE_IMMERSED,
                    session.lockedYaw,
                    0,
                    session.seed,
                    false,
                    session.liePos.x,
                    session.liePos.y,
                    session.liePos.z
            ));
        }
    }

    private static void wakeToIdle(ServerPlayer player, DreamSession session) {
        TrueDreamChunkLoader.untrackPlayer(player);
        restoreBody(player, session, true);
        LAST_WAKE_TICK.put(player.getUUID(), player.serverLevel().getGameTime());
        if (session.singleEpisode) {
            SESSIONS.remove(player.getUUID());
            removeTrueDreamSilently(player);
            return;
        }
        session.phase = Phase.IDLE;
        session.shatteringSent = false;
        // 由上次醒来的时间统一控制间隔，避免叠加随机等待。
        session.remainingTicks = 1;
    }

    private static void restoreBody(ServerPlayer player, DreamSession session, boolean broadcastToAll) {
        player.setNoGravity(session.wasNoGravity);
        player.setPose(Pose.STANDING);
        player.refreshDimensions();
        if (player.level().dimension() == session.dimension
                && player.position().distanceToSqr(session.liePos) <= BED_RETURN_DISTANCE_SQR) {
            ServerLevel level = player.serverLevel();
            Vec3 target = session.wakePos;
            if (!canWakeAt(player, target)) {
                BlockPos head = BlockPos.containing(session.liePos);
                BlockState state = level.getBlockState(head);
                target = session.usedBed && state.getBlock() instanceof BedBlock
                        ? BedBlock.findStandUpPosition(player.getType(), level, head, state.getValue(BedBlock.FACING),
                                player.getYRot()).filter(pos -> canWakeAt(player, pos)).orElse(null) : null;
                if (target == null) {
                    for (BlockPos pos : BlockPos.withinManhattan(BlockPos.containing(session.wakePos), 2, 1, 2)) {
                        Vec3 candidate = Vec3.atBottomCenterOf(pos);
                        if (canWakeAt(player, candidate)) {
                            target = candidate;
                            break;
                        }
                    }
                }
            }
            if (target != null && player.position().distanceToSqr(target) > 1.0E-6D) {
                player.teleportTo(level, target.x, target.y, target.z, RELATIVE_ROTATION, 0.0F, 0.0F);
            }
        }
        for (Holder<MobEffect> added : session.addedEffects) {
            player.removeEffect(added);
        }
        session.addedEffects.clear();
        sendAwake(player, broadcastToAll);
    }

    static boolean canWakeAt(ServerPlayer player, Vec3 target) {
        ServerLevel level = player.serverLevel();
        AABB box = player.getDimensions(Pose.STANDING).makeBoundingBox(target);
        return level.hasChunkAt(BlockPos.containing(target)) && level.getWorldBorder().isWithinBounds(box)
                && level.noCollision(player, box) && !level.noBlockCollision(player, box.move(0, -0.08, 0));
    }

    private static void sendAwake(ServerPlayer player, boolean broadcastToAll) {
        TrueDreamStateS2CPacket packet = new TrueDreamStateS2CPacket(
                player.getUUID(), TrueDreamPolicy.STAGE_AWAKE, 0.0F, 0, 0L, false, 0.0D, 0.0D, 0.0D);
        if (broadcastToAll) {
            broadcastToLevel(player.serverLevel(), packet);
        } else {
            ServerPlayNetworking.send(player, packet);
        }
    }

    private static void broadcastToLevel(ServerLevel level, TrueDreamStateS2CPacket packet) {
        for (ServerPlayer viewer : level.players()) {
            ServerPlayNetworking.send(viewer, packet);
        }
    }

    private static void applyLyingPose(ServerPlayer player, float lockedYaw) {
        player.setPose(Pose.SLEEPING);
        player.setYBodyRot(lockedYaw);
        player.yBodyRotO = lockedYaw;
        player.setYHeadRot(lockedYaw);
        player.yHeadRotO = lockedYaw;
        player.refreshDimensions();
    }

    private record BedSpot(Vec3 liePos, float yaw) {
    }

    private static @Nullable BedSpot inspectBedAt(ServerLevel level, BlockPos pos, UUID selfId) {
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof BedBlock)) {
            return null;
        }
        Direction facing = state.getValue(BedBlock.FACING);
        BlockPos headPos = state.getValue(BedBlock.PART) == BedPart.HEAD
                ? pos.immutable()
                : pos.relative(facing);
        BlockState headState = level.getBlockState(headPos);
        if (!(headState.getBlock() instanceof BedBlock)
                || headState.getValue(BedBlock.PART) != BedPart.HEAD
                || headState.getValue(BedBlock.OCCUPIED)) {
            return null;
        }
        // 对齐原版 LivingEntity.setPosToBed，渲染器再根据朝向将脚移向床尾。
        Vec3 liePos = Vec3.atBottomCenterOf(headPos).add(0.0D, 0.6875D, 0.0D);
        if (isBedOccupiedBySleeper(level, liePos, selfId)) {
            return null;
        }
        return new BedSpot(liePos, TrueDreamPolicy.bedSleepYaw(headState.getValue(BedBlock.FACING)));
    }

    private static @Nullable BedSpot findNearbyFreeBed(ServerLevel level, ServerPlayer self, int radius) {
        BlockPos center = self.blockPosition();
        BedSpot best = null;
        double bestDistSqr = Double.MAX_VALUE;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

        for (int dx = -radius; dx <= radius; dx++) {
            for (int dy = -1; dy <= 2; dy++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    cursor.set(center.getX() + dx, center.getY() + dy, center.getZ() + dz);
                    BedSpot spot = inspectBedAt(level, cursor, self.getUUID());
                    if (spot == null) {
                        continue;
                    }
                    double distSqr = spot.liePos().distanceToSqr(self.position());
                    if (distSqr < bestDistSqr) {
                        bestDistSqr = distSqr;
                        best = spot;
                    }
                }
            }
        }
        return best;
    }

    private static boolean isBedOccupiedBySleeper(ServerLevel level, Vec3 liePos, UUID selfId) {
        for (ServerPlayer other : level.players()) {
            if (other.getUUID().equals(selfId)) {
                continue;
            }
            if ((other.isSleeping() || isLying(other)) && other.position().distanceToSqr(liePos) < 0.81D) {
                return true;
            }
        }
        return false;
    }
}
