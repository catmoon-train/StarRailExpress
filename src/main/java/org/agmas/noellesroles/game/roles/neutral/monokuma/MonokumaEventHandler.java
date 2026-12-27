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

package org.agmas.noellesroles.game.roles.neutral.monokuma;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.AfterShieldAllowPlayerDeathWithKiller;
import io.wifi.starrailexpress.event.AllowGameEnd;
import io.wifi.starrailexpress.event.AllowPlayerDeathWithKiller;
import io.wifi.starrailexpress.event.OnPlayerDeath;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role_data.neutral.MonokumaRoleData;
import org.agmas.noellesroles.utils.RoleUtils;
import org.agmas.noellesroles.utils.ReplayEventLog;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;
import pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent;

/**
 * 黑白角色事件注册
 *
 * 处理：
 * - 被击中时触发狂暴前奏
 * - 特制左轮50%概率命中
 * - 黑白熊形态免疫一切伤害
 * - 好人误杀好人机制
 * - 获胜条件判定
 */
public class MonokumaEventHandler {

    public static void register() {
        registerHitTrigger();
        registerMonokumaProtection();
        registerWinCondition();
        registerPickupRestriction();
        registerPandaCleanup();
    }

    /**
     * 黑白死亡时立刻脱掉熊猫皮。
     *
     * <p>{@code serverTick} 里有「不在场就 {@link MonokumaRoleData#clear()}」的兜底，但那要等到
     * 下一 tick，期间死亡流程已经把玩家切成旁观者，其他客户端仍按旧的 isPanda 把他画成熊猫。
     * 这里在死亡事件里直接收尾，让熊猫皮与隐身、无敌、体型等状态同帧收回。
     */
    private static void registerPandaCleanup() {
        OnPlayerDeath.EVENT.register((player, deathReason) -> {
            if (!(player instanceof ServerPlayer sp))
                return;
            MonokumaRoleData comp = RoleData.getNullable(MonokumaRoleData.class, sp);
            if (comp == null)
                return;
            // 数据已经被清过就没什么可收的（clear() 幂等，这里只是省一次无用广播）。
            if (comp.phase == 0 && !comp.isPanda)
                return;
            comp.clear();
        });
    }

    /**
     * 被攻击时触发狂暴前奏
     */
    private static void registerHitTrigger() {
        // 使用 AllowPlayerDeathWithKiller 来截获被攻击事件
        // 在伪装义警阶段(phase 1)，任何攻击命中都触发狂暴前奏
        // AllowPlayerDeathWithKiller.EVENT.register((player, killer, deathReason) -> {
        // if (!(player instanceof ServerPlayer sp)) return true;
        // WorldModifierComponent worldModifierComponent =
        // WorldModifierComponent.KEY.get(sp.level());
        // if (!worldModifierComponent.isModifier(sp, SEModifiers.BLACK_WHITE)) return
        // true;
        //
        // MonokumaRoleData comp = RoleData.getNullable(MonokumaRoleData.class, sp);
        // if (comp.phase == 1) {
        // // 触发狂暴前奏，阻止死亡
        // comp.onHitTriggered();
        // return false;
        // }
        // // 狂暴阶段(2)正常接受伤害判定（有护盾）
        // // 黑白熊阶段(3)
        // return true;
        // });
        AllowPlayerDeathWithKiller.EVENT.register((player, killer, deathReason) -> {
            // 特制左轮的 50% 命中只针对黑白自己开枪的场景。
            // 「误杀平民而亡」等惩罚性死亡会把受罚者本人作为 killer 传进来，
            // 若不做排除，手里拿着左轮的黑白会有 50% 概率免疫这次惩罚（等同于不因误杀而亡）。
            if (GameConstants.DeathReasons.SHOT_INNOCENT.equals(deathReason))
                return true;
            if (!(killer instanceof ServerPlayer sp))
                return true;
            if (killer.getMainHandItem().is(TMMItems.REVOLVER)) {
                WorldModifierComponent worldModifierComponent = WorldModifierComponent.KEY.get(sp.level());
                if (worldModifierComponent.isModifier(killer, SEModifiers.BLACK_WHITE)) {
                    return !(Math.random() > 0.5);
                }

            }
            return true;
        });

        // 黑白玩家在狂暴前奏中掉线时，平衡疯狂 BGM 与全服狂暴效果，避免音乐永久残留。
        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            ServerPlayer sp = handler.getPlayer();
            if (sp == null)
                return;
            MonokumaRoleData comp = RoleData.getNullable(MonokumaRoleData.class, sp);
            if (comp != null && comp.phase == 2) {
                comp.clear();
            }
        });

        AfterShieldAllowPlayerDeathWithKiller.EVENT.register((player, killer, deathReason) -> {
            if (deathReason.equals(GameConstants.DeathReasons.DEATH_AFK))
                return true;
            if (deathReason.equals(GameConstants.DeathReasons.DISCONNECT))
                return true;
            if (deathReason.equals(GameConstants.DeathReasons.FELL_OUT_OF_TRAIN))
                return true;
            if (deathReason.equals(GameConstants.DeathReasons.IGNITED))
                return true;
            // 「误杀平民而亡」是惩罚性死亡：既不能被黑白抵消，也不能被当成一次攻击去触发变身。
            // 否则拥有黑白修饰符的警长/义警误杀平民后不但不会死，还会当场变成黑白。
            // 与起义军的同款豁免一致（TraitorAndModifiers 的 AllowPlayerDeathWithKiller 处理）。
            if (GameConstants.DeathReasons.SHOT_INNOCENT.equals(deathReason))
                return true;
            if (!(player instanceof ServerPlayer sp))
                return true;
            WorldModifierComponent worldModifierComponent = WorldModifierComponent.KEY.get(sp.level());
            if (!worldModifierComponent.isModifier(sp, SEModifiers.BLACK_WHITE))
                return true;
            MonokumaRoleData comp = RoleData.getNullable(MonokumaRoleData.class, sp);
            // 不能是难民
            if (RefugeeComponent.KEY.get(sp.level()).isAnyRevivals)
                return true;
            // 玩家
            if (!RoleUtils.isPlayerTheJob(player, ModRoles.MONOKUMA)
                    && ((comp != null && comp.phase <= 1) || (comp == null))) {
                // 注意：直接在死亡事件回调里同步执行换职业 / 启动疯狂，会让其中任何异常顺着
                // “攻击者攻击封包”的调用栈抛出，导致触发黑白的玩家（如义警）掉线。
                // 这里只同步取消死亡，把繁重的狂暴触发推迟到干净的服务端任务栈上执行并捕获异常。
                if (sp.getServer() != null) {
                    sp.getServer().execute(() -> {
                        try {
                            RoleUtils.dropAndClearAllSatisfiedItems(sp, TMMItemTags.GUNS);
                            RoleUtils.changeRole(sp, ModRoles.MONOKUMA);
                            RoleUtils.sendWelcomeAnnouncement(sp);
                            MonokumaRoleData c = RoleData.getNullable(MonokumaRoleData.class, sp);
                            if (c != null) {
                                c.onHitTriggered();
                            }
                            worldModifierComponent.removeModifier(sp, SEModifiers.BLACK_WHITE);
                            // 回放记录：黑白修饰符被触发（与被命中的攻击同一条死亡链上）
                            ReplayEventLog.record("replay.event.modifier.black_white",
                                    ReplayEventLog.player(sp));

                        } catch (Exception e) {
                            org.agmas.noellesroles.Noellesroles.LOGGER.error("黑白狂暴触发失败", e);
                        }
                    });
                }
                return false;
            } else if (comp == null) {
                return true;
            } else if (comp.phase == 3) {
                // 只有真黑白熊（本体）才无敌；试炼中被杀转化来的小黑白熊可以被杀死。
                if (!comp.isPrime)
                    return true;
                var gameCCA = SREGameWorldComponent.KEY.get(player.level());
                if (!gameCCA.isRole(player, ModRoles.MONOKUMA))
                    return true;
                boolean flag = false;
                if (!flag) {
                    if (killer != null) {
                        if (gameCCA.isRole(player, ModRoles.MONOKUMA)) {
                            if (gameCCA.isRole(killer, TMMRoles.LOOSE_END)) {
                                return true;
                            }
                        }
                    }
                }
                if (!flag) {
                    boolean hasGood = false, hasBad = false;
                    final var players = player.level().players();
                    for (var p : players) {
                        if (!GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(p))
                            continue;
                        if (p.getUUID().equals(player.getUUID()))
                            continue;
                        SRERole role = gameCCA.getRole(p);
                        if (role != null) {
                            if (role.isCanUseKiller() && !role.isInnocent() && !role.isNeutrals()) {
                                hasBad = true;
                            }
                            if (role.isInnocent()) {
                                hasGood = true;
                            }
                            if (hasBad && hasGood)
                                break;
                        }
                    }
                    if (!hasBad || !hasGood) {
                        flag = true;
                    }
                }
                return flag;
            }
            return true;
        });
    }

    // /**
    // * 特制左轮50%命中和好人误杀机制
    // */
    // private static void registerRevolverMechanic() {
    // // 拦截枪击事件：检查是否为特制左轮
    // OnRevolverUsed.EVENT.register((shooter, target) -> {
    // if (target == null) return;
    // if (!(shooter instanceof ServerPlayer sp)) return;
    // SREGameWorldComponent gameComponent =
    // SREGameWorldComponent.KEY.get(sp.level());
    // if (!gameComponent.isRole(sp, ModRoles.MONOKUMA)) return;
    //
    // MonokumaRoleData comp = RoleData.getNullable(MonokumaRoleData.class, sp);
    // if (comp.phase != 1) return;
    //
    // // 50%概率不击杀 → 在 onGunHit 回调中处理
    // });
    // }

    private static void registerMonokumaProtection() {
        // 黑白熊无法被验尸官查验
        // 这通过在杀手直觉/角色查看中返回特殊标记处理
    }

    /**
     * 获胜条件判定
     */
    private static void registerWinCondition() {
        AllowGameEnd.EVENT_END.register((serverLevel, winStatus, isLooseEnd) -> {
            if (isLooseEnd)
                return GameUtils.WinStatus.NOT_MODIFY;

            // 不阻止游戏结束，只是在结束时计算黑白熊的胜负
            // 黑白熊的获胜/失败在结果界面中体现
            // 返回 NOT_MODIFY 不修改默认胜负逻辑
            return GameUtils.WinStatus.NOT_MODIFY;
        });
    }

    /**
     * 物品拾取限制：黑白熊形态无法捡起左轮
     */
    private static void registerPickupRestriction() {
        // 通过 Role.onPickUpItems 处理
    }

    /**
     * 检查某个玩家是否是黑白熊形态（供其他系统查询）
     */
    public static boolean isMonokumaBearForm(Player player) {
        var comp = RoleData.getNullable(MonokumaRoleData.class, player);
        return comp != null && comp.phase == 3;
    }

    /**
     * 检查某个玩家是否在狂暴前奏阶段
     */
    public static boolean isInFrenzy(Player player) {
        var comp = RoleData.getNullable(MonokumaRoleData.class, player);
        return comp != null && comp.phase == 2;
    }
}
