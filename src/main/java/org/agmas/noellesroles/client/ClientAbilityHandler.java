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

package org.agmas.noellesroles.client;

import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.SREGameModes;
import io.wifi.starrailexpress.api.RoleSkill.Definition;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.gamemode.CustomRoleGameModeTeamsPlayerComponent;
import io.wifi.starrailexpress.client.gui.screen.gamemode.custom_role.CustomRoleSelectScreen;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.roles.SpecialGameModeRoles;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import org.agmas.noellesroles.client.screen.SkillWheelScreen;
import org.agmas.noellesroles.role_data.killer.ImitatorRoleData;
import org.agmas.noellesroles.game.roles.neutral.puppeteer.PuppeteerPlayerComponent;
import org.agmas.noellesroles.role_data.killer.ManipulatorRoleData;
import org.agmas.noellesroles.packet.*;
import org.agmas.noellesroles.role.ModRoles;
import pro.fazeclan.river.stupid_express.client.modifier.split_personality.SplitPersonalityControlClient;

import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;

public class ClientAbilityHandler {
    /**
     * 长按技能键 / 切换技能键呼出轮盘所需的按住时长。
     * 0.5 秒（500ms）。
     */
    private static final long WHEEL_HOLD_THRESHOLD_MS = 500L;

    private static boolean unifiedSkillHeld;
    private static int heldSlot = -1;

    private static boolean abilityKeyTracking = false;
    private static long abilityHoldStartMs = 0L;
    private static boolean abilityWheelOpened = false;

    private static boolean nextKeyTracking = false;
    private static long nextHoldStartMs = 0L;
    private static boolean nextWheelOpened = false;

    private static boolean isBlockedSplitObserver(Minecraft client) {
        return SplitPersonalityControlClient.isMainControlledBySecond(client)
                || (SplitPersonalityControlClient.isSecondMerged(client)
                        && !SplitPersonalityControlClient.isSecondControllingMain(client));
    }

    private static Player bodyPlayer(Minecraft client) {
        return SplitPersonalityControlClient.resolveBodyPlayer(client.player);
    }

    public static void onWheelClosed() {
        abilityKeyTracking = false;
        abilityWheelOpened = false;
        nextKeyTracking = false;
        nextWheelOpened = false;
    }

    public static void tickSkillKeys(Minecraft client, boolean abilityPressed, boolean nextPressed) {
        if (client.player == null || client.level == null || client.screen != null || isBlockedSplitObserver(client)) {
            if (client.screen == null) {
                abilityKeyTracking = false;
                abilityWheelOpened = false;
                nextKeyTracking = false;
                nextWheelOpened = false;
            }
            return;
        }

        Player body = bodyPlayer(client);
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(client.level);
        SRERole role = gameWorld.getRole(body);
        boolean hasUnified = RoleSkill.hasUnifiedSkills(role)
                && !org.agmas.noellesroles.game.fake_steve.FakeSteveDirector.isReplaced(body);

        // ── 技能键：短按直接释放，长按呼出释放轮盘 ─────────────────────────
        boolean abilityDown = NoellesrolesClient.abilityBind.isDown();
        if (abilityPressed && !abilityKeyTracking) {
            if (org.agmas.noellesroles.game.modes.echo.client.EchoRollClient.handleAbility(client)) {
                abilityDown = false;
            } else {
                abilityKeyTracking = true;
                abilityHoldStartMs = Util.getMillis();
                abilityWheelOpened = false;
            }
        } else if (abilityDown && !abilityKeyTracking) {
            abilityKeyTracking = true;
            abilityHoldStartMs = Util.getMillis();
            abilityWheelOpened = false;
        }

        if (abilityKeyTracking && abilityDown && !abilityWheelOpened) {
            if (hasUnified && Util.getMillis() - abilityHoldStartMs >= WHEEL_HOLD_THRESHOLD_MS) {
                // 只列出当前可见（已解锁）的技能，避免露出尚未解锁的技能槽位
                List<Definition> defs = RoleSkill.getVisibleDefinitions(role, body);
                if (!defs.isEmpty()) {
                    abilityWheelOpened = true;
                    client.execute(() -> client.setScreen(
                            new SkillWheelScreen(SkillWheelScreen.Mode.CAST, NoellesrolesClient.abilityBind, role, defs)));
                    return;
                }
            }
        } else if (abilityKeyTracking && !abilityDown) {
            boolean opened = abilityWheelOpened;
            abilityKeyTracking = false;
            abilityWheelOpened = false;
            if (!opened && !org.agmas.noellesroles.game.modes.echo.client.EchoRollClient.handleAbility(client)) {
                handler(client);
            }
        }

        // ── 切换技能键：短按顺次切换，长按呼出选择轮盘 ──────────────────────
        boolean nextDown = NoellesrolesClient.nextAbilityBind.isDown();
        if ((nextPressed || nextDown) && !nextKeyTracking) {
            nextKeyTracking = true;
            nextHoldStartMs = Util.getMillis();
            nextWheelOpened = false;
        }

        if (nextKeyTracking && nextDown && !nextWheelOpened) {
            if (hasUnified && Util.getMillis() - nextHoldStartMs >= WHEEL_HOLD_THRESHOLD_MS) {
                List<Definition> selectable = RoleSkill.getSelectableDefinitions(role, body);
                if (!selectable.isEmpty()) {
                    nextWheelOpened = true;
                    client.execute(() -> client.setScreen(
                            new SkillWheelScreen(SkillWheelScreen.Mode.SELECT, NoellesrolesClient.nextAbilityBind, role, selectable)));
                }
            }
        } else if (nextKeyTracking && !nextDown) {
            boolean opened = nextWheelOpened;
            nextKeyTracking = false;
            nextWheelOpened = false;
            if (!opened) {
                selectNextSkill(client);
            }
        }
    }

    public static void castWheelSkill(Minecraft client, SRERole role, Definition def) {
        if (client.player == null || role == null || def == null) {
            return;
        }
        Player body = bodyPlayer(client);
        List<Definition> defs = RoleSkill.getVisibleDefinitions(role, body);
        List<Definition> subList = defs.stream().filter(d -> d.shifted() == def.shifted()).toList();
        int slot = Math.max(0, subList.indexOf(def));
        var ability = SREAbilityPlayerComponent.KEY.get(body);
        if (role.identifier().equals(ModRoles.JADE_GENERAL_ID) && ability.canUseSkill(def.id())) {
            if (body instanceof io.wifi.starrailexpress.util.PlayerStaminaGetter stamina) {
                stamina.starrailexpress$setStamina(0f);
            }
        }
        ClientPlayNetworking.send(new UnifiedSkillInputC2SPacket(
                slot, RoleSkill.Phase.PRESS, findTarget(client, def.targetType()), def.shifted()));
    }

    public static void selectWheelSkill(Minecraft client, SRERole role, Definition def, int index) {
        if (client.player == null || role == null || def == null) {
            return;
        }
        Player body = bodyPlayer(client);
        if (def.modeSwitch()) {
            List<Definition> defs = RoleSkill.getVisibleDefinitions(role, body);
            List<Definition> subList = defs.stream().filter(d -> d.shifted() == def.shifted()).toList();
            int slot = Math.max(0, subList.indexOf(def));
            ClientPlayNetworking.send(new UnifiedSkillInputC2SPacket(
                    slot, RoleSkill.Phase.PRESS, findTarget(client, def.targetType()), def.shifted()));
            return;
        }
        ClientPlayNetworking.send(new UnifiedSkillSelectC2SPacket(index));
    }

    public static void handler(Minecraft client) {
        if (FakeSteveClient.handleAbilityKey(client, true)) return;
        if (isBlockedSplitObserver(client)) {
            return;
        }

        Player body = bodyPlayer(client);
        SREGameWorldComponent gameWorldComponent = (SREGameWorldComponent) SREGameWorldComponent.KEY
                .get(client.player.level());

        // 操纵师附身：技能键改为以被操控目标的身份释放目标自身技能（冷却记在目标身上）
        ManipulatorRoleData manipulatorComp = RoleData.getNullable(ManipulatorRoleData.class, body);
        if (manipulatorComp != null && manipulatorComp.isControlling && manipulatorComp.target != null) {
            ClientPlayNetworking.send(new ManipulatorAbilityC2SPacket());
            return;
        }
        // 游戏模式：自选职业
        if (gameWorldComponent.isRunning() && gameWorldComponent.getGameMode().equals(SREGameModes.CUSTOM_SELECTED_MODE)
                && gameWorldComponent.isRole(body, SpecialGameModeRoles.CUSTOM_PENDING)) {
            if (!CustomRoleGameModeTeamsPlayerComponent.KEY.get(body).selected()) {
                client.execute(() -> {
                    client.setScreen(new CustomRoleSelectScreen(client.player));
                });
            }
            return;
        }
        // 慕恋者持续按键检测（窥视）

        RicesRoleRhapsodyClient.handleAdmirerContinuousInput(client);
        if (client.player == null)
            return;

        var currentRole = gameWorldComponent.getRole(body);

        // 菌菇学者由自己的技能状态决定 G 键释放内容，避免 RoleSkill 的冷却拦截影响技能切换。
        if (gameWorldComponent.isRole(body, ModRoles.MUSHROOM_SCHOLAR)) {
            ClientPlayNetworking.send(new MushroomScholarSkillC2SPacket(false));
            return;
        }

        // 模仿者客户端前置逻辑：复制模式无目标→提示，消息技能→打开界面
        if (currentRole != null
                && gameWorldComponent.isRole(body, org.agmas.noellesroles.role.ModRoles.IMITATOR)) {
            var comp = RoleData.getNullable(ImitatorRoleData.class, body);
            if (comp != null && comp.isCopyMode) {
                var hitResult = client.hitResult;
                if (hitResult != null && hitResult.getType() == net.minecraft.world.phys.HitResult.Type.ENTITY) {
                    net.minecraft.world.phys.EntityHitResult entityHit = (net.minecraft.world.phys.EntityHitResult) hitResult;
                    if (entityHit.getEntity() instanceof net.minecraft.world.entity.player.Player
                            && io.wifi.starrailexpress.event.TargetingEvents.ALLOW_SKILL_TARGET.invoker()
                                    .allow(body, entityHit.getEntity())) {
                        // 有目标，继续走统一技能发包（带target）
                        var ability = io.wifi.starrailexpress.cca.SREAbilityPlayerComponent.KEY.get(body);
                        heldSlot = ability.getSelectedSkill();
                        unifiedSkillHeld = true;
                        ClientPlayNetworking.send(new UnifiedSkillInputC2SPacket(
                                heldSlot, RoleSkill.Phase.PRESS, entityHit.getEntity().getUUID()));
                        return;
                    }
                }
                // 复制模式无目标 → 提示
                client.player.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                        "message.noellesroles.imitator.copy_mode_hint").withStyle(net.minecraft.ChatFormatting.YELLOW),
                        true);
                return;
            }
            // 非复制模式：检查当前能力是否是消息技能
            var currentAbility = comp == null ? null : comp.getCurrentAbilityRoleId();
            if (currentAbility != null && org.agmas.noellesroles.game.roles.killer.imitator.ImitatorSkillRegistry
                    .isMessageSkill(currentAbility)) {
                int cd = comp.getCurrentSkillCooldown();
                if (cd > 0) {
                    client.player.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                            "message.noellesroles.imitator.cooldown", (cd + 19) / 20)
                            .withStyle(net.minecraft.ChatFormatting.RED), true);
                    return;
                }
                if (currentAbility.equals(org.agmas.noellesroles.role.bouns.BounsRoles.TELEGRAPHER_ID)) {
                    client.execute(
                            () -> client.setScreen(new org.agmas.noellesroles.client.screen.TelegrapherScreen()));
                } else if (currentAbility.equals(org.agmas.noellesroles.role.ModRoles.BROADCASTER_ID)) {
                    client.execute(
                            () -> client.setScreen(new org.agmas.noellesroles.client.screen.BroadcasterScreen()));
                }
                return;
            }
        }

        if (RoleSkill.hasUnifiedSkills(currentRole)) {
            // 当前可见（已解锁）技能的槽位表，与服务端 useUnified 的过滤保持一致
            var defs = RoleSkill.getVisibleDefinitions(currentRole, body);
            var ability = SREAbilityPlayerComponent.KEY.get(body);
            if (defs.isEmpty()) {
                return;
            }
            heldSlot = ability.getSelectedSkill();
            unifiedSkillHeld = true;
            boolean sneaking = client.player.isShiftKeyDown() || body.isShiftKeyDown();
            if (heldSlot >= defs.size()) {
                heldSlot = heldSlot % defs.size();
            }
            Definition def = defs.get(heldSlot);
            if (currentRole != null && currentRole.identifier().equals(ModRoles.JADE_GENERAL_ID)
                    && ability.canUseSkill(def.id())
                    && body instanceof io.wifi.starrailexpress.util.PlayerStaminaGetter stamina) {
                stamina.starrailexpress$setStamina(0f);
            }
            ClientPlayNetworking.send(new UnifiedSkillInputC2SPacket(
                    heldSlot, RoleSkill.Phase.PRESS, findTarget(client, def.targetType()), sneaking));
            return;
        }


        if (GKeyRoleSkill.trigger(client, gameWorldComponent, true)) {
            return;
        }
        if (RicesRoleRhapsodyClient.onAbilityKeyPressed(client)) {
            return;
        }
        if (GKeyRoleSkill.trigger(client, gameWorldComponent, false)) {
            return;
        }
        ClientPlayNetworking.send(new AbilityC2SPacket());
    }

    public static void tickContinuousInput(Minecraft client) {
        if (client.player == null || client.level == null) {
            unifiedSkillHeld = false;
            heldSlot = -1;
            return;
        }
        Player body = bodyPlayer(client);
        if (org.agmas.noellesroles.game.fake_steve.FakeSteveDirector.isReplaced(body)
                || isBlockedSplitObserver(client)) {
            unifiedSkillHeld = false;
            heldSlot = -1;
            return;
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(client.level);
        var role = gameWorld.getRole(body);
        if (!RoleSkill.hasUnifiedSkills(role)) {
            unifiedSkillHeld = false;
            heldSlot = -1;
            return;
        }

        var ability = SREAbilityPlayerComponent.KEY.get(body);
        heldSlot = ability.getSelectedSkill();
        var defs = RoleSkill.getVisibleDefinitions(role, body);
        if (defs.isEmpty()) {
            return;
        }
        if (heldSlot >= defs.size()) {
            heldSlot = heldSlot % defs.size();
        }
        UUID target = findTarget(client, defs.get(heldSlot).targetType());
        if (unifiedSkillHeld && NoellesrolesClient.abilityBind.isDown()) {
            ClientPlayNetworking.send(new UnifiedSkillInputC2SPacket(
                    heldSlot, RoleSkill.Phase.HOLD, target));
        } else if (unifiedSkillHeld) {
            ClientPlayNetworking.send(new UnifiedSkillInputC2SPacket(
                    heldSlot, RoleSkill.Phase.RELEASE, target));
            unifiedSkillHeld = false;
            heldSlot = -1;
        }
    }

    public static void selectNextSkill(Minecraft client) {
        if (client.player == null || client.level == null || isBlockedSplitObserver(client)) {
            return;
        }
        Player body = bodyPlayer(client);
        if (org.agmas.noellesroles.game.fake_steve.FakeSteveDirector.isReplaced(body)) return;

        // ==================== 傀儡师：优先检测操控假人状态 ====================
        // 必须放在所有角色之前，因为傀儡师操控假人时角色会临时变成其他杀手
        // 如果不优先检测，假人角色的按键处理会拦截G键
        PuppeteerPlayerComponent puppeteerComp = PuppeteerPlayerComponent.KEY.get(body);
        if (puppeteerComp.isControllingPuppet && (client.player.isShiftKeyDown() || body.isShiftKeyDown())) {
            // 检查玩家是否存活
            if (GameUtils.isPlayerAliveAndSurvival(body)) {
                // 正在操控假人，按G返回本体
                ClientPlayNetworking.send(new PuppeteerC2SPacket(PuppeteerC2SPacket.Action.RETURN_TO_BODY));
            }
            return;
        }
        var gameWorld = SREGameWorldComponent.KEY.get(client.level);
        var role = gameWorld.getRole(body);

        // 处理统一技能体系中的模式切换角色（会计、小偷、药剂师、建筑师、葬仪、设陷者、模仿者等）
        if (gameWorld.isRole(body, ModRoles.MUSHROOM_SCHOLAR)) {
            ClientPlayNetworking.send(new MushroomScholarSkillC2SPacket(true));
            return;
        }
        if (gameWorld.isRole(body, ModRoles.WIZARD)) {
            ClientPlayNetworking.send(new WizardSwitchSpellC2SPacket());
            return;
        }

        // 仅显式标记 modeSwitch 的技能才由切换键触发。其余潜行技能（重启、篡夺、领域……）
        // 只能由 潜行+技能键 释放，否则切换键会误放技能。
        var modeSwitch = RoleSkill.getModeSwitchDefinition(role);
        if (modeSwitch.isPresent()) {
            // modeSwitch 技能本身可能是「潜行切换」（建筑师、葬仪、设陷者……），
            // 也可能是「不潜行就能切换」（厨师）。服务端 useUnified 会按 shifted 过滤出
            // 一个子列表再用 slot 取下标，所以这里必须用同一个 shifted 值、同一个子列表算下标。
            // 切换键只负责触发这个模式技能，不要求玩家真的蹲下。
            var definition = modeSwitch.get();
            boolean shifted = definition.shifted();
            var definitions = RoleSkill.getVisibleDefinitions(role, body);
            var subList = definitions.stream().filter(d -> d.shifted() == shifted).toList();
            ClientPlayNetworking.send(new UnifiedSkillInputC2SPacket(
                    Math.max(0, subList.indexOf(definition)),
                    RoleSkill.Phase.PRESS,
                    findTarget(client, definition.targetType()),
                    shifted));
            return;
        }

        // 普通多技能切换：不再依赖客户端注册的技能数量（避免客户端配置未同步、
        // 或某个技能模块为空导致 getEffectiveSkills 只返回 1 个时切换键静默失效）。
        // 客户端直接把「当前选中 + 1」发给服务端，由服务端用权威列表取模
        // （RoleSkill.selectSkill 内的 Math.floorMod(slot, definitions.size())）。
        // 服务端只有 1 个技能时取模后仍为原槽位，行为正确；≥2 个时正常循环切换。
        var ability = io.wifi.starrailexpress.cca.SREAbilityPlayerComponent.KEY.get(body);
        int next = ability.getSelectedSkill() + 1;
        ClientPlayNetworking.send(new org.agmas.noellesroles.packet.UnifiedSkillSelectC2SPacket(next));
    }

    private static UUID findTarget(Minecraft client, Predicate<Entity> targetType) {
        Player body = bodyPlayer(client);
        if (client.hitResult instanceof net.minecraft.world.phys.EntityHitResult entityHit
                && targetType.test(entityHit.getEntity())
                && io.wifi.starrailexpress.event.TargetingEvents.ALLOW_SKILL_TARGET.invoker()
                        .allow(body, entityHit.getEntity())) {
            return entityHit.getEntity().getUUID();
        }
        return null;
    }
}
