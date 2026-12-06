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

package org.agmas.noellesroles.content.item;

import io.wifi.starrailexpress.content.item.ChargeableThrowableItem;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.content.entity.ChlorineBombEntity;
import org.agmas.noellesroles.init.ModEntities;

/**
 * 氯气弹物品
 * - 按住右键拉栓蓄力，松手投掷，蓄得越久扔得越远
 * - 落地时对半径3格内的玩家造成中毒效果
 * - 落地时播放FIRE_EXTINGUISH（火熄灭）声音
 */
public class ChlorineBombItem extends ChargeableThrowableItem {

    public ChlorineBombItem(Properties settings) {
        super(settings);
    }

    @Override
    protected float getFullChargeSpeed(ItemStack stack, LivingEntity user) {
        return 0.5F;
    }

    @Override
    protected void onThrow(Level world, LivingEntity user, ItemStack stack, float velocity) {
        ChlorineBombEntity chlorineBomb = new ChlorineBombEntity(ModEntities.CHLORINE_BOMB, world);
        chlorineBomb.setOwner(user);
        chlorineBomb.setPosRaw(user.getX(), user.getEyeY() - 0.1, user.getZ());
        chlorineBomb.shootFromRotation(user, user.getXRot(), user.getYRot(), 0.0F, velocity, 1.0F);
        world.addFreshEntity(chlorineBomb);
    }
}
