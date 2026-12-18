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

package org.agmas.noellesroles.init.events;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.*;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.ServerTaskInfoClasses;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import io.wifi.starrailexpress.util.TrueFalseResult;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.ConfigWorldComponent;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.content.entity.UndeadEntity;
import org.agmas.noellesroles.content.item.katana.KatanaHandler;
import org.agmas.noellesroles.role_data.killer.ExecutionerRoleData;
import io.wifi.starrailexpress.api.data.RoleData;
import org.agmas.noellesroles.role_data.neutral.RavenRoleData;
import org.agmas.noellesroles.content.item.*;
import org.agmas.noellesroles.game.roles.innocence.hoan_meirin.HoanMeirinFistPunchHandler;
import org.agmas.noellesroles.game.roles.innocence.tailor.TailorClothesHandler;
import org.agmas.noellesroles.game.roles.innocence.veteran.VeteranKnifeHandler;
import org.agmas.noellesroles.game.roles.innocence.voodoo.VoodooDeathHandler;
import org.agmas.noellesroles.game.roles.killer.ma_chen_xu.MaChenXuEventHandler;
import org.agmas.noellesroles.game.roles.neutral.agent47.Agent47Role;
import org.agmas.noellesroles.game.roles.neutral.cuckoo.CuckooEggHandler;
import org.agmas.noellesroles.game.roles.neutral.gambler.GamblerHandler;
import org.agmas.noellesroles.game.roles.neutral.skeleton.SkeletonRole;
import org.agmas.noellesroles.game.roles.vigilante.guard.GuardPlayerHandler;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.TraitorAndModifiers;
import org.agmas.noellesroles.utils.MCItemsUtils;

import java.util.ArrayList;

/**
 * 武器、战斗、技能相关事件处理
 */
public class NRCombatEvents {

    public static void register() {
        registerAllowPlayerPunching();
        registerAllowShootRevolverDrop();
        registerOnRevolverUsed();
        registerOnPlayerUsedSkill();
        registerWeaponHandlers();
        registerCombatRoleEvents();
    }

    // --- AllowPlayerPunching ---

    private static void registerAllowPlayerPunching() {
        // 渡鸦狩猎期间允许空手攻击
        AllowPlayerPunching.EVENT.register(player -> {
            RavenRoleData raven = RoleData.getNullable(RavenRoleData.class, player);
            return SREGameWorldComponent.KEY.get(player.level()).isRole(player, ModRoles.RAVEN)
                    && raven != null && raven.isHunting();
        });
    }

    // --- AllowShootRevolverDrop ---

    private static void registerAllowShootRevolverDrop() {
        // 代号47用消音左轮击杀平民时不掉枪；其他职业或击杀杀手时保持原规则
        AllowShootRevolverDrop.EVENT.register((player, target) -> {
            if (player.getMainHandItem().is(ModItems.SILENCED_REVOLVER)
                    && Agent47Role.isAgent47(player)
                    && SREGameWorldComponent.KEY.get(player.level()).isInnocent(target)) {
                return TrueFalseResult.FALSE;
            }
            return TrueFalseResult.PASS;
        });
    }

    // --- OnRevolverUsed (合并为单一注册) ---

    private static void registerOnRevolverUsed() {
        OnRevolverUsed.EVENT.register((player, target) -> {
            // 打掉亡灵的这一枪不算「打中人」：通用枪械冷却、JOJO 双倍冷却与黄油手随机冷却都不写入。
            if (!UndeadEntity.wasUndeadGunKill(player)) {
                handleUniversalGunCooldown(player);
                handleJojoDoubleCooldown(player);
                handleButterFingersCooldown(player);
            }
            DesperadoGunItem.onFired(player);
        });
    }

    /** 所有枪械公用冷却 */
    private static void handleUniversalGunCooldown(Player player) {
        if (player.isCreative() || !(player instanceof ServerPlayer sp))
            return;
        var cooldowns = sp.getCooldowns();
        ItemStack mainHandStack = sp.getMainHandItem();
        var items = new ArrayList<>(MCItemsUtils.getItemsByTag(sp.serverLevel(), TMMItemTags.GUNS));
        int REVOLVER_COOLDOWN = GameConstants.ITEM_COOLDOWNS.getOrDefault(TMMItems.REVOLVER, 0);
        items.remove(ModItems.FAKE_REVOLVER);
        if (mainHandStack.is(ModItems.ONCE_REVOLVER)) {
            items.remove(ModItems.ONCE_REVOLVER);
        }
        items.remove(ModItems.PATROLLER_REVOLVER);
        if (mainHandStack.is(ModItems.PATROLLER_REVOLVER)) {
            cooldowns.addCooldown(ModItems.PATROLLER_REVOLVER, REVOLVER_COOLDOWN / 3);
        } else {
            cooldowns.addCooldown(ModItems.PATROLLER_REVOLVER, REVOLVER_COOLDOWN / 15);
        }
        items.forEach((item) -> {
            cooldowns.addCooldown(item,
                    (Integer) GameConstants.ITEM_COOLDOWNS.getOrDefault(item, REVOLVER_COOLDOWN));
        });
    }

    /** JOJO 两倍冷却 */
    private static void handleJojoDoubleCooldown(Player player) {
        var gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
        ItemStack mainHandStack = player.getMainHandItem();
        if (mainHandStack.is(TMMItemTags.GUNS)) {
            if (gameWorldComponent.isRole(player, ModRoles.JOJO)) {
                player.getCooldowns().addCooldown(mainHandStack.getItem(),
                        (Integer) GameConstants.ITEM_COOLDOWNS.getOrDefault(mainHandStack.getItem(), 0) * 2);
            }
        }
    }

    /** 黄油手 - 手枪冷却随机变化 */
    private static void handleButterFingersCooldown(Player player) {
        if (!(player instanceof ServerPlayer))
            return;
        WorldModifierComponent modifiers = WorldModifierComponent.KEY.get(player.level());
        ItemStack mainHandStack = player.getMainHandItem();
        if (mainHandStack.is(TMMItemTags.GUNS)
                && modifiers.isModifier(player.getUUID(), TraitorAndModifiers.BUTTER_FINGERS)) {
            int roll = player.getRandom().nextInt(100);
            int baseCooldown = (Integer) GameConstants.ITEM_COOLDOWNS.getOrDefault(mainHandStack.getItem(), 400);
            int newCooldown = baseCooldown;
            if (roll < 33) {
                newCooldown = baseCooldown + 60;
                player.displayClientMessage(
                        Component.translatable("modifier.noellesroles.butter_fingers.cooldown_up"), true);
            } else if (roll < 66) {
                newCooldown = Math.max(0, baseCooldown - 60);
                player.displayClientMessage(
                        Component.translatable("modifier.noellesroles.butter_fingers.cooldown_down"), true);
            } else if (roll < 99) {
                // 无事发生
            } else {
                newCooldown = 0;
                player.displayClientMessage(Component.translatable("modifier.noellesroles.butter_fingers.reset"), true);
            }
            if (newCooldown != baseCooldown) {
                player.getCooldowns().addCooldown(mainHandStack.getItem(), newCooldown);
            }
        }
    }

    // --- OnPlayerUsedSkill ---

    private static void registerOnPlayerUsedSkill() {
        OnPlayerUsedSkill.EVENT.register((player) -> {
            NoellesRolesConfig config = NoellesRolesConfig.HANDLER.instance();
            if (!config.skillEchoEventEnabled)
                return false;
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
            if (!gameWorld.isRunning())
                return false;
            var role = gameWorld.getRole(player);
            if (role == null)
                return false;
            if (Math.random() <= 0.6)
                return false;

            int delayTicks = (int) ((Math.random() * 4 + 3) * 20);
            if (player.level() instanceof ServerLevel serverLevel) {
                GameUtils.serverAsynTaskLists.add(new ServerTaskInfoClasses.SchedulerTask(delayTicks, () -> {
                    ConfigWorldComponent.KEY.get(serverLevel).announceSkillEchoForRole(role);
                }));
            }
            return false;
        });
    }

    // --- 武器处理器注册 ---

    private static void registerWeaponHandlers() {
        MaChenXuEventHandler.register();
        VeteranKnifeHandler.register();
        GamblerHandler.register();
        HoanMeirinFistPunchHandler.register();
        // 骷髅：空手左键攻击（虚拟伤害）+ 骸骨之书对尸体蓄力
        SkeletonRole.registerEvents();
        BoneBookItem.registerEvents();
        BatonHandler.register();
        BoneStaffHandler.register();
        RiotShieldHandler.register();
        // 武士刀：右键格挡死亡拦截（可格挡死亡原因复用防暴盾牌白名单）
        KatanaHandler.register();
        BenevolenceSwordHandler.register();
        CuckooEggHandler.register();
        GuardPlayerHandler.register();
        GroselleJourneyManager.register();
        // 裁缝的衣服：抵挡伤害 / 攻击者冷却惩罚（AllowPlayerDeathWithKiller）
        TailorClothesHandler.register();
    }

    // --- 战斗相关的角色事件 ---

    private static void registerCombatRoleEvents() {
        ExecutionerRoleData.registerGunNoDropEvent();
        ExecutionerRoleData.registerBackfireEvent();
        ExecutionerRoleData.registerFrenzyCooldownEvent();
        org.agmas.noellesroles.role_data.killer.SpellbreakerRoleData.registerEvents();
        VoodooDeathHandler.registerEvents();
        org.agmas.noellesroles.game.roles.innocence.diviner.DivinerDeathHandler.registerEvents();
    }
}
