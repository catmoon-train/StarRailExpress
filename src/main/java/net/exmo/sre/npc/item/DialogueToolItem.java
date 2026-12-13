package net.exmo.sre.npc.item;
import io.wifi.utils.SreI18n;

import net.exmo.sre.npc.network.NpcPayloads;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * 右键打开服务端对话树编辑器。
 */
public class DialogueToolItem extends Item {

    public DialogueToolItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide() && player instanceof ServerPlayer sp) {
            if (!sp.hasPermissions(2)) {
                return InteractionResultHolder.fail(stack);
            }
            NpcPayloads.sendOpenDialogueEditor(sp);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.literal(SreI18n.tr("sre.auto.23fcd823c42d")).withStyle(ChatFormatting.GRAY));
    }
}
