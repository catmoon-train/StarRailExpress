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

package org.agmas.noellesroles.game.roles.neutral.commander;

import de.maxhenkel.voicechat.api.VoicechatConnection;
import de.maxhenkel.voicechat.api.events.MicrophonePacketEvent;
import io.wifi.starrailexpress.api.RoleTeam;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.commands.BroadcastCommand;
import org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager;
import org.agmas.noellesroles.role.ModRoles;

public class CommanderHandler {

    /**
     * 是否能使用杀手频道。
     * <p>判定层口径：拥有杀手能力、杀手方中立、以及隐藏身份为杀手阵营的职业（魔术师）都算。
     */
    public static boolean canUseKillerChannel(SRERole role) {
        return RoleTeam.isKillerTeam(role);
    }

    public static void vcparanoidEvent(SREGameWorldComponent gameWorldComponent, ServerPlayer player,
            MicrophonePacketEvent event) {
        var api = event.getVoicechat();
        if (gameWorldComponent.isRole(player, ModRoles.COMMANDER)) {
            if (GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player)) {
                var napc = SREAbilityPlayerComponent.KEY.get(player);
                if (napc.status == 1) { // 给杀手广播
                    event.cancel();
                    player.level().players().forEach((p) -> {
                        if (PelicanManager.isExcludedFromOtherRoleChannels(p, gameWorldComponent))
                            return;
                        if (p.getUUID() != player.getUUID()) {
                            var role = gameWorldComponent.getRole(p.getUUID());
                            if (role == null)
                                return;
                            if (!canUseKillerChannel(role))
                                return;
                            VoicechatConnection con = api.getConnectionOf(p.getUUID());
                            if (con != null && con.isInstalled() && con.isConnected()) {
                                api.sendLocationalSoundPacketTo(con, event.getPacket()
                                        .locationalSoundPacketBuilder()
                                        .position(api.createPosition(p.getX(), p.getY(), p.getZ()))
                                        .distance((float) api.getVoiceChatDistance())
                                        .build());
                            }
                        }
                    });
                    return;
                }
            }
        } else {
            var role = gameWorldComponent.getRole(player);
            if (!canUseKillerChannel(role))
                return;
            player.server.getPlayerList().getPlayers().forEach(p -> {
                if (PelicanManager.isExcludedFromOtherRoleChannels(p, gameWorldComponent))
                    return;
                if (gameWorldComponent.isRole(p, ModRoles.COMMANDER)) {
                    var napc = SREAbilityPlayerComponent.KEY.get(p);
                    if (napc.status == 1) {
                        VoicechatConnection con = api.getConnectionOf(p.getUUID());
                        if (con != null && con.isInstalled() && con.isConnected()) {
                            api.sendLocationalSoundPacketTo(con, event.getPacket()
                                    .locationalSoundPacketBuilder()
                                    .position(api.createPosition(p.getX(), p.getY(), p.getZ()))
                                    .distance((float) api.getVoiceChatDistance())
                                    .build());
                        }
                    }
                }
            });
        }
    }

    public static void registerChatEvent() {
        // 指挥官说话
        ServerMessageEvents.ALLOW_CHAT_MESSAGE.register((message, serverPlayer, bound) -> {
            SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(serverPlayer.level());
            if (gameWorldComponent.isRole(serverPlayer, ModRoles.COMMANDER)) {
                if (!GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(serverPlayer)) {
                    return true;
                }
                var napc = SREAbilityPlayerComponent.KEY.get(serverPlayer);
                if (napc.status == 1) { // 杀手频道
                    var broadcastMessage = Component
                            .translatable("message.commander.broadcast_prefix",
                                    Component.literal("").append(serverPlayer.getDisplayName())
                                            .withStyle(ChatFormatting.GREEN),
                                    Component.literal(message.signedContent()).withStyle(ChatFormatting.WHITE))
                            .withStyle(ChatFormatting.LIGHT_PURPLE);
                    serverPlayer.getServer().getPlayerList().getPlayers().forEach((p) -> {
                        if (PelicanManager.isExcludedFromOtherRoleChannels(p, gameWorldComponent))
                            return;
                        var role = gameWorldComponent.getRole(p.getUUID());
                        if (role == null)
                            return;
                        if (!GameUtils.isPlayerAliveAndSurvival(p)) {
                            p.displayClientMessage(broadcastMessage, false);
                        }
                        if (!canUseKillerChannel(role)) {
                            return;
                        }
                        BroadcastCommand.BroadcastMessage(p, broadcastMessage);
                        p.displayClientMessage(broadcastMessage, false);
                    });
                    return false;
                }
            }
            return true;
        });
        // 杀手说话
        ServerMessageEvents.ALLOW_CHAT_MESSAGE.register((message, serverPlayer, bound) -> {
            SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(serverPlayer.level());
            if(GameUtils.isPlayerSpectatingOrCreative(serverPlayer))
                return true;
            if (gameWorldComponent.isRole(serverPlayer, ModRoles.COMMANDER))
                return true;
            var role = gameWorldComponent.getRole(serverPlayer.getUUID());
            if (role == null)
                return true;
            if (!canUseKillerChannel(role))
                return true;

            serverPlayer.server.getPlayerList().getPlayers().forEach((p) -> {
                if (PelicanManager.isExcludedFromOtherRoleChannels(p, gameWorldComponent))
                    return;
                if (gameWorldComponent.isRole(p, ModRoles.COMMANDER)) {
                    var napc = SREAbilityPlayerComponent.KEY.get(p);
                    if (napc.status == 1) { // 杀手频道
                        var broadcastMessage = Component
                                .translatable("message.commander.recieve_broadcast_prefix",
                                        Component.literal("").append(serverPlayer.getDisplayName())
                                                .withStyle(ChatFormatting.GREEN),
                                        Component.literal(message.signedContent()).withStyle(ChatFormatting.WHITE))
                                .withStyle(ChatFormatting.DARK_PURPLE);
                        BroadcastCommand.BroadcastMessage(p, broadcastMessage);
                    }
                }
            });
            return true;

        });

    }

    public static void tryActiveAbility(ServerPlayer player) {
        var napc = SREAbilityPlayerComponent.KEY.get(player);
        if (napc.status == 1) {
            napc.status = -1;
            player.displayClientMessage(Component
                    .translatable("message.commander.channel.change",
                            Component.translatable("message.commander.channel.normal").withStyle(ChatFormatting.GREEN))
                    .withStyle(ChatFormatting.GOLD), true);
            napc.sync();
        } else {
            player.displayClientMessage(Component
                    .translatable("message.commander.channel.change",
                            Component.translatable("message.commander.channel.killer").withStyle(ChatFormatting.RED))
                    .withStyle(ChatFormatting.GOLD), true);
            napc.status = 1;
            napc.sync();
        }
    }
}
