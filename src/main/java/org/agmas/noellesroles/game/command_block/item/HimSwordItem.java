package org.agmas.noellesroles.game.command_block.item;

import org.agmas.noellesroles.game.command_block.HimCombat;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * 雷霆万钧·虚影共鸣（沿用 {@code him_sword} 物品 ID，10 耐久）。
 * 右键在身后展开 3 道悬浮苍白雷枪齐射，并触发场上所有白瞳虚影分身同步发射雷枪夹击。
 */
public class HimSwordItem extends Item {
    public HimSwordItem(Properties properties) {
        super(properties);
    }

    public static Properties properties() {
        return new Properties().stacksTo(1).durability(7);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isSpectator() || player.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.fail(stack);
        }
        if (!level.isClientSide && player instanceof ServerPlayer serverPlayer) {
            if (!HimCombat.castSpearVolley(serverPlayer)) {
                return InteractionResultHolder.fail(stack);
            }
            if (!serverPlayer.getAbilities().instabuild) {
                EquipmentSlot slot = hand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND;
                stack.hurtAndBreak(1, serverPlayer, slot);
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
