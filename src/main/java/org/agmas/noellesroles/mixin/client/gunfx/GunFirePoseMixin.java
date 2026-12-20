package org.agmas.noellesroles.mixin.client.gunfx;

import io.wifi.starrailexpress.network.original.CustomItemFirePayload;
import io.wifi.starrailexpress.network.original.SniperShootPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.world.InteractionHand;
import org.agmas.noellesroles.client.gunfx.ClassicGunPose;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 左键枪械绕过原版 useItem，只观察通过本地冷却和弹药检查的开火请求。 */
@Mixin(ClientCommonPacketListenerImpl.class)
abstract class GunFirePoseMixin {
    @Inject(method = "send", at = @At("RETURN"))
    private void gunfx$fire(Packet<?> packet, CallbackInfo ci) {
        if (!(packet instanceof ServerboundCustomPayloadPacket custom)) return;
        if (custom.payload() instanceof CustomItemFirePayload || custom.payload() instanceof SniperShootPayload sniper
                && sniper.action() == SniperShootPayload.Action.SHOOT) {
            var player = Minecraft.getInstance().player;
            if (player != null) ClassicGunPose.ready(player, InteractionHand.MAIN_HAND);
        }
    }
}
