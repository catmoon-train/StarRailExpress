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

package io.wifi.starrailexpress.backpack;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.UUID;

/**
 * 自定义阵营卡的「每日个人职业随机池」：按 <b>世界日 + 玩家 UUID</b> 派生的唯一种子，从
 * 当前可进入分配池的职业里抽 {@value #DEFAULT_SIZE} 个，一天一刷新。
 *
 * <h2>为什么不带 Minecraft 类型</h2>
 * 这里只处理职业 ID 字符串与种子，不引用注册表、配置或任何运行期状态：
 * <ul>
 * <li>同一个玩家同一天无论重启多少次、换多少张图，拿到的池子都一样（可复现、可测试）；</li>
 * <li>不同玩家同一天拿到的池子不同（种子含 UUID），不会所有人抢同一批职业；</li>
 * <li>池子只是<b>候选</b>，真正能不能分到该职业仍由本局职业池与地图 / 启用限制裁决，
 * 见 {@link FactionCardForcing}。</li>
 * </ul>
 *
 * <p>
 * 「日」的口径与每日任务一致：{@code epochMs / 86_400_000}（UTC 日界）。
 */
public final class CustomCardRolePool {

    /** 每日池容量。 */
    public static final int DEFAULT_SIZE = 30;

    /** 每日池容量上限（与服务端配置和指令参数的取值范围一致）。 */
    public static final int MAX_SIZE = 200;

    /** 一日毫秒数，用于把墙钟时间折算成「日序号」。 */
    public static final long DAY_MS = 86_400_000L;

    private CustomCardRolePool() {
    }

    /** 墙钟时间 → 日序号（与每日任务同口径）。 */
    public static long dayIndex(long epochMs) {
        return Math.floorDiv(epochMs, DAY_MS);
    }

    /**
     * 单个玩家某一天的池子种子：UUID 高低位混合日序号，再用 SplitMix64 打散，
     * 相邻两天的种子不会线性相邻。
     */
    public static long seedFor(UUID player, long dayIndex) {
        long mixed = (player == null ? 0L : player.getMostSignificantBits())
                ^ Long.rotateLeft(player == null ? 0L : player.getLeastSignificantBits(), 17)
                ^ (dayIndex * 0x9E3779B97F4A7C15L);
        return splitMix64(mixed);
    }

    /** SplitMix64 终混，保证低位也有足够熵（{@link Random} 只用低位种子时尤其重要）。 */
    private static long splitMix64(long value) {
        long z = value + 0x9E3779B97F4A7C15L;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    /**
     * 生成个人每日池。
     *
     * @param player     玩家 UUID（为 null 时等同于全零 UUID，仅用于兜底）
     * @param dayIndex   日序号，见 {@link #dayIndex(long)}
     * @param candidates 候选职业 ID（顺序不影响结果）
     * @param size       池容量；非正数时退回 {@value #DEFAULT_SIZE}
     * @return 抽中的职业 ID（去重、稳定顺序）；候选不足时原样返回全部候选
     */
    public static List<String> build(UUID player, long dayIndex, Collection<String> candidates, int size) {
        if (candidates == null || candidates.isEmpty()) {
            return List.of();
        }
        // 先排序：调用方传进来的集合可能是 HashMap 的 values，顺序不稳定会让同一天出现不同池子
        List<String> ordered = new ArrayList<>(candidates.size());
        for (String role : candidates) {
            if (role != null && !role.isBlank()) {
                ordered.add(role);
            }
        }
        if (ordered.isEmpty()) {
            return List.of();
        }
        ordered.sort(Comparator.naturalOrder());
        // 去重后仍要排序，避免重复项占位影响洗牌结果
        List<String> unique = new ArrayList<>(ordered.size());
        String previous = null;
        for (String role : ordered) {
            if (!role.equals(previous)) {
                unique.add(role);
                previous = role;
            }
        }

        int want = Math.min(size <= 0 ? DEFAULT_SIZE : size, unique.size());
        // Random(long) 只用种子的低位做初混，这里传入已经充分打散的种子
        Random random = new Random(seedFor(player, dayIndex));
        shuffle(unique, random);
        return List.copyOf(unique.subList(0, want));
    }

    /** 与 {@link java.util.Collections#shuffle(List, Random)} 同算法的原地洗牌。 */
    private static void shuffle(List<String> list, Random random) {
        for (int i = list.size(); i > 1; i--) {
            int j = random.nextInt(i);
            String tmp = list.get(i - 1);
            list.set(i - 1, list.get(j));
            list.set(j, tmp);
        }
    }
}
