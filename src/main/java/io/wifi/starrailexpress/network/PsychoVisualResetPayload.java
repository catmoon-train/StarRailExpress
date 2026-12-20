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

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * 服务端强制结束某位玩家的疯狂模式（psycho）时下发的兜底重置包。
 *
 * <p>疯狂模式的后处理滤镜（褪色 + 对比拉伸）、精神状态栏、疯魔皮肤全部由客户端本地副本
 * （{@link SREPlayerPsychoComponent#psychoTicks}）驱动。正常收尾链路走 CCA 同步，
 * 但一些强制收尾（例如被鹈鹕吞进肚子里、野人魔了形态被提前打断）发生在玩家已经变成旁观者
 * 或同一 tick 内多次改写状态的场合，客户端副本可能无法及时归零，于是人已经离开疯狂模式、
 * 计时栏也消失了，屏幕上那层疯狂模式滤镜却还留着。
 *
 * <p>这个包不复用 CCA 同步，而是让客户端把本地疯狂模式副本直接清零，并顺手清掉
 * 皮肤缓存、精神状态栏与本地视觉效果累计量，保证滤镜一定随疯狂模式一起结束。
 * 包本身无字段（{@link StreamCodec#unit}），接收器只做薄转发，真正的重置逻辑在
 * {@link SREClient#resetLocalPlayerPsychoVisuals()}。
 */
public record PsychoVisualResetPayload() implements CustomPacketPayload {
    public static final Type<PsychoVisualResetPayload> ID = new Type<>(
            ResourceLocation.fromNamespaceAndPath(SRE.MOD_ID, "psycho_visual_reset"));
    public static final StreamCodec<FriendlyByteBuf, PsychoVisualResetPayload> CODEC =
            StreamCodec.unit(new PsychoVisualResetPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }

    /** 客户端接收：只做薄转发，重置逻辑放在客户端 Handler 里。 */
    @Environment(EnvType.CLIENT)
    public static void registerReceiver() {
        ClientPlayNetworking.registerGlobalReceiver(ID, (payload, context) ->
                context.client().execute(SREClient::resetLocalPlayerPsychoVisuals));
    }
}
