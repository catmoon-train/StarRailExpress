package org.agmas.noellesroles.content.item;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.function.Predicate;

/** 股票：右键由客户端打开自绘行情页；价格与交易始终由服务端判定。 */
public class StockItem extends Item {
    public static Predicate<Player> openScreenCallback = player -> false;

    public StockItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide() && openScreenCallback.test(player)) {
            return InteractionResultHolder.success(stack);
        }
        return super.use(level, player, hand);
    }
}
