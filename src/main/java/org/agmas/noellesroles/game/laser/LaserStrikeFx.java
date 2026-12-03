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

package org.agmas.noellesroles.game.laser;

import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;

/**
 * 激光轰击用到的「自定义形状粒子」id。
 *
 * <p>服务端只发 id + 原点 + 时长 + 参数（一个包），形状全部由客户端
 * （{@code org.agmas.noellesroles.client.fx.LaserStrikeClientFx}）在本地摆点生成，
 * 所以这里只放 id，不引用任何客户端类。
 */
public final class LaserStrikeFx {

    /** 即将落下的预警光圈（参数：半径）。 */
    public static final ResourceLocation WARNING = Noellesroles.id("laser_strike_warning");

    /** 激光柱 + 落点冲击（参数：半径）。 */
    public static final ResourceLocation BEAM = Noellesroles.id("laser_strike_beam");

    private LaserStrikeFx() {
    }
}
