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

package org.agmas.noellesroles.game.modifier.refugee;

import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.component.DeathPenaltyComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.events.NRDeathEvents;
import org.jetbrains.annotations.Nullable;

import java.util.Iterator;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 亡命徒时刻（难民修饰符触发）期间的「临时旁观」限制。
 *
 * <p>
 * 阿蒙、轮盘恶魔、对立双刃、南方大蟑螂这四个职业在亡命徒时刻开启时会被直接切到旁观模式，
 * 不经过真正的死亡流程，因此拿不到其它死者旁观时拥有的全部限制。这里统一补齐：
 * </p>
 * <ul>
 * <li>死亡惩罚：走 {@link NRDeathEvents#handleDeathPenalty(Player)} 同一套判定（阴谋家 / 无我 / 无妄存活时永久惩罚、
 * 亡命徒存活时镜头锁定亡命徒等）；</li>
 * <li>玩家语音隔离 {@link ModEffects#PLAYER_VOICE_ISOLATION}、禁止聊天 {@link ModEffects#CHAT_BAN}、语音禁言
 * {@link ModEffects#VOICE_SILENCE} 三个现成的药水效果。</li>
 * </ul>
 *
 * <p>
 * 亡命徒时刻结束、玩家恢复正常存活后，{@link #tick(ServerLevel, boolean)} 会把这三个效果与死亡惩罚一起清掉。
 * 整局状态由时间回溯还原时（恢复节点早于本类施加的惩罚与效果），也会自然回到施加前状态。
 * </p>
 */
public final class LooseEndSpectatorRules {

    /** 被亡命徒时刻临时压制为旁观的玩家；掉线玩家保留到时刻结束，重连后继续维护。 */
    private static final Set<UUID> TEMPORARY_SPECTATORS = ConcurrentHashMap.newKeySet();

    private LooseEndSpectatorRules() {
    }

    /** 记录一名刚被亡命徒时刻切到旁观的存活玩家（必须在切旁观之后调用）。 */
    public static void markSuspended(@Nullable Player player) {
        if (player != null && player.isSpectator()) {
            TEMPORARY_SPECTATORS.add(player.getUUID());
        }
    }

    /** 该玩家当前是否属于亡命徒时刻的临时旁观者。 */
    public static boolean isTemporarilySuspended(@Nullable Player player) {
        return player != null && TEMPORARY_SPECTATORS.contains(player.getUUID());
    }

    /**
     * 每服务端 tick 维护临时旁观限制：时刻期间补齐缺失的死亡惩罚与药水效果，
     * 时刻结束或玩家恢复存活后清理，保证不残留到下一局。
     *
     * @param level          服务端世界
     * @param refugeeActive  亡命徒时刻是否仍在进行（{@code RefugeeComponent#isAnyRevivals}）
     */
    public static void tick(ServerLevel level, boolean refugeeActive) {
        if (TEMPORARY_SPECTATORS.isEmpty()) {
            return;
        }
        var server = level.getServer();
        // RefugeeComponent 每个维度各一份，只有触发时刻的世界 isAnyRevivals 为真；
        // 不能把其它维度传入的 false 当作时刻结束，否则下界 / 末地一 tick 就会把记录整批清掉。
        boolean active = refugeeActive || anyDesperadoActive(server);
        Iterator<UUID> iterator = TEMPORARY_SPECTATORS.iterator();
        while (iterator.hasNext()) {
            UUID id = iterator.next();
            ServerPlayer player = server == null ? null : server.getPlayerList().getPlayer(id);
            if (player != null) {
                if (!active) {
                    // 亡命徒时刻结束：专用死亡惩罚与限制只在此时解除。
                    clear(player);
                    iterator.remove();
                } else {
                    // 时刻进行期间无论玩家当前是否仍是旁观、身处哪个维度，都持续锁死这条死亡惩罚，
                    // 不能被复活、其它惩罚、整局惩罚开关或 init() 等任何路径解除。
                    apply(player);
                }
            } else if (!active) {
                // 掉线玩家：时刻结束后不再跟踪，重连时由整局重置清理。
                iterator.remove();
            }
            // 时刻进行中掉线：保留记录，重连后若仍为旁观会重新补齐限制。
        }
    }

    private static boolean anyDesperadoActive(@Nullable net.minecraft.server.MinecraftServer server) {
        if (server == null) {
            return false;
        }
        for (ServerLevel other : server.getAllLevels()) {
            if (pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent.KEY
                    .get(other).isAnyRevivals) {
                return true;
            }
        }
        return false;
    }

    /** 补齐与真正死亡旁观者一致的限制：不可解除的死亡惩罚 + 玩家语音隔离 + 禁止聊天 + 禁言。可重复调用。 */
    public static void apply(ServerPlayer player) {
        if (player == null || player.level().isClientSide()) {
            return;
        }
        DeathPenaltyComponent penalty = DeathPenaltyComponent.KEY.get(player);
        if (!penalty.hasLooseEndSpectatorPenalty()) {
            // 复用统一判定补上镜头限制与提示，再锁死为不可解除的亡命徒临时旁观惩罚。
            if (!penalty.hasPenalty()) {
                NRDeathEvents.handleDeathPenalty(player);
            }
            penalty.setLooseEndSpectatorPenalty(true);
        }
        addEffect(player, ModEffects.PLAYER_VOICE_ISOLATION);
        addEffect(player, ModEffects.CHAT_BAN);
        addEffect(player, ModEffects.VOICE_SILENCE);
    }

    /** 解除临时旁观限制。仅应在亡命徒时刻结束时调用。可重复调用。 */
    public static void clear(ServerPlayer player) {
        if (player == null || player.level().isClientSide()) {
            return;
        }
        player.removeEffect(ModEffects.PLAYER_VOICE_ISOLATION);
        player.removeEffect(ModEffects.CHAT_BAN);
        player.removeEffect(ModEffects.VOICE_SILENCE);
        DeathPenaltyComponent penalty = DeathPenaltyComponent.KEY.get(player);
        penalty.setLooseEndSpectatorPenalty(false);
        if (penalty.hasPenalty()) {
            // init() 内部会跳过整局死亡惩罚（stickyPenalty），不会误清未参与玩家的限制。
            penalty.init();
        }
    }

    private static void addEffect(ServerPlayer player, Holder<MobEffect> effect) {
        if (!player.hasEffect(effect)) {
            // -1 为无限期，只由 clear() / 整局重置 / 时间回溯还原移除。
            player.addEffect(new MobEffectInstance(effect, -1, 0, false, false, true));
        }
    }
}
