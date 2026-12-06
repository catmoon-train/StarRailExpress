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
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.content.entity.EmpBombEntity;
import org.agmas.noellesroles.game.roles.neutral.silver_wing.SilverWingEffects;
import org.agmas.noellesroles.init.ModEntities;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;

/** 银翼电磁脉冲炸弹：按住右键拉栓蓄力，松手掷出，命中玩家后使其无法使用物品并缓慢。 */
public class EmpBombItem extends ChargeableThrowableItem {

    public EmpBombItem(Properties settings) {
        super(settings);
    }

    @Override
    protected boolean canStartCharging(Level world, Player user, ItemStack stack, InteractionHand hand) {
        // 电磁脉冲炸弹不再限制职业：任何存活玩家都能蓄力投掷
        return !user.isSpectator() && GameUtils.isPlayerAliveAndSurvival(user);
    }

    @Override
    protected float getFullChargeSpeed(ItemStack stack, LivingEntity user) {
        return 0.85F;
    }

    @Override
    protected void onThrow(Level world, LivingEntity user, ItemStack stack, float velocity) {
        EmpBombEntity empBomb = new EmpBombEntity(ModEntities.EMP_BOMB, world);
        empBomb.setOwner(user);
        empBomb.setPosRaw(user.getX(), user.getEyeY() - 0.1, user.getZ());
        empBomb.shootFromRotation(user, user.getXRot(), user.getYRot(), 0.0F, velocity, 1.0F);
        world.addFreshEntity(empBomb);
        // 银翼技能冷却只对银翼自己有意义，其它职业不写入
        if (user instanceof net.minecraft.server.level.ServerPlayer serverPlayer
                && RoleUtils.isPlayerTheJob(serverPlayer, ModRoles.SILVER_WING)) {
            SilverWingEffects.applyEmpUseCooldownIfReady(serverPlayer);
        }
    }
}
