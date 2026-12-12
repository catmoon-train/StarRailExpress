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

package pro.fazeclan.river.stupid_express.mixin.modifier.split_personality;

import io.wifi.starrailexpress.network.MinigameQuestPayload;
import io.wifi.starrailexpress.network.OpenClueArchivePayload;
import net.exmo.sre.client.chat.OpenChatDialoguePayload;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.agmas.noellesroles.game.modes.echo.economy.EchoVendingOpenPayload;
import org.agmas.noellesroles.game.roles.innocence.fool.FoolOpenTarotVoteS2CPacket;
import org.agmas.noellesroles.packet.*;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SplitPersonalityComponent;

@Mixin(ServerCommonPacketListenerImpl.class)
public abstract class SplitPersonalityUiRedirectMixin {

    @Inject(method = "send(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketSendListener;)V", at = @At("HEAD"), cancellable = true)
    private void splitPersonality$redirectUiPacket(Packet<?> packet, @Nullable PacketSendListener listener, CallbackInfo ci) {
        if (!((Object) this instanceof ServerGamePacketListenerImpl gameListener)) {
            return;
        }
        ServerPlayer target = gameListener.player;
        // 仅在服务端主线程安全读写 CCA 组件
        if (target == null || target.server == null || !target.server.isSameThread()) {
            return;
        }
        if (!(packet instanceof ClientboundCustomPayloadPacket customPkt)) {
            return;
        }
        if (!splitPersonality$isRedirectableUiPayload(customPkt.payload())) {
            return;
        }
        ServerPlayer controller = SplitPersonalityComponent.resolveActiveController(target);
        if (controller != null && controller != target && controller.connection != null) {
            controller.connection.send(packet, listener);
            ci.cancel();
        }
    }

    @Unique
    private static boolean splitPersonality$isRedirectableUiPayload(CustomPacketPayload payload) {
        return payload instanceof OpenVendingMachinesScreenS2CPacket
                || payload instanceof VendingBuyMessageCallBackS2CPacket
                || payload instanceof OpenLotteryMachineScreenS2CPacket
                || payload instanceof LotteryMachineResultS2CPacket
                || payload instanceof OpenSupplyCrateScreenS2CPacket
                || payload instanceof OpenLockGuiS2CPacket
                || payload instanceof OpenKeyForgeGuiS2CPacket
                || payload instanceof OpenWeightliftingMinigameS2CPacket
                || payload instanceof OpenScreenPayload
                || payload instanceof InsuranceOpenS2CPacket
                || payload instanceof LoanContractOpenS2CPacket
                || payload instanceof MediumSeanceOpenS2CPacket
                || payload instanceof ReasonerOpenScreenS2CPacket
                || payload instanceof RivalBladesOpenFactionS2CPacket
                || payload instanceof FoolOpenTarotVoteS2CPacket
                || payload instanceof EchoVendingOpenPayload
                || payload instanceof OpenChatDialoguePayload
                || payload instanceof OpenClueArchivePayload
                || payload instanceof MinigameQuestPayload.OpenGame
                || payload instanceof MinigameQuestPayload.OpenConfig;
    }
}
