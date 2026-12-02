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

package io.wifi.starrailexpress.mixin.item;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.wifi.starrailexpress.customitem.CustomItem;
import io.wifi.starrailexpress.customitem.CustomItemData;
import io.wifi.starrailexpress.customitem.CustomItemLoader;
import io.wifi.starrailexpress.customitem.CustomItemRuntime;
import io.wifi.starrailexpress.util.AdventureUsable;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.component.FoodDrinkGlowComponent;
import org.agmas.noellesroles.role.TraitorAndModifiers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ItemStack.class)
public abstract class ItemStackMixin {
    @Shadow
    public abstract Item getItem();

    @Unique
    private static boolean sre$isEdibleFood(ItemStack stack) {
        return (stack.has(DataComponents.FOOD) || stack.getUseAnimation() == UseAnim.EAT)
                && !FoodDrinkGlowComponent.isDrink(stack);
    }

    @WrapOperation(method = "useOn", at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/player/Abilities;mayBuild:Z"))
    public boolean useOnBlock(Abilities instance, Operation<Boolean> original, UseOnContext context) {
        if (this.getItem() instanceof AdventureUsable au)
            return au.canUseOn(context, (ItemStack) (Object) this);
        return original.call(instance);
    }

    @Inject(method = "getUseDuration", at = @At("RETURN"), cancellable = true)
    private void sre$applyGluttonyUseDuration(LivingEntity entity, CallbackInfoReturnable<Integer> cir) {
        ItemStack self = (ItemStack) (Object) this;
        if (!sre$isEdibleFood(self) || !(entity instanceof Player player)) {
            return;
        }
        WorldModifierComponent modifiers = WorldModifierComponent.KEY.get(player.level());
        if (modifiers != null && modifiers.isModifier(player.getUUID(), TraitorAndModifiers.GLUTTONY)) {
            int original = cir.getReturnValueI();
            if (original > 1) {
                cir.setReturnValue(Math.max(1, Math.round(original / 1.5f)));
            }
        }
    }

    @Inject(method = "use", at = @At("HEAD"), cancellable = true)
    private void sre$applyInstantEat(Level level, Player player, InteractionHand hand,
            CallbackInfoReturnable<InteractionResultHolder<ItemStack>> cir) {
        ItemStack self = (ItemStack) (Object) this;
        if (!sre$isEdibleFood(self)) {
            return;
        }
        WorldModifierComponent modifiers = WorldModifierComponent.KEY.get(level);
        if (modifiers == null || !modifiers.isModifier(player.getUUID(), TraitorAndModifiers.INSTANT_EAT)) {
            return;
        }
        if (self.getItem() instanceof CustomItem) {
            CustomItemData data = CustomItemLoader.getData(self);
            if (data == null || data.kind() != CustomItemData.Kind.FOOD
                    || CustomItemRuntime.isOnCooldown(player, self)) {
                return;
            }
            if (!level.isClientSide() && player instanceof ServerPlayer sp
                    && !CustomItemRuntime.ensureCanUse(sp, data)) {
                return;
            }
        }
        FoodProperties food = self.get(DataComponents.FOOD);
        if (food != null && !player.canEat(food.canAlwaysEat())) {
            return;
        }
        ItemStack result = self.finishUsingItem(level, player);
        cir.setReturnValue(InteractionResultHolder.sidedSuccess(result, level.isClientSide()));
    }
}