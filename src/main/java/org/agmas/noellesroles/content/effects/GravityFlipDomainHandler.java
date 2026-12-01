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

package org.agmas.noellesroles.content.effects;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import org.agmas.noellesroles.init.ModEffects;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 领域期间的反重力暂停 / 恢复。
 *
 * <p>领域标记（{@code ModEffects.DOMAIN_MARK}）进入时记下玩家进入前的反重力状态（无论是否处于反重力），
 *然后把药水路径和方块路径都清掉；退出时严格按快照恢复。领域里的传送、天花板、方块碰撞
 *都不应该被反重力干扰，所以进入时是「暂停」而不是「屏蔽判定」：
 *期间踩到反重力方块或喝下药水不会被记下，退出后玩家立刻回到进入前的重力方向。
 */
public final class GravityFlipDomainHandler {

    private record Saved(boolean blockFlipped, @Nullable MobEffectInstance potion) {
    }

    /** 当前被领域暂停的反重力状态。 */
    private static final Map<UUID, Saved> SUSPENDED = new ConcurrentHashMap<>();

    private GravityFlipDomainHandler() {
    }

    public static boolean isSuspended(UUID playerId) {
        return SUSPENDED.containsKey(playerId);
    }

    /** 进入领域：清掉两条反重力路径，并存下进入前的状态（即使当前没有反重力也要存）。 */
    public static void onDomainEntered(ServerPlayer player) {
        if (player == null || player.level().isClientSide()) {
            return;
        }
        UUID id = player.getUUID();
        if (SUSPENDED.containsKey(id)) {
            return;
        }
        boolean blockFlipped = GravityFlipManager.isFlipped(player);
        MobEffectInstance potion = player.getEffect(ModEffects.GRAVITY_FLIP);
        SUSPENDED.put(id, new Saved(blockFlipped, potion == null ? null : new MobEffectInstance(potion)));
        if (potion != null) {
            player.removeEffect(ModEffects.GRAVITY_FLIP);
        }
        if (blockFlipped) {
            GravityFlipManager.setBlockFlipped(player, false);
        }
        GravityFlipManager.syncFlipState(player);
    }

    /** 退出领域：清掉期间获得的状态，严格恢复到进入前的快照（含客户端同步）。 */
    public static void onDomainExited(ServerPlayer player) {
        if (player == null || player.level().isClientSide()) {
            return;
        }
        UUID id = player.getUUID();
        Saved saved = SUSPENDED.get(id);
        if (saved == null) {
            return;
        }
        // 领域切换（移除旧标记后立刻挂新标记）不算退出，保留暂停状态。
        if (player.hasEffect(ModEffects.DOMAIN_MARK)) {
            return;
        }
        SUSPENDED.remove(id);
        if (!saved.blockFlipped && GravityFlipManager.isFlipped(player)) {
            GravityFlipManager.setBlockFlipped(player, false);
        }
        if (saved.potion == null && player.hasEffect(ModEffects.GRAVITY_FLIP)) {
            player.removeEffect(ModEffects.GRAVITY_FLIP);
        }
        if (saved.potion != null) {
            player.addEffect(new MobEffectInstance(saved.potion));
        }
        if (saved.blockFlipped) {
            GravityFlipManager.setBlockFlipped(player, true);
        }
        GravityFlipManager.syncFlipState(player);
    }

    public static void clear(UUID playerId) {
        SUSPENDED.remove(playerId);
    }

    public static void clearAll() {
        SUSPENDED.clear();
    }
}
