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

package io.wifi.starrailexpress.roster.pool;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.content.vote.network.RolePoolSyncS2CPacket;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

/** 服务端职业池同步协调器：把当前池子快照推送给在线玩家。 */
public final class RolePoolSyncServer {

    private RolePoolSyncServer() {
    }

    /** 向所有在线玩家发送当前快照。 */
    public static void sendToAll() {
        if (SRE.SERVER == null) {
            return;
        }
        RolePoolSyncS2CPacket packet = new RolePoolSyncS2CPacket(RolePoolRegistry.snapshotJson());
        for (var player : SRE.SERVER.getPlayerList().getPlayers()) {
            ServerPlayNetworking.send(player, packet);
        }
    }
}
