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

package io.wifi.starrailexpress.content.vote.client;

import io.wifi.starrailexpress.content.vote.network.RolePoolSyncS2CPacket;
import io.wifi.starrailexpress.content.vote.network.VoteSyncS2CPacket;
import io.wifi.starrailexpress.roster.pool.RolePoolRegistry;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;

public class VoteClientReceiver {
    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(RolePoolSyncS2CPacket.TYPE, (packet, context) -> {
            context.client().execute(() -> RolePoolRegistry.applyClientSnapshot(packet.json()));
        });
        ClientPlayNetworking.registerGlobalReceiver(VoteSyncS2CPacket.TYPE, (packet, context) -> {
            Minecraft client = context.client();
            client.execute(() -> {
                ClientVoteCache.updateFromPacket(packet);
                if (packet.active()) {
                    if (client.screen instanceof GameModeVoteScreen screen) {
                        screen.updateData(packet);
                    } else if (client.screen instanceof RolePoolVoteScreen screen) {
                        screen.updateData(packet);
                    } else if (client.screen instanceof VoteScreen screen) {
                        // 更新屏幕数据
                        screen.updateData(packet);
                    } else if (packet.hasOptions()) {
                        if (ClientVoteCache.isRolePoolVote()) {
                            // 模式投票 → 职业池投票：切换时播放过场
                            if (client.screen instanceof GameModeVoteScreen) {
                                VoteFlowTransition.armModeToPool();
                            }
                            client.setScreen(new RolePoolVoteScreen());
                        } else if (ClientVoteCache.isGameModeVote()) {
                            client.setScreen(new GameModeVoteScreen());
                        } else {
                            client.setScreen(new VoteScreen()); // 无参构造
                        }
                    }
                } else {
                    // 投票结束，关闭屏幕
                    if (client.screen instanceof RolePoolVoteScreen) {
                        VoteFlowTransition.armPoolToMap();
                        client.screen.onClose();
                    } else if (client.screen instanceof VoteScreen) {
                        client.screen.onClose();
                    } else if (client.screen instanceof GameModeVoteScreen) {
                        // 后面若是职业池投票，会由上面 role_pool 分支重新装填过场文案
                        client.screen.onClose();
                    }
                }
            });
        });
    }
}
