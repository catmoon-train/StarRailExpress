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

package io.wifi.starrailexpress.content.vote.client;

import io.wifi.starrailexpress.content.vote.RolePoolVote;

import io.wifi.starrailexpress.content.vote.VoteOption;
import io.wifi.starrailexpress.content.vote.network.VoteSyncS2CPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.*;

public class ClientVoteCache {
    private static boolean active;
    private static Component title = Component.empty();
    private static List<VoteOption> options = new ArrayList<>();
    private static long endTick;
    private static boolean showResults;
    private static Map<Integer, Integer> results = Map.of();
    private static int totalVotes;
    private static boolean allowReVote;
    private static int maxSelectCount = 1;
    private static String typeId = "";
    private static long lastSubmitAt;

    public static void updateFromPacket(VoteSyncS2CPacket packet) {
        active = packet.active();
        if (packet.active()) {
            title = packet.title();
            if (packet.hasOptions()) {
                options = new ArrayList<>(packet.options());
            }
            endTick = packet.endTick();
            showResults = packet.showResults();
            results = packet.results();
            totalVotes = packet.totalVotes();
            allowReVote = packet.allowReVote();
            maxSelectCount = packet.maxSelectCount();
            typeId = packet.typeId();
        } else {
            active = false;
            typeId = "";
        }

        if (!packet.active()) {
            // 投票会话结束，重置本地状态
            hasVoted = false;
            pendingIndices.clear();
            selectedIndices.clear();
        } else if (packet.totalVotes() > 0) {
            // 会话仍在，但服务端已经有票：自己发过包就认为已确认，避免界面一直停在“待确认”
            pendingIndices.clear();
        }
    }

    public static void clientTick() {
        if (active) {
            if (Minecraft.getInstance().level == null) {
                active = false;
                return;
            }
            if (endTick == -1) {
                active = false;
                return;
            }
            long currentTick = Minecraft.getInstance().level.getGameTime();
            if (currentTick > endTick + 30) { // 延迟1.5s
                clear();
            }
        }
    }

    public static boolean isActive() {
        return active;
    }

    public static boolean canReOpen() {
        return active;
    }

    public static Component getTitle() {
        return title;
    }

    public static List<VoteOption> getOptions() {
        return options;
    }

    public static boolean isShowResults() {
        return showResults;
    }

    public static Map<Integer, Integer> getResults() {
        return results;
    }

    public static int getTotalVotes() {
        return totalVotes;
    }

    public static boolean isAllowReVote() {
        return allowReVote;
    }

    public static int getMaxSelectCount() {
        return maxSelectCount;
    }

    public static String getTypeId() {
        return typeId;
    }

    /** 当前投票是否为"模式投票"（地图投票前的游戏模式投票）。 */
    public static boolean isGameModeVote() {
        return active && "game_mode".equals(typeId);
    }

    /** 当前投票是否为"职业池投票"（地图投票前的那一步）。 */
    public static boolean isRolePoolVote() {
        return active && RolePoolVote.TYPE_ID.equals(typeId);
    }

    public static int getRemainingSeconds() {
        if (endTick == -1)
            return -1;
        if (Minecraft.getInstance().level == null)
            return 0;
        long currentTick = Minecraft.getInstance().level.getGameTime();
        long remainingTicks = endTick - (int) currentTick;
        long seconds = remainingTicks / 20;
        return (int) Math.max(0, seconds);
    }

    // 新增：客户端本地投票状态
    private static boolean hasVoted = false;
    /** 已发出投票包、还没等到服务端确认的选项下标（点一下即投时的“待确认”状态）。 */
    private static final Set<Integer> pendingIndices = new LinkedHashSet<>();
    private static final Set<Integer> selectedIndices = new LinkedHashSet<>();

    // 新增 getter
    public static boolean hasVoted() {
        return hasVoted;
    }

    public static Set<Integer> getSelectedIndices() {
        return Collections.unmodifiableSet(selectedIndices);
    }

    // 新增 setter（仅供 VoteScreen 调用）
    public static void onVoteSubmitted(Collection<Integer> indices) {
        hasVoted = true;
        selectedIndices.clear();
        selectedIndices.addAll(indices);
    }

    /** 是否已发出投票包、正在等服务端确认。 */
    public static boolean isSubmitPending() {
        return !pendingIndices.isEmpty();
    }

    /** 待确认的选项下标：界面用它回显“已投出、等确认”。 */
    public static Set<Integer> getPendingIndices() {
        return Collections.unmodifiableSet(pendingIndices);
    }

    /** 距上一次发出投票包是否已超过最短间隔（防止同一次点击重复发包）。 */
    public static boolean canSubmitNow(long nowMillis) {
        return nowMillis - lastSubmitAt >= 120L;
    }

    /** 记录一次投票包已发出：进入待确认态，服务端确认后会落到 {@link #onVoteSubmitted()}。 */
    public static void onSubmitSent(Collection<Integer> indices, long nowMillis) {
        lastSubmitAt = nowMillis;
        pendingIndices.clear();
        pendingIndices.addAll(indices);
    }

    /** 服务端确认投票后调用：清掉待确认态。 */
    public static void onConfirmed() {
        pendingIndices.clear();
    }

    public static void clear() {
        active = false;
        typeId = "";
        pendingIndices.clear();
        selectedIndices.clear();
    }
}
