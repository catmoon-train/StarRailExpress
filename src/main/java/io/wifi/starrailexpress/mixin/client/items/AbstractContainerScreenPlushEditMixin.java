/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package io.wifi.starrailexpress.mixin.client.items;

import io.wifi.starrailexpress.client.gui.screen.FumoPoseEditorScreen;
import io.wifi.starrailexpress.plush.PlushEquipmentIdentity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 原版玩家背包界面（大堂 / 生存 / 创造模式快捷栏与背包槽位）中右键 Fumo 时，打开 Fumo 姿势编辑器。
 * <p>
 * 局内限制背包（{@code LimitedInventoryScreen}）由其自身直接处理，不走此类。
 */
@Mixin(AbstractContainerScreen.class)
public abstract class AbstractContainerScreenPlushEditMixin<T extends AbstractContainerMenu> {
    @Shadow
    @Final
    protected T menu;

    @Inject(method = "slotClicked(Lnet/minecraft/world/inventory/Slot;IILnet/minecraft/world/inventory/ClickType;)V", at = @At("HEAD"), cancellable = true)
    private void sre$openFumoPoseEditorOnRightClick(@Nullable Slot slot, int slotId, int mouseButton,
            ClickType type, CallbackInfo ci) {
        Object self = this;
        if (!(self instanceof InventoryScreen) && !(self instanceof CreativeModeInventoryScreen)) {
            return;
        }
        if (mouseButton != GLFW.GLFW_MOUSE_BUTTON_RIGHT || type != ClickType.PICKUP) {
            return;
        }
        if (slot == null || !(slot.container instanceof Inventory) || !slot.hasItem()) {
            return;
        }
        if (!this.menu.getCarried().isEmpty()) {
            return;
        }
        if (!PlushEquipmentIdentity.isPlushItem(slot.getItem())) {
            return;
        }
        Minecraft client = Minecraft.getInstance();
        client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        client.setScreen(new FumoPoseEditorScreen((Screen) self, slot.getItem().copy()));
        ci.cancel();
    }
}
