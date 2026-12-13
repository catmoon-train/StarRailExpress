package org.agmas.noellesroles.mixin.effects;

import io.wifi.starrailexpress.network.DeathCinematicPayload;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.agmas.noellesroles.content.effects.DreamLoopManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerCommonPacketListenerImpl.class)
public abstract class DreamDeathCameraMixin {
    @Inject(method = "send(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketSendListener;)V",
            at = @At("HEAD"), cancellable = true)
    private void noellesroles$skipDreamDeath(Packet<?> packet, PacketSendListener listener, CallbackInfo ci) {
        if (packet instanceof ClientboundCustomPayloadPacket custom && custom.payload() instanceof DeathCinematicPayload
                && (Object) this instanceof ServerGamePacketListenerImpl connection
                && DreamLoopManager.active(connection.player)) ci.cancel();
    }
}
