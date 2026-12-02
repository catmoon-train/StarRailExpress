package org.agmas.noellesroles.game.command_block.item;

import org.agmas.noellesroles.game.command_block.HimCombat;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * 星陨天火（一次性法器，沿用 {@code him_fireball} 物品 ID）。
 * 右键在高空撕开漆黑虚空裂隙，召唤巨型猩红陨石坠落，中心直击重创、外圈引爆神罚印记。
 */
public class HimFireballItem extends Item {
    public HimFireballItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isSpectator() || player.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.fail(stack);
        }
        if (!level.isClientSide && player instanceof ServerPlayer serverPlayer) {
            if (!HimCombat.castMeteorStrike(serverPlayer)) {
                return InteractionResultHolder.fail(stack);
            }
            if (!serverPlayer.getAbilities().instabuild) {
                stack.shrink(1);
            }
        }
        player.swing(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity entity,
            InteractionHand hand) {
        return use(player.level(), player, hand).getResult();
    }
}
