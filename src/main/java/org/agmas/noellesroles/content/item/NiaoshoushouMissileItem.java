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
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.content.entity.NiaoshoushouMissileEntity;
import org.agmas.noellesroles.init.ModEntities;

/** 鸟兽兽巡飞弹：按住右键拉栓蓄力，松手发射，蓄得越久初速越快；发射后把使用者的相机绑定到弹体。 */
public class NiaoshoushouMissileItem extends ChargeableThrowableItem {
    private static final int COOLDOWN_TICKS = 60 * 20;

    public NiaoshoushouMissileItem(Properties properties) {
        super(properties);
    }

    @Override
    protected boolean canStartCharging(Level level, Player player, ItemStack stack, InteractionHand hand) {
        return !player.isSpectator() && !player.getCooldowns().isOnCooldown(this);
    }

    @Override
    protected float getFullChargeSpeed(ItemStack stack, LivingEntity user) {
        return NiaoshoushouMissileEntity.FLY_SPEED;
    }

    @Override
    protected void onThrow(Level level, LivingEntity user, ItemStack stack, float velocity) {
        if (!(user instanceof ServerPlayer owner) || !GameUtils.isPlayerAliveAndSurvival(owner)) {
            return;
        }
        NiaoshoushouMissileEntity missile = new NiaoshoushouMissileEntity(ModEntities.NIAOSHOU_SHOU_MISSILE, level);
        missile.setOwner(owner);
        Vec3 launchDirection = owner.getLookAngle().normalize();
        missile.setPos(owner.getX() + launchDirection.x * 0.8D,
                owner.getEyeY() - 0.1D + launchDirection.y * 0.8D,
                owner.getZ() + launchDirection.z * 0.8D);
        missile.shootFromRotation(owner, owner.getXRot(), owner.getYRot(), 0.0F, velocity, 0.0F);
        level.addFreshEntity(missile);
        // 相机绑定由导弹实体在首个服务端 tick 发送，避免生成包与相机包乱序导致绑定失败。
        if (!owner.isCreative()) {
            owner.getCooldowns().addCooldown(this, COOLDOWN_TICKS);
        }
    }
}
