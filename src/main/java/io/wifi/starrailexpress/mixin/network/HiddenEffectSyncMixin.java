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

package io.wifi.starrailexpress.mixin.network;

import io.wifi.starrailexpress.network.traffic.TrafficOptimization;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 「隐藏药水效果」跨玩家广播的统一节流。
 *
 * <p><b>背景</b>：原版只把玩家的 {@code MobEffect} 下发给他自己，因此模组里有一批
 * 「只作信息载体」的效果必须额外广播给其他客户端——语音特效、里世界描边、隐身脚步、
 * 换维度特效、伪装、真皮同步等，共 8 个广播器。它们全都是每 10~20 tick 无条件重发一次
 * {@link ClientboundUpdateMobEffectPacket} 给除自己以外的所有玩家，60 人时这是全项目
 * 最大的包数放大源（最坏每 10 tick 数千个包）。
 *
 * <p><b>本 mixin 做什么</b>：在「向单个客户端发送」这一层，对隐藏效果的<b>续期包</b>
 * 做统一最小间隔节流——同一个（接收方, 实体, 效果）在间隔内只放行一个续期包，其余直接丢弃。
 * 由于下发的时长（{@code effectDurationTicks}）已由各广播器拉长到远大于间隔，
 * 客户端的效果不会在两次续期之间到期，功能完全不受影响。
 *
 * <p><b>为什么放在这一层</b>：8 个广播器分布在三个不同的包里、各自有一份刷新间隔常量，
 * 逐个改造容易漏且难以保持一致；收敛到发送层只需一处即可覆盖全部。
 *
 * <p><b>节流键必须包含接收方</b>：广播器是「一个包发给所有人」，
 * 如果只用 (实体, 效果) 做键，第一个接收者会把这一轮的时间戳写进去，
 * 后面所有接收者都会被误判成「间隔内重复」而丢掉包——
 * 结果就是同一帧里只有一个人收到伪装/描边/语音等隐藏效果（渡鸦伪装失效即由此而来）。
 * 因此键里再加上接收方的连接标识，保证「每个接收方各自节流一次」。
 *
 * <p><b>安全性</b>：
 * <ul>
 *   <li>只拦截 {@link ClientboundUpdateMobEffectPacket}；</li>
 *   <li><b>「流量优化」总开关关闭时完全旁路</b>（{@code TrafficOptimization#hiddenEffectThrottleIntervalTicks()}
 *       返回 0），行为与优化前逐字节一致；</li>
 *   <li>只节流「隐藏的」信息载体效果（不显示图标的那些），真实药水效果不受影响；</li>
 *   <li>移除包（{@code ClientboundRemoveMobEffectPacket}）不拦截，效果消失仍能立即通知客户端。</li>
 * </ul>
 */
@Mixin(ServerCommonPacketListenerImpl.class)
public abstract class HiddenEffectSyncMixin {

    /**
     * 节流键：(接收方连接标识, 实体 id, 效果 id) → 上次放行续期包的时间戳（毫秒）。
     *
     * @param receiver 接收方连接的标识（{@code System.identityHashCode}）
     * @param entityId 被作用实体的 id
     * @param effectHash 效果的注册 id 哈希
     */
    private record ThrottleKey(int receiver, int entityId, int effectHash) {
    }

    private static final Map<ThrottleKey, Long> LAST_SYNC = new ConcurrentHashMap<>();

    @Inject(method = "send(Lnet/minecraft/network/protocol/Packet;)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void tmm$throttleHiddenEffectSync(Packet<?> packet, CallbackInfo ci) {
        // 节流是「流量优化」总开关引入的行为：总开关关闭时必须完全旁路，
        // 否则没开优化也会拦截隐藏效果续期包（伪装/描边/语音等会大面积失效）。
        int interval = TrafficOptimization.hiddenEffectThrottleIntervalTicks();
        if (interval <= 0) {
            return;
        }
        if (!(packet instanceof ClientboundUpdateMobEffectPacket update)) {
            return;
        }
        // 只节流「隐藏的」信息载体效果：不显示图标的那些。
        if (update.isEffectVisible()) {
            return;
        }
        int effectHash = update.getEffect().unwrapKey()
                .map(key -> key.registryKey().hashCode())
                .orElse(update.getEffect().value().hashCode());
        // 接收方也要参与键计算：广播是「一个包发给所有人」，
        // 只按 (实体, 效果) 节流会让同一轮里除第一个接收者外的人全部收不到包。
        ThrottleKey key = new ThrottleKey(System.identityHashCode(this), update.getEntityId(), effectHash);
        long now = System.currentTimeMillis();
        Long last = LAST_SYNC.get(key);
        if (last != null && now - last < interval * 50L) {
            ci.cancel();
            return;
        }
        LAST_SYNC.put(key, now);
    }
}
