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

package io.wifi.starrailexpress.network;
import io.wifi.starrailexpress.network.traffic.TrafficOptimization;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import java.util.ArrayList;
import java.util.List;

public class NetworkHandler {
    // 优化：减少发送距离从96格到64格，减少网络占用
    // 「启动流量优化」开启后，该半径可由配置项 trafficBroadcastRange 进一步收窄。
    private static final int DEFAULT_NETWORK_RANGE = 64;

    public static void sendToNearBy(Level world, BlockPos pos, CustomPacketPayload toSend) {
        if (world instanceof ServerLevel serverWorld) {
            int range = TrafficOptimization.broadcastRange();
            if (range <= 0) {
                range = DEFAULT_NETWORK_RANGE;
            }
            double rangeSquared = (double) range * range;
            double cx = pos.getX() + 0.5D;
            double cy = pos.getY() + 0.5D;
            double cz = pos.getZ() + 0.5D;

            List<ServerPlayer> targets = new ArrayList<>();
            for (ServerPlayer player : serverWorld.players()) {
                if (player.distanceToSqr(cx, cy, cz) < rangeSquared) {
                    targets.add(player);
                }
            }
            if (!targets.isEmpty()) {
                PacketTracker.sendToClients(targets, toSend);
            }
        }
    }

    public static void sendToClientPlayer(CustomPacketPayload toSend, ServerPlayer player) {
        PacketTracker.sendToClient(player, toSend);
    }
    public static void sendToServer(CustomPacketPayload toSend) {
        ClientPlayNetworking.send(toSend);
    }
}