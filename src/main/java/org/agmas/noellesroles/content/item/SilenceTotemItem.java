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

import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.item.ChargeableThrowableItem;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.content.entity.SilenceTotemEntity;
import org.agmas.noellesroles.init.ModEntities;
import org.agmas.noellesroles.role_data.killer.SpellbreakerRoleData;

/** 沉默图腾：按住右键拉栓蓄力，松手掷出，蓄得越久扔得越远。 */
public class SilenceTotemItem extends ChargeableThrowableItem {

    public SilenceTotemItem(Properties properties) {
        super(properties);
    }

    @Override
    protected boolean canStartCharging(Level world, Player user, ItemStack stack, InteractionHand hand) {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(world);
        return gameWorld.isRunning() && GameUtils.isPlayerAliveAndSurvival(user)
                && (world.isClientSide || SpellbreakerRoleData.canThrowTotem(stack,
                        RoleData.getNullable(SpellbreakerRoleData.class, user)));
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity user, int remainingUseTicks) {
        if (user instanceof Player player && canStartCharging(level, player, stack, player.getUsedItemHand())
                && !SpellbreakerRoleData.blocksRoleItem(player, stack)) {
            super.releaseUsing(stack, level, user, remainingUseTicks);
        }
    }

    @Override
    protected float getFullChargeSpeed(ItemStack stack, LivingEntity user) {
        return 0.55F;
    }

    @Override
    protected void onThrow(Level level, LivingEntity user, ItemStack stack, float velocity) {
        if (!(user instanceof net.minecraft.server.level.ServerPlayer player)) {
            return;
        }
        var component = RoleData.getNullable(SpellbreakerRoleData.class, player);
        SilenceTotemEntity totem = new SilenceTotemEntity(ModEntities.SILENCE_TOTEM, level);
        totem.setOwner(player);
        totem.setPosRaw(player.getX(), player.getEyeY() - 0.1, player.getZ());
        totem.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, velocity, 1.0F);
        if (level.addFreshEntity(totem) && component != null) {
            component.onTotemThrown(totem, stack);
        }
    }
}
