package org.agmas.noellesroles.game.roles.neutral.director;

import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.content.item.FilmItem;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.utils.ReplayEventLog;
import org.agmas.noellesroles.utils.RoleUtils;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * 导演「录像机」录制会话管理器（服务端）。
 * <p>
 * 录像机右键启动后录制 {@link #RECORD_DURATION_TICKS}（20 秒），
 * 期间「以使用者为锥顶点、前方 {@link #CONE_RANGE} 格锥形范围内」发生的、
 * 属于导演可记录死因（{@link DirectorWeaponType}）的死亡会被记录，并给予使用者一张对应死因的胶片。
 * 录制结束后录像机进入 {@link #COOLDOWN_SECONDS}（60 秒）的原版物品冷却。
 */
public final class DirectorRecorderManager {

    /** 录制时长（tick）：20 秒。 */
    public static final int RECORD_DURATION_TICKS = 20 * 20;
    /** 录制结束后的物品冷却（秒）：60 秒。 */
    public static final int COOLDOWN_SECONDS = 60;
    /** 锥形范围的前方距离（格）。 */
    public static final double CONE_RANGE = 10.0D;
    /** 锥形半角（度）。 */
    public static final double CONE_HALF_ANGLE_DEG = 45.0D;
    /** 锥形判定用的余弦阈值。 */
    public static final double CONE_COS = Math.cos(Math.toRadians(CONE_HALF_ANGLE_DEG));

    private static final Map<UUID, Session> SESSIONS = new HashMap<>();

    private static final class Session {
        final UUID ownerUuid;
        final long endTick;
        int recorded;

        Session(UUID ownerUuid, long endTick) {
            this.ownerUuid = ownerUuid;
            this.endTick = endTick;
        }
    }

    private DirectorRecorderManager() {
    }

    /** 当前是否正在录制。 */
    public static boolean isRecording(ServerPlayer player) {
        return player != null && SESSIONS.containsKey(player.getUUID());
    }

    /**
     * 启动一次录制。
     *
     * @return 是否成功启动（正在录制或冷却中会返回 false）
     */
    public static boolean startRecording(ServerPlayer player) {
        if (player == null || !(player.level() instanceof ServerLevel level)) {
            return false;
        }
        if (!GameUtils.isPlayerAliveAndSurvival(player)) {
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.director.recorder_dead")
                            .withStyle(ChatFormatting.RED),
                    true);
            return false;
        }
        if (player.getCooldowns().isOnCooldown(ModItems.RECORDER)) {
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.director.recorder_cooling")
                            .withStyle(ChatFormatting.RED),
                    true);
            return false;
        }
        if (isRecording(player)) {
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.director.recorder_busy")
                            .withStyle(ChatFormatting.RED),
                    true);
            return false;
        }
        SESSIONS.put(player.getUUID(), new Session(player.getUUID(), level.getGameTime() + RECORD_DURATION_TICKS));
        org.agmas.noellesroles.content.item.RecorderItem.playShutterSound(player);
        player.displayClientMessage(
                Component.translatable("message.noellesroles.director.recorder_started",
                        RECORD_DURATION_TICKS / 20)
                        .withStyle(ChatFormatting.GOLD),
                true);
        return true;
    }

    /**
     * 世界逐 tick：录制到期后给录像机挂上原版物品冷却。
     */
    public static void tickWorld(ServerLevel level) {
        if (level == null || SESSIONS.isEmpty()) {
            return;
        }
        long now = level.getGameTime();
        boolean changed = false;
        Iterator<Map.Entry<UUID, Session>> it = SESSIONS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Session> entry = it.next();
            Session session = entry.getValue();
            if (now < session.endTick) {
                continue;
            }
            it.remove();
            changed = true;
            ServerPlayer owner = level.getServer().getPlayerList().getPlayer(entry.getKey());
            if (owner == null || owner.level() != level) {
                continue;
            }
            owner.getCooldowns().addCooldown(ModItems.RECORDER, COOLDOWN_SECONDS * 20);
            owner.displayClientMessage(
                    Component.translatable("message.noellesroles.director.recorder_finished",
                            session.recorded)
                            .withStyle(ChatFormatting.AQUA),
                    true);
        }
        if (changed) {
            // 录制期间玩家离线时不会有会话残留，这里无需额外处理。
        }
    }

    /**
     * 死亡事件：把「录制范围内、属于导演可记录死因」的死亡记录下来，并给予胶片。
     */
    public static void onPlayerDeath(Player victim, Player killer, ResourceLocation deathReason) {
        if (SESSIONS.isEmpty() || victim == null || deathReason == null) {
            return;
        }
        DirectorWeaponType weapon = DirectorWeaponType.fromDeathReason(deathReason);
        if (weapon == null) {
            return;
        }
        if (!(victim.level() instanceof ServerLevel level)) {
            return;
        }
        Vec3 deathPos = victim.position();
        for (Session session : SESSIONS.values()) {
            ServerPlayer owner = level.getServer().getPlayerList().getPlayer(session.ownerUuid);
            if (owner == null || owner.level() != level || owner.isSpectator()
                    || !GameUtils.isPlayerAliveAndSurvival(owner)) {
                continue;
            }
            if (owner.getUUID().equals(victim.getUUID())) {
                continue;
            }
            if (!inCone(owner, deathPos)) {
                continue;
            }
            session.recorded++;
            ItemStack film = FilmItem.createFor(weapon);
            if (!RoleUtils.insertStackInFreeSlot(owner, film)) {
                owner.drop(film, false);
            }
            // 回放记录：导演用录像机成功记录一次死因
            ReplayEventLog.record("replay.event.director.film_recorded",
                    ReplayEventLog.player(owner), weapon.displayName());
            owner.displayClientMessage(
                    Component.translatable("message.noellesroles.director.recorder_captured",
                            weapon.displayName())
                            .withStyle(ChatFormatting.GOLD),
                    true);
        }
    }

    /**
     * 判断目标点是否位于「以 owner 为锥顶点、前方 CONE_RANGE 格」的锥形范围内。
     */
    public static boolean inCone(ServerPlayer owner, Vec3 target) {
        if (owner == null || target == null) {
            return false;
        }
        Vec3 origin = owner.position();
        double dx = target.x - origin.x;
        double dz = target.z - origin.z;
        double distSq = dx * dx + dz * dz;
        if (distSq > CONE_RANGE * CONE_RANGE) {
            return false;
        }
        if (distSq < 1.0E-6D) {
            return true;
        }
        double yawRad = Math.toRadians(owner.getYRot());
        double forwardX = -Math.sin(yawRad);
        double forwardZ = Math.cos(yawRad);
        double dot = (dx * forwardX + dz * forwardZ) / Math.sqrt(distSq);
        return dot >= CONE_COS;
    }

    /** 清理所有录制会话（开局 / 结算 / 世界卸载）。 */
    public static void clear(ServerLevel level) {
        if (level == null) {
            return;
        }
        SESSIONS.entrySet().removeIf(entry -> {
            ServerPlayer owner = level.getServer().getPlayerList().getPlayer(entry.getKey());
            return owner == null || owner.level() != level;
        });
    }

    /** 清理所有录制会话。 */
    public static void clearAll() {
        SESSIONS.clear();
    }
}
