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

import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.game.roles.special.variant_loose_end.VariantLooseEndRole;

/**
 * 手铐挣脱速度规则。
 *
 * <p>亡命徒（含变种亡命徒）挣脱手铐速度提高 125%：每秒耐久消耗期望为
 * {@code 1 × 2.25 = 2.25}（每四秒循环「2、2、2、3」，合计 9 点）。</p>
 * <p>处于疯魔（Psycho）状态的玩家挣脱手铐速度提高 75%：每秒耐久消耗期望为
 * {@code 1 × 1.75 = 1.75}（每四秒循环「1、2、2、2」，合计 7 点）。</p>
 */
public final class CuffEscapeRule {
    /** 亡命徒状态下挣脱手铐的速度倍率（+125%）。 */
    public static final double LOOSE_END_ESCAPE_MULTIPLIER = 2.25D;
    /** 疯魔状态下挣脱手铐的速度倍率（+75%）。 */
    public static final double PSYCHO_ESCAPE_MULTIPLIER = 1.75D;

    private CuffEscapeRule() {
    }

    public static boolean isLooseEnd(Player player) {
        if (player == null || player.level() == null) {
            return false;
        }
        return RoleUtils.isPlayerTheJob(player, TMMRoles.LOOSE_END)
                || VariantLooseEndRole.isVariant(player);
    }

    public static boolean isPsycho(Player player) {
        if (player == null) {
            return false;
        }
        SREPlayerPsychoComponent psycho = SREPlayerPsychoComponent.KEY.get(player);
        return psycho != null && psycho.getPsychoTicks() > 0;
    }

    /**
     * 按确定性周期计算指定秒数索引应消耗的手铐耐久点。
     */
    public static int durabilityDamageForSecond(double multiplier, long secondIndex) {
        if (multiplier <= 1.0D) {
            return 1;
        }
        if (Double.compare(multiplier, LOOSE_END_ESCAPE_MULTIPLIER) == 0) {
            // 每四秒消耗 2、2、2、3 = 9 点，即 2.25 点/秒（+125%）。
            return Math.floorMod(secondIndex, 4L) == 3L ? 3 : 2;
        }
        if (Double.compare(multiplier, PSYCHO_ESCAPE_MULTIPLIER) == 0) {
            // 每四秒消耗 1、2、2、2 = 7 点，即 1.75 点/秒（+75%）。
            return Math.floorMod(secondIndex, 4L) == 0L ? 1 : 2;
        }
        long next = (long) Math.floor((secondIndex + 1L) * multiplier);
        long prev = (long) Math.floor(secondIndex * multiplier);
        return (int) Math.max(1L, next - prev);
    }

    /**
     * 每秒结算时应当消耗的手铐耐久点。
     *
     * @param player   挣脱手铐的玩家
     * @param gameTime 当前世界 gameTime（与每秒结算的 20 tick 周期对齐）
     * @return 本次应消耗的耐久点
     */
    public static int durabilityDamagePerSecond(Player player, long gameTime) {
        long secondIndex = Math.floorDiv(gameTime, 20L);
        if (isLooseEnd(player)) {
            return durabilityDamageForSecond(LOOSE_END_ESCAPE_MULTIPLIER, secondIndex);
        }
        if (isPsycho(player)) {
            return durabilityDamageForSecond(PSYCHO_ESCAPE_MULTIPLIER, secondIndex);
        }
        return durabilityDamageForSecond(1.0D, secondIndex);
    }
}
