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

package org.agmas.harpymodloader.modifiers;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.harpymodloader.events.GameInitializeEvent;
import org.agmas.harpymodloader.events.ModifierAssigned;
import org.agmas.harpymodloader.events.ModifierRemoved;
import org.agmas.noellesroles.utils.RoleUtils;
import org.agmas.noellesroles.game.roles.killer.navigator.NavigatorRole;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/**
 * 「连锁型修饰符」的统一处理：类似恋人 / 双重人格 / 双生之子 —— 被分配时还会把<b>同一个</b>修饰符
 * 随机分给另一名玩家。
 *
 * <p>
 * 声明方式：{@link SREModifier#setChainModifier(boolean)}。配对时机由 {@link #init()} 统一监听
 * {@link ModifierAssigned}，因此随机分配、强制分配、命令等任何添加路径都会补齐伙伴：
 * <ul>
 * <li>通用连锁（只有连锁标记）：走 {@link #assignChainPartner}，随机挑一名合格玩家补上同一个修饰符，
 * 找不到则以移除发起者的修饰符收场（不留单只，与恋人一致）；</li>
 * <li>专用连锁（恋人 / 双重人格 / 双生之子这类需要额外组件与状态）：用
 * {@link SREModifier#setChainHandler} 注册专用处理器，候选人同样用
 * {@link #findPartner} 筛选，保证「阵营 + 职业 + 互斥」口径一致。</li>
 * </ul>
 *
 * <p>
 * 候选人判定统一在 {@link #canBecomeChainPartner}：
 * 存活且非旁观 → {@link SREModifier#isApplicableTo}（职业白/黑名单 + {@link io.wifi.starrailexpress.api.RoleTeam}
 * 阵营白/黑名单，隐藏身份不参与）→ 尚未持有该修饰符 → 身上没有与它互斥的修饰符。
 */
public final class ModifierChainHelper {

    /**
     * 通用连锁的配对记录：「玩家 UUID + 修饰符 id」→ 伙伴 UUID。
     *
     * <p>
     * 用来保证「同一个玩家在同一修饰符上只配一次对」（否则两名玩家同时被随机分配时，
     * 第二个人自己的 {@link ModifierAssigned} 会再找第三个人），以及任一方失去该修饰符时
     * 让另一方同步失去（见 {@link #onChainModifierRemoved}）。
     */
    private static final Map<String, UUID> GENERIC_PAIRS = new ConcurrentHashMap<>();

    private ModifierChainHelper() {
    }

    /** 注册统一的连锁型修饰符配对监听。由 {@link HMLModifiers#init()} 调用。 */
    public static void init() {
        ModifierAssigned.EVENT.register((player, modifier) -> {
            if (!(player instanceof ServerPlayer owner) || modifier == null) {
                return;
            }
            if (!modifier.isChainModifier()) {
                return;
            }
            if (modifier.hasChainHandler()) {
                modifier.runChainHandler(owner);
                return;
            }
            assignChainPartner(owner, modifier);
        });
        // 通用连锁：任一方失去修饰符时解除配对，并让另一方同步失去
        ModifierRemoved.EVENT.register(ModifierChainHelper::onChainModifierRemoved);
        // 每局开始时清空配对记录
        GameInitializeEvent.EVENT.register((level, gameWorldComponent, readyPlayerList) -> GENERIC_PAIRS.clear());
    }

    /**
     * 候选人能否成为连锁伙伴：存活、职业 / 阵营适用、未持有该修饰符、身上没有与它互斥的修饰符。
     *
     * @param candidate 候选玩家
     * @param modifier  连锁型修饰符
     * @param owner     发起者（会排除自己），{@code null} 时不排除
     */
    public static boolean canBecomeChainPartner(ServerPlayer candidate, SREModifier modifier, ServerPlayer owner) {
        return canBecomeChainPartner(candidate, modifier, owner, true);
    }

    /**
     * 候选人能否成为连锁伙伴。
     *
     * @param requireNotHolding 是否要求候选人尚未持有该修饰符；恋人模式的「不限恋人」配置下传
     *                          {@code false}（那时人人都带恋人，不该因此被判不合格）
     */
    public static boolean canBecomeChainPartner(ServerPlayer candidate, SREModifier modifier, ServerPlayer owner,
            boolean requireNotHolding) {
        if (candidate == null || modifier == null) {
            return false;
        }
        if (owner != null && candidate.getUUID().equals(owner.getUUID())) {
            return false;
        }
        if (!GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(candidate)) {
            return false;
        }
        SRERole role = roleOf(candidate);
        // 阵营限制按实际阵营判定（潜伏中的迷途船长 = 杀手），职业白 / 黑名单仍按能力职业
        SRERole campRole = SREGameWorldComponent.KEY.get(candidate.level()).getAllegianceRole(candidate);
        // 迷途船长：按阵营划分的修饰符（平民专属 / 杀手专属 / 阵营白黑名单）一律不发
        if (NavigatorRole.blocksTeamScopedModifier(candidate, modifier)
                || !modifier.isApplicableTo(role, campRole)) {
            return false;
        }
        WorldModifierComponent wmc = WorldModifierComponent.getInstance(candidate);
        if (wmc == null) {
            return false;
        }
        if (requireNotHolding && wmc.isModifier(candidate, modifier)) {
            return false;
        }
        if (ModifierOpposingHelper.hasOpposingModifier(modifier, wmc.getModifiers(candidate))) {
            return false;
        }
        // 待发放的强制修饰符同样算「已经持有」：强制修饰符统一在应用阶段最后一批才落到组件里
        // （见 SREMurderGameMode#applyPriority），只看组件的话会挑中一个马上要挂上互斥强制修饰符的
        // 玩家，等强制修饰符到达时把连锁修饰符顶掉，配对就成半截。这里提前避开。
        return !hasPendingOpposingForcedModifier(candidate.getUUID(), modifier);
    }

    /**
     * 该玩家本局是否存在「尚未落地、且与 {@code modifier} 互斥」的强制修饰符。
     *
     * <p>强制修饰符登记在 {@link Harpymodloader#FORCED_MODDED_MODIFIER}，只在开局分配期间存在
     * （分配结束后由 {@code clearAllForcedModifiers} 清空），所以运行时（换职、命令补发等）不会误判。
     */
    private static boolean hasPendingOpposingForcedModifier(UUID playerId, SREModifier modifier) {
        List<SREModifier> pending = Harpymodloader.FORCED_MODDED_MODIFIER.get(playerId);
        if (pending == null || pending.isEmpty()) {
            return false;
        }
        for (SREModifier forced : pending) {
            if (forced != null && forced != modifier && modifier.isOpposingModifier(forced)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 随机挑一名合格的连锁伙伴；没有合格人选时返回 {@code null}。
     *
     * @param owner       发起者
     * @param modifier    连锁型修饰符
     * @param extraFilter 额外筛选（例如恋人要求对方尚无恋人、双生之子要求同阵营），可为 {@code null}
     */
    public static ServerPlayer findPartner(ServerPlayer owner, SREModifier modifier,
            Predicate<ServerPlayer> extraFilter) {
        return findPartner(owner, modifier, extraFilter, true);
    }

    /**
     * 随机挑一名合格的连锁伙伴（可放宽「尚未持有」这一条）。
     *
     * @param requireNotHolding 是否要求候选人尚未持有该修饰符
     */
    public static ServerPlayer findPartner(ServerPlayer owner, SREModifier modifier,
            Predicate<ServerPlayer> extraFilter, boolean requireNotHolding) {
        if (owner == null || modifier == null) {
            return null;
        }
        List<ServerPlayer> candidates = new ArrayList<>(owner.serverLevel().players());
        Collections.shuffle(candidates);
        for (ServerPlayer candidate : candidates) {
            if (!canBecomeChainPartner(candidate, modifier, owner, requireNotHolding)) {
                continue;
            }
            if (extraFilter != null && !extraFilter.test(candidate)) {
                continue;
            }
            return candidate;
        }
        return null;
    }

    /**
     * 通用连锁配对：把同一个修饰符补给随机挑中的合格伙伴。
     *
     * <p>
     * 找不到伙伴时移除发起者身上的该修饰符（不留单只，与恋人 / 双生之子一致）。
     * 伙伴侧不会再触发 {@link ModifierAssigned}，避免递归再次配对；伙伴的绑定修饰符照常补发。
     *
     * @return 配对成功（或该玩家已在本修饰符上配对过）返回 {@code true}
     */
    public static boolean assignChainPartner(ServerPlayer owner, SREModifier modifier) {
        if (owner == null || modifier == null) {
            return false;
        }
        String ownerKey = keyOf(owner.getUUID(), modifier);
        if (GENERIC_PAIRS.containsKey(ownerKey)) {
            // 同一玩家身上的重复触发（例如两人被同时随机分配到同一连锁修饰符）：不重复配对
            return true;
        }
        ServerPlayer partner = findPartner(owner, modifier, null);
        if (partner == null) {
            RoleUtils.removeModifier(owner, modifier);
            return false;
        }
        WorldModifierComponent wmc = WorldModifierComponent.getInstance(partner);
        if (wmc == null) {
            return false;
        }
        GENERIC_PAIRS.put(ownerKey, partner.getUUID());
        GENERIC_PAIRS.put(keyOf(partner.getUUID(), modifier), owner.getUUID());
        wmc.addModifier(partner.getUUID(), modifier, false);
        // 伙伴身上的绑定修饰符同样补齐
        ModifierBindingHelper.grantBoundModifiers(partner, modifier);
        wmc.sync();
        return true;
    }

    /** 通用连锁的移除处理：解除配对，并让伙伴同步失去该修饰符。 */
    private static void onChainModifierRemoved(Player player, SREModifier modifier) {
        if (player == null || modifier == null || !modifier.isChainModifier() || modifier.hasChainHandler()) {
            return;
        }
        String key = keyOf(player.getUUID(), modifier);
        UUID partnerId = GENERIC_PAIRS.remove(key);
        if (partnerId == null) {
            return;
        }
        // 先把另一侧的记录也清掉：伙伴的移除再触发本方法时会立刻返回，不会递归
        GENERIC_PAIRS.remove(keyOf(partnerId, modifier));
        MinecraftServer server = player.getServer();
        if (server == null) {
            return;
        }
        ServerPlayer partner = server.getPlayerList().getPlayer(partnerId);
        if (partner == null) {
            return;
        }
        WorldModifierComponent wmc = WorldModifierComponent.getInstance(partner);
        if (wmc != null && wmc.isModifier(partner, modifier)) {
            RoleUtils.removeModifier(partner, modifier);
        }
    }

    /** 配对记录键：玩家 UUID + 修饰符 id。 */
    private static String keyOf(UUID playerId, SREModifier modifier) {
        ResourceLocation id = modifier.identifier();
        return playerId + "|" + (id == null ? "?" : id.toString());
    }

    /** 玩家本局职业（取不到时返回 {@code null}）。 */
    private static SRERole roleOf(ServerPlayer player) {
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(player.level());
        return game == null ? null : game.getRole(player);
    }
}
