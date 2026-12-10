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

package io.wifi.starrailexpress.network.traffic;

/**
 * 流量消息的优先级，用于 {@link TrafficBudgetGuard} 在带宽吃紧时分级降级。
 *
 * <p>分级的原则是「先丢不影响玩法的，再丢影响观感的，游戏状态类永不丢」：
 * <ul>
 *   <li>{@link #P0_GAMEPLAY} —— 决定玩法结果的消息（角色分配、胜负、关键状态变更）。
 *       任何情况下都不允许被带宽策略拦下。</li>
 *   <li>{@link #P1_INFORMATION} —— 重要但可延后/可合并的消息（属性同步、外观同步、语音效果同步）。
 *       超预算时降频，但仍然送达。</li>
 *   <li>{@link #P2_DECORATIVE} —— 纯装饰性消息（粒子、进度条、地图重置百分比、状态栏装饰）。
 *       超预算时最先被暂停。</li>
 * </ul>
 */
public enum TrafficPriority {

    /** 游戏状态：永不丢弃。 */
    P0_GAMEPLAY(0),
    /** 重要信息：超预算时降频，不丢弃。 */
    P1_INFORMATION(1),
    /** 装饰性消息：超预算时优先暂停。 */
    P2_DECORATIVE(2);

    private final int level;

    TrafficPriority(int level) {
        this.level = level;
    }

    /** 数值越大越容易被降级。 */
    public int level() {
        return level;
    }

    /**
     * 数字越大越先被降级，用于排序与阈值比较。
     */
    public static int maxLevel(TrafficPriority a, TrafficPriority b) {
        if (a == null) {
            return b == null ? 0 : b.level;
        }
        if (b == null) {
            return a.level;
        }
        return Math.max(a.level, b.level);
    }
}
