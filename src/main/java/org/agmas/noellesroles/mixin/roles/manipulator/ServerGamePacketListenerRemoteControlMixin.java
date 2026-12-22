/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package org.agmas.noellesroles.mixin.roles.manipulator;

import net.minecraft.network.protocol.game.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.agmas.noellesroles.game.roles.killer.manipulator.InControlCCA;
import org.agmas.noellesroles.game.penalty.SpectatorTeleportRules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SplitPersonalityComponent;

/**
 * 远程操控服务端包拦截：
 * <ol>
 *   <li>宿主体被远程控制期间：忽略宿主原客户端上报的移动/旋转/动作/使用包，防止与服务端物理驱动冲突。</li>
 *   <li>双重人格第二人格处于合体旁观状态时：屏蔽旁观者潜行脱离（{@code handlePlayerInput}）与旁观传送菜单，锁定视角附着在主人格上。</li>
 * </ol>
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerGamePacketListenerRemoteControlMixin {

    @Shadow
    public ServerPlayer player;

    @Unique
    private boolean noellesroles$isServerMainThread() {
        return this.player != null && this.player.server != null && this.player.server.isSameThread();
    }

    @Unique
    private boolean noellesroles$isHostRemotelyControlled() {
        if (!noellesroles$isServerMainThread()) {
            return false;
        }
        InControlCCA cca = InControlCCA.KEY.maybeGet(this.player).orElse(null);
        return cca != null && cca.isControlling;
    }

    @Unique
    private boolean noellesroles$isSplitSpectatorAttached() {
        if (!noellesroles$isServerMainThread()) {
            return false;
        }
        SplitPersonalityComponent spc = SplitPersonalityComponent.KEY.maybeGet(this.player).orElse(null);
        return spc != null && spc.isMerged() && spc.isSecondPersonality();
    }

    @Inject(method = "handleMovePlayer", at = @At("HEAD"), cancellable = true)
    private void noellesroles$blockHostMove(ServerboundMovePlayerPacket packet, CallbackInfo ci) {
        if (noellesroles$isHostRemotelyControlled()) {
            ci.cancel();
        }
    }

    @Inject(method = "handleMoveVehicle", at = @At("HEAD"), cancellable = true)
    private void noellesroles$blockHostVehicleMove(ServerboundMoveVehiclePacket packet, CallbackInfo ci) {
        if (noellesroles$isHostRemotelyControlled()) {
            ci.cancel();
        }
    }

    @Inject(method = "handlePaddleBoat", at = @At("HEAD"), cancellable = true)
    private void noellesroles$blockHostPaddle(ServerboundPaddleBoatPacket packet, CallbackInfo ci) {
        if (noellesroles$isHostRemotelyControlled()) {
            ci.cancel();
        }
    }

    @Inject(method = "handlePlayerInput", at = @At("HEAD"), cancellable = true)
    private void noellesroles$blockPlayerInput(ServerboundPlayerInputPacket packet, CallbackInfo ci) {
        if (noellesroles$isHostRemotelyControlled() || noellesroles$isSplitSpectatorAttached()) {
            ci.cancel();
        }
    }

    @Inject(method = "handleSetCarriedItem", at = @At("HEAD"), cancellable = true)
    private void noellesroles$blockHostCarriedItem(ServerboundSetCarriedItemPacket packet, CallbackInfo ci) {
        if (noellesroles$isHostRemotelyControlled()) {
            ci.cancel();
        }
    }

    @Inject(method = "handleUseItem", at = @At("HEAD"), cancellable = true)
    private void noellesroles$blockHostUseItem(ServerboundUseItemPacket packet, CallbackInfo ci) {
        if (noellesroles$isHostRemotelyControlled()) {
            ci.cancel();
        }
    }

    @Inject(method = "handleUseItemOn", at = @At("HEAD"), cancellable = true)
    private void noellesroles$blockHostUseItemOn(ServerboundUseItemOnPacket packet, CallbackInfo ci) {
        if (noellesroles$isHostRemotelyControlled()) {
            ci.cancel();
        }
    }

    @Inject(method = "handleInteract", at = @At("HEAD"), cancellable = true)
    private void noellesroles$blockHostInteract(ServerboundInteractPacket packet, CallbackInfo ci) {
        if (noellesroles$isHostRemotelyControlled()) {
            ci.cancel();
        }
    }

    @Inject(method = "handlePlayerAction", at = @At("HEAD"), cancellable = true)
    private void noellesroles$blockHostAction(ServerboundPlayerActionPacket packet, CallbackInfo ci) {
        if (noellesroles$isHostRemotelyControlled()) {
            ci.cancel();
        }
    }

    @Inject(method = "handlePlayerCommand", at = @At("HEAD"), cancellable = true)
    private void noellesroles$blockHostCommand(ServerboundPlayerCommandPacket packet, CallbackInfo ci) {
        if (noellesroles$isHostRemotelyControlled()) {
            ci.cancel();
        }
    }

    @Inject(method = "handleTeleportToEntityPacket", at = @At("HEAD"), cancellable = true)
    private void noellesroles$blockSpectatorTeleport(ServerboundTeleportToEntityPacket packet, CallbackInfo ci) {
        if (noellesroles$isSplitSpectatorAttached()
                || (noellesroles$isServerMainThread() && SpectatorTeleportRules.blocked(player))) {
            ci.cancel();
        }
    }
}
