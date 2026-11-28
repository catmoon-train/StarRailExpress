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
 * 虚空雷狱（一次性终极大招法器）。
 * 右键展开半径 11 格、持续 10 秒的巨型穹顶黑雷领域，持续施加神罚印记并降下天雷追劈。
 */
public class HimDomainItem extends Item {
    public HimDomainItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isSpectator() || player.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.fail(stack);
        }
        if (!level.isClientSide && player instanceof ServerPlayer serverPlayer) {
            if (!HimCombat.castVoidDomain(serverPlayer)) {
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
