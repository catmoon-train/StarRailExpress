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

package org.agmas.noellesroles.packet;

import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.content.item.AirForceGunItem;
import org.agmas.noellesroles.init.ModEffects;
import org.jetbrains.annotations.NotNull;

/**
 * 空军枪械（战术冲锋枪 / 反器材重狙）的开火请求。
 *
 * <p>
 * 客户端只上报准心命中的实体编号，弹道、贯穿与伤害全部由
 * {@link AirForceGunItem#fire(ServerPlayer, ServerPlayer, ItemStack)} 在服务端结算。
 */
public record AirForceShootPayload(int target) implements CustomPacketPayload {

    public static final Type<AirForceShootPayload> ID = new Type<>(Noellesroles.id("airforce_shoot"));
    public static final StreamCodec<FriendlyByteBuf, AirForceShootPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.INT, AirForceShootPayload::target, AirForceShootPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }

    public static class Receiver implements ServerPlayNetworking.PlayPayloadHandler<AirForceShootPayload> {
        @Override
        public void receive(@NotNull AirForceShootPayload payload, ServerPlayNetworking.@NotNull Context context) {
            ServerPlayer player = context.player();
            if (player.isSpectator() || player.hasEffect(ModEffects.USED_BANED)) {
                return;
            }
            ItemStack held = player.getMainHandItem();
            if (!(held.getItem() instanceof AirForceGunItem gun)) {
                return;
            }
            if (player.getCooldowns().isOnCooldown(gun)) {
                return;
            }
            Entity reported = payload.target() < 0 ? null : player.serverLevel().getEntity(payload.target());
            ServerPlayer target = reported instanceof ServerPlayer sp && GameUtils.isPlayerAliveAndSurvival(sp) ? sp
                    : null;
            gun.fire(player, target, held);
        }
    }
}
