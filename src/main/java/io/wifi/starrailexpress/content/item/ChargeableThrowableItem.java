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

package io.wifi.starrailexpress.content.item;

import io.wifi.starrailexpress.api.ChargeableItem;
import io.wifi.starrailexpress.client.StaminaRenderer;
import io.wifi.starrailexpress.index.TMMSounds;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;

import java.awt.Color;

/**
 * 手榴弹式拉栓蓄力投掷物基类。
 *
 * <p>按住右键拉栓蓄力（弓动作 + 蓄力条），松手投出；蓄力越久投得越远，
 * 蓄满后仍可继续举着瞄准，与 {@link GrenadeItem} 的行为一致。
 * 子类只需给出满蓄力初速度与实体生成方式，冷却、音效、消耗等可按需覆写。
 */
public abstract class ChargeableThrowableItem extends Item implements ChargeableItem {
    /** 蓄满所需刻数，与 {@link GrenadeItem#MAX_CHARGE_TIME} 一致。 */
    public static final int MAX_CHARGE_TIME = 20;
    /** 右键按住上限：蓄满后仍可继续举着，松手才投出。 */
    private static final int HOLD_DURATION = 72000;

    protected ChargeableThrowableItem(Properties properties) {
        super(properties);
    }

    @Override
    public @NotNull InteractionResultHolder<ItemStack> use(@NotNull Level level, @NotNull Player player,
            @NotNull InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!canStartCharging(level, player, stack, hand)) {
            return InteractionResultHolder.fail(stack);
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    /** 是否允许开始拉栓。子类可在此检查冷却、职业、存活等前置条件。 */
    protected boolean canStartCharging(Level level, Player player, ItemStack stack, InteractionHand hand) {
        return true;
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity user, int remainingUseTicks) {
        if (user.isSpectator()) {
            return;
        }
        int charged = getUseDuration(stack, user) - remainingUseTicks;
        float ratio = Math.max(0.0F, Math.min(1.0F, (float) charged / (float) MAX_CHARGE_TIME));
        // 未蓄满也允许投出，只是力度更小；力度曲线与自定义投掷物一致。
        float velocity = getFullChargeSpeed(stack, user) * (0.4F + 0.6F * ratio);
        if (!level.isClientSide) {
            playThrowSound(level, user);
            onThrow(level, user, stack, velocity);
        }
        if (user instanceof Player player) {
            player.awardStat(Stats.ITEM_USED.get(this));
        }
        consumeAfterThrow(stack, user);
    }

    /** 投掷音效，默认与手榴弹一致。 */
    protected void playThrowSound(Level level, LivingEntity user) {
        level.playSound(null, user.getX(), user.getY(), user.getZ(), TMMSounds.ITEM_GRENADE_THROW,
                SoundSource.NEUTRAL, 0.5F, 1.0F + (level.random.nextFloat() - 0.5F) / 10.0F);
    }

    /** 满蓄力时的初速度；实际初速度会按蓄力比例乘以 0.4~1.0。 */
    protected abstract float getFullChargeSpeed(ItemStack stack, LivingEntity user);

    /** 在服务端生成投掷物实体。 */
    protected abstract void onThrow(Level level, LivingEntity user, ItemStack stack, float velocity);

    /** 投出后的物品消耗，默认消耗 1 个。 */
    protected void consumeAfterThrow(ItemStack stack, LivingEntity user) {
        stack.consume(1, user);
    }

    @Override
    public final int getUseDuration(ItemStack stack, LivingEntity user) {
        return HOLD_DURATION;
    }

    @Override
    public final @NotNull UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.BOW;
    }

    @Override
    public int getMaxChargeTime(ItemStack stack, Player player) {
        return MAX_CHARGE_TIME;
    }

    @Override
    public float getChargePercentage(ItemStack stack, Player player, int ticksUsingItem) {
        return Math.min(1.0F, (float) ticksUsingItem / (float) MAX_CHARGE_TIME);
    }

    @Override
    public void onFullyCharged(ItemStack stack, Player player) {
        StaminaRenderer.triggerScreenEdgeEffect(Color.WHITE.getRGB(), 300L, 0.5f);
    }
}
