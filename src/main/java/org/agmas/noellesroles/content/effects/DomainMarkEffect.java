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

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;

/**
 * 领域标记的进入 / 退出钩子。
 *
 * <p>进入领域时立刻暂停反重力（药水与方块两条路径都清掉并记住原状态），
 * 离开领域时若进入前确实有反重力则立刻恢复。具体状态保存在
 * {@link GravityFlipDomainHandler}，本类只负责挂到效果生命周期上。
 */
public class DomainMarkEffect extends SimpleMobEffect {

    public DomainMarkEffect() {
        super(MobEffectCategory.NEUTRAL, 0x9B59B6);
    }

    @Override
    public void onEffectStarted(LivingEntity entity, int amplifier) {
        if (entity instanceof ServerPlayer player) {
            GravityFlipDomainHandler.onDomainEntered(player);
        }
    }

    @Override
    public void onEffectEnded(ServerPlayer player) {
        GravityFlipDomainHandler.onDomainExited(player);
    }
}
