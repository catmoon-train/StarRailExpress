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

package org.agmas.noellesroles.mixin.roles.undead_lord;

import io.wifi.starrailexpress.network.original.GunShootPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.content.entity.UndeadEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 让所有走 {@code GunShootPayload} 的枪械（左轮 / 德林加 / 制式左轮 / 警长 / 巡警 / 015 / 处刑枪等）
 * 都能击杀亡灵之主召唤的亡灵实体（服务端结算）。
 *
 * <p>
 * 与 {@code CommandBlockCrackGunMixin} 一致：不取消原射击，枪声、冷却、弹道照常；
 * 其它射击入口（狙击枪、强盗左轮、自定义枪械道具）各自调用 {@link UndeadEntity#shotByGun}。
 * 客户端能否瞄准到亡理由各枪械的目标拾取负责（见 {@link UndeadEntity#isGunTarget}）。
 */
@Mixin(GunShootPayload.Receiver.class)
public class UndeadGunPayloadMixin {
    @Inject(method = "receive", at = @At("HEAD"))
    private void handleUndeadTarget(GunShootPayload payload, ServerPlayNetworking.Context context, CallbackInfo ci) {
        ServerPlayer player = context.player();
        // 与手枪正常射程一致，避免伪造远端实体编号隔空击杀。
        if (player.serverLevel().getEntity(payload.target()) instanceof UndeadEntity undead
                && undead.distanceToSqr(player) <= 30.0D * 30.0D) {
            undead.shotByGun(player);
        }
    }
}
