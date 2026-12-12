package org.agmas.noellesroles.mixin.client.scatterer;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.client.fx.ScattererControls;
import org.agmas.noellesroles.role_data.killer.ScattererRoleData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 小幅服务端位移保留前一帧插值起点，离散传送同步重置本地预测状态。 */
@Mixin(ClientPacketListener.class)
public abstract class ScattererPositionMixin {
    @WrapOperation(method = "handleMovePlayer", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/player/Player;setPos(DDD)V"))
    private void scatterer$smoothStep(Player player, double x, double y, double z, Operation<Void> original,
                                       ClientboundPlayerPositionPacket packet) {
        double oldX = player.getX(), oldY = player.getY(), oldZ = player.getZ();
        original.call(player, x, y, z);
        var data = ScattererRoleData.get(player);
        if (data == null || !data.moving()) return;
        ScattererControls.onAuthoritativeTeleport(x, y, z);
        if (packet.getXRot() != 0 || packet.getYRot() != 0
                || !packet.getRelativeArguments().contains(RelativeMovement.X_ROT)
                || !packet.getRelativeArguments().contains(RelativeMovement.Y_ROT)) return;
        double dx = x - oldX, dy = y - oldY, dz = z - oldZ;
        if (dx * dx + dy * dy + dz * dz > .65) return;
        player.xo = player.xOld = oldX;
        player.yo = player.yOld = oldY;
        player.zo = player.zOld = oldZ;
    }
}
