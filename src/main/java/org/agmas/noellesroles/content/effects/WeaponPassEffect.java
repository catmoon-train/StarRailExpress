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

package org.agmas.noellesroles.content.effects;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.init.ModEffects;

/**
 * 武器通行证：按药水等级临时授予「可使用特殊原版武器 / 弓弩 / 三叉戟」的资格。
 *
 * <ul>
 * <li>1 级（amplifier 0）：可使用特殊原版武器（Dream 系列、武士刀、骑兵矛、烟花弩、自定义特殊原版物品），
 * 并对其它玩家的虚拟血量造成伤害与击杀</li>
 * <li>2 级（amplifier 1）：在 1 级基础上追加弓 / 弩</li>
 * <li>3 级（amplifier 2 及以上）：在 2 级基础上追加三叉戟（忠诚投掷与激流冲刺）</li>
 * </ul>
 *
 * <p>效果本身不做任何 tick 逻辑，只在各个武器判定入口被读取；判定与职业开关（
 * {@code SRERole#canUseSpVanillaWeapon} / {@code canKillWithBowAndCrossbow} / {@code canKillWithTrident}）
 * 取「或」的关系：职业本身已有该资格时效果不再额外生效，没有资格的普通职业则获得对应资格。
 */
public class WeaponPassEffect extends SimpleMobEffect {

    /** 药水最高等级（3 级）。 */
    public static final int MAX_LEVEL = 3;

    public WeaponPassEffect() {
        super(MobEffectCategory.BENEFICIAL, 0xF2C14E);
    }

    /**
     * 武器通行证等级：0 表示未持有该效果，1~3 表示对应等级。
     */
    public static int level(LivingEntity entity) {
        if (entity == null) {
            return 0;
        }
        MobEffectInstance instance = entity.getEffect(ModEffects.WEAPON_PASS);
        if (instance == null) {
            return 0;
        }
        return Mth.clamp(instance.getAmplifier() + 1, 1, MAX_LEVEL);
    }

    /**
     * 是否可使用「特殊原版武器」：职业开关，或武器通行证 1 级及以上。
     */
    public static boolean canUseSpecialVanillaWeapon(LivingEntity entity) {
        SRERole role = roleOf(entity);
        if (role != null && role.canUseSpVanillaWeapon()) {
            return true;
        }
        return level(entity) >= 1;
    }

    /**
     * 是否可用弓 / 弩击杀：职业开关，或武器通行证 2 级及以上。
     */
    public static boolean canKillWithBowAndCrossbow(LivingEntity entity) {
        SRERole role = roleOf(entity);
        if (role != null && role.canKillWithBowAndCrossbow()) {
            return true;
        }
        return level(entity) >= 2;
    }

    /**
     * 是否可用三叉戟击杀：职业开关，或武器通行证 3 级。
     */
    public static boolean canKillWithTrident(LivingEntity entity) {
        SRERole role = roleOf(entity);
        if (role != null && role.canKillWithTrident()) {
            return true;
        }
        return level(entity) >= MAX_LEVEL;
    }

    /** 取玩家当前职业，未开局 / 无职业 / 不是玩家时返回 {@code null}。 */
    private static SRERole roleOf(LivingEntity entity) {
        if (!(entity instanceof Player player) || player.level() == null) {
            return null;
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        return gameWorld == null ? null : gameWorld.getRole(player);
    }
}
