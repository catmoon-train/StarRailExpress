package org.agmas.noellesroles.game.command_block.item;

import io.wifi.starrailexpress.content.item.ChargeableThrowableItem;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.game.command_block.CommandBlockThrownEntity;

/** 掷出后命中才眩晕 5 秒。按住右键拉栓蓄力，松手投出，蓄得越久扔得越远。 */
public class ThrowStoneItem extends ChargeableThrowableItem {

    public ThrowStoneItem(Properties properties) {
        super(properties);
    }

    @Override
    protected boolean canStartCharging(Level level, Player player, ItemStack stack, InteractionHand hand) {
        return !player.isSpectator() && !stack.isEmpty();
    }

    @Override
    protected float getFullChargeSpeed(ItemStack stack, LivingEntity user) {
        return 1.25F;
    }

    @Override
    protected void onThrow(Level level, LivingEntity user, ItemStack stack, float velocity) {
        if (user instanceof ServerPlayer serverPlayer) {
            CommandBlockThrownEntity.throwStone(serverPlayer, velocity);
        }
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity entity,
            InteractionHand hand) {
        if (!canStartCharging(player.level(), player, stack, hand)) {
            return InteractionResult.FAIL;
        }
        player.startUsingItem(hand);
        return InteractionResult.CONSUME;
    }
}
