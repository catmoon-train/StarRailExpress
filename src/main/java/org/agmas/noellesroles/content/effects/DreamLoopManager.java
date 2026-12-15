package org.agmas.noellesroles.content.effects;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.modifier.NRModifiers;
import org.agmas.noellesroles.packet.TrueDreamActionC2SPacket;
import org.agmas.noellesroles.packet.TrueDreamStateS2CPacket;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static org.agmas.noellesroles.content.effects.TrueDreamPolicy.*;

/** 死亡已在主游戏中结算。循环内只推进个人梦境，不生成尸体、不重复触发死亡事件。 */
public final class DreamLoopManager {
    private static final Map<UUID, Session> SESSIONS = new ConcurrentHashMap<>();
    private static final Direction[] SIDES = {Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST};

    private DreamLoopManager() {}

    private static final class Session {
        final ServerLevel level;
        final boolean dead;
        final Vec3 origin;
        UUID pursuer;
        int remaining;
        boolean hunting;
        boolean pendingOrb;
        Vec3 light;
        Vec3 feet;
        int token;
        int move = -1;
        int orbTicks;
        int lastChunkTick;

        Session(ServerPlayer player, boolean dead) {
            level = player.serverLevel();
            this.dead = dead;
            origin = player.position();
        }
    }

    public static boolean active(ServerPlayer player) {
        return active(player.getUUID());
    }

    public static boolean active(UUID playerId) {
        Session session = SESSIONS.get(playerId);
        return session != null && session.dead;
    }

    static void onDeath(ServerPlayer player, @Nullable net.minecraft.world.entity.player.Player killer) {
        if (!player.isSpectator() || !SREGameWorldComponent.KEY.get(player.level()).isRunning()
                || !RoleUtils.isPlayerTheModifier(player, NRModifiers.DREAMER) || active(player)) return;
        TrueDreamManager.endEpisode(player);
        Session session = new Session(player, true);
        // 无击杀者时也固定一个身份，避免每次假醒都换人。
        session.pursuer = killer == null ? UUID.randomUUID() : killer.getUUID();
        SESSIONS.put(player.getUUID(), session);
        player.setCamera(player);
        begin(player, session);
    }

    private static void begin(ServerPlayer player, Session session) {
        session.remaining = 700 + player.getRandom().nextInt(501);
        session.hunting = false;
        session.light = null;
        session.move = -1;
        Vec3 start = bedExit(player, session.origin);
        session.feet = start;
        TrueDreamChunkLoader.updateFocus(session.level, player, new ChunkPos(BlockPos.containing(start)));
        ServerPlayNetworking.send(player, new TrueDreamStateS2CPacket(player.getUUID(), STAGE_LOOP, player.getYRot(),
                session.remaining, player.getRandom().nextLong(), false, start.x, start.y, start.z, session.pursuer));
    }

    private static Vec3 bedExit(ServerPlayer player, Vec3 fallback) {
        Vec3 room = GameUtils.getPlayerRoomSpawnPos(player);
        ServerLevel level = player.serverLevel();
        for (Vec3 center : new Vec3[]{room, fallback}) {
            if (center == null || !level.hasChunkAt(BlockPos.containing(center))) continue;
            for (BlockPos pos : BlockPos.withinManhattan(BlockPos.containing(center), 6, 2, 6)) {
                if (!level.hasChunkAt(pos)) continue;
                var state = level.getBlockState(pos);
                if (!(state.getBlock() instanceof BedBlock) || state.getValue(BedBlock.PART) != BedPart.HEAD) continue;
                var exit = BedBlock.findStandUpPosition(player.getType(), level, pos, state.getValue(BedBlock.FACING),
                        player.getYRot()).filter(p -> standable(player, p));
                if (exit.isPresent()) return exit.get();
            }
        }
        if (room != null && standable(player, room)) return room;
        if (standable(player, fallback)) return fallback;
        for (BlockPos pos : BlockPos.withinManhattan(BlockPos.containing(fallback), 3, 2, 3)) {
            Vec3 candidate = Vec3.atBottomCenterOf(pos);
            if (standable(player, candidate)) return candidate;
        }
        return fallback;
    }

    private static boolean standable(ServerPlayer player, Vec3 pos) {
        var level = player.serverLevel();
        AABB box = player.getDimensions(Pose.STANDING).makeBoundingBox(pos);
        return level.hasChunkAt(BlockPos.containing(pos)) && level.getWorldBorder().isWithinBounds(box)
                && level.noBlockCollision(null, box) && !level.noBlockCollision(null, box.move(0, -0.08, 0));
    }

    static boolean tick(ServerPlayer player) {
        Session session = SESSIONS.get(player.getUUID());
        if (session == null) return false;
        if (session.level != player.serverLevel() || (session.dead && !SREGameWorldComponent.KEY.get(player.level()).isRunning())
                || !player.isAlive() || (session.dead && !player.isSpectator())) {
            finish(player);
            return false;
        }
        if (!session.dead && (!TrueDreamManager.isImmersed(player) || player.isSpectator())) {
            SESSIONS.remove(player.getUUID());
            return false;
        }
        if (session.light != null) {
            advanceOrb(player, session);
            return session.dead;
        }
        if (!session.dead) return false;
        if (session.pendingOrb && !session.hunting && session.remaining % 40 == 0 && spawnOrb(player)) return true;
        if (--session.remaining <= 0) {
            if (!session.hunting) {
                session.hunting = true;
                session.remaining = HUNT_TICKS;
                send(player, STAGE_HUNT, HUNT_TICKS, 0, Vec3.ZERO);
            } else {
                boolean rolled = orbAfterDeath(player.getRandom().nextInt(100));
                session.pendingOrb |= rolled;
                begin(player, session);
            }
        }
        return true;
    }

    public static boolean spawnOrb(ServerPlayer player) {
        boolean dead = active(player);
        if (!dead && !TrueDreamManager.isImmersed(player)) return false;
        Session session = SESSIONS.get(player.getUUID());
        if (session == null) session = new Session(player, false);
        if (session.light != null || session.level != player.serverLevel() || dead != player.isSpectator()) return false;
        Vec3 start = dead && standable(player, session.feet) ? session.feet : bedExit(player, session.origin);
        if (!standable(player, start)) return false;
        // 光团只出现在一段完整且无障碍的平地上。场景由服务端固定，不接受客户端落点。
        Vec3 best = null;
        double farthest = 0;
        for (Direction side : SIDES) {
            for (int i = 1; i <= 24; i++) {
                Vec3 spot = start.relative(side, i * 0.25D);
                if (!standable(player, spot)) break;
                if (i >= 6 && i > farthest) {
                    farthest = i;
                    best = spot;
                }
            }
        }
        if (best == null) return false;
        session.pendingOrb = false;
        session.feet = start;
        session.light = best;
        session.orbTicks = ORB_TICKS;
        session.move = -1;
        session.token = player.getRandom().nextInt();
        session.hunting = false;
        session.remaining = 400;
        SESSIONS.put(player.getUUID(), session);
        TrueDreamChunkLoader.updateFocus(session.level, player, new ChunkPos(BlockPos.containing(start)));
        send(player, STAGE_ORB, ORB_TICKS, session.token, best);
        send(player, STAGE_ORB_POSITION, ORB_TICKS, session.token, start);
        return true;
    }

    static boolean handle(ServerPlayer player, TrueDreamActionC2SPacket packet) {
        Session session = SESSIONS.get(player.getUUID());
        if (session == null) return false;
        if (session.light != null) {
            if (packet.action() == TrueDreamActionC2SPacket.ACTION_ORB_MOVE && packet.chunkZ() == session.token
                    && packet.chunkX() >= 0 && packet.chunkX() < 360) session.move = packet.chunkX();
            return true;
        }
        if (!session.dead) return false;
        if (packet.action() == TrueDreamActionC2SPacket.ACTION_REPORT_CHUNK && player.isSpectator()
                && player.tickCount - session.lastChunkTick >= 5) {
            session.lastChunkTick = player.tickCount;
            TrueDreamChunkLoader.updateFocus(player.serverLevel(), player, new ChunkPos(packet.chunkX(), packet.chunkZ()));
        }
        return true;
    }

    private static void advanceOrb(ServerPlayer player, Session session) {
        int move = session.move;
        session.move = -1;
        if (--session.orbTicks <= 0 || !standable(player, session.light)) {
            session.light = null;
            send(player, STAGE_ORB_END, 0, 0, session.feet);
            if (!session.dead) SESSIONS.remove(player.getUUID());
            return;
        }
        if (move < 0) return;
        Vec3 delta = Vec3.directionFromRotation(0, move).scale(ORB_STEP);
        Vec3 next = session.feet.add(delta);
        AABB sweep = player.getDimensions(Pose.STANDING).makeBoundingBox(session.feet).expandTowards(delta);
        if (next.distanceToSqr(session.light) > 100 || !standable(player, next)
                || !session.level.noBlockCollision(null, sweep)) return;
        session.feet = next;
        send(player, STAGE_ORB_POSITION, session.orbTicks, session.token, next);
        if (next.distanceToSqr(session.light) > 0.65D * 0.65D) return;
        if (!session.dead) {
            wake(player);
            return;
        }
        if (!player.isSpectator() || !TrueDreamManager.canWakeAt(player, next)) return;
        session.light = null;
        GameUtils.revivePlayer(player, next.x, next.y, next.z);
        if (!player.isSpectator()) finish(player);
        else send(player, STAGE_ORB_END, 0, 0, next);
    }

    public static boolean wake(ServerPlayer player) {
        if (active(player)) {
            finish(player);
            if (player.isSpectator()) {
                io.wifi.starrailexpress.game.PendingDeathVoiceManager.completeSpectatorVoice(player);
            }
            return true;
        }
        if (!TrueDreamManager.isImmersed(player) && !player.hasEffect(org.agmas.noellesroles.init.ModEffects.TRUE_DREAM)) return false;
        SESSIONS.remove(player.getUUID());
        TrueDreamManager.endEpisode(player);
        send(player, STAGE_RELEASE, 0, 0, Vec3.ZERO);
        return true;
    }

    private static void send(ServerPlayer player, byte stage, int ticks, long seed, Vec3 pos) {
        ServerPlayNetworking.send(player, new TrueDreamStateS2CPacket(player.getUUID(), stage, player.getYRot(),
                ticks, seed, false, pos.x, pos.y, pos.z));
    }

    private static void finish(ServerPlayer player) {
        if (SESSIONS.remove(player.getUUID()) == null) return;
        TrueDreamChunkLoader.untrackPlayer(player);
        if (!player.hasDisconnected()) send(player, STAGE_RELEASE, 0, 0, Vec3.ZERO);
    }

    static void disconnect(ServerPlayer player) {
        SESSIONS.remove(player.getUUID());
    }

    static void unload(ServerLevel level) {
        for (ServerPlayer player : level.players()) finish(player);
    }

    static void clear(@Nullable MinecraftServer server) {
        if (server != null) for (ServerPlayer player : server.getPlayerList().getPlayers()) finish(player);
        SESSIONS.clear();
    }
}
