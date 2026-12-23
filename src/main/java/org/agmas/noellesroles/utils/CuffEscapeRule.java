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

package org.agmas.noellesroles.utils;

import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import net.minecraft.world.entity.player.Player;

/**
 * 手铐挣脱速度规则。
 *
 * <p>处于疯魔（Psycho）状态的玩家挣脱手铐速度提高 75%：每秒耐久消耗期望为
 * {@code 1 × 1.75 = 1.75}。手铐耐久按整数结算，因此采用「1、2、2、2」的
 * 每四秒循环，四秒合计 7 点，平均正好是 1.75 点/秒。</p>
 */
public final class CuffEscapeRule {
    /** 疯魔状态下挣脱手铐的速度倍率。 */
    public static final double PSYCHO_ESCAPE_MULTIPLIER = 1.75D;

    private CuffEscapeRule() {
    }

    public static boolean isPsycho(Player player) {
        if (player == null) {
            return false;
        }
        SREPlayerPsychoComponent psycho = SREPlayerPsychoComponent.KEY.get(player);
        return psycho != null && psycho.getPsychoTicks() > 0;
    }

    /**
     * 每秒结算时应当消耗的手铐耐久点。
     *
     * @param player   挣脱手铐的玩家
     * @param gameTime 当前世界 gameTime（与每秒结算的 20 tick 周期对齐）
     * @return 本次应消耗的耐久点
     */
    public static int durabilityDamagePerSecond(Player player, long gameTime) {
        if (!isPsycho(player)) {
            return 1;
        }
        // 每四秒消耗 1、2、2、2 = 7 点，即 1.75 点/秒（+75%）。
        return (Math.floorDiv(gameTime, 20L) % 4L == 0L) ? 1 : 2;
    }
}
