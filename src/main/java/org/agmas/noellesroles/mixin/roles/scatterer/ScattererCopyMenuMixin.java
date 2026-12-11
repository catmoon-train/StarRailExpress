package org.agmas.noellesroles.mixin.roles.scatterer;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.BundleItem;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.role_data.killer.ScattererRoleData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractContainerMenu.class)
public abstract class ScattererCopyMenuMixin {
    @Inject(method = "clicked", at = @At("HEAD"), cancellable = true)
    private void scatterer$rejectTransfer(int slot, int button, ClickType action, Player player, CallbackInfo ci) {
        if (player.level().isClientSide()) return;
        if (ScattererRoleData.possessed(player)) { ci.cancel(); return; }
        var data = ScattererRoleData.get(player);
        if (data == null || !data.moving()) return;
        AbstractContainerMenu menu = (AbstractContainerMenu)(Object)this;
        ItemStack clicked = slot >= 0 && slot < menu.slots.size() ? menu.getSlot(slot).getItem() : ItemStack.EMPTY;
        ItemStack carried = menu.getCarried();
        ItemStack swap = action == ClickType.SWAP && button >= 0 && button < player.getInventory().getContainerSize()
                ? player.getInventory().getItem(button) : ItemStack.EMPTY;
        if (!(ScattererRoleData.isCopy(clicked) || ScattererRoleData.isCopy(carried) || ScattererRoleData.isCopy(swap))) return;
        if (menu != player.inventoryMenu || clicked.getItem() instanceof BundleItem || carried.getItem() instanceof BundleItem
                || action == ClickType.THROW || action == ClickType.CLONE || action == ClickType.QUICK_CRAFT) ci.cancel();
    }
}
