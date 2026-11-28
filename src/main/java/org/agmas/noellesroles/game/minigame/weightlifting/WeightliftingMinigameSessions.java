/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package org.agmas.noellesroles.game.minigame.weightlifting;

import io.wifi.starrailexpress.cca.SREPlayerTaskComponent;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.content.block.scene.WeightliftingBenchBlock;
import org.agmas.noellesroles.init.ModSceneBlocks;
import org.agmas.noellesroles.packet.OpenWeightliftingMinigameS2CPacket;
import org.agmas.noellesroles.packet.WeightliftingPoseS2CPacket;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 举重小游戏服务端会话管理：
 * <ul>
 *     <li>单台举重器材同时仅允许一名玩家使用。</li>
 *     <li>进入时让玩家以躺姿（{@link Pose#SLEEPING}）躺在卧推凳上。</li>
 *     <li>完成任务、关闭界面、按 Shift、死亡、断线或方块被破坏时立刻起身并释放占用。</li>
 * </ul>
 */
public final class WeightliftingMinigameSessions {
    private static final long MIN_COMPLETION_MS = 4500L;
    private static final double MAX_DISTANCE_SQR = 49.0D; // 7 blocks

    private record Session(
            BlockPos benchPos,
            Vec3 liePos,
            float lieYaw,
            Vec3 returnPos,
            long startedAtMs) {
    }

    private static final Map<UUID, Session> SESSIONS = new ConcurrentHashMap<>();
    private static final Map<BlockPos, UUID> OCCUPIED_BENCHES = new ConcurrentHashMap<>();
    private static final Set<UUID> CLIENT_LYING_PLAYERS = ConcurrentHashMap.newKeySet();
    private static volatile boolean eventsRegistered = false;

    private WeightliftingMinigameSessions() {
    }

    public static void registerEvents() {
        if (eventsRegistered) {
            return;
        }
        eventsRegistered = true;

        ServerTickEvents.END_SERVER_TICK.register(WeightliftingMinigameSessions::tickSessions);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            ServerPlayer player = handler.player;
            if (player != null) {
                exit(player, false);
            }
        });
    }

    public static boolean isLying(Player player) {
        if (player == null) {
            return false;
        }
        if (player.level().isClientSide) {
            return CLIENT_LYING_PLAYERS.contains(player.getUUID());
        }
        return SESSIONS.containsKey(player.getUUID());
    }

    public static void setClientLying(UUID playerId, boolean lying) {
        if (lying) {
            CLIENT_LYING_PLAYERS.add(playerId);
        } else {
            CLIENT_LYING_PLAYERS.remove(playerId);
        }
    }

    public static void open(ServerPlayer player, BlockPos anchorPos) {
        if (player == null || player.isSpectator() || !player.isAlive()) {
            return;
        }
        BlockPos immutableAnchor = anchorPos.immutable();
        ServerLevel level = player.serverLevel();
        BlockState state = level.getBlockState(immutableAnchor);
        if (!state.is(ModSceneBlocks.WEIGHTLIFTING_BENCH)) {
            return;
        }

        // 检查该举重器材是否已被其他玩家占用
        UUID currentOccupant = OCCUPIED_BENCHES.get(immutableAnchor);
        if (currentOccupant != null && !currentOccupant.equals(player.getUUID())) {
            ServerPlayer occupantPlayer = level.getServer().getPlayerList().getPlayer(currentOccupant);
            if (occupantPlayer != null && occupantPlayer.isAlive() && !occupantPlayer.isSpectator()
                    && SESSIONS.containsKey(currentOccupant)) {
                player.displayClientMessage(
                        Component.translatable("message.noellesroles.weightlifting.occupied")
                                .withStyle(ChatFormatting.RED),
                        true);
                return;
            }
            // 清理失效占用
            OCCUPIED_BENCHES.remove(immutableAnchor, currentOccupant);
            SESSIONS.remove(currentOccupant);
        }

        // 若该玩家之前占用了另一台举重器材，先释放旧会话
        Session previous = SESSIONS.get(player.getUUID());
        if (previous != null && !previous.benchPos().equals(immutableAnchor)) {
            exit(player, false);
        }

        Direction facing = state.getValue(WeightliftingBenchBlock.FACING);
        Direction towardFoot = facing.getOpposite();
        // Pose.SLEEPING 渲染以实体坐标为脚部、身体沿 (yBodyRot + 90°) 方向延伸约 1.7 格：
        // 将实体放在 FOOT 端靠外处，并令 lieYaw = facing.getCounterClockWise().toYRot()，
        // 使玩家脚在卧推凳尾端、身体平躺于红色软垫正中、头部正好位于 HEAD 端杠铃正下方。
        Vec3 liePos = new Vec3(
                immutableAnchor.getX() + 0.5D + towardFoot.getStepX() * 1.15D,
                immutableAnchor.getY() + 0.5625D,
                immutableAnchor.getZ() + 0.5D + towardFoot.getStepZ() * 1.15D);
        float lieYaw = facing.getCounterClockWise().toYRot();
        Vec3 returnPos = previous != null ? previous.returnPos() : player.position();

        Session session = new Session(immutableAnchor, liePos, lieYaw, returnPos, System.currentTimeMillis());
        SESSIONS.put(player.getUUID(), session);
        OCCUPIED_BENCHES.put(immutableAnchor, player.getUUID());

        // 让玩家以躺姿平躺在举重凳上
        player.stopRiding();
        player.setDeltaMovement(Vec3.ZERO);
        player.fallDistance = 0.0F;
        player.teleportTo(level, liePos.x, liePos.y, liePos.z, lieYaw, -55.0F);
        player.setYBodyRot(lieYaw);
        player.setYHeadRot(lieYaw);
        player.setPose(Pose.SLEEPING);
        player.refreshDimensions();
        broadcastPose(level, player.getUUID(), true);

        boolean hasExerciseTask = hasActiveExerciseTask(player);
        ServerPlayNetworking.send(player, new OpenWeightliftingMinigameS2CPacket(immutableAnchor, hasExerciseTask));
    }

    public static void handleExit(ServerPlayer player, BlockPos benchPos) {
        if (player == null) {
            return;
        }
        Session session = SESSIONS.get(player.getUUID());
        if (session == null) {
            return;
        }
        if (benchPos != null && !session.benchPos().equals(benchPos)) {
            return;
        }
        exit(player, true);
    }

    public static void handleComplete(ServerPlayer player, BlockPos benchPos) {
        if (player == null || player.isSpectator() || benchPos == null) {
            return;
        }
        Session session = SESSIONS.get(player.getUUID());
        if (session == null) {
            return;
        }
        if (!session.benchPos().equals(benchPos)) {
            return;
        }
        long elapsed = System.currentTimeMillis() - session.startedAtMs();
        if (elapsed < MIN_COMPLETION_MS) {
            return;
        }
        ServerLevel level = player.serverLevel();
        if (!level.getBlockState(benchPos).is(ModSceneBlocks.WEIGHTLIFTING_BENCH)) {
            exit(player, true);
            return;
        }
        if (player.distanceToSqr(benchPos.getX() + 0.5D, benchPos.getY() + 0.5D, benchPos.getZ() + 0.5D) > MAX_DISTANCE_SQR) {
            exit(player, true);
            return;
        }

        boolean completedTask = false;
        var taskComponent = SREPlayerTaskComponent.KEY.get(player);
        if (taskComponent != null && taskComponent.tasks.get(SREPlayerTaskComponent.Task.EXERCISE) instanceof SREPlayerTaskComponent.ExerciseTask exerciseTask) {
            if (exerciseTask.timer > 0) {
                exerciseTask.timer = 0;
                completedTask = true;
            }
        }

        // 完成后立即起身并释放器材
        exit(player, true);

        level.playSound(null, benchPos, SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.7F, 1.15F);
        level.sendParticles(ParticleTypes.HAPPY_VILLAGER,
                benchPos.getX() + 0.5D, benchPos.getY() + 1.1D, benchPos.getZ() + 0.5D,
                12, 0.4D, 0.3D, 0.4D, 0.02D);
        player.displayClientMessage(
                Component.translatable(completedTask
                        ? "message.noellesroles.weightlifting.task_complete"
                        : "message.noellesroles.weightlifting.practice_complete")
                        .withStyle(ChatFormatting.GREEN),
                true);
    }

    public static void releaseBench(ServerLevel level, BlockPos anchorPos) {
        if (level == null || anchorPos == null) {
            return;
        }
        UUID occupantId = OCCUPIED_BENCHES.remove(anchorPos);
        if (occupantId == null) {
            return;
        }
        ServerPlayer player = level.getServer().getPlayerList().getPlayer(occupantId);
        if (player != null) {
            exit(player, true);
        } else {
            SESSIONS.remove(occupantId);
            broadcastPose(level, occupantId, false);
        }
    }

    private static void exit(ServerPlayer player, boolean standUp) {
        UUID uuid = player.getUUID();
        Session session = SESSIONS.remove(uuid);
        if (session != null) {
            OCCUPIED_BENCHES.remove(session.benchPos(), uuid);
        }
        ServerLevel level = player.serverLevel();
        player.setPose(Pose.STANDING);
        player.refreshDimensions();
        broadcastPose(level, uuid, false);

        if (standUp && session != null && player.isAlive() && !player.isSpectator()) {
            Vec3 ret = session.returnPos();
            if (ret.distanceToSqr(session.liePos()) <= 25.0D) {
                player.teleportTo(level, ret.x, ret.y, ret.z, player.getYRot(), 0.0F);
            }
        }
    }

    private static void tickSessions(MinecraftServer server) {
        if (SESSIONS.isEmpty()) {
            return;
        }
        List<UUID> snapshot = new ArrayList<>(SESSIONS.keySet());
        for (UUID uuid : snapshot) {
            Session session = SESSIONS.get(uuid);
            if (session == null) {
                continue;
            }
            ServerPlayer player = server.getPlayerList().getPlayer(uuid);
            if (player == null) {
                SESSIONS.remove(uuid);
                OCCUPIED_BENCHES.remove(session.benchPos(), uuid);
                continue;
            }
            ServerLevel level = player.serverLevel();
            if (!player.isAlive()
                    || player.isSpectator()
                    || player.isShiftKeyDown()
                    || !level.getBlockState(session.benchPos()).is(ModSceneBlocks.WEIGHTLIFTING_BENCH)) {
                exit(player, true);
                continue;
            }
            // 维持玩家平躺在举重凳上
            player.setDeltaMovement(Vec3.ZERO);
            player.fallDistance = 0.0F;
            player.setYBodyRot(session.lieYaw());
            if (player.position().distanceToSqr(session.liePos()) > 0.04D) {
                player.teleportTo(level, session.liePos().x, session.liePos().y, session.liePos().z,
                        session.lieYaw(), player.getXRot());
            }
            if (player.getPose() != Pose.SLEEPING) {
                player.setPose(Pose.SLEEPING);
            }
        }
    }

    private static void broadcastPose(ServerLevel level, UUID playerId, boolean lying) {
        WeightliftingPoseS2CPacket packet = new WeightliftingPoseS2CPacket(playerId, lying);
        for (ServerPlayer viewer : level.players()) {
            ServerPlayNetworking.send(viewer, packet);
        }
    }

    private static boolean hasActiveExerciseTask(ServerPlayer player) {
        var taskComponent = SREPlayerTaskComponent.KEY.get(player);
        if (taskComponent == null) {
            return false;
        }
        return taskComponent.tasks.get(SREPlayerTaskComponent.Task.EXERCISE) instanceof SREPlayerTaskComponent.ExerciseTask et
                && et.timer > 0;
    }
}
