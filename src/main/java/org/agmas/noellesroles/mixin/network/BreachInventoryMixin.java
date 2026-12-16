package org.agmas.noellesroles.mixin.network;

import net.minecraft.network.protocol.PacketUtils;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.agmas.noellesroles.game.modes.breach.BreachMode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 主副槽和短刃由模式维护，防止普通背包操作绕过购买、掉落和拾取。 */
@Mixin(ServerGamePacketListenerImpl.class)
abstract class BreachInventoryMixin {
    @Shadow public ServerPlayer player;

    @Inject(method="handleSetCarriedItem", at=@At("TAIL"))
    private void breach$selected(CallbackInfo ci) {
        BreachMode.selected(player);
    }

    @Inject(method="handlePlayerAction", at=@At("HEAD"), cancellable=true)
    private void breach$action(ServerboundPlayerActionPacket packet, CallbackInfo ci) {
        PacketUtils.ensureRunningOnSameThread(packet,(ServerGamePacketListenerImpl)(Object)this, player.serverLevel());
        if (!BreachMode.inMatch(player)) return;
        switch (packet.getAction()) {
            case DROP_ITEM, DROP_ALL_ITEMS, SWAP_ITEM_WITH_OFFHAND -> {
                player.inventoryMenu.sendAllDataToRemote();
                ci.cancel();
            }
            default -> { }
        }
    }
    @Inject(method="handleContainerClick", at=@At("HEAD"), cancellable=true)
    private void breach$click(ServerboundContainerClickPacket packet, CallbackInfo ci) {
        PacketUtils.ensureRunningOnSameThread(packet,(ServerGamePacketListenerImpl)(Object)this, player.serverLevel());
        if (!BreachMode.inMatch(player)) return;
        player.containerMenu.sendAllDataToRemote();
        ci.cancel();
    }
}
