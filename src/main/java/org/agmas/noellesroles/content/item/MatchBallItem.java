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

import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMSounds;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.content.entity.MatchBallEntity;
import org.agmas.noellesroles.init.ModEntities;
import org.jetbrains.annotations.NotNull;

/**
 * 前锋专用「比赛用球」：掷出后命中玩家造成击退、减速、技能冷却+40%、5秒禁用物品与虚拟伤害（9 + 每10%移速加1点）；
 * 未命中则落地变成持续5秒的「活球」。
 */
public class MatchBallItem extends Item {
    public static final int BASE_VIRTUAL_DAMAGE = 9;

    public MatchBallItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(@NotNull Level world, @NotNull Player user, InteractionHand hand) {
        ItemStack itemStack = user.getItemInHand(hand);
        if (user.isSpectator() || !GameUtils.isPlayerAliveAndSurvival(user)) {
            return InteractionResultHolder.fail(itemStack);
        }

        world.playSound(null, user.getX(), user.getY(), user.getZ(),
                TMMSounds.ITEM_GRENADE_THROW, SoundSource.PLAYERS,
                0.7F, 1.05F + (world.random.nextFloat() - 0.5F) * 0.1F);
        world.playSound(null, user.getX(), user.getY(), user.getZ(),
                SoundEvents.WIND_CHARGE_THROW, SoundSource.PLAYERS,
                0.6F, 1.1F);

        if (!world.isClientSide) {
            double baseSpeed = user.getAttributeBaseValue(Attributes.MOVEMENT_SPEED);
            double currentSpeed = user.getAttributeValue(Attributes.MOVEMENT_SPEED);
            double bonusRatio = baseSpeed > 0.0D ? Math.max(0.0D, (currentSpeed / baseSpeed) - 1.0D) : 0.0D;
            int bonusDamage = (int) Math.floor(bonusRatio * 10.0D + 1.0E-6D);
            int totalDamage = BASE_VIRTUAL_DAMAGE + bonusDamage;

            MatchBallEntity ball = new MatchBallEntity(ModEntities.MATCH_BALL, world);
            ball.setOwner(user);
            ball.setVirtualDamage(totalDamage);
            ball.setPosRaw(user.getX(), user.getEyeY() - 0.1D, user.getZ());
            ball.shootFromRotation(user, user.getXRot(), user.getYRot(), 0.0F, 1.35F, 0.5F);
            world.addFreshEntity(ball);
        }

        user.awardStat(Stats.ITEM_USED.get(this));
        itemStack.consume(1, user);
        return InteractionResultHolder.sidedSuccess(itemStack, world.isClientSide());
    }
}
