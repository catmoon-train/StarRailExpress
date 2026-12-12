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

package io.wifi.starrailexpress.mixin.world;

import io.wifi.starrailexpress.network.traffic.TrafficOptimization;
import io.wifi.starrailexpress.network.traffic.TrafficPriority;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 原版粒子包的接收者裁剪。
 *
 * <p><b>原版行为</b>：{@code ServerLevel#sendParticles} 把粒子包发给「该世界内、
 * 距发射点 32 格内」的每一位玩家（{@code closerToCenterThan(pos, 32.0)}）。
 * 原版已经有一层距离裁剪，但 32 格在 60 人挤在一起的场景里几乎等于全服下发。
 *
 * <p><b>本 mixin 做什么</b>：在原版判定之前加一道<b>更严格</b>的距离闸门
 * （配置项 {@code trafficParticleSendRange}），把更远的玩家直接排除，
 * 那个包根本不会产生。判定语义与原版一致（同样按玩家所在方块中心到发射点算距离），
 * 只是半径更小。
 *
 * <p><b>不做什么</b>：不改粒子的数量、类型、速度等任何参数；不拦截
 * {@code overrideLimiter=true} 的单玩家路径（那是调用方明确要求「无视距离发给某个人」）；
 * 配置为 0（默认）时完全旁路，行为与原版逐字节一致。
 *
 * <p><b>降级联动</b>：带宽超预算时粒子属于装饰性消息（{@link TrafficPriority#P2_DECORATIVE}），
 * 是「优先暂停」的一类，这里直接不发包。
 */
@Mixin(ServerLevel.class)
public abstract class ServerLevelParticleMixin {

    /** 单个粒子包的估算字节数（含包 id 与各字段），用于出站流量计量。 */
    private static final int ESTIMATED_PACKET_BYTES = 61;

    /**
     * 在原版的距离判定之前加一道可配置的额外闸门。
     */
    @Inject(
            method = "sendParticles(Lnet/minecraft/server/level/ServerPlayer;ZDDDLnet/minecraft/network/protocol/Packet;)Z",
            at = @At("HEAD"),
            cancellable = true,
            require = 0)
    private void sre$cullDistantParticleRecipient(ServerPlayer player, boolean overrideLimiter,
            double x, double y, double z, Packet<?> packet, CallbackInfoReturnable<Boolean> cir) {
        if (overrideLimiter || !TrafficOptimization.enabled() || player == null) {
            return;
        }
        if (TrafficOptimization.guard().shouldDrop(TrafficPriority.P2_DECORATIVE)) {
            cir.setReturnValue(false);
            return;
        }
        int range = TrafficOptimization.particleSendRange();
        if (range <= 0) {
            return;
        }
        BlockPos playerPos = player.blockPosition();
        double dx = (playerPos.getX() + 0.5D) - x;
        double dy = (playerPos.getY() + 0.5D) - y;
        double dz = (playerPos.getZ() + 0.5D) - z;
        if (dx * dx + dy * dy + dz * dz >= (double) range * range) {
            cir.setReturnValue(false);
        }
    }

    /**
     * 记录实际发出的粒子包，供带宽预算守护判断当前出站速率。
     */
    @Inject(
            method = "sendParticles(Lnet/minecraft/server/level/ServerPlayer;ZDDDLnet/minecraft/network/protocol/Packet;)Z",
            at = @At("RETURN"),
            require = 0)
    private void sre$countSentParticle(ServerPlayer player, boolean overrideLimiter,
            double x, double y, double z, Packet<?> packet, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && TrafficOptimization.isMeteringActive()) {
            TrafficOptimization.meter().recordVanillaPackets(1, ESTIMATED_PACKET_BYTES);
        }
    }
}
