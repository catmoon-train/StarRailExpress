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

package org.agmas.noellesroles.mixin.client.entity;

import net.minecraft.world.entity.animal.Panda;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * 为客户端自建的熊猫伪装实体按游戏 tick 推进坐姿插值（{@code sitAmount}）。
 *
 * <p>伪装用的熊猫从未进入世界，Level 不会替它 tick；而直接调用 {@link Panda#tick()}
 * 会连带动到进食逻辑（见 PandaDisguiseRenderer 注释），所以这里只取「推进坐姿插值」这一小步。
 */
@Mixin(Panda.class)
public interface PandaSitAmountInvoker {

    @Invoker("updateSitAmount")
    void noellesroles$updateSitAmount();
}
