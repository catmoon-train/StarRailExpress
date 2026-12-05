package org.agmas.noellesroles.mixin.roles.ma_chen_xu;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.content.item.GhostArtItem;
import org.agmas.noellesroles.game.roles.killer.ma_chen_xu.SackGhostItems;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 布袋鬼的鬼物丢弃即销毁：按 Q 丢出时不生成地面掉落物，并记为已消耗。
 *
 * <p>只拦布袋鬼自身的诡物（{@link GhostArtItem}）；诡客的法器
 * {@code GhostWardRelicItem} 需要能正常丢给别人，不走这里。</p>
 */
@Mixin(Player.class)
public abstract class GhostArtDropMixin {

    /** 覆盖 {@code drop(ItemStack, boolean, boolean)}，所有内部丢弃路径都汇聚到这里。 */
    @Inject(method = "drop(Lnet/minecraft/world/item/ItemStack;ZZ)Lnet/minecraft/world/entity/item/ItemEntity;",
            at = @At("HEAD"), cancellable = true)
    private void noellesroles$destroyGhostArtOnDrop(ItemStack stack, boolean dropAround, boolean traceItem,
            CallbackInfoReturnable<ItemEntity> cir) {
        if (!(stack.getItem() instanceof GhostArtItem)) return;
        Player self = (Player) (Object) this;
        if (self.level().isClientSide()) return;
        if (!(self instanceof ServerPlayer owner)) return;
        SackGhostItems.discardOnDrop(owner, stack);
        cir.setReturnValue(null);
    }
}
