package org.agmas.noellesroles.mixin.network;

import net.minecraft.network.protocol.game.ServerboundSwingPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.game.roles.neutral.rival_blades.RivalBladeCombat;
import org.agmas.noellesroles.init.ModItems;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 捕获手持「对立双刀长刀」左键空挥的挥手包，驱动第 3 段突进刺与双刀对劈拼刀检测。
 */
@Mixin(ServerGamePacketListenerImpl.class)
public class ServerGamePacketListenerRivalBladeMixin {

    @Shadow
    public ServerPlayer player;

    @Inject(method = "handleAnimate", at = @At("HEAD"))
    private void rivalBlades$handleSwing(ServerboundSwingPacket packet, CallbackInfo ci) {
        ServerPlayer sp = this.player;
        if (sp == null) {
            return;
        }
        ItemStack main = sp.getMainHandItem();
        if (!main.isEmpty() && main.is(ModItems.RIVAL_LONGBLADE)) {
            RivalBladeCombat.handleAirSwing(sp, main);
        }
    }
}
