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
import io.wifi.starrailexpress.index.TMMSounds;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.content.entity.MatchBallEntity;
import org.agmas.noellesroles.init.ModEntities;

/**
 * 前锋专用「比赛用球」：按住右键拉栓蓄力，松手掷出，蓄得越久扔得越远。
 * 命中玩家造成击退、减速、技能冷却+40%、5秒禁用物品与虚拟伤害（6 + 每10%移速加1点）；
 * 命中或落空后均变成持续5秒的滚动球，其他玩家右键可将其踩碎。
 */
public class MatchBallItem extends ChargeableThrowableItem {
    public static final int BASE_VIRTUAL_DAMAGE = 6;

    public MatchBallItem(Properties properties) {
        super(properties);
    }

    @Override
    protected boolean canStartCharging(Level world, Player user, ItemStack stack, InteractionHand hand) {
        return !user.isSpectator() && GameUtils.isPlayerAliveAndSurvival(user);
    }

    @Override
    protected void playThrowSound(Level world, LivingEntity user) {
        world.playSound(null, user.getX(), user.getY(), user.getZ(), TMMSounds.ITEM_GRENADE_THROW,
                SoundSource.PLAYERS, 0.7F, 1.05F + (world.random.nextFloat() - 0.5F) * 0.1F);
        world.playSound(null, user.getX(), user.getY(), user.getZ(), SoundEvents.WIND_CHARGE_THROW,
                SoundSource.PLAYERS, 0.6F, 1.1F);
    }

    @Override
    protected float getFullChargeSpeed(ItemStack stack, LivingEntity user) {
        return 1.25F;
    }

    @Override
    protected void onThrow(Level world, LivingEntity user, ItemStack stack, float velocity) {
        double baseSpeed = user.getAttributeBaseValue(Attributes.MOVEMENT_SPEED);
        double currentSpeed = user.getAttributeValue(Attributes.MOVEMENT_SPEED);
        double bonusRatio = baseSpeed > 0.0D ? Math.max(0.0D, (currentSpeed / baseSpeed) - 1.0D) : 0.0D;
        int bonusDamage = (int) Math.floor(bonusRatio * 10.0D + 1.0E-6D);
        int totalDamage = BASE_VIRTUAL_DAMAGE + bonusDamage;

        MatchBallEntity ball = new MatchBallEntity(ModEntities.MATCH_BALL, world);
        ball.setOwner(user);
        ball.setVirtualDamage(totalDamage);
        ball.setPosRaw(user.getX(), user.getEyeY() - 0.1D, user.getZ());
        ball.shootFromRotation(user, user.getXRot(), user.getYRot(), 0.0F, velocity, 0.4F);
        world.addFreshEntity(ball);
    }
}
