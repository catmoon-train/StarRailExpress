package org.agmas.noellesroles.wheelchair;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import org.agmas.noellesroles.ModDataComponentTypes;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

public final class WheelchairLockItem extends Item {
    public WheelchairLockItem() {
        super(new Properties().stacksTo(1));
    }

    public static boolean allows(Player player, @Nullable UUID lockId) {
        return lockId == null || player.isCreative()
                || player.getInventory().contains(stack -> matches(stack, lockId));
    }

    static boolean matches(ItemStack stack, @Nullable UUID lockId) {
        return lockId != null && stack.getItem() instanceof WheelchairLockItem
                && lockId.equals(stack.get(ModDataComponentTypes.WHEELCHAIR_LOCK));
    }

    public static boolean requireAccess(Player player, @Nullable UUID lockId) {
        if (lockId == null || allows(player, lockId)) return true;
        if (!player.level().isClientSide) {
            player.displayClientMessage(Component.translatable("chair.lock.required", label(lockId)), true);
        }
        return false;
    }

    public static String label(UUID lockId) {
        return lockId.toString().substring(0, 8);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tips, TooltipFlag flag) {
        UUID lockId = stack.get(ModDataComponentTypes.WHEELCHAIR_LOCK);
        tips.add(lockId == null ? Component.translatable("chair.lock.unpaired")
                : Component.translatable("chair.lock.paired", label(lockId)));
    }
}
