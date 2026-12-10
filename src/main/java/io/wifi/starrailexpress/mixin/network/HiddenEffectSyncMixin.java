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
 * 做统一最小间隔节流——同一个（实体, 效果）在间隔内只放行一个续期包，其余直接丢弃。
 * 由于下发的时长（{@code effectDurationTicks}）已由各广播器拉长到远大于间隔，
 * 客户端的效果不会在两次续期之间到期，功能完全不受影响。
 *
 * <p><b>为什么放在这一层</b>：8 个广播器分布在三个不同的包里、各自有一份刷新间隔常量，
 * 逐个改造容易漏且难以保持一致；收敛到发送层只需一处即可覆盖全部。
 *
 * <p><b>安全性</b>：
 * <ul>
 *   <li>只拦截 {@link ClientboundUpdateMobEffectPacket}；间隔为 0（未启用优化）时完全旁路；</li>
 *   <li>只节流「隐藏的」信息载体效果（不显示图标的那些），真实药水效果不受影响；</li>
 *   <li>移除包（{@code ClientboundRemoveMobEffectPacket}）不拦截，效果消失仍能立即通知客户端。</li>
 * </ul>
 */
@Mixin(ServerCommonPacketListenerImpl.class)
public abstract class HiddenEffectSyncMixin {

    /** (实体 id, 效果 id) → 上次放行续期包的时间戳（毫秒）。 */
    private static final Map<Long, Long> LAST_SYNC = new ConcurrentHashMap<>();

    @Inject(method = "send(Lnet/minecraft/network/protocol/Packet;)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void tmm$throttleHiddenEffectSync(Packet<?> packet, CallbackInfo ci) {
        int interval = TrafficOptimization.effectSyncIntervalTicks();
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
        long key = ((long) update.getEntityId() << 32) | (effectHash & 0xFFFFFFFFL);
        long now = System.currentTimeMillis();
        Long last = LAST_SYNC.get(key);
        if (last != null && now - last < interval * 50L) {
            ci.cancel();
            return;
        }
        LAST_SYNC.put(key, now);
    }
}
