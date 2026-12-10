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

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.util.SREItemUtils;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BundleItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BundleItem.class)
public class BundleItemMixin {

    private static final float CUSTOM_BUNDLE_MAX_WEIGHT_FLOAT = 16.0F;

    @Inject(method = "use", at = @At("HEAD"), cancellable = true)
    private void cancelUseIfFull(Level level, Player player, InteractionHand interactionHand,
            CallbackInfoReturnable<InteractionResultHolder<ItemStack>> cir) {
        if (!SRE.isLobby || inPsycho(player)) {
            cir.setReturnValue(InteractionResultHolder.pass(player.getItemInHand(interactionHand)));
            cir.cancel();
        }
    }

    @Inject(method = "overrideStackedOnOther", at = @At("HEAD"), cancellable = true)
    private void cancelBundleStackedOnOther(ItemStack stack, Slot slot, ClickAction action, Player player,
            CallbackInfoReturnable<Boolean> cir) {
        if (action != ClickAction.SECONDARY) {
            return;
        }
        if (inPsycho(player)) {
            cir.setReturnValue(true);
            cir.cancel();
            return;
        }
        // 收纳袋不允许收纳球棒：光标拿着收纳袋、Shift+右键槽位里的球棒时直接拒绝
        if (SREItemUtils.isBatLike(slot.getItem())) {
            denyBat(player);
            cir.setReturnValue(true);
            cir.cancel();
        }
    }

    @Inject(method = "overrideOtherStackedOnMe", at = @At("HEAD"), cancellable = true)
    private void cancelOtherStackedOnBundle(ItemStack stack, ItemStack otherStack, Slot slot, ClickAction action,
            Player player, SlotAccess slotAccess, CallbackInfoReturnable<Boolean> cir) {
        if (action != ClickAction.SECONDARY) {
            return;
        }
        if (inPsycho(player)) {
            cir.setReturnValue(true);
            cir.cancel();
            return;
        }
        // 收纳袋不允许收纳球棒：光标上的球棒想塞进收纳袋时直接拒绝
        if (SREItemUtils.isBatLike(otherStack)) {
            denyBat(player);
            cir.setReturnValue(true);
            cir.cancel();
        }
    }

    /** 提示玩家收纳袋拒绝收纳球棒（只在服务端发，避免客户端/服务端各发一次）。 */
    private static void denyBat(Player player) {
        if (player.level().isClientSide()) {
            return;
        }
        player.displayClientMessage(Component.translatable("message.bundle.no_bat"), true);
    }

    private static boolean inPsycho(Player player) {
        return SREPlayerPsychoComponent.KEY.get(player).inPsycho();
    }

    @ModifyConstant(method = "appendHoverText", constant = @Constant(intValue = 64, ordinal = 1))
    private int modifyTooltipMaxWeight(int original) {
        return 64 * 4; // 与新上限一致
    }

    @ModifyReturnValue(method = "getFullnessDisplay", at = @At("RETURN"))
    private static float modifyFullnessDisplay(float original, ItemStack stack) {
        BundleContents contents = stack.getOrDefault(
                DataComponents.BUNDLE_CONTENTS,
                BundleContents.EMPTY);

        return contents.weight().floatValue() / CUSTOM_BUNDLE_MAX_WEIGHT_FLOAT;
    }

    @ModifyExpressionValue(method = "getBarWidth", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;mulAndTruncate(Lorg/apache/commons/lang3/math/Fraction;I)I"))
    private int modifyBarWidthValue(int original, ItemStack stack) {
        BundleContents contents = stack.getOrDefault(DataComponents.BUNDLE_CONTENTS, BundleContents.EMPTY);
        float fullness = contents.weight().floatValue() / CUSTOM_BUNDLE_MAX_WEIGHT_FLOAT;

        return Math.min(1 + (int) (fullness * 12.0F), 13);
    }
}