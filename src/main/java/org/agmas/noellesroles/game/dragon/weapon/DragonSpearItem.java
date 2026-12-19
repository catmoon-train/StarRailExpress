package org.agmas.noellesroles.game.dragon.weapon;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.game.dragon.DragonData;

/** 少年右键立即投矛，只有服务端成功生成弹道后才扣除物品并进入冷却。 */
public final class DragonSpearItem extends Item {
    public DragonSpearItem(Item.Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isSpectator() || player.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.fail(stack);
        }
        if (player instanceof ServerPlayer owner) {
            boolean psycho = DragonData.isPsycho(owner);
            if (!DragonWeapons.spear(owner, psycho)) {
                return InteractionResultHolder.fail(stack);
            }
            if (!psycho) stack.shrink(1);
            // 出手先按满冷却计，未命中由 DragonWeapons.spearMiss 缩短为 5 秒。
            owner.getCooldowns().addCooldown(this, psycho
                    ? DragonWeapons.SPEAR_PSYCHO_COOLDOWN_TICKS : DragonWeapons.SPEAR_HIT_COOLDOWN_TICKS);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
        return use(player.level(), player, hand).getResult();
    }
}
