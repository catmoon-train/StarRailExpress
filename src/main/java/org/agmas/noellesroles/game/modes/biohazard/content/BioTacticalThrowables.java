package org.agmas.noellesroles.game.modes.biohazard.content;

import io.wifi.starrailexpress.util.AdventureUsable;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.content.item.IncendiaryGrenadeItem;
import org.agmas.noellesroles.game.modes.biohazard.BiohazardRules;
import org.agmas.noellesroles.game.modes.biohazard.combat.BiohazardCombatService;
import org.jetbrains.annotations.NotNull;

import java.util.List;

public final class BioTacticalThrowables {
    private BioTacticalThrowables() {}

    public static class BioShockGrenadeItem extends IncendiaryGrenadeItem implements AdventureUsable {
        public BioShockGrenadeItem(Properties properties) {
            super(properties);
        }

        @Override
        public @NotNull InteractionResultHolder<ItemStack> use(@NotNull Level world, @NotNull Player user, @NotNull InteractionHand hand) {
            if (user.isSpectator() || user.getCooldowns().isOnCooldown(this)
                    || (user instanceof ServerPlayer sp && !BiohazardCombatService.canUseShockGrenade(sp))) {
                return InteractionResultHolder.fail(user.getItemInHand(hand));
            }
            return super.use(world, user, hand);
        }

        @Override
        public void releaseUsing(ItemStack stack, Level world, LivingEntity user, int remainingUseTicks) {
            if (!(world instanceof ServerLevel level) || !(user instanceof ServerPlayer sp)
                    || !stack.is(this) || sp.getCooldowns().isOnCooldown(this)) {
                return;
            }
            int chargeTime = Math.clamp(getUseDuration(stack, user) - remainingUseTicks, 0, MAX_CHARGE_TIME);
            float velocity = 0.4F + 0.75F * chargeTime / MAX_CHARGE_TIME;
            if (BiohazardCombatService.useShockGrenade(level, sp, stack, velocity)) {
                sp.getCooldowns().addCooldown(this, 60);
                stack.consume(1, sp);
            }
        }

        @Override
        public void appendHoverText(@NotNull ItemStack stack, @NotNull TooltipContext context,
                @NotNull List<Component> tooltip, @NotNull TooltipFlag flag) {
            tooltip.add(Component.translatable("item.noellesroles.bio_shock_grenade.desc").withStyle(ChatFormatting.GRAY));
            super.appendHoverText(stack, context, tooltip, flag);
        }
    }

    public static class BioAcidOrbItem extends Item implements AdventureUsable {
        public BioAcidOrbItem(Properties properties) {
            super(properties);
        }

        @Override
        public @NotNull InteractionResultHolder<ItemStack> use(@NotNull Level world, @NotNull Player user, @NotNull InteractionHand hand) {
            ItemStack stack = user.getItemInHand(hand);
            if (user.isSpectator() || user.getCooldowns().isOnCooldown(this)) {
                return InteractionResultHolder.fail(stack);
            }
            if (!world.isClientSide && world instanceof ServerLevel level && user instanceof ServerPlayer sp) {
                if (!BiohazardCombatService.throwAcidOrb(level, sp)) {
                    return InteractionResultHolder.fail(stack);
                }
                sp.getCooldowns().addCooldown(this, BiohazardRules.ACID_ORB_COOLDOWN_TICKS);
                if (!sp.isCreative()) {
                    stack.shrink(1);
                }
            }
            return InteractionResultHolder.consume(stack);
        }

        @Override
        public void appendHoverText(@NotNull ItemStack stack, @NotNull TooltipContext context,
                @NotNull List<Component> tooltip, @NotNull TooltipFlag flag) {
            tooltip.add(Component.translatable("item.noellesroles.bio_acid_orb.desc").withStyle(ChatFormatting.GRAY));
            super.appendHoverText(stack, context, tooltip, flag);
        }
    }
}
