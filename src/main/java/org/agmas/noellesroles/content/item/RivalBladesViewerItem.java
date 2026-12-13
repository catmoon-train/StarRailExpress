package org.agmas.noellesroles.content.item;

import io.wifi.starrailexpress.content.item.api.SREItemProperties.DropAndClearItem;
import io.wifi.starrailexpress.util.AdventureUsable;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.game.roles.neutral.rival_blades.RivalBladesArenaViewer;

import java.util.List;

public final class RivalBladesViewerItem extends Item implements AdventureUsable, DropAndClearItem {
    public RivalBladesViewerItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide || (player instanceof ServerPlayer serverPlayer
                && RivalBladesArenaViewer.use(serverPlayer, false))) {
            return InteractionResultHolder.consume(stack);
        }
        player.displayClientMessage(Component.translatable("message.noellesroles.rival_blades.viewer.unavailable"), true);
        return InteractionResultHolder.fail(stack);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        return context.getPlayer() == null ? InteractionResult.PASS
                : use(context.getLevel(), context.getPlayer(), context.getHand()).getResult();
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (!(entity instanceof ServerPlayer player)) return;
        // 有效性校验要读物品的自定义 NBT（会复制一份 CompoundTag），
        // 每 tick 对每个持有者做一次纯属浪费：改成每秒校验一次，
        // 失效后最多 1 秒内被清除，玩家感知不到。
        if (level.getGameTime() % 20 != 0) return;
        if (!RivalBladesArenaViewer.isValidViewer(player, stack)) {
            stack.setCount(0);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable(getDescriptionId() + ".tooltip", Component.keybind("key.use"),
                Component.keybind("key.drop")).withStyle(ChatFormatting.GRAY));
    }
}
