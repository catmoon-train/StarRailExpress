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
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.content.entity.FlareEntity;
import org.agmas.noellesroles.init.ModEntities;

/**
 * 照明弹：按住右键拉栓蓄力，松手投掷，蓄得越久扔得越远；
 * 落地后生成照明弹方块照亮区域，10秒后消失。
 */
public class FlareItem extends ChargeableThrowableItem {

    public FlareItem(Properties properties) {
        super(properties);
    }

    @Override
    protected void playThrowSound(Level world, LivingEntity user) {
        world.playSound(null, user.getX(), user.getY(), user.getZ(), SoundEvents.EGG_THROW,
                SoundSource.NEUTRAL, 0.5F, 0.4F / (world.random.nextFloat() * 0.4F + 0.8F));
    }

    @Override
    protected float getFullChargeSpeed(ItemStack stack, LivingEntity user) {
        return 1.2F;
    }

    @Override
    protected void onThrow(Level world, LivingEntity user, ItemStack stack, float velocity) {
        FlareEntity flare = new FlareEntity(ModEntities.FLARE, world);
        flare.setOwner(user);
        flare.setPosRaw(user.getX(), user.getEyeY() - 0.1, user.getZ());
        flare.shootFromRotation(user, user.getXRot(), user.getYRot(), 0.0F, velocity, 0.5F);
        world.addFreshEntity(flare);
    }
}
