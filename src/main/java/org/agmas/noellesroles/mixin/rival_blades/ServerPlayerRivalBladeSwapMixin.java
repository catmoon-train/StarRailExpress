package org.agmas.noellesroles.mixin.rival_blades;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.game.roles.neutral.rival_blades.RivalBladeSwapGuard;
import org.agmas.noellesroles.game.roles.neutral.rival_blades.RivalBladesRole;
import org.agmas.noellesroles.packet.RivalBladeSwapC2SPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 「对立双刃」切换物品的服务端探测：在 {@code ServerPlayer.tick} 的 {@code TAIL} 处比较主手变化。
 *
 * <p>原版 {@code ServerPlayer.tick} 会先处理滚轮 / 数字键 / 拾取补充等切换请求，
 * 再把 {@code Inventory.selected} 同步成 {@code InventoryMenu.selected}；
 * 在 TAIL 处既能拿到「本轮切换之后」的主手物品，又不会把同一把枪误判成两次切换。</p>
 *
 * <p>只在对决期间比对 {@link ItemStack#isEmpty()} 与 {@link ItemStack#getItem()}，
 * 不读物品组件、不做额外分配，非双刃玩家的开销是一次职业判断。</p>
 */
@Mixin(ServerPlayer.class)
public class ServerPlayerRivalBladeSwapMixin {

    /** 上一 tick 的主手物品（只保留 1 个数量，避免持有可变栈引用）。 */
    @Unique
    private ItemStack rivalBlades$lastMainHand = ItemStack.EMPTY;
    @Unique
    private boolean rivalBlades$hasLastMainHand = false;

    @Inject(method = "tick", at = @At("TAIL"))
    private void rivalBlades$detectMainHandSwap(CallbackInfo ci) {
        ServerPlayer self = (ServerPlayer) (Object) this;
        if (!RivalBladesRole.isDueling(self)) {
            rivalBlades$lastMainHand = ItemStack.EMPTY;
            rivalBlades$hasLastMainHand = false;
            return;
        }
        ItemStack current = self.getMainHandItem();
        boolean changed = !rivalBlades$hasLastMainHand
                || rivalBlades$lastMainHand.isEmpty() != current.isEmpty()
                || (!current.isEmpty() && !rivalBlades$lastMainHand.is(current.getItem()));
        rivalBlades$lastMainHand = current.isEmpty() ? ItemStack.EMPTY : current.copyWithCount(1);
        rivalBlades$hasLastMainHand = true;
        if (changed) {
            RivalBladeSwapGuard.handleSwapReport(self, RivalBladeSwapC2SPacket.KIND_NORMAL);
        }
    }
}
