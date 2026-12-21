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

package io.wifi.starrailexpress.mixin.network;

import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundPlayerChatPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerCommonPacketListenerImpl.class)
public class ServerChatPacketFilterMixin {
    /**
     * 鹈鹕肚内玩家只能听到鹈鹕和同肚玩家的专用频道；已死亡（旁观）玩家的普通聊天不能进入。
     * 这里在发包端按接收者过滤，不影响其他玩家正常聊天。
     */
    @Inject(method = "send(Lnet/minecraft/network/protocol/Packet;)V", at = @At("HEAD"), cancellable = true)
    private void sre$hideDeadChatFromPelicanBelly(Packet<?> packet, CallbackInfo ci) {
        if (!(packet instanceof ClientboundPlayerChatPacket chatPacket)) {
            return;
        }
        if (!((Object) this instanceof ServerGamePacketListenerImpl gameListener)) {
            return;
        }
        ServerPlayer receiver = gameListener.player;
        if (receiver == null) {
            return;
        }
        // 私聊、队伍消息可能直接发给接收者，不经过普通聊天的广播事件。
        ServerPlayer sender = receiver.server.getPlayerList().getPlayer(chatPacket.sender());
        if (io.wifi.starrailexpress.game.modes.funny.SREVolunteerOpenSelectGameMode.isDraftMuted(sender)
                || (sender != null && PelicanManager.isStashed(receiver) && GameUtils.isPlayerSpectator(sender))) {
            ci.cancel();
        }
    }
}
