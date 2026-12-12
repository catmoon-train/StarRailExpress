package org.agmas.noellesroles.mixin.roles.scatterer;

import net.minecraft.network.protocol.PacketUtils;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundSwingPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.agmas.noellesroles.role_data.killer.ScattererRoleData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ScattererMovePacketMixin {
    @Shadow public ServerPlayer player;

    @Inject(method = "handleMovePlayer", at = @At("HEAD"), cancellable = true)
    private void scatterer$authoritativeMove(ServerboundMovePlayerPacket packet, CallbackInfo ci) {
        PacketUtils.ensureRunningOnSameThread(packet, (ServerGamePacketListenerImpl)(Object)this, player.serverLevel());
        var data = ScattererRoleData.get(player);
        if (ScattererRoleData.possessed(player) || data != null && data.moving()) ci.cancel();
    }

    @Inject(method = "handleAnimate", at = @At("HEAD"), cancellable = true)
    private void scatterer$shadowSwing(ServerboundSwingPacket packet, CallbackInfo ci) {
        PacketUtils.ensureRunningOnSameThread(packet, (ServerGamePacketListenerImpl)(Object)this, player.serverLevel());
        if (ScattererRoleData.possessed(player)) { ci.cancel(); return; }
        var data = ScattererRoleData.get(player);
        if (data != null && data.shadow()) {
            data.tryPossessByAim(player);
            ci.cancel();
        }
    }

    @Inject(method = "handlePlayerAction", at = @At("HEAD"), cancellable = true)
    private void scatterer$protectCopy(ServerboundPlayerActionPacket packet, CallbackInfo ci) {
        PacketUtils.ensureRunningOnSameThread(packet, (ServerGamePacketListenerImpl)(Object)this, player.serverLevel());
        if (ScattererRoleData.possessed(player)) { ci.cancel(); return; }
        switch (packet.getAction()) {
            case DROP_ITEM, DROP_ALL_ITEMS -> {
                if (ScattererRoleData.isCopy(player.getMainHandItem())) { ci.cancel(); player.containerMenu.sendAllDataToRemote(); }
            }
            default -> { }
        }
    }
}
