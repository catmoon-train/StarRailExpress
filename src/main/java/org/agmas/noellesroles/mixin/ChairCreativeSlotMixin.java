package org.agmas.noellesroles.mixin;

import net.minecraft.world.Container;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.wheelchair.client.*;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(targets="net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen$CustomCreativeSlot")
public abstract class ChairCreativeSlotMixin extends Slot implements CreativeModuleSlot {
    protected ChairCreativeSlotMixin(Container inventory,int index,int x,int y) { super(inventory,index,x,y); }
    @Override public ItemStack getItem() {
        var stack=super.getItem();
        return CreativeModuleSlot.isCatalogTab() ? ChairClient.catalogStack(stack) : stack;
    }
}
