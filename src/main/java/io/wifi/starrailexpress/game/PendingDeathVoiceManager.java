package io.wifi.starrailexpress.game;

import io.wifi.starrailexpress.compat.TrainVoicePlugin;
import org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 死亡演出期间延迟加入死亡（旁观者）语音频道的服务端协调器。
 *
 * <p>玩家死亡后先暂缓调用 {@link TrainVoicePlugin#addPlayer(UUID)}，等待客户端动画
 * 结束时通过 {@code JoinSpecGroupPayload(true)} 主动加入；若玩家在此期间被复活、
 * 重置或超时（5.5 秒兜底），则取消或补齐加入。
 */
public final class PendingDeathVoiceManager {

    /** 兜底超时 tick（110 ticks = 5.5s，大于客户端 4.2s 动画总长）。 */
    private static final long FALLBACK_DELAY_TICKS = 110L;

    private static final Map<UUID, Long> PENDING_DEADLINES = new ConcurrentHashMap<>();

    private PendingDeathVoiceManager() {
    }

    /** 登记延迟加入死亡语音频道。 */
    public static void deferSpectatorVoice(ServerPlayer player) {
        if (player == null || player.getServer() == null || TrainVoicePlugin.isVoiceChatMissing()
                || PelicanManager.isStashed(player)) {
            return;
        }
        long deadline = player.getServer().getTickCount() + FALLBACK_DELAY_TICKS;
        PENDING_DEADLINES.put(player.getUUID(), deadline);
    }

    /** 动画结束（或客户端主动请求）时正式加入死亡语音频道。 */
    public static void completeSpectatorVoice(ServerPlayer player) {
        if (player == null) {
            return;
        }
        PENDING_DEADLINES.remove(player.getUUID());
        // 被吞玩家是旁观者，但不是死者，不能进死者语音频道。
        if (!TrainVoicePlugin.isVoiceChatMissing() && GameUtils.isPlayerSpectator(player)
                && !PelicanManager.isStashed(player)) {
            TrainVoicePlugin.addPlayer(player.getUUID());
        }
    }

    /** 玩家被复活、重置或局内状态切换时立即取消延迟加入。 */
    public static void cancel(UUID uuid) {
        if (uuid != null) {
            PENDING_DEADLINES.remove(uuid);
        }
    }

    public static void clearAll() {
        PENDING_DEADLINES.clear();
    }

    /** 每服务端 tick 检查兜底超时（例如客户端卡顿或未启用死亡演出时）。 */
    public static void tick(MinecraftServer server) {
        if (server == null || PENDING_DEADLINES.isEmpty()) {
            return;
        }
        long nowTick = server.getTickCount();
        Iterator<Map.Entry<UUID, Long>> it = PENDING_DEADLINES.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Long> entry = it.next();
            if (nowTick < entry.getValue()) {
                continue;
            }
            UUID uuid = entry.getKey();
            it.remove();
            ServerPlayer player = server.getPlayerList().getPlayer(uuid);
            if (player != null && !TrainVoicePlugin.isVoiceChatMissing() && GameUtils.isPlayerSpectator(player)
                    && !PelicanManager.isStashed(player)) {
                TrainVoicePlugin.addPlayer(uuid);
            }
        }
    }
}
