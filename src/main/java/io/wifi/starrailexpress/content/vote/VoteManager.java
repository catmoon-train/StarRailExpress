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

package io.wifi.starrailexpress.content.vote;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.content.vote.VoteOption.ItemOption;
import io.wifi.starrailexpress.content.vote.VoteOption.PlayerOption;
import io.wifi.starrailexpress.content.vote.VoteOption.TextOption;
import io.wifi.starrailexpress.content.vote.network.VoteSyncS2CPacket;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.Collectors;

public class VoteManager {

    @Nullable
    private static VoteSession currentSession;
    private static MinecraftServer server;
    private static long lastSyncTick = 0;
    private static boolean optionsSent = false;
    private static final List<Consumer<VoteSession>> endCallbacks = new ArrayList<>();

    public static void init(MinecraftServer server) {
        VoteManager.server = server;
    }

    public static void addEndCallback(Consumer<VoteSession> callback) {
        endCallbacks.add(callback);
    }

    public static void registerEvents() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, joinedServer) -> {
            VoteSession session = getCurrentSession();
            // isAllowedToVote 在不限制参与者时恒为 true；用 getTargetPlayers() 判空会漏掉「无目标」的投票
            if (session != null && !session.isEnded()
                    && session.isAllowedToVote(handler.getPlayer().getUUID())) {
                ServerPlayNetworking.send(handler.getPlayer(), VoteSyncS2CPacket.fullSync(session));
            }
        });
    }

    public static VoteBuilder builder(Component title) {
        return new VoteBuilder(title);
    }

    // 内部使用，支持传入 maxSelectCount
    @Nullable
    static VoteSession startVote(Component title,
            List<VoteOption> options,
            int durationTicks,
            boolean allowReVote,
            boolean showResults,
            int syncIntervalTicks,
            @Nullable Predicate<VoteSession> customEnd,
            @Nullable Set<UUID> targetPlayers,
            Consumer<VoteSession> callback,
            int maxSelectCount,
            String typeId) {
        if (currentSession != null && !currentSession.isEnded())
            return null;
        clear(); // 清除之前的结束回调等
        if (callback != null)
            addEndCallback(callback);
        return startVote(title, options, durationTicks, allowReVote, showResults, syncIntervalTicks, customEnd,
                targetPlayers, maxSelectCount, typeId);
    }

    @Nullable
    static VoteSession startVote(Component title,
            List<VoteOption> options,
            int durationTicks,
            boolean allowReVote,
            boolean showResults,
            int syncIntervalTicks,
            @Nullable Predicate<VoteSession> customEnd,
            @Nullable Set<UUID> targetPlayers,
            int maxSelectCount,
            String typeId) {
        if (currentSession != null && !currentSession.isEnded())
            return null;
        if (currentSession != null && currentSession.isEnded())
            clear();
        io.wifi.starrailexpress.settlement.SettlementManager.stopAll(server);
        VoteSession session = new VoteSession(title, options, showResults, syncIntervalTicks,
                durationTicks, customEnd, allowReVote, targetPlayers, maxSelectCount, typeId);
        optionsSent = false;
        session.start(server.overworld().getGameTime());
        currentSession = session;
        broadcastUpdate();
        return session;
    }

    /**
     * 只读查看当前会话：<b>不会</b>触发「到点结束 / 派发结束回调」的逻辑。
     *
     * <p>
     * 给「当前是否正在跑某类投票」这类查询用（例如
     * {@link io.wifi.starrailexpress.content.vote.RolePoolVote#isRunning()}），
     * 避免查询动作本身把投票提前结束掉。
     */
    @Nullable
    public static VoteSession peekSession() {
        return currentSession == null || currentSession.isEnded() ? null : currentSession;
    }

    @Nullable
    public static VoteSession getCurrentSession() {
        if (server == null) {
            return null;
        }
        VoteSession ending = currentSession;
        if (ending != null && !ending.isEnded() && ending.shouldEnd(server.overworld().getGameTime())) {
            ending.markEnded();
            broadcastEnd();
            // 结束回调里可能立刻开启下一段投票（模式投票 → 职业池投票 → 地图投票）：
            // 这里只能清掉「自己」这个会话，不能把回调里新建的会话一起清掉，
            // 否则新会话会变成没人 tick、没人同步的孤儿（客户端界面卡住、投票直接消失）。
            fireEndCallbacks(ending);
            if (currentSession == ending) {
                currentSession = null;
                optionsSent = false;
            }
            return null;
        }
        if (currentSession != null && currentSession.isEnded()) {
            currentSession = null;
            optionsSent = false;
            return null;
        }
        return currentSession;
    }

    public static void stopCurrentVote() {
        VoteSession stopping = currentSession;
        if (stopping == null || stopping.isEnded()) {
            return;
        }
        stopping.markEnded();
        broadcastEnd();
        fireEndCallbacks(stopping);
        if (currentSession == stopping) {
            currentSession = null;
            optionsSent = false;
        }
    }

    public static boolean pauseCurrentVote() {
        if (currentSession == null || currentSession.isEnded() || currentSession.isPaused())
            return false;
        currentSession.pause();
        broadcastUpdate();
        return true;
    }

    public static boolean resumeCurrentVote() {
        if (currentSession == null || currentSession.isEnded() || !currentSession.isPaused())
            return false;
        currentSession.resume(server.getTickCount());
        broadcastUpdate();
        return true;
    }

    public static void clear() {
        if (currentSession != null) {
            currentSession.reset(server.overworld().getGameTime());
            broadcastEnd();
            currentSession = null;
            optionsSent = false;
        }
        endCallbacks.clear();
    }

    public static void handleVoteCast(ServerPlayer player, List<Integer> optionIndices) {
        VoteSession session = getCurrentSession();
        if (session == null || session.isEnded())
            return;
        if (!session.isAllowedToVote(player.getUUID())) {
            player.displayClientMessage(Component.translatable("vote.not_allowed").withStyle(ChatFormatting.RED), true);
            return;
        }
        if (session.castVote(player.getUUID(), optionIndices)) {
            if (session.isShowResults())
                broadcastUpdate();
            if (!session.isEnded() && session.shouldEnd(server.overworld().getGameTime())) {
                session.markEnded();
                broadcastEnd();
                // 与 getCurrentSession 同理：回调里可能直接开下一段投票，不能无条件清空。
                fireEndCallbacks(session);
                if (currentSession == session) {
                    currentSession = null;
                    optionsSent = false;
                }
            }
            // 可拼接选项名称
            StringBuilder names = new StringBuilder();
            for (int idx : optionIndices) {
                if (idx >= 0 && idx < session.getOptions().size()) {
                    names.append(session.getOptions().get(idx).display().getString()).append(" ");
                }
            }
            player.displayClientMessage(Component.translatable("vote.cast_success", names.toString().trim()), true);
            io.wifi.starrailexpress.progression.ProgressionDataManager.onCastVote(player);
        } else {
            player.displayClientMessage(Component.translatable("vote.already_voted"), true);
        }
    }

    public static void onServerTick() {
        VoteSession session = getCurrentSession();
        if (session == null || session.isEnded())
            return;
        long tick = server.overworld().getGameTime();
        if (session.isShowResults() && session.getSyncIntervalTicks() > 0
                && tick - lastSyncTick >= session.getSyncIntervalTicks()) {
            broadcastUpdate();
            lastSyncTick = tick;
        }
    }

    public static int getServerTick() {
        return server == null ? 0 : server.getTickCount();
    }

    public static String getStatusString() {
        if (currentSession == null || currentSession.isEnded())
            return "idle";
        if (currentSession.isPaused())
            return "paused";
        return "active";
    }

    public static boolean isStatus(String status) {
        return getStatusString().equals(status);
    }

    // 用于 VoteSession.pause() 中计算剩余 tick
    public static long getCurrentTick() {
        return server == null ? 0 : server.overworld().getGameTime();
    }

    private static void fireEndCallbacks(VoteSession session) {
        // 复制一份再遍历：结束回调里可能立刻开启下一段投票（→ startVote → clear() 清空 endCallbacks），
        // 直接遍历原表会抛 ConcurrentModificationException，把后面的回调全部跳过。
        for (Consumer<VoteSession> c : List.copyOf(endCallbacks)) {
            try {
                c.accept(session);
            } catch (Exception e) {
                SRE.LOGGER.error("Error in vote end callback", e);
            }
        }
    }

    private static void broadcastUpdate() {
        if (currentSession == null || server == null || currentSession.isEnded())
            return;
        VoteSyncS2CPacket packet;
        if (!optionsSent) {
            packet = VoteSyncS2CPacket.fullSync(currentSession);
            optionsSent = true;
        } else {
            packet = VoteSyncS2CPacket.update(currentSession);
        }
        VoteSession session = currentSession;
        for (ServerLevel level : server.getAllLevels()) {
            for (ServerPlayer player : level.players()) {
                // 用 isAllowedToVote 判断：没有指定目标玩家的投票（职业池 / 模式 / 地图前那几步）
                // 必须广播给所有人。曾按 getTargetPlayers().contains(...) 判断，
                // 而它在「不限制参与者」时返回空集合，结果谁都收不到包，界面一片空白。
                if (session.isAllowedToVote(player.getUUID())) {
                    ServerPlayNetworking.send(player, packet);
                }
            }
        }
    }

    private static void broadcastEnd() {
        if (server == null)
            return;
        VoteSyncS2CPacket packet = VoteSyncS2CPacket.end();
        VoteSession session = currentSession;
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (session == null || session.isAllowedToVote(player.getUUID())) {
                ServerPlayNetworking.send(player, packet);
            }
        }
    }

    // ═══════════════════════════════════════════════════════
    // 投票构建器
    // ═══════════════════════════════════════════════════════
    public static class VoteBuilder {
        private final Component title;
        private final List<VoteOption> options = new ArrayList<>();
        private int durationTicks = 20 * 30;
        private boolean allowReVote = false;
        private boolean showResults = false;
        private Consumer<VoteSession> callbackConsumer = null;
        private int syncIntervalTicks = 0;
        private Predicate<VoteSession> customEnd = null;
        private int autoIdCounter = 0;
        private Set<UUID> targetPlayers = null;
        private int maxSelectCount = 1; // 默认单选
        private String typeId = "";

        VoteBuilder(Component title) {
            this.title = title;
        }

        public VoteBuilder callback(Consumer<VoteSession> consumer) {
            this.callbackConsumer = consumer;
            return this;
        }

        public VoteBuilder addOption(VoteOption option) {
            if (option.resultId().isEmpty()) {
                option = wrapWithResultId(option, "autoid:" + autoIdCounter++);
            }
            options.add(option);
            return this;
        }

        public VoteBuilder addOption(VoteOption option, @Nullable String resultId) {
            String id = resultId != null ? resultId : String.valueOf(autoIdCounter++);
            options.add(wrapWithResultId(option, id));
            return this;
        }

        private VoteOption wrapWithResultId(VoteOption original, String id) {
            if (original instanceof TextOption t)
                return new TextOption(t.text(), t.typeId(), id, t.description());
            if (original instanceof ItemOption i)
                return new ItemOption(i.stack(), id, i.description());
            if (original instanceof PlayerOption p)
                return new PlayerOption(p.display(), p.uuid(), id, p.description());
            return original;
        }

        public VoteBuilder duration(int ticks) {
            this.durationTicks = ticks;
            return this;
        }

        public VoteBuilder allowReVote(boolean allow) {
            this.allowReVote = allow;
            return this;
        }

        public VoteBuilder showResults(boolean show) {
            this.showResults = show;
            return this;
        }

        public VoteBuilder syncInterval(int ticks) {
            this.syncIntervalTicks = ticks;
            return this;
        }

        public VoteBuilder endCondition(Predicate<VoteSession> condition) {
            this.customEnd = condition;
            return this;
        }

        public VoteBuilder targetPlayers(Collection<ServerPlayer> players) {
            this.targetPlayers = players.stream().map(ServerPlayer::getUUID).collect(Collectors.toSet());
            return this;
        }

        public VoteBuilder targetPlayerUUIDs(Set<UUID> uuids) {
            this.targetPlayers = uuids;
            return this;
        }

        /** 批量添加选项 */
        public VoteBuilder options(List<VoteOption> opts) {
            for (VoteOption opt : opts) this.addOption(opt);
            return this;
        }

        /** 设置多选模式，maxCount 必须 >=1，大于1时启用多选 */
        public VoteBuilder maxSelect(int maxCount) {
            this.maxSelectCount = Math.max(1, maxCount);
            return this;
        }

        public VoteBuilder type(String typeId) {
            this.typeId = typeId == null ? "" : typeId;
            return this;
        }

        @Nullable
        public VoteSession start() {
            return VoteManager.startVote(title, options, durationTicks,
                    allowReVote, showResults, syncIntervalTicks, customEnd, targetPlayers,
                    callbackConsumer, maxSelectCount, typeId);
        }
    }
}
