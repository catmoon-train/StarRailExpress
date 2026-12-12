package org.agmas.noellesroles.mixin.roles.odm_scout;

import net.minecraft.network.protocol.game.ServerboundSwingPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.vigilante.OdmScoutRole;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 捕获手持调查兵团双刃时的左键挥手包，兼容空挥掠袭、宽锥锁定、疯魔连招与 Shift+左键回旋刃舞。
 */
@Mixin(ServerGamePacketListenerImpl.class)
public class OdmBladesSwingMixin {

    @Shadow
    public ServerPlayer player;

    @Inject(method = "handleAnimate", at = @At("HEAD"))
    private void odmScout$onBladeSwing(ServerboundSwingPacket packet, CallbackInfo ci) {
        if (packet.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }
        ServerPlayer sp = this.player;
        if (sp == null || !sp.getMainHandItem().is(ModItems.ODM_BLADES)) {
            return;
        }
        OdmScoutRole.handleBladeLeftClick(sp, null);
    }
}
