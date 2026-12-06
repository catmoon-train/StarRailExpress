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
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.content.entity.SmokeGrenadeEntity;
import org.agmas.noellesroles.init.ModEntities;

/**
 * 烟雾弹物品
 * - 按住右键拉栓蓄力，松手投掷，蓄得越久扔得越远
 * - 形成烟雾区域，进入烟雾的玩家获得失明效果
 * - 如果直接砸中玩家，清空目标的san值（精神值）
 * - 烟雾持续10秒
 */
public class SmokeGrenadeItem extends ChargeableThrowableItem {

    public SmokeGrenadeItem(Properties settings) {
        super(settings);
    }

    @Override
    protected boolean canStartCharging(Level world, Player user, ItemStack stack, InteractionHand hand) {
        return !user.getCooldowns().isOnCooldown(stack.getItem());
    }

    @Override
    protected float getFullChargeSpeed(ItemStack stack, LivingEntity user) {
        return 0.5F;
    }

    @Override
    protected void onThrow(Level world, LivingEntity user, ItemStack stack, float velocity) {
        SmokeGrenadeEntity smokeGrenade = new SmokeGrenadeEntity(ModEntities.SMOKE_GRENADE, world);
        smokeGrenade.setOwner(user);
        smokeGrenade.setPosRaw(user.getX(), user.getEyeY() - 0.1, user.getZ());
        smokeGrenade.shootFromRotation(user, user.getXRot(), user.getYRot(), 0.0F, velocity, 1.0F);
        world.addFreshEntity(smokeGrenade);
        if (user instanceof Player player && !player.isCreative()) {
            player.getCooldowns().addCooldown(stack.getItem(), 30 * 20);
        }
    }
}
