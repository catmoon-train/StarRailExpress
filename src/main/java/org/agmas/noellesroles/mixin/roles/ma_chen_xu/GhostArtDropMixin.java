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
 * 只有布袋鬼能丢出自己的诡物；丢出后立刻销毁地面掉落物，并记为已消耗。
 *
 * <p>只处理布袋鬼自身的诡物（{@link GhostArtItem}）；诡客的法器
 * {@code GhostWardRelicItem} 需要能正常丢给别人，不走这里。</p>
 */
@Mixin(Player.class)
public abstract class GhostArtDropMixin {
    private static final String DROP = "drop(Lnet/minecraft/world/item/ItemStack;ZZ)Lnet/minecraft/world/entity/item/ItemEntity;";

    /** 非布袋鬼无法丢出诡物；布袋鬼仍走原版丢弃流程，由 RETURN 处销毁掉落物。 */
    @Inject(method = DROP, at = @At("HEAD"), cancellable = true)
    private void noellesroles$guardGhostArtDrop(ItemStack stack, boolean dropAround, boolean traceItem,
            CallbackInfoReturnable<ItemEntity> cir) {
        if (!(stack.getItem() instanceof GhostArtItem)) return;
        Player self = (Player) (Object) this;
        if (self.level().isClientSide() || !(self instanceof ServerPlayer owner)) return;
        if (!SackGhostItems.canDropArt(owner)) cir.setReturnValue(null);
    }

    /** 原版已把栈移出背包并生成掉落物，这里立刻销毁该实体并结清令牌。 */
    @Inject(method = DROP, at = @At("RETURN"))
    private void noellesroles$destroyDroppedGhostArt(ItemStack stack, boolean dropAround, boolean traceItem,
            CallbackInfoReturnable<ItemEntity> cir) {
        if (!(stack.getItem() instanceof GhostArtItem)) return;
        Player self = (Player) (Object) this;
        if (self.level().isClientSide() || !(self instanceof ServerPlayer owner)) return;
        if (!SackGhostItems.canDropArt(owner)) return;
        ItemEntity dropped = cir.getReturnValue();
        if (dropped != null) dropped.discard();
        SackGhostItems.discardOnDrop(owner, stack);
    }
}
