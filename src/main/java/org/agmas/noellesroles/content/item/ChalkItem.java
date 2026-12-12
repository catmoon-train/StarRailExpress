package org.agmas.noellesroles.content.item;

import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.util.AdventureUsable;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.game.roles.innocence.chalk_master.ChalkColor;
import org.agmas.noellesroles.game.roles.innocence.chalk_master.ChalkMasterRole;
import org.agmas.noellesroles.game.roles.innocence.chalk_master.ChalkType;
import org.agmas.noellesroles.role_data.innocence.ChalkMasterRoleData;

import java.util.List;

public class ChalkItem extends Item implements AdventureUsable {

    private final ChalkType chalkType;

    public ChalkItem(ChalkType chalkType, Properties properties) {
        super(properties);
        this.chalkType = chalkType;
    }

    public ChalkType getChalkType() {
        return chalkType;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        return InteractionResult.sidedSuccess(context.getLevel().isClientSide());
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity interactionTarget,
            InteractionHand usedHand) {
        return InteractionResult.sidedSuccess(player.level().isClientSide());
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(getDescriptionId() + ".tooltip").withStyle(ChatFormatting.GRAY));
        ChalkColor req = chalkType.requiredColor();
        if (req != null) {
            tooltip.add(Component.translatable("tooltip.noellesroles.chalk.requires_color", req.displayName())
                    .withStyle(ChatFormatting.YELLOW));
        }
        super.appendHoverText(stack, context, tooltip, flag);
    }

    public static void appendLocalUnlockStatus(Player localPlayer, ChalkType type, List<Component> tooltip) {
        if (localPlayer == null || type.requiredColor() == null) {
            return;
        }
        ChalkMasterRoleData data = RoleData.getNullable(ChalkMasterRoleData.class, localPlayer);
        boolean unlocked = data != null && data.hasColor(type.requiredColor());
        tooltip.add(Component.translatable(
                unlocked ? "tooltip.noellesroles.chalk.unlocked" : "tooltip.noellesroles.chalk.locked")
                .withStyle(unlocked ? ChatFormatting.GREEN : ChatFormatting.RED));
    }

    public static boolean canLocalUse(Player localPlayer, ChalkType type) {
        return ChalkMasterRole.canUseChalk(localPlayer, type);
    }
}
