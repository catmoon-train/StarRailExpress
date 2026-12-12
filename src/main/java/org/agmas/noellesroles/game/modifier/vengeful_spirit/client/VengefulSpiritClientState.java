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

package org.agmas.noellesroles.game.modifier.vengeful_spirit.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import org.agmas.noellesroles.packet.VengefulSpiritStateS2CPacket;

import java.util.UUID;

/**
 * 怨灵附身状态的客户端缓存。
 *
 * <p>服务端在「怨灵死亡触发修饰符并附身到击杀者身上」时下发一次，
 * 解除附身时再下发一次空状态，客户端据此渲染屏幕中央下方的提示。
 */
public final class VengefulSpiritClientState {
    private static volatile boolean possessing;
    private static volatile UUID targetUuid;
    private static volatile String targetName = "";
    private static boolean registered;

    private VengefulSpiritClientState() {
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        ClientPlayNetworking.registerGlobalReceiver(VengefulSpiritStateS2CPacket.ID,
                (payload, context) -> context.client().execute(() -> apply(payload)));
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> clear());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clear());
    }

    public static void apply(VengefulSpiritStateS2CPacket payload) {
        possessing = payload.possessing();
        targetUuid = payload.targetUuid();
        targetName = payload.targetName() == null ? "" : payload.targetName();
    }

    public static void clear() {
        possessing = false;
        targetUuid = null;
        targetName = "";
    }

    public static boolean isPossessing() {
        return possessing;
    }

    public static UUID targetUuid() {
        return targetUuid;
    }

    public static String targetName() {
        return targetName;
    }
}
