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

import io.wifi.starrailexpress.custommodifier.CustomModifierRuntime;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 对方块「使用物品」（{@link ItemStack#useOn}）成功时，通知自定义修饰符的 USE_ITEM 条件。
 *
 * <p>原因：Fabric 的 {@code UseItemCallback} 只注入右键空气的 {@code ServerPlayerGameMode#useItem}，
 * 右键方块那一路走的是 {@code UseBlockCallback}，所以撬棍撬门、钥匙开锁这类 {@code useOn} 交互
 * 以前完全收不到事件 —— 配置里写「使用撬棍」触发的自定义修饰符（例如暴徒的「乱动的前夕」加金币）
 * 永远不会判定成功。
 *
 * <p>注入 {@link ItemStack#useOn} 而不是 {@code Item#useOn}：撬棍这类物品自己覆写了 {@code useOn}，
 * 只钩基类实现的话它们的覆写根本不会走到；{@code ItemStack#useOn} 是所有物品统一的入口。
 *
 * <p>只在物品自己真的消耗了这次交互（{@code consumesAction}）时通知：右键无关方块、或被方块交互
 * 拦下（开箱子、按按钮等）都不会触发，避免拿着撬棍随便右键方块刷触发。
 */
@Mixin(ItemStack.class)
public class ItemUseOnModifierMixin {

    @Inject(method = "useOn", at = @At("RETURN"))
    private void sre$notifyUseItemOnBlock(UseOnContext context, CallbackInfoReturnable<InteractionResult> cir) {
        if (context == null || context.getLevel() == null || context.getLevel().isClientSide()) {
            return;
        }
        if (!(context.getPlayer() instanceof ServerPlayer serverPlayer)) {
            return;
        }
        InteractionResult result = cir.getReturnValue();
        if (result == null || !result.consumesAction()) {
            return;
        }
        CustomModifierRuntime.notifyItemUsed(serverPlayer, context.getItemInHand());
    }
}
