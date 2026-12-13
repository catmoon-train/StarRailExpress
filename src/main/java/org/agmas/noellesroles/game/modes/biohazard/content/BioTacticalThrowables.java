package org.agmas.noellesroles.game.modes.biohazard.content;

import io.wifi.starrailexpress.util.AdventureUsable;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.game.modes.biohazard.combat.BiohazardCombatService;
import org.jetbrains.annotations.NotNull;

import java.util.List;

public final class BioTacticalThrowables {
    private BioTacticalThrowables() {}

    public static class BioShockGrenadeItem extends Item implements AdventureUsable {
        public BioShockGrenadeItem(Properties properties) {
            super(properties);
        }

        @Override
        public @NotNull InteractionResultHolder<ItemStack> use(@NotNull Level world, @NotNull Player user, @NotNull InteractionHand hand) {
            ItemStack stack = user.getItemInHand(hand);
            if (user.isSpectator() || user.getCooldowns().isOnCooldown(this)) {
                return InteractionResultHolder.fail(stack);
            }
            if (!world.isClientSide && world instanceof ServerLevel level && user instanceof ServerPlayer sp) {
                if (!BiohazardCombatService.useShockGrenade(level, sp)) {
                    return InteractionResultHolder.fail(stack);
                }
                sp.getCooldowns().addCooldown(this, 60);
                if (!sp.isCreative()) {
                    stack.shrink(1);
                }
            }
            return InteractionResultHolder.consume(stack);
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
                if (!BiohazardCombatService.useAcidBreachOrb(level, sp)) {
                    return InteractionResultHolder.fail(stack);
                }
                sp.getCooldowns().addCooldown(this, 60);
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
