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

package io.wifi.starrailexpress.game.modes.funny;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.backpack.FactionCardForcing;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.cca.SRERoleWorldComponent;
import io.wifi.starrailexpress.cca.gamemode.CustomRoleGameModeTeamsPlayerComponent;
import io.wifi.starrailexpress.cca.gamemode.CustomRoleGameModeWorldComponent;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.event.OnGameTrueStarted;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.modes.SREMurderGameMode;
import io.wifi.starrailexpress.game.roles.SpecialGameModeRoles;
import io.wifi.starrailexpress.game.utils.RoleInstance;
import io.wifi.starrailexpress.network.CloseUiPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.harpymodloader.commands.RoleCountManager;
import org.agmas.harpymodloader.config.HarpyModLoaderConfig;
import org.agmas.harpymodloader.events.ModdedRoleAssigned;
import org.agmas.harpymodloader.modded_murder.PlayerRoleWeightManager;
import org.agmas.harpymodloader.modded_murder.ForcedRolePlanner;
import org.agmas.harpymodloader.modded_murder.ForceTeamInfo.ForceTeamType;
import org.agmas.noellesroles.game.roles.killer.navigator.NavigatorRole;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.utils.RoleUtils;
import pro.fazeclan.river.stupid_express.role.avaricious.AvariciousGoldHandler;

import java.util.*;

import static io.wifi.starrailexpress.game.GameUtils.addItemCooldowns;
import io.wifi.starrailexpress.game.RoundOverrides;

public class SRECustomRoleGameMode extends SREMurderGameMode {
    public SRECustomRoleGameMode(ResourceLocation identifier) {
        super(identifier, 10, 6);
    }

    long roleSelectTimeout = -1;
    int selectionTick = -1;

    @Override
    public void initializeGame(ServerLevel serverWorld, SREGameWorldComponent gameWorldComponent,
            List<ServerPlayer> players) {
        gameWorldComponent.clearRoleMap();
        selectionTick = getSelectionTicks(players.size());
        roleSelectTimeout = serverWorld.getGameTime() + selectionTick;
        ArrayList<ServerPlayer> unassignedPlayers = new ArrayList<>(players);
        for (ServerPlayer player : unassignedPlayers) {
            gameWorldComponent.addRole(player, SpecialGameModeRoles.CUSTOM_PENDING, false);
            var ccca = CustomRoleGameModeTeamsPlayerComponent.KEY.get(player);
            ccca.setSelected(false);
            ccca.setTeam(0);
            player.addEffect(new MobEffectInstance(
                    ModEffects.SAFE_TIME,
                    selectionTick + 20,
                    10,
                    true, // ambient - 环境效果（粒子更少更透明）
                    false, // showParticles - 不显示粒子
                    false // showIcon - 不显示图标
            ));
            player.addEffect(new MobEffectInstance(
                    MobEffects.INVISIBILITY,
                    selectionTick + 20,
                    10,
                    true, // ambient - 环境效果（粒子更少更透明）
                    false, // showParticles - 不显示粒子
                    false // showIcon - 不显示图标
            ));
            player.addEffect(new MobEffectInstance(
                    ModEffects.SKILL_BANED,
                    40,
                    10,
                    true, // ambient - 环境效果（粒子更少更透明）
                    false, // showParticles - 不显示粒子
                    false // showIcon - 不显示图标
            ));
            RoleUtils.sendWelcomeAnnouncement(player);
        }
        getRolesAndAssignTeams(serverWorld, gameWorldComponent, unassignedPlayers);
        gameWorldComponent.syncRoles();
        if (!deferModifiersUntilRoleSelected()) {
            assignModifiersForRound(serverWorld, gameWorldComponent, players);
            Harpymodloader.clearAllForcedModifiers();
        }
        Harpymodloader.clearAllForcedRoles();
    }

    /**
     * 修饰符分配时机。
     *
     * <p>
     * 默认<b>延后</b>到职业全部落定后再分配（{@code trueStartAfterSelectedRoles}）：
     * 开局时玩家身上还是占位职业 {@code CUSTOM_PENDING}，此时去判「仅作用于特定职业 / 不作用于
     * 特定职业 / 阵营限制 / 杀手·平民专属 / 警长除外 / 绑定职业」只能拿占位职业当依据——
     * 白名单会把所有人都挡掉、黑名单与阵营限制又全部失效，玩家选完真正职业后也不会重新判定，
     * 等于限制被绕过。延后分配的依据才是玩家真正的职业，与职业轮选模式
     * {@code completeRoleSelection}、黑暗自选模式的时机一致。
     *
     * <p>
     * 只有在「开局就能确定全员最终职业」的模式才应覆盖为 {@code false}。
     */
    protected boolean deferModifiersUntilRoleSelected() {
        return true;
    }

    /** 按配置的修饰符倍率给在场玩家分配修饰符。 */
    protected void assignModifiersForRound(ServerLevel serverWorld, SREGameWorldComponent gameWorldComponent,
            List<ServerPlayer> players) {
        int modifierRoleCount = (int) ((float) players.size()
                * HarpyModLoaderConfig.HANDLER.instance().modifierMultiplier);
        assignModifiers(modifierRoleCount, serverWorld, gameWorldComponent, players);
    }

    protected int getSelectionTicks(int playerCount) {
        return SREConfig.instance().customRoleModeForceSelectTime * 20;
    }

    public void getRolesAndAssignTeams(ServerLevel serverWorld, SREGameWorldComponent gameWorldComponent,
            ArrayList<ServerPlayer> players) {
        ArrayList<ServerPlayer> unassignedPlayers = new ArrayList<>(players);
        // 第一步：处理强制分配的角色

        // 强制职业解析：与谋杀模式一致（展开绑定生成链、按 occupiedRoleCount 扣减阵营名额、
        // 剔除互斥职业、safe 校验），自定义/暗职模式不再忽略 /forceRole。
        Map<UUID, SRERole> applicableForcedRoles = new LinkedHashMap<>();
        for (var entry : Harpymodloader.FORCED_MODDED_ROLE.entrySet()) {
            if (players.stream().noneMatch(p -> p.getUUID().equals(entry.getKey())))
                continue;
            SRERole role = entry.getValue();
            if (role != null)
                applicableForcedRoles.put(entry.getKey(), role);
        }
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(serverWorld);
        ForcedRolePlanner.ForcedSet forcedSet = ForcedRolePlanner.resolve(applicableForcedRoles,
                areas != null ? areas.mapName : null,
                areas != null ? areas.areasSettings : null,
                players.size());
        for (SRERole dropped : forcedSet.dropped()) {
            SRE.LOGGER.warn("[ForceRole] 强制职业 {} 在本局地图/条件下不满足，已忽略（safe 模式）",
                    dropped.identifier().toString());
        }

        int killerCount = Math.max(0, RoleCountManager.getKillerCount(players.size()) - forcedSet.killerSlots());
        int vigilanteCount = Math.max(0,
                RoleCountManager.getVigilanteCount(players.size()) - forcedSet.vigilanteSlots());
        int neutralsCount = Math.max(0, RoleCountManager.getNeutralCount(players.size()) - forcedSet.neutralSlots());

        List<RoleInstance> expandedRoles = SREMurderGameMode.getAllRoles(killerCount, vigilanteCount, neutralsCount,
                players.size(), forcedSet.memberCount(), forcedSet, players);
        List<RoleInstance> remainingInstances = new ArrayList<>(expandedRoles);
        if (!forcedSet.voided().isEmpty()) {
            remainingInstances.removeIf(ri -> ri != null && ri.role() != null && forcedSet.isVoided(ri.role()));
        }
        List<SRERole> roster = remainingInstances.stream().map(RoleInstance::role).toList();
        HashMap<Integer, Integer> roleTypesCount = new HashMap<>();

        var crgmwc = CustomRoleGameModeWorldComponent.KEY.get(serverWorld);
        crgmwc.getRoles().clear();

        // 强制主职业直接落位给被强制玩家（safe 作废的除外），他们不再参与卡牌 / 队伍 / 选角分配
        for (var entry : forcedSet.applied().entrySet()) {
            UUID pid = entry.getKey();
            SRERole role = entry.getValue();
            if (role == null || forcedSet.isVoided(role))
                continue;
            ServerPlayer forcedPlayer = players.stream()
                    .filter(p -> p.getUUID().equals(pid)).findFirst().orElse(null);
            if (forcedPlayer == null)
                continue;
            int roleType = PlayerRoleWeightManager.getRoleType(role);
            var ccca = CustomRoleGameModeTeamsPlayerComponent.KEY.get(forcedPlayer);
            ccca.setTeamAndSync(roleType);
            crgmwc.changeRoleButNoEvents(forcedPlayer, role);
            forcedPlayer.displayClientMessage(Component
                    .translatable("gui.noellesroles.gambler.selected",
                            RoleUtils.getRoleOrModifierNameWithColor(role))
                    .withStyle(ChatFormatting.GOLD), true);
            unassignedPlayers.remove(forcedPlayer);
        }
        List<ServerPlayer> shuffledForCards = new ArrayList<>(unassignedPlayers);
        Collections.shuffle(shuffledForCards);
        for (ServerPlayer player : shuffledForCards) {
            UUID pid = player.getUUID();
            if (Harpymodloader.FORCED_MODDED_ROLE.containsKey(pid) || !FactionCardForcing.hasRoleTarget(pid)) {
                continue;
            }
            RoleInstance match = FactionCardForcing.findAvailableTarget(pid, remainingInstances, roster, serverWorld,
                    players.size());
            if (match == null) {
                FactionCardForcing.handleRoleFailure(player, pid);
                continue;
            }
            remainingInstances.remove(match);
            int roleType = PlayerRoleWeightManager.getRoleType(match.role());
            var ccca = CustomRoleGameModeTeamsPlayerComponent.KEY.get(player);
            ccca.setTeamAndSync(roleType);
            crgmwc.changeRoleButNoEvents(player, match.role());
            player.displayClientMessage(Component
                    .translatable("gui.noellesroles.gambler.selected",
                            RoleUtils.getRoleOrModifierNameWithColor(match.role()))
                    .withStyle(ChatFormatting.GOLD), true);
            unassignedPlayers.remove(player);
        }

        crgmwc.addAllRoles(remainingInstances);
        for (var roleInstance : remainingInstances) {
            SRERole role = roleInstance.role();
            if (role != null) {
                int roleType = PlayerRoleWeightManager.getRoleType(role);
                int nc = roleTypesCount.getOrDefault(roleType, 0);
                roleTypesCount.put(roleType, nc + 1);
            }
        }

        // 保底
        for (var p : players) {
            if (PlayerRoleWeightManager.ForcePlayerTeam.containsKey(p.getUUID())
                    || FactionCardForcing.hasPending(p.getUUID()))
                continue;
            var manager = PlayerRoleWeightManager.playerWeights.get(p.getUUID());
            if (manager != null) {
                if (manager.getStreakCount() >= serverWorld.random.nextInt(4, 7)) {
                    int highestWeightType = PlayerRoleWeightManager.getHighestScoredType(p.getUUID());
                    if (highestWeightType == manager.getLastAssignedFactionGroup())
                        continue;
                    PlayerRoleWeightManager.forceTeam(p.getUUID(), highestWeightType,ForceTeamType.ROLE_WEIGHTS);
                }
            }
        }

        {
            {
                // 分配forceTeam：handleForceFailure 会删除 ForcePlayerTeam 中的条目，
                // 必须遍历快照，否则直接迭代原 Map 会抛 ConcurrentModificationException
                for (var entry : new ArrayList<>(PlayerRoleWeightManager.ForcePlayerTeam.entrySet())) {
                    UUID playerUid = entry.getKey();
                    var selectedPlayer = unassignedPlayers.stream().filter((p) -> p.getUUID().equals(playerUid))
                            .findFirst().orElse(null);
                    if (selectedPlayer == null)
                        continue;
                    var t = entry.getValue();
                    int roleType = t.roleType();
                    Harpymodloader.LOGGER.debug(
                            "Assign player [{}] to {}",
                            playerUid,
                            roleType);
                    int nc = roleTypesCount.getOrDefault(roleType, 0);
                    if (nc > 0) {
                        roleTypesCount.put(roleType, nc - 1);
                        var ccca = CustomRoleGameModeTeamsPlayerComponent.KEY.get(selectedPlayer);
                        ccca.setSelected(false);
                        ccca.setTeamAndSync(roleType);
                        unassignedPlayers.remove(selectedPlayer);
                    } else {
                        // 阵营卡统一处理：退卡 / 提示都在 FactionCardForcing，模式不再各写一份
                        FactionCardForcing.handleForceFailure(selectedPlayer, playerUid, roleType, t.type());
                    }

                }
            }
        }

        Collections.shuffle(unassignedPlayers);
        ArrayList<Integer> roleSelector = new ArrayList<>();
        for (var t : roleTypesCount.entrySet()) {
            for (int i = 0; i < t.getValue(); i++) {
                roleSelector.add(t.getKey());
            }
        }
        Collections.shuffle(roleSelector);

        while (unassignedPlayers.size() > 0 && roleSelector.size() > 0) {
            int selectedRoleType = roleSelector.getFirst();
            Player selectedPlayer = super.pickPlayerWithProgressBias(serverWorld, unassignedPlayers, selectedRoleType);
            if (selectedPlayer != null) {
                unassignedPlayers.remove(selectedPlayer);
                var ccca = CustomRoleGameModeTeamsPlayerComponent.KEY.get(selectedPlayer);
                ccca.setSelected(false);
                ccca.setTeamAndSync(selectedRoleType);

                roleSelector.removeFirst();
            }
        }
        for (var up : unassignedPlayers) {
            // 职业不够分配平民
            var ccca = CustomRoleGameModeTeamsPlayerComponent.KEY.get(up);
            ccca.setSelected(false);
            ccca.setTeamAndSync(1);
        }

        crgmwc.sync();
    }

    @Override
    public void finalizeGame(ServerLevel serverWorld, SREGameWorldComponent gameWorldComponent) {
        super.finalizeGame(serverWorld, gameWorldComponent);
        roleSelectTimeout = -1;
        CustomRoleGameModeWorldComponent.KEY.get(serverWorld).clear();
    }

    @Override
    public void tickServerGameLoop(ServerLevel serverWorld, SREGameWorldComponent gameWorldComponent) {
        if (roleSelectTimeout != -1) {
            if (serverWorld.getGameTime() >= roleSelectTimeout) {
                trueStartAfterSelectedRoles(serverWorld, gameWorldComponent);
                roleSelectTimeout = -1;
            }
        }

        super.tickServerGameLoop(serverWorld, gameWorldComponent);
    }

    @Override
    public boolean autoTriggerGameTrueStarted() {
        return false;
    }

    private void trueStartAfterSelectedRoles(ServerLevel serverWorld, SREGameWorldComponent gameWorldComponent) {
        var gamblerPlayers = serverWorld.getPlayers((p) -> GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(p)
                && gameWorldComponent.isRole(p, SpecialGameModeRoles.CUSTOM_PENDING));
        if (gamblerPlayers != null && !gamblerPlayers.isEmpty()) {
            var crgmwcca = CustomRoleGameModeWorldComponent.KEY.get(serverWorld);
            for (var p : gamblerPlayers) {
                crgmwcca.autoSelect(p);
            }
        }
        SRERoleWorldComponent roleWorldComponent = SRERoleWorldComponent.KEY.get(serverWorld);
        // 自定义 / 黑暗自选不由 OnGamePlayerRolesConfirm 派发职业，这里补上迷航者的潜伏落位：
        // 选到迷航者的玩家先以带「迷途」修饰符的船长身份潜伏（与随机模式一致）。
        // 黑暗自选已在 applyRoles 里换过职业（此时是船长），这里不会重复处理。
        for (ServerPlayer p : serverWorld.getPlayers(GameUtils::isPlayerAliveAndSurvivalIgnoreShitSplit)) {
            SRERole selected = roleWorldComponent.getRole(p);
            SRERole finalRole = NavigatorRole.resolveLostWayDisguise(selected, p.getUUID());
            if (finalRole != selected) {
                CustomRoleGameModeWorldComponent.KEY.get(serverWorld).changeRoleButNoEvents(p, finalRole);
            }
        }
        roleWorldComponent.sync();
        List<ServerPlayer> players = serverWorld
                .getPlayers((p) -> GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(p));
        for (ServerPlayer p : players) {
            SRERole role = roleWorldComponent.getRole(p);
            p.removeEffect(ModEffects.SKILL_BANED);
            p.removeEffect(ModEffects.SAFE_TIME);
            if (role != null) {
                RoleUtils.sendWelcomeAnnouncement(p);
                if (role.canUseKiller()) {
                    SREPlayerShopComponent playerShopComponent = SREPlayerShopComponent.KEY.get(p);
                    if (playerShopComponent.balance < RoundOverrides.startingMoney())
                        playerShopComponent.setBalance(RoundOverrides.startingMoney());
                }
                ModdedRoleAssigned.EVENT.invoker().assignModdedRole(p, role);
            }
            ServerPlayNetworking.send(p, new CloseUiPayload());
        }
        if (deferModifiersUntilRoleSelected()) {
            // 职业已全部落定，这时才分配修饰符，判定依据是玩家真正的职业
            assignModifiersForRound(serverWorld, gameWorldComponent, players);
            Harpymodloader.clearAllForcedModifiers();
        }
        GameUtils.recordPlayerStats(serverWorld, gameWorldComponent, new ArrayList<>(serverWorld.players()));
        int SAFE_TIME_COOLDOWN = SREConfig.instance().safeTimeCooldown * 20;
        addItemCooldowns(serverWorld, SAFE_TIME_COOLDOWN);
        SRE.REPLAY_MANAGER.updateReplayInitialRoles(players, gameWorldComponent.getRoles());
        AvariciousGoldHandler.gameStartTime = -1;
        SREGameTimeComponent.KEY.get(serverWorld).addTime(selectionTick);
        FactionCardForcing.settleRound(serverWorld);
        OnGameTrueStarted.EVENT.invoker().onGameTrueStarted(serverWorld);
    }

    @Override
    public GameUtils.WinStatus allowGameEnd(ServerLevel serverWorld, GameUtils.WinStatus winStatus,
            boolean isLooseEndsMode, SREGameWorldComponent gameWorldComponent) {
        if (roleSelectTimeout != -1) {
            var gamblerPlayers = serverWorld.getPlayers((p) -> GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(p)
                    && gameWorldComponent.isRole(p, SpecialGameModeRoles.CUSTOM_PENDING));
            if (!gamblerPlayers.isEmpty()) {
                if (serverWorld.getGameTime() <= roleSelectTimeout) {
                    return GameUtils.WinStatus.NONE;
                }
            }
        }
        return super.allowGameEnd(serverWorld, winStatus, isLooseEndsMode, gameWorldComponent);
    }

    @Override
    public void recordPlayerStats(ServerLevel serverWorld, SREGameWorldComponent gameComponent,
            ArrayList<ServerPlayer> readyPlayerList) {
        // 开始游戏后记录
    }
}
