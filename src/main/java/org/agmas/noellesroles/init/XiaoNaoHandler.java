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

package org.agmas.noellesroles.init;

import io.wifi.starrailexpress.api.RoleTeam;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.event.OnTeammateKilledTeammate;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.TeamKillViolationHandler;
import io.wifi.starrailexpress.game.modes.funny.SREDarkRoleGameMode;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.training.TrainingRules;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.role_data.killer.BloodFeudistRoleData;
import org.agmas.noellesroles.role_data.innocence.AvengerRoleData;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.touhou.THMiscRoles;
import org.agmas.noellesroles.utils.RoleUtils;

import org.jetbrains.annotations.Nullable;
/**
 * 小脑惩罚
 */
public class XiaoNaoHandler {

    public static void registerEvent() {
        TeamKillViolationHandler.registerEvent();
        OnTeammateKilledTeammate.EVENT.register((victim, killer, isInnocent, deathReason) -> {
            if (io.wifi.starrailexpress.training.TrainingRules.suppressFriendlyPenalty(victim)) return;
            if (killer == null)
                return;
            if (victim.getUUID().equals(killer.getUUID()))
                return;

            final SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(victim.level());
            if (GameUtils.isPlayerAliveAndSurvival(killer)) {
                if (isInnocent) {
                    if (SREDarkRoleGameMode.hasDropOnlyPenalty(killer)
                            || SREDarkRoleGameMode.usesDropOnlyGunPenalty(killer, victim)) {
                        return;
                    }
                    // 复制了好人能力的克隆仍是杀手：双方任一为实际杀手，都不算好人误杀。
                    // 注意用「真实阵营」判定：隐藏身份为杀手阵营的职业（魔术师）真实仍是平民，
                    // 不能在这里被一刀切豁免，必须继续走到下方 canBeXiaonao / canXiaonao，
                    // 由职业自己决定小脑收不收得到（魔术师：可以被小脑，但不能小脑别人）。
                    if (gameWorldComponent.isActualKillerTeam(killer.getUUID())
                            || gameWorldComponent.isActualKillerTeam(victim.getUUID())) {
                        return;
                    }
                    if (gameWorldComponent.isRole(victim, TMMRoles.DISCOVERY_CIVILIAN)) {
                        // 跳过游客惩罚
                        return;
                    }
                    // 跳过家族成员（教父、教徒、侍卫）的惩罚——好人不应该因为打家族成员而受小脑惩罚
                    if (gameWorldComponent.getRole(victim) != null
                            && gameWorldComponent.getRole(victim).isMafiaTeam()) {
                        return;
                    }
                    // 检查是否是疯狂模式下的魔术师，如果是则不算误杀
                    if (gameWorldComponent.isRole(victim, ModRoles.MAGICIAN)) {
                        var psychoComponent = SREPlayerPsychoComponent.KEY.get(victim);
                        if (psychoComponent != null && psychoComponent.getPsychoTicks() > 0) {
                            // 魔术师处于疯狂模式，不算误杀
                            return;
                        }
                    }
                    // 检查是否是复仇者击杀复仇目标的凶手，如果是则不算误杀
                    if (gameWorldComponent.isRole(killer, ModRoles.AVENGER)) {
                        AvengerRoleData avengerComp = RoleData.getNullable(AvengerRoleData.class, killer);
                        if (avengerComp != null && avengerComp.killerUuid != null
                                && avengerComp.killerUuid.equals(victim.getUUID())) {
                            // 复仇者击杀的是杀死复仇目标的凶手，不算误杀
                            return;
                        }
                    }

                    if (gameWorldComponent.isRole(victim, ModRoles.VOODOO)) {
                        return;
                    }
                    if (gameWorldComponent.isRole(killer, ModRoles.CONDUCTOR)
                            && gameWorldComponent.isRole(victim, ModRoles.CONDUCTOR)
                            && org.agmas.harpymodloader.component.WorldModifierComponent.KEY
                                    .get(victim.level())
                                    .isModifier(victim, org.agmas.noellesroles.game.modifier.NRModifiers.LOST_WAY)) {
                        return;
                    }
                    var victimRole = gameWorldComponent.getRole(victim);
                    var killerRole = gameWorldComponent.getRole(killer);
                    if (victimRole == null || killerRole == null)
                        return;
                    if (victimRole.canBeXiaonao(victim, killer, deathReason))
                        return;
                    if (killerRole.canXiaonao(victim, killer, deathReason))
                        return;
                    // 小脑(误杀)惩罚写这里
                    TeamKillViolationHandler.handle(victim, killer, isInnocent, deathReason);
                    if (isPunishableWeapon(killer, deathReason)) {
                        punishAccidentalKill(victim.serverLevel(), gameWorldComponent, killer);
                    }
                } else {
                    var victimRole = gameWorldComponent.getAllegianceRole(victim);
                    var killerRole = gameWorldComponent.getAllegianceRole(killer);
                    if (victimRole == null || killerRole == null)
                        return;
                    if (victimRole.isKiller() && !victimRole.isNeutrals() && killerRole.isKiller()
                            && !killerRole.isNeutrals()) {
                        if (victimRole.canBeXiaonao(victim, killer, deathReason))
                            return;
                        if (killerRole.canXiaonao(victim, killer, deathReason))
                            return;
                        if (deathReason.getPath().equals("trident")
                                || deathReason.getPath().equals("knife_stab")
                                || deathReason.getPath().equals("stalker_knife")
                                || deathReason.getPath().equals("heart_attack")
                                || deathReason.getPath().equals("dream_axe")
                                || deathReason.getPath().equals("spear")
                                || deathReason.getPath().equals("gun_shot")
                                || deathReason.getPath().equals("knife")
                                || deathReason.getPath().equals(GameConstants.DeathReasons.STAR.getPath())) {
                            TeamKillViolationHandler.handle(victim, killer, isInnocent, deathReason);
                        }
                    }
                }
            }
        });
    }

    /** 平民 NPC 只触发对局内的小脑惩罚，不记为玩家互杀违规。 */
    public static void onCivilianNpcKilled(ServerLevel level, ServerPlayer killer,
            @Nullable ResourceLocation deathReason) {
        if (killer.serverLevel() != level || killer.isCreative() || !GameUtils.isPlayerAliveAndSurvival(killer)
                || TrainingRules.suppressFriendlyPenalty(killer) || SREDarkRoleGameMode.hasDropOnlyPenalty(killer)) {
            return;
        }
        var game = SREGameWorldComponent.KEY.get(level);
        if (game.getGameStatus() != SREGameWorldComponent.GameStatus.ACTIVE
                || !RoleTeam.isInnocentTeamReal(game.getAllegianceRole(killer))) {
            return;
        }
        var role = game.getRole(killer);
        ResourceLocation reason = deathReason != null ? deathReason : GameConstants.DeathReasons.GENERIC;
        // NPC 没有玩家受害者；这里仅检查击杀者职业自身的豁免设置。
        if (role == null || role.canXiaonao(null, killer, reason)) {
            return;
        }
        if (reason.equals(GameConstants.DeathReasons.GENERIC) || isPunishableWeapon(killer, reason)) {
            punishAccidentalKill(level, game, killer);
        }
    }

    private static boolean isPunishableWeapon(ServerPlayer killer, ResourceLocation deathReason) {
        return isXiaoNaoReason(deathReason) || (deathReason.equals(GameConstants.DeathReasons.DERRINGER)
                && RoleUtils.isPlayerTheJob(killer, THMiscRoles.SHIKIEIKI));
    }

    private static void punishAccidentalKill(ServerLevel level, SREGameWorldComponent game, ServerPlayer killer) {
        if (!NoellesRolesConfig.HANDLER.instance().accidentalKillPunishment) return;
        GameUtils.killPlayer(killer, true, null, GameConstants.DeathReasons.SHOT_INNOCENT);
        // 仇杀客事件：误杀发生时强化仇杀客
        for (ServerPlayer player : level.players()) {
            if (game.isRole(player, ModRoles.BLOOD_FEUDIST)) {
                var bfData = RoleData.getNullable(BloodFeudistRoleData.class, player);
                if (bfData != null) bfData.onAccidentalKill();
            }
        }
    }

    public static boolean isXiaoNaoReason(ResourceLocation deathReason) {
        return deathReason.getPath().equals("revolver_shot")
                || deathReason.getPath().equals("fall_damage")
                || deathReason.getPath().equals("cant_swim_drowned")
                || deathReason.getPath().equals("swim_in_lava")
                || deathReason.getPath().equals("sniper_rifle")
                || deathReason.getPath().equals("nunchuck_hit")
                || deathReason.getPath().equals("bat_hit")
                || deathReason.getPath().equals("touch_incorrect")
                || deathReason.getPath().equals("death_in_darkness")
                || deathReason.getPath().equals("scarlet_perception_sword")
                || deathReason.getPath().equals("youmu_sword")
                || deathReason.getPath().equals("gun_shot")
                || deathReason.getPath().equals("hoan_meirin_attack")
                || deathReason.getPath().equals("arrow")
                || deathReason.getPath().equals("trident")
                || deathReason.getPath().equals("knife_stab")
                || deathReason.getPath().equals("stalker_knife")
                || deathReason.getPath().equals("knife")
                || deathReason.getPath().equals("fell_out_of_train")
                || deathReason.getPath().equals("poison")
                || deathReason.getPath().equals("throwing_knife")
                || deathReason.getPath().equals("bowen")
                || deathReason.getPath().equals("baton_kill")
                || deathReason.getPath().equals("fire_axe")
                || deathReason.getPath().equals("ninja_knife_kill")
                || deathReason.getPath().equals("ninja_shuriken")
                || deathReason.getPath().equals("short_shotgun")
                || deathReason.getPath().equals("danmuku")
                || deathReason.getPath().equals("zero_one_five_shot")
                || deathReason.getPath().equals("incinerator_pushed")
                || deathReason.getPath().equals("general_attack")
                || deathReason.getPath().equals("manhole_suffocation")
                || deathReason.getPath().equals("stalactite_impale")
                || deathReason.getPath().equals("flamethrower_burned")
                || deathReason.getPath().equals(GameConstants.DeathReasons.STAR.getPath())
                || deathReason.getPath().equals(GameConstants.DeathReasons.CRUSH.getPath())
                || deathReason.getPath().equals("wizard_fire_arrow")
                || deathReason.getPath().equals("wizard_fireball")
                || deathReason.getPath().equals("undead_infection")
                || deathReason.getPath().equals("throwing_axe")
                || deathReason.getPath().equals("dream_axe")
                || deathReason.getPath().equals("dream_mace")
                || deathReason.getPath().equals("dream_diamond_sword")
                || deathReason.getPath().equals("katana")
                || deathReason.getPath().equals("firework_crossbow")
                || deathReason.getPath().equals("spear")
                // 前锋（足球运动员）：比赛用球击毙玩家（误杀平民同样要吃小脑惩罚）
                || deathReason.getPath().equals(GameConstants.DeathReasons.MATCH_BALL.getPath())
                // 对立双刃：白板长刀（抉择平民阵营后击杀平民同样要吃小脑惩罚）
                || deathReason.getPath().equals(GameConstants.DeathReasons.RIVAL_LONGBLADE.getPath());

    }
}
