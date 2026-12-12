package org.agmas.noellesroles.mixin.network;

import net.minecraft.network.protocol.game.ServerboundSwingPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.game.roles.neutral.rival_blades.RivalBladeCombat;
import org.agmas.noellesroles.content.item.RivalDuelWeaponItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 等原版切回服务端线程后再处理主手空挥，命中后的同次挥手由攻击冷却去重。
 */
@Mixin(ServerGamePacketListenerImpl.class)
public class ServerGamePacketListenerRivalBladeMixin {

    @Shadow
    public ServerPlayer player;

    @Inject(method = "handleAnimate", at = @At("TAIL"))
    private void rivalBlades$handleSwing(ServerboundSwingPacket packet, CallbackInfo ci) {
        ServerPlayer sp = this.player;
        if (sp == null || packet.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }
        ItemStack main = sp.getMainHandItem();
        if (RivalDuelWeaponItem.isAwakenedDuelWeapon(main)) {
            RivalBladeCombat.handleAirSwing(sp, main);
        }
    }
}
