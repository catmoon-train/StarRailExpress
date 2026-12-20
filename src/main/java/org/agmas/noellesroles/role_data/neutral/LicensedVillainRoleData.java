/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by the
 * Free Software Foundation, either version 3 of the License, or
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

package org.agmas.noellesroles.role_data.neutral;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import org.agmas.noellesroles.init.NRSounds;
import org.agmas.noellesroles.packet.BroadcastMessageS2CPacket;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.utils.ReplayEventLog;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import org.agmas.noellesroles.game.moment.MomentManager;
import org.agmas.noellesroles.game.moment.MomentType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.role.bouns.BounsRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.NotNull;
import pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent;

import java.util.OptionalInt;

/**
 * 黑警（Licensed villain）职业数据。
 * <p>
 * 核心机制：当场上存活玩家数量低于开局人数的 40% 时触发「黑警时刻」。
 * 黑警时刻触发后，以触发时在场玩家为基准比较三大阵营（杀手阵营含杀手方中立 /
 * 平民阵营含警长阵营 / 中立阵营不含杀手方中立）的存活数量，取最多者作为黑警的击杀目标阵营；
 * 若出现平票，按「杀手 > 中立 > 平民」的优先级选择。
 * 黑警只需击杀完该阵营的所有玩家即可独立获胜；若误杀其它阵营玩家，则黑警因「悔恨自尽」而死。
 */
public class LicensedVillainRoleData extends SimpleRoleData {

    /** 黑警职业颜色（浅黑色）。 */
    public static final int LICENSED_VILLAIN_COLOR = new java.awt.Color(0x2B, 0x2B, 0x2B).getRGB();

    /** 阶段：未触发。 */
    public static final int PHASE_NONE = 0;
    /** 阶段：击杀所有杀手阵营（含杀手方中立）玩家。 */
    public static final int PHASE_KILLER = 1;
    /** 阶段：击杀所有平民阵营（含警长阵营）玩家。 */
    public static final int PHASE_CIVILIAN = 2;
    /** 阶段：击杀所有中立阵营（不含杀手方中立）玩家。 */
    public static final int PHASE_NEUTRAL = 3;

    /** 全局触发守卫，确保黑警时刻只触发一次。 */
    private static boolean momentTriggeredGuard = false;

    /**
     * 黑警时刻触发阈值（百分比）：存活人数不足开局人数的该比例时触发。
     * <p>
     * 用整数百分比而非 {@code 0.4} 之类的浮点字面量做比较：0.4 在二进制下是无限循环小数，
     * {@code playerCount * 0.4} 在 10/15/20 人等开局人数下会产生 6.000000000000001 之类的
     * 浮点误差，再套 {@code Math.ceil} 会使阈值整体偏移 1 人。
     */
    public static final int MOMENT_ALIVE_PERCENT = 40;

    /**
     * 黑警时刻的持续时长（tick）：3 分钟。
     * <p>
     * 时间耗尽即视为黑警时刻结束：黑警会立刻死于「到达不了那个地方」（亡语杀手同款死因）。
     */
    public static final int MOMENT_DURATION_TICKS = 3 * 60 * 20;

    /** 本实例（黑警）已知黑警时刻已触发。会同步给客户端用于透视。 */
    public boolean momentTriggered = false;
    /** 当前目标阵营阶段。会同步给客户端用于透视。 */
    public int targetPhase = PHASE_NONE;

    public LicensedVillainRoleData(RoleDataContext context) {
        super(context);
    }

    /**
     * 复位黑警时刻的全局触发守卫，必须在每局游戏初始化时调用。
     * <p>
     * {@link #momentTriggeredGuard} 是静态字段：触发后置 {@code true} 且原先没有任何地方清零，
     * 导致同一服务器进程内第一局触发过黑警时刻后，之后所有对局都无法再进入黑警时刻。
     * 现在由 {@code GameInitializeEvent} 监听（见 {@code BounsRoles#registerEvents}）在每局开局前复位。
     */
    public static void resetMomentTriggered() {
        momentTriggeredGuard = false;
    }

    /**
     * 向统一时刻管理器登记黑警时刻的「持有者」校验。
     *
     * <p>
     * 黑警时刻的生命周期绑在黑警的 {@link RoleData} 实例上：一旦黑警被转职 / 被撤销职业 /
     * 职业数据被整套替换（走 {@code RoleUtils#changeRole} 时旧实例会被直接丢弃），原实例就再也
     * 收不到 {@code serverTick} 回调，没有机会自己结束时刻。登记之后 {@link MomentManager#tick}
     * 每 2 秒复查一次「触发时刻的那名黑警」是否仍持有（{@link #stillHoldsMoment}），不再持有就
     * 立刻出栈并停播 / 回退时刻音乐。单次判定只读这一名玩家，不遍历全场。
     * </p>
     */
    static {
        MomentManager.registerHolderCheck(MomentType.LICENSED_VILLAIN,
                LicensedVillainRoleData::stillHoldsMoment);
    }

    /**
     * 该玩家（触发黑警时刻的那名黑警）此刻是否仍持有黑警时刻：当前职业仍为黑警、存活、
     * 且其职业数据里 {@link #momentTriggered} 为 {@code true}。
     */
    public static boolean stillHoldsMoment(ServerPlayer holder) {
        if (holder == null || !(holder.level() instanceof ServerLevel level)) {
            return false;
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(level);
        if (!gameWorld.isRole(holder, BounsRoles.LICENSED_VILLAIN)) {
            return false;
        }
        if (!GameUtils.isPlayerAliveAndSurvival(holder)) {
            return false;
        }
        LicensedVillainRoleData data = RoleData.getNullable(LicensedVillainRoleData.class, holder);
        return data != null && data.momentTriggered;
    }

    // ---- 服务端的黑警时刻触发与状态 ----

    @Override
    public void serverTick() {
        super.serverTick();
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorld.isRole(player, BounsRoles.LICENSED_VILLAIN)) {
            // 职业已不是黑警（被转职 / 被撤销职业）：本实例不再持有黑警时刻。
            // 放开自己的持有标记后，统一的持有者校验（见 hasActiveHolder）会立刻结束时刻；
            // 原先这里直接 return，时刻会永远留在活动栈里，音乐停不下来、进度也不再结算。
            if (momentTriggered || targetPhase != PHASE_NONE) {
                momentTriggered = false;
                targetPhase = PHASE_NONE;
                sync();
            }
            return;
        }

        if (!gameWorld.isRunning() || !GameUtils.isPlayerAliveAndSurvival(player)) {
            // 黑警时刻结束（游戏结束或黑警死亡）：统一管理器出栈并停播/回退时刻音乐。
            if (momentTriggered) {
                MomentManager.end((ServerLevel) player.level(), MomentType.LICENSED_VILLAIN);
                momentTriggered = false;
            }
            return;
        }

        // 黑警时刻已触发：检查独立胜利（目标阵营是否已被清空）
        if (momentTriggered) {
            if (areAllTargetsCleared(player.level(), gameWorld, targetPhase)) {
                if (player.level() instanceof ServerLevel serverLevel) {
                    MomentManager.end(serverLevel, MomentType.LICENSED_VILLAIN);
                    RoleUtils.customWinnerWin(serverLevel, GameUtils.WinStatus.CUSTOM,
                            BounsRoles.LICENSED_VILLAIN.identifier().getPath(),
                            OptionalInt.of(LICENSED_VILLAIN_COLOR));
                }
                momentTriggered = false;
                return;
            }
            // 黑警时刻限时 3 分钟：直接用统一时刻管理器的进度计时，
            // 亡命徒时刻插队期间进度暂停，结束后继续累计，到点立即结束并停播时刻音乐。
            if (MomentManager.progress((ServerLevel) player.level(), MomentType.LICENSED_VILLAIN)
                    >= MOMENT_DURATION_TICKS) {
                onMomentTimeout();
            }
            return;
        }

        int playerCount = gameWorld.getPlayerCount();
        if (playerCount <= 0)
            return;

        int alive = countAlivePlayers(gameWorld);
        // 存活人数不足开局人数的 40% 时触发（整数乘法比较，等价于 alive < playerCount * 0.4）
        if (alive > 0 && alive * 100 < playerCount * MOMENT_ALIVE_PERCENT) {
            // 统一时刻判定：一局仅触发一次（原有的静态守卫继续作为兼容兜底）。
            if (momentTriggeredGuard || !MomentManager.canTrigger((ServerLevel) player.level(),
                    MomentType.LICENSED_VILLAIN))
                return;
            // 亡命徒时刻（由难民修饰符触发）期间不触发黑警时刻：
            // 此时存活人数常被压到阈值以下，且整局状态会在时刻结束时被时间回溯还原。
            // 必须在置 momentTriggeredGuard 之前返回，否则本局黑警时刻会永久失效。
            if (RefugeeComponent.KEY.get(player.level()).isAnyRevivals)
                return;
            momentTriggeredGuard = true;
            triggerLicensedVillainMoment(gameWorld);
        }
    }

    /** 黑警时刻触发：广播、发放德林加、播放音效、决定目标阵营并同步给所有黑警。 */
    private void triggerLicensedVillainMoment(SREGameWorldComponent gameWorld) {
        ServerLevel level = (ServerLevel) player.level();
        // 统一时刻入口：一局仅第一次真正触发；之后保持已有状态，不重复开场。
        if (!MomentManager.trigger(level, MomentType.LICENSED_VILLAIN))
            return;

        // 登记本局的「持有者」= 触发时刻的这名黑警：统一管理器的持有者校验只判定他一个人。
        if (player instanceof ServerPlayer holder) {
            MomentManager.setHolder(level, MomentType.LICENSED_VILLAIN, holder);
        }

        // 回放记录：黑警时刻触发
        ReplayEventLog.record("replay.event.moment.licensed_villain", ReplayEventLog.player(player));

        // 以触发时在场（存活）玩家为基准统计三大阵营数量
        int killerCount = 0;
        int civilianCount = 0;
        int neutralCount = 0;
        for (Player p : level.players()) {
            if (!GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(p))
                continue;
            if (gameWorld.isRole(p, BounsRoles.LICENSED_VILLAIN))
                continue;
            SRERole role = gameWorld.getAllegianceRole(p);
            if (role == null)
                continue;
            if (role.isKillerTeam()) {
                killerCount++;
            } else if (role.isInnocent() || role.isNeutralForInnocent()) {
                // 平民阵营含警长阵营；好人方中立（isNeutralForInnocent）也计入平民阵营
                civilianCount++;
            } else if (role.isNeutrals() && !role.isNeutralForKiller()) {
                neutralCount++;
            }
        }

        // 取数量最多的阵营作为目标；出现平票时按「杀手 > 中立 > 平民」的优先级选择
        int phase;
        if (killerCount >= neutralCount && killerCount >= civilianCount) {
            phase = PHASE_KILLER;
        } else if (neutralCount >= civilianCount) {
            phase = PHASE_NEUTRAL;
        } else {
            phase = PHASE_CIVILIAN;
        }

        // 向所有玩家广播「有人会为你们带来迟到的正义」
        Component momentMessage = Component.translatable("message.noellesroles.licensed_villain.moment");
        for (ServerPlayer sp : level.players()) {
            ServerPlayNetworking.send(sp, new BroadcastMessageS2CPacket(momentMessage));
        }

        // 给所有黑警发放德林加手枪，并同步状态
        for (ServerPlayer sp : level.players()) {
            if (gameWorld.isRole(sp, BounsRoles.LICENSED_VILLAIN)) {
                sp.getInventory().add(new net.minecraft.world.item.ItemStack(
                        io.wifi.starrailexpress.index.TMMItems.DERRINGER));
                RoleData data = RoleData.getNullable(sp);
                if (data instanceof LicensedVillainRoleData lv) {
                    lv.momentTriggered = true;
                    lv.targetPhase = phase;
                    lv.sync();
                }
            }
        }

    }

    /**
     * 黑警时刻超时（3 分钟耗尽）：统一结束时刻，并让所有黑警立刻死于「到达不了那个地方」。
     */
    private void onMomentTimeout() {
        ServerLevel level = (ServerLevel) player.level();
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(level);
        MomentManager.end(level, MomentType.LICENSED_VILLAIN);
        for (ServerPlayer sp : level.players()) {
            if (!gameWorld.isRole(sp, BounsRoles.LICENSED_VILLAIN)) {
                continue;
            }
            RoleData data = RoleData.getNullable(sp);
            if (data instanceof LicensedVillainRoleData lv) {
                lv.momentTriggered = false;
                lv.targetPhase = PHASE_NONE;
                lv.sync();
            }
            if (GameUtils.isPlayerAliveAndSurvival(sp)) {
                GameUtils.forceKillPlayer(sp, true, null,
                        GameConstants.DeathReasons.INSANE_KILLER_DEATH);
            }
        }
    }

    /** 统计当前存活玩家数。 */
    private int countAlivePlayers(SREGameWorldComponent gameWorld) {
        int count = 0;
        for (Player p : ((ServerLevel) player.level()).players()) {
            if (GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(p))
                count++;
        }
        return count;
    }

    // ---- 客户端读取（透视用） ----

    /** 黑警时刻是否已触发（客户端同步）。 */
    public boolean isMomentTriggered() {
        return momentTriggered;
    }

    /** 当前目标阵营阶段（客户端同步）。 */
    public int getTargetPhase() {
        return targetPhase;
    }

    /**
     * 判断某角色在当前阶段是否属于黑警的击杀目标阵营（不含黑警自身）。
     * 中立阶段以下，目标以玩家当前阵营挂钩：若玩家在此期间从目标阵营变为其它阵营，
     * 则该方法会自动返回 false（自动不再是目标）。
     */
    public boolean isTargetRole(@NotNull SRERole role) {
        if (RoleUtils.compareRole(role, BounsRoles.LICENSED_VILLAIN))
            return false; // 黑警自己永远不是目标
        return switch (targetPhase) {
            case PHASE_KILLER -> role.isKillerTeam();
            case PHASE_CIVILIAN -> role.isInnocent() || role.isNeutralForInnocent();
            case PHASE_NEUTRAL -> role.isNeutrals() && !role.isNeutralForKiller() && !role.isNeutralForInnocent();
            default -> false;
        };
    }

    // ---- NBT 同步（供客户端透视） ----

    @Override
    public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putBoolean("lvMoment", momentTriggered);
        tag.putInt("lvPhase", targetPhase);
    }

    @Override
    public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        momentTriggered = tag.getBoolean("lvMoment");
        targetPhase = tag.getInt("lvPhase");
    }

    // ---- 静态工具：供击杀校验事件使用 ----

    /** 当前目标阵营是否仍有存活的非黑警玩家（用于判独立胜利）。 */
    public static boolean areAllTargetsCleared(@NotNull Level level, SREGameWorldComponent gameWorld, int phase) {
        for (Player p : level.players()) {
            if (!GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(p))
                continue;
            SRERole role = gameWorld.getRole(p);
            if (role == null)
                continue;
            if (role.equals(BounsRoles.LICENSED_VILLAIN))
                continue;
            boolean target = switch (phase) {
                case PHASE_KILLER -> role.isKillerTeam();
                case PHASE_CIVILIAN -> role.isInnocent() || role.isNeutralForInnocent();
                case PHASE_NEUTRAL -> role.isNeutrals() && !role.isNeutralForKiller() && !role.isNeutralForInnocent();
                default -> false;
            };
            if (target)
                return false;
        }
        return true;
    }
}
