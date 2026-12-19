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

package io.wifi.starrailexpress.api;

import io.wifi.starrailexpress.DeathInfo;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.replay.GameReplayData;
import io.wifi.starrailexpress.api.replay.GameReplayManager;
import io.wifi.starrailexpress.api.replay.board.ReplayBoardService;
import io.wifi.starrailexpress.cca.*;
import io.wifi.starrailexpress.compat.TrainVoicePlugin;
import io.wifi.starrailexpress.content.command.ListRoleInRoundCommand;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.event.*;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.PendingDeathVoiceManager;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.network.BreakArmorPayload;
import io.wifi.starrailexpress.network.DeathCinematicPayload;
import io.wifi.starrailexpress.network.PlayerDeathPayload;
import io.wifi.starrailexpress.network.TriggerScreenEdgeEffectPayload;
import io.wifi.starrailexpress.progression.ProgressionDataManager;
import io.wifi.starrailexpress.rules.ArmorRules;
import io.wifi.starrailexpress.rules.ReplayRules;
import io.wifi.starrailexpress.stats.PlayerStats;
import io.wifi.starrailexpress.stats.PlayerStatsManager;
import io.wifi.starrailexpress.util.BrokenGunDropUtils;
import io.wifi.starrailexpress.util.TrueFalseResult;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import org.agmas.noellesroles.utils.MCItemsUtils;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.Nullable;

import java.awt.*;
import java.util.ArrayList;
import java.util.List;

/**
 * ！！！AI禁止修改！！！
 * GameMode
 */
public abstract class GameMode {
    public final ResourceLocation identifier;
    public final int defaultStartTime;
    public final int minPlayerCount;
    public long safeTimeStarted = 0;

    public boolean canPickBodyContent() {
        return false;
    };

    public boolean shouldGiveKillerBalance(Player victim, Player killer, ResourceLocation deathReason) {
        var result = ShouldGiveKillerBalance.EVENT.invoker().shouldGiveKillerBalance(victim, killer, deathReason);
        if (result == TrueFalseResult.FALSE)
            return false;
        if (result == TrueFalseResult.TRUE)
            return true;
        var killerRole = RoleUtils.getPlayerRole(killer);
        if (!killerRole.canEarnKillerCoinAwardsFromKills()) {
            return false;
        }
        return true;
    }

    public boolean cantSeeBodyContent() {
        return false;
    };

    /**
     * 如轮抽，开局可能播放声音
     * 
     * @return
     */
    public boolean hasPreSounds() {
        return false;
    }

    public boolean canSeeBodyContent() {
        return false;
    };

    /**
     * @param identifier       游戏的id
     * @param defaultStartTime 默认游戏时长（分钟）
     * @param minPlayerCount   最小启动玩家人数
     */
    public GameMode(ResourceLocation identifier, int defaultStartTime, int minPlayerCount) {
        this.identifier = identifier;
        this.defaultStartTime = defaultStartTime;
        this.minPlayerCount = minPlayerCount;
    }

    public void writeToNbt(CompoundTag nbtCompound, HolderLookup.Provider wrapperLookup) {
    }

    public void readFromNbt(CompoundTag nbtCompound, HolderLookup.Provider wrapperLookup) {
    }

    /**
     * 服务端/客户端共通主循环
     * 
     * @return
     */
    public void tickCommonGameLoop(Level level) {
    }

    /**
     * 客户端游戏主循环
     * 
     * @return
     */
    public void tickClientGameLoop(Level level) {
    }

    /**
     * 此模式是否计入玩家数据
     * 
     * @return
     */
    public boolean shouldRecordPlayerStats() {
        return false;
    }

    /**
     * 此模式是否记录胜负统计。默认与玩家数据一致；娱乐模式可只开启胜负统计，
     * 让获胜职业（例如邪恶战争的变种亡命徒）切实被记作胜利，而不改动常规场次/击杀统计。
     */
    public boolean shouldRecordWinStats() {
        return shouldRecordPlayerStats();
    }

    /**
     * 此模式是否记录参赛场次。与胜负统计配套，避免出现「有胜场但没有场次」的畸形战绩。
     */
    public boolean shouldRecordParticipationStats() {
        return shouldRecordPlayerStats();
    }

    /**
     * 此模式是否必须有职业（true将导致没职业的玩家变旁观）
     * 
     * @return
     */
    public boolean requiresAssignedRole() {
        return true;
    }

    /**
     * 是否是亡命徒模式
     * 
     * @return
     */
    public boolean isLooseEndMode() {
        return false;
    }

    /**
     * 记录玩家数据
     * 
     * @param serverWorld
     * @param gameComponent
     * @param readyPlayerList
     */
    public void recordPlayerStats(ServerLevel serverWorld, SREGameWorldComponent gameComponent,
            ArrayList<ServerPlayer> readyPlayerList) {
        if (shouldRecordParticipationStats()) {
            GameUtils.recordPlayerStats(serverWorld, gameComponent, readyPlayerList);
        }
    }

    /**
     * 是否使用程序化地图生成（启用时在开局截断原地图加载与重置流程）。
     *
     * <p><b>落点规范</b>：程序化地图必须落在「很远的负 X、Z 避开 ±5000」的专属坐标带，
     * 且与其他模式的程序化地图互不重叠，禁止按当前游玩区中心就地生成（会覆盖正在使用的普通地图）。
     * 落点统一登记在 {@code io.wifi.starrailexpress.game.modes.ProceduralMapPlacement}，详见 {@code docs/程序化地图落点规范.md}。
     */
    public boolean usesProceduralMap() {
        return false;
    }

    /**
     * 创建程序化地图构建任务（在 {@link #usesProceduralMap()} 为 true 时由开局流程调度）。
     */
    @Nullable
    public io.wifi.starrailexpress.game.ServerTaskInfoClasses.ServerTaskInfo createProceduralMapTask(
            ServerLevel world, AreasWorldComponent areas, int time) {
        return null;
    }

    /**
     * 在游戏开始initializeGame后触发，在OnGameStarted前触发
     * 
     * @param serverWorld
     * @param gameComponent
     * @param readyPlayerList
     */
    public void gameStarted(ServerLevel serverWorld, SREGameWorldComponent gameComponent,
            ArrayList<ServerPlayer> readyPlayerList) {
        int SAFE_TIME_COOLDOWN = SREConfig.instance().safeTimeCooldown * 20;
        safeTimeStarted = 0;
        if (hasSafeTime()) {
            if (autoTriggerGameTrueStarted()) {
                safeTimeStarted = serverWorld.getGameTime();
            }
            GameUtils.addItemCooldowns(serverWorld, SAFE_TIME_COOLDOWN);
        }
        GameUtils.executeFunction(serverWorld.getServer().createCommandSourceStack(),
                "harpymodloader:start_game_" + AreasWorldComponent.KEY.get(serverWorld).mapName);
    }

    public boolean autoTriggerGameTrueStarted() {
        return true;
    }

    /** 默认无存活在线玩家就结束；维护断线宽限的模式可自行接管该判定。 */
    public boolean shouldStopWhenNoPlayers() { return true; }

    /**
     * 是否启用环境检测（水/禁止方块/区域等）
     * 
     * @return
     */
    public boolean enableEnvironmentDetection() {
        return true;
    }

    /**
     * 是否启用区域外检测（区域）
     * 
     * @return
     */
    public boolean enablePlayAreaDetections() {
        return true;
    }

    public void tickServerSafeTimeChecker(ServerLevel serverWorld, SREGameWorldComponent gameCCA) {
        if (safeTimeStarted > 10) {
            if (serverWorld.getGameTime() - safeTimeStarted >= SREConfig.instance().safeTimeCooldown * 20) {
                safeTimeStarted = 0;
                OnGameTrueStarted.EVENT.invoker().onGameTrueStarted(serverWorld);
                SRE.LOGGER.info("-".repeat(20));
                SRE.LOGGER.info("Game True Started after Safe Time!");
                SRE.LOGGER.info("-".repeat(20));

                if (SREConfig.instance().logGameEvent) {
                    SRE.LOGGER.info("-".repeat(20));
                    SRE.LOGGER.info(ListRoleInRoundCommand.generateRoleInRoundText(serverWorld).getString()
                            .replaceAll("\n", "; "));
                    SRE.LOGGER.info("-".repeat(20));
                }
            }
        }
    }

    /**
     * 服务器游戏主循环
     * 
     * @param serverWorld
     * @param gameWorldComponent
     */
    public void tickServerGameLoop(ServerLevel serverWorld, SREGameWorldComponent gameWorldComponent) {
        tickServerSafeTimeChecker(serverWorld, gameWorldComponent);
    }

    /**
     * 初始化游戏，还未正式开始。
     * 
     * @param serverWorld
     * @param gameWorldComponent
     * @param players
     */
    public abstract void initializeGame(ServerLevel serverWorld, SREGameWorldComponent gameWorldComponent,
            List<ServerPlayer> players);

    /**
     * 在initializeGame前执行（baseInitialize）
     * 
     * @param serverWorld
     * @param gameWorldComponent
     * @param players
     */
    public void beforeInitializeGame(ServerLevel serverWorld, SREGameWorldComponent gameWorldComponent,
            List<ServerPlayer> players) {
        GameUtils.baseInitialize(serverWorld, gameWorldComponent, players);
        safeTimeStarted = 0;
    }

    /**
     * 游戏结束
     * 
     * @param serverWorld
     * @param gameWorldComponent
     */
    public void finalizeGame(ServerLevel serverWorld, SREGameWorldComponent gameWorldComponent) {
    }

    public boolean hasSafeTime() {
        return true;
    }

    public boolean hasMood() {
        return true;
    }

    /**
     * 是否禁止生成普通 Mood 任务。默认 false。
     */
    public boolean suppressMoodTasks() {
        return false;
    }

    /**
     * 小游戏任务是否顶替 Mood 任务：完成后回同等 SAN，并走 Mood 完成逻辑
     *（警卫手枪、厨师食材、进度任务等）。默认与 {@link #suppressMoodTasks()} 一致。
     */
    public boolean minigameReplacesMoodTasks() {
        return suppressMoodTasks();
    }

    /**
     * 完成任务时是否发放普通 Mood 任务金币（civilianTaskReward / killerTaskIncome）。
     * 小游戏已有独立金币的模式可返回 false，避免叠算。
     */
    public boolean shouldGrantDefaultQuestMoneyOnFinish() {
        return true;
    }

    /**
     * 是否强制小游戏任务走独立计时（不并入 Mood 轮换槽）。默认 false。
     */
    public boolean usesIndependentMinigameTasks() {
        return false;
    }

    /**
     * 小游戏任务独立刷新间隔倍率。默认 1。
     */
    public float getMinigameTaskIntervalMultiplier() {
        return 1f;
    }

    /**
     * 会议讨论结束后是否允许进入投票阶段。默认 true。
     */
    public boolean canHaveMeetingVote() {
        return true;
    }

    public Component getName() {
        // 根据游戏模式ID返回本地化的名称
        String gameModeId = this.identifier.getPath();
        return Component.translatableWithFallback("hud.sre.tip.gamemode." + gameModeId, gameModeId);
    }

    /**
     * 在initializeGame后执行
     * 
     * @param serverWorld
     * @param gameComponent
     * @param readyPlayerList
     */
    public void afterInitializeGame(ServerLevel serverWorld, SREGameWorldComponent gameComponent,
            ArrayList<ServerPlayer> readyPlayerList) {
        // 初始化回放管理器,此时角色已经分配完成
        SRE.REPLAY_MANAGER.initializeReplay(readyPlayerList, gameComponent.getRoles());
        // 记录游戏开始事件
        SRE.REPLAY_MANAGER.addEvent(GameReplayData.EventType.GAME_START, null, null, null, null);

        // Update replay with actual roles after assignment
        SRE.REPLAY_MANAGER.updateRolesFromComponent(gameComponent);
    }

    /**
     * 触发游戏结束时触发（并未返回大厅）
     * 
     * @param world
     */
    public void stopGame(ServerLevel world) {
    }

    /**
     * 记录玩家胜利
     * 
     * @param world
     * @param roundEnd
     * @param gameComponent
     */
    public void recordWinStats(ServerLevel world, SREGameRoundEndComponent roundEnd,
            SREGameWorldComponent gameComponent) {
        if (shouldRecordWinStats()) {
            GameUtils.recordWinStats(world, this, roundEnd, gameComponent);

        }
    }

    /**
     * 游戏结束后显示replay调用
     * 
     * @param world
     * @param roundEnd
     * @param gameComponent
     */
    public void showReplay(ServerLevel world, SREGameRoundEndComponent roundEnd, SREGameWorldComponent gameComponent) {
        Component text = SRE.REPLAY_MANAGER.generateReplay();
        for (ServerPlayer player : world.players()) {
            GameReplayManager.sendSystemMessage(player, text);
        }
        ReplayBoardService.showDefault(world, SRE.REPLAY_MANAGER);
    }

    /**
     * 限制旁观者的游戏区域
     * 
     * @param player
     * @param gameWorldComponent
     * @param areas
     */
    public void limitSpectatorPlayer(ServerPlayer player, SREGameWorldComponent gameWorldComponent,
            AreasWorldComponent areas) {
        if (!AllowSpectatorPlayerInAreas.EVENT.invoker().allowInAreas(player)) {
            GameUtils.limitPlayerToBox(player, areas.getPlayArea());
        }
    }

    /**
     * 尝试杀死玩家时触发（GameUtils.killPlayer传递）
     * 
     * @param victim      受害者
     * @param spawnBody   生成尸体
     * @param _killer     杀手（为空认为无杀手）
     * @param deathReason 死亡原因
     * @param forceDeath  强制死亡
     */
    public void killPlayer(Player victim, boolean spawnBody, @Nullable Player _killer,
            ResourceLocation deathReason, boolean forceDeath) {
        if (!GameplayExtensionEvents.ALLOW_KILL_ENTRY.invoker().allow(victim, spawnBody, _killer, deathReason, forceDeath)) {
            return;
        }
        var earlyKillerEvent = EarlyKillPlayer.FIND_KILLER_EVENT.invoker();
        Player trueKiller = GameplayExtensionEvents.ALLOW_KILLER_RESOLUTION.invoker()
                .allow(victim, spawnBody, _killer, deathReason, forceDeath)
                        ? earlyKillerEvent.findTrueKiller(victim, _killer, deathReason, forceDeath) : null;
        Player killer;
        if (trueKiller != null)
            killer = trueKiller;
        else
            killer = _killer;
        // 克隆博士的10秒隐身窗口禁止任何有归因的伤害，先于事件、护盾和强制击杀。
        if (org.agmas.noellesroles.game.roles.killer.clone_doctor.CloneDoctorSessionManager.blocksDamage(killer)) {
            return;
        }
        _killer = killer;
        {
            if (!GameplayExtensionEvents.ALLOW_KILL_AFTER_ATTRIBUTION.invoker()
                    .allow(victim, spawnBody, killer, deathReason, forceDeath)) {
                return;
            }
            var c = OnKillPlayerTriggered.EVENT.invoker().onKillPlayerTriggered(victim, spawnBody, killer, deathReason,
                    forceDeath);
            if (c != null && c.isFalse() && (!forceDeath))
                return;
        }
        SREPlayerPsychoComponent psychocca = SREPlayerPsychoComponent.KEY.get(victim);
        if (killer != null && killer instanceof ServerPlayer serverPlayer) {
            final var triggerScreenEdgeEffectPayload = new TriggerScreenEdgeEffectPayload(Color.RED.getRGB(),
                    600,
                    0.6f);
            ServerPlayNetworking.send(serverPlayer, triggerScreenEdgeEffectPayload);
        }

        boolean canDeath = true;
        Component deathMessageComponent = Component.translatable("message.death_reason.null");
        if (victim instanceof ServerPlayer serverVictim) {
            deathMessageComponent = SRE.REPLAY_MANAGER.recordPlayerKill(killer != null ? killer.getUUID() : null,
                    serverVictim.getUUID(),
                    deathReason);
        }

        // Check if victim has a role assigned - if not, skip role-dependent logic
        SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(victim.level());
        SRERole role = gameWorldComponent.getRole(victim);
        if (role == null) {
            // Player doesn't have a role (game not started or joined mid-game), don't kill
            // them
            return;
        }

        if (killer != null) {
            if (shouldReloadDerringer(victim, killer, deathReason)) {
                GameUtils.refillDerringer(killer, true);
            }
        }
        if (killer != null) {
            if (killer instanceof ServerPlayer spkiller) {
                if (victim instanceof ServerPlayer spvictim) {
                    OnPlayerKilledPlayer.DeathReason eventDeathReason;
                    switch (deathReason.getPath()) {
                        case "derringer_shot":
                        case "revolver_shot":
                        case "gun_shot":
                            eventDeathReason = OnPlayerKilledPlayer.DeathReason.GUN_SHOOT;
                            break;
                        case "knife_stab":
                            eventDeathReason = OnPlayerKilledPlayer.DeathReason.KNIFE;
                            break;
                        case "grenade":
                            eventDeathReason = OnPlayerKilledPlayer.DeathReason.GRENADE;
                            break;
                        case "bat_hit":
                            eventDeathReason = OnPlayerKilledPlayer.DeathReason.BAT;
                            break;
                        case "poison":
                            eventDeathReason = OnPlayerKilledPlayer.DeathReason.POISON;
                            break;
                        case "arrow":
                            eventDeathReason = OnPlayerKilledPlayer.DeathReason.ARROW;
                            break;
                        case "trident":
                            eventDeathReason = OnPlayerKilledPlayer.DeathReason.TRIDENT;
                            break;
                        default:
                            eventDeathReason = OnPlayerKilledPlayer.DeathReason.UNKNOWN;
                    }
                    // LoggerFactory.getLogger("death_Reason").info(deathReason.getPath());
                    OnPlayerKilledPlayer.EVENT.invoker().playerKilled(spvictim, spkiller, eventDeathReason);
                    OnPlayerKilledPlayerIdentifier.EVENT.invoker().playerKilled(spvictim, spkiller, deathReason);
                }
            }
        }
        if (!role.allowDeath(victim, killer, deathReason, spawnBody)) {
            if (!forceDeath) {
                if (victim instanceof ServerPlayer serverVictim) {
                    SRE.REPLAY_MANAGER.recordPlayerNotKilled(
                            killer,
                            serverVictim,
                            deathReason);
                }
                GameUtils.recordPlayerKill(killer, victim, deathReason, false);
                return;
            }
        }
        if (!AllowPlayerDeath.EVENT.invoker().allowDeath(victim, deathReason))
            if (!forceDeath) {
                if (victim instanceof ServerPlayer serverVictim) {
                    SRE.REPLAY_MANAGER.recordPlayerNotKilled(
                            killer,
                            serverVictim,
                            deathReason);
                }

                GameUtils.recordPlayerKill(killer, victim, deathReason, false);
                return;
            }
        if (!AllowPlayerDeathWithKiller.EVENT.invoker().allowDeath(victim, killer, deathReason))
            if (!forceDeath) {
                if (victim instanceof ServerPlayer serverVictim) {
                    SRE.REPLAY_MANAGER.recordPlayerNotKilled(
                            killer,
                            serverVictim,
                            deathReason);
                }

                GameUtils.recordPlayerKill(killer, victim, deathReason, false);
                return;
            }
        if (killer != null) {
            if (killer instanceof ServerPlayer spkiller) {
                SREArmorPlayerComponent armorComponent = SREArmorPlayerComponent.KEY.get(victim);
                if (armorComponent != null) {
                    if (armorComponent.hasArmor(1)) {
                        boolean cantDefend = ArmorRules.canStickArmor.stream().anyMatch((pre) -> {
                            return pre.test(new DeathInfo(victim, killer, deathReason));
                        });
                        if (!cantDefend) {
                            victim.displayClientMessage(Component.translatable("message.bartender.armor_broke_self")
                                    .withStyle(ChatFormatting.YELLOW), true);
                            victim.playNotifySound(TMMSounds.ITEM_PSYCHO_ARMOUR,
                                    SoundSource.MASTER, 5.0F, 1.0F);
                            armorComponent.consumeArmor();
                            SRE.REPLAY_MANAGER.breakArmor(victim.getUUID());
                            SRE.REPLAY_MANAGER.recordPlayerNotKilled(
                                    killer,
                                    victim,
                                    deathReason);
                            ServerPlayNetworking.send(spkiller,
                                    new BreakArmorPayload(victim.getX(), victim.getY(), victim.getZ()));
                            OnShieldBroken.EVENT.invoker().onShieldBroken(victim, killer);
                            if (!forceDeath) {
                                GameUtils.recordPlayerKill(killer, victim, deathReason, false);
                                return;
                            }
                        }
                    }
                }
            }
        }

        // 弱效护盾拦截检查
        SREWeakArmorPlayerComponent weakArmorComponent = SREWeakArmorPlayerComponent.KEY.get(victim);
        Integer weakArmorOverride = weakArmorComponent != null
                ? GameplayExtensionEvents.WEAK_ARMOR_OVERRIDE.invoker().get(victim) : null;
        if (weakArmorComponent != null && (weakArmorOverride != null
                ? weakArmorOverride : weakArmorComponent.getWeakArmor()) > 0) {
            if (weakArmorComponent.canBlockDeathReason(deathReason)) {
                weakArmorComponent.consumeWeakArmor();
                victim.displayClientMessage(Component.translatable("message.bartender.weak_armor_broke_self")
                        .withStyle(ChatFormatting.YELLOW), true);
                victim.playNotifySound(TMMSounds.ITEM_PSYCHO_ARMOUR,
                        SoundSource.MASTER, 5.0F, 1.0F);
                if (SRE.REPLAY_MANAGER != null) {
                    SRE.REPLAY_MANAGER.breakArmor(victim.getUUID());
                    SRE.REPLAY_MANAGER.recordPlayerNotKilled(
                            killer,
                            victim,
                            deathReason);
                }
                if (killer instanceof ServerPlayer serverPlayer) {
                    ServerPlayNetworking.send(serverPlayer,
                            new BreakArmorPayload(victim.getX(), victim.getY(), victim.getZ()));
                }
                OnShieldBroken.EVENT.invoker().onShieldBroken(victim, killer);
                if (!forceDeath) {
                    GameUtils.recordPlayerKill(killer, victim, deathReason, false);
                    return;
                }
            }
        }

        // 疯狂模式（疯魔护盾）耗尽后，本次伤害本应结束疯狂模式；但后面的护盾（如窃皮者偷来的
        // 皮肤盾）仍可能挡下这次伤害 —— 若真被挡下就不该结束疯狂模式。因此这里只登记「待结束」，
        // 等确定玩家确实会死亡（没有任何护盾挡下）时再结束，护盾的触发优先级保持不变。
        boolean endPsychoWhenDying = false;
        if (psychocca.getPsychoTicks() > 0) {
            if (!forceDeath && psychocca.getArmour() > 0) {
                psychocca.setArmour(psychocca.getArmour() - 1);
                if (SRE.REPLAY_MANAGER != null) {
                    SRE.REPLAY_MANAGER.breakArmor(victim.getUUID());
                }

                victim.displayClientMessage(Component.translatable("message.bartender.armor_broke_self")
                        .withStyle(ChatFormatting.YELLOW), true);
                SRE.REPLAY_MANAGER.recordPlayerNotKilled(
                        killer,
                        victim,
                        deathReason);
                if (killer instanceof ServerPlayer serverPlayer) {
                    ServerPlayNetworking.send(serverPlayer,
                            new BreakArmorPayload(victim.getX(), victim.getY(), victim.getZ()));
                }
                psychocca.sync();
                victim.playNotifySound(TMMSounds.ITEM_PSYCHO_ARMOUR, SoundSource.MASTER, 5F, 1F);
                victim.displayClientMessage(Component.translatable("message.bartender.armor_broke_self")
                        .withStyle(ChatFormatting.YELLOW), true);

                if (!forceDeath) {
                    GameUtils.recordPlayerKill(killer, victim, deathReason, false);
                    return;
                }
            } else if (forceDeath) {
                // 强制死亡：立即结束疯狂模式（与旧行为一致）
                psychocca.stopPsycho();
                psychocca.sync();
            } else {
                // 疯魔护盾已耗尽：推迟到确定死亡时再结束（见方法开头 endPsychoWhenDying）
                endPsychoWhenDying = true;
            }
        }
        if (!role.afterShieldAllowDeath(victim, killer, deathReason, spawnBody)) {
            if (!forceDeath) {
                if (victim instanceof ServerPlayer serverVictim) {
                    SRE.REPLAY_MANAGER.recordPlayerNotKilled(
                            killer,
                            serverVictim,
                            deathReason);
                }

                GameUtils.recordPlayerKill(killer, victim, deathReason, false);
                return;
            }
        }
        if (!AfterShieldAllowPlayerDeath.EVENT.invoker().allowDeath(victim, deathReason))
            if (!forceDeath) {
                if (victim instanceof ServerPlayer serverVictim) {
                    SRE.REPLAY_MANAGER.recordPlayerNotKilled(
                            killer,
                            serverVictim,
                            deathReason);
                }

                GameUtils.recordPlayerKill(killer, victim, deathReason, false);
                return;
            }
        if (!AfterShieldAllowPlayerDeathWithKiller.EVENT.invoker().allowDeath(victim, killer, deathReason))
            if (!forceDeath) {
                if (victim instanceof ServerPlayer serverVictim) {
                    SRE.REPLAY_MANAGER.recordPlayerNotKilled(
                            killer,
                            serverVictim,
                            deathReason);
                }

                GameUtils.recordPlayerKill(killer, victim, deathReason, false);
                return;
            } // --- 新增统计数据更新逻辑 (击杀者) ---
        if (killer instanceof ServerPlayer serverKiller) {
            PlayerStats killerStats = PlayerStatsManager.get(serverKiller);
            if (shouldRecordPlayerStats()) {
                killerStats.incrementTotalKills();
            }

            // 增加本局击杀数
            gameWorldComponent.addPlayerKill(serverKiller.getUUID());
            // 同阵营击杀不计入 MVP；中立互杀会在下方例外放行。
            boolean sameTeamKillForMvp = false;

            ProgressionDataManager.onPlayerKill(serverKiller);

            SRERole killerRole = gameWorldComponent.getRole(serverKiller);
            // 击杀者 / 受害者的实际阵营职业，MVP 评分用它判定高价值击杀与误杀。
            SRERole killerAllegiance = gameWorldComponent.getAllegianceRole(serverKiller);
            SRERole victimAllegiance = victim instanceof ServerPlayer mvpVictim
                    ? gameWorldComponent.getAllegianceRole(mvpVictim) : null;
            // 惩罚性死亡（小脑 / 起义军反伤等 shot_innocent）不是玩家主动击杀，不计入 MVP 击杀评分。
            if (!GameConstants.DeathReasons.SHOT_INNOCENT.equals(deathReason)) {
                io.wifi.starrailexpress.settlement.MvpScoreTracker
                        .recordKill(serverKiller.getUUID(), killerAllegiance, victimAllegiance);
            }
            if (killerRole != null) {
                killerRole.onKill(victim, spawnBody, killer, deathReason);
                if (shouldRecordPlayerStats()) {
                    killerStats.getOrCreateRoleStats(killerRole.identifier()).incrementKillsAsRole();
                    // 更新阵营击杀数
                    if (killerAllegiance.isVigilanteTeam()) {
                        killerStats.incrementTotalSheriffKills();
                    } else if (killerAllegiance.canUseKiller()) {
                        killerStats.incrementTotalKillerKills();
                    } else if (killerAllegiance.isNeutrals()) {
                        killerStats.incrementTotalNeutralKills();
                    } else if (killerAllegiance.isInnocent() && !killerAllegiance.isVigilanteTeam()) {
                        killerStats.incrementTotalCivilianKills();
                    }
                }

                // 检测是否为友军击杀
                if (victim instanceof ServerPlayer serverVictim) {
                    SRERole victimRole = gameWorldComponent.getAllegianceRole(serverVictim);
                    if (victimRole != null) {
                        boolean isTeamKill = false;
                        // 杀手击杀杀手
                        if (killerAllegiance.canUseKiller() && victimRole.canUseKiller()) {
                            isTeamKill = true;
                            OnTeammateKilledTeammate.EVENT.invoker().playerKilled(serverVictim, serverKiller, false,
                                    deathReason);
                        }
                        // 无辜者击杀无辜者
                        else if (killerAllegiance.isInnocent() && victimRole.isInnocent()) {
                            isTeamKill = true;
                            OnTeammateKilledTeammate.EVENT.invoker().playerKilled(serverVictim, serverKiller, true,
                                    deathReason);
                        }
                        if (isTeamKill) {
                            // 中立击杀中立仍算正常击杀，不排除出 MVP。
                            sameTeamKillForMvp = !(killerAllegiance.isNeutrals() && victimRole.isNeutrals());
                            if (shouldRecordPlayerStats()) {
                                killerStats.incrementTotalTeamKills();
                                killerStats.getOrCreateRoleStats(killerRole.identifier()).incrementTeamKillsAsRole();
                            }
                        } else {
                            // 非友军击杀 → 触发"击杀不同阵营玩家"进度任务
                            ProgressionDataManager.onPlayerKillDifferentTeam(serverKiller);
                        }
                    }
                }
            }
            if (!sameTeamKillForMvp) {
                gameWorldComponent.addPlayerMvpKill(serverKiller.getUUID());
            }
        }
        // --- 结束新增统计数据更新逻辑 (击杀者) ---
        canDeath = canDeath || forceDeath;
        // --- 结束新增统计数据更新逻辑 (受害者) ---
        if (canDeath) {
            if (endPsychoWhenDying && psychocca.getPsychoTicks() > 0) {
                // 走到这里说明没有任何护盾挡下本次伤害，玩家确实会死亡 —— 此时才结束疯狂模式
                psychocca.stopPsycho();
                psychocca.sync();
            }
            // --- 新增统计数据更新逻辑 (受害者) ---
            PlayerBodyEntity spawnedBody = null;
            if (victim instanceof ServerPlayer serverVictim) {
                SRERole victimRole = gameWorldComponent.getRole(serverVictim);
                victimRole.onDeath(victim, spawnBody, killer, deathReason, forceDeath);
                PlayerStats victimStats = PlayerStatsManager.get(serverVictim);
                if (shouldRecordPlayerStats()) {
                    victimStats.incrementTotalDeaths();
                }
                if (victimRole != null) {
                    if (shouldRecordPlayerStats()) {
                        victimStats.getOrCreateRoleStats(victimRole.identifier()).incrementDeathsAsRole();
                        // 更新阵营死亡数
                        if (victimRole.isVigilanteTeam()) {
                            victimStats.incrementTotalSheriffDeaths();
                        } else if (victimRole.canUseKiller()) {
                            victimStats.incrementTotalKillerDeaths();
                        } else if (victimRole.isNeutrals()) {
                            victimStats.incrementTotalNeutralDeaths();
                        } else if (victimRole.isInnocent() && !victimRole.isVigilanteTeam()) {
                            victimStats.incrementTotalCivilianDeaths();
                        }
                    }
                }
                if (spawnBody) {
                    PlayerBodyEntity body = GameUtils.spawnBodyEntity(victim, killer, victimRole, deathReason);
                    spawnedBody = body;
                    victimRole.onDeathWithBody(victim, spawnBody, killer, deathReason, body);
                    OnPlayerDeathWithBody.EVENT.invoker().onDeathWithBody(victim, killer, deathReason, body);
                }
            }

            canDeath = canDeath || forceDeath;
            if (victim instanceof ServerPlayer serverPlayerEntity
                    && GameUtils.isPlayerAliveAndSurvival(serverPlayerEntity)
                    && canDeath) {
                serverPlayerEntity.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
                // 必须在 setGameMode 之后：职业飞行技能残留的 mayfly/flyingSpeed 会让旁观者飞不起来
                GameUtils.normalizeSpectatorFlightAbilities(serverPlayerEntity);

                // 关闭任务透视发包
                ServerPlayNetworking.send(serverPlayerEntity, new PlayerDeathPayload());

                // 切换到一个空物品物品栏

                int slot = MCItemsUtils.getHotbarNotKnifeSlot(victim);
                if (slot >= 0 && slot < 9) {
                    victim.getInventory().selected = slot;
                }

                SREPlayerPoisonComponent poisonComponent = SREPlayerPoisonComponent.KEY.maybeGet(serverPlayerEntity)
                        .orElse(null);
                SREArmorPlayerComponent bartenderPlayerComponent = SREArmorPlayerComponent.KEY
                        .maybeGet(serverPlayerEntity)
                        .orElse(null);
                // 删除玩家死后中毒
                if (poisonComponent != null) {
                    poisonComponent.clear();
                }
                // 删除玩家死后盾
                if (bartenderPlayerComponent != null) {
                    bartenderPlayerComponent.clear();
                }
                OnPlayerDeath.EVENT.invoker().onPlayerDeath(victim, deathReason);

                OnPlayerDeathWithKiller.EVENT.invoker().onPlayerDeath(victim, killer, deathReason);

                var cantSend = ReplayRules.cantSendReplay.stream().anyMatch((pre) -> {
                    return pre.test(serverPlayerEntity);
                });
                if (!cantSend) {
                    serverPlayerEntity.sendSystemMessage(
                            Component.translatable("message.death_reason.prefix", Component.literal("")
                                    .withStyle(ChatFormatting.LIGHT_PURPLE)
                                    .append(deathMessageComponent))
                                    .withStyle(ChatFormatting.DARK_RED));
                }
            } else {
                GameUtils.recordPlayerKill(killer, victim, deathReason, false);
                return;
            }

            // 杀手击杀获得金钱奖励
            if (killer != null) {

                var killerRole = RoleUtils.getPlayerRole(killer);
                if (killerRole != null) {

                    if (GameplayExtensionEvents.ALLOW_BASE_KILL_COINS.invoker().allow(victim, killer, deathReason)
                            && shouldGiveKillerBalance(victim, killer, deathReason)) {
                        int gift = OnGiveKillerBalance.EVENT.invoker().onGiveKillerBalance(victim, killer, deathReason);
                        gift += GameConstants.getMoneyPerKill();
                        // 金币账本：击杀玩家收入（必须先于余额变动登记，供兜底认领）
                        org.agmas.noellesroles.game.economy.MoneyFlow.recordIncome(killer,
                                org.agmas.noellesroles.game.economy.MoneyFlow.IncomeType.KILL, gift);
                        SREPlayerShopComponent.KEY.get(killer).addToBalance(gift);
                    }
                    {
                        // 获取额外金币
                        if (GameplayExtensionEvents.ALLOW_EXTRA_KILL_COINS.invoker().allow(victim, killer, deathReason)) {
                            killerRole.grantKillCoin(killer);
                        }
                    }
                }
            }

            SREPlayerMoodComponent.KEY.get(victim).init();

            for (List<ItemStack> list : victim.getInventory().compartments) {
                for (int i = 0; i < list.size(); i++) {
                    ItemStack stack = list.get(i);
                    if (GameUtils.shouldDropOnDeath(stack)) {
                        if (BrokenGunDropUtils.shouldBreakVictimGunOnKillerKill(gameWorldComponent, victim, killer,
                                stack)) {
                            BrokenGunDropUtils.dropBrokenGun(victim);
                        } else {
                            victim.drop(stack, true, false);
                        }
                        list.set(i, ItemStack.EMPTY);
                    }
                }
            }

            if (shouldRewardKillerTime(gameWorldComponent, victim, killer, deathReason, forceDeath, spawnBody)) {
                final var gameTimeComponent = SREGameTimeComponent.KEY.get(victim.level());
                this.addKillRewardTime(gameTimeComponent);
            }
            if (victim instanceof ServerPlayer sp && sp.isSpectator()) {
                ServerPlayNetworking.send(sp, new DeathCinematicPayload(
                        spawnedBody != null ? spawnedBody.getId() : -1,
                        victim.getX(), victim.getY(), victim.getZ(), spawnedBody != null));
                PendingDeathVoiceManager.deferSpectatorVoice(sp);
            }
            GameUtils.recordPlayerKill(killer, victim, deathReason, true);

            OnPlayerDeathWithKiller.FINAL_EVENT.invoker().onPlayerDeath(victim, killer, deathReason);
        }
    }

    public boolean shouldReloadDerringer(Player victim, Player killer, ResourceLocation deathReason) {
        var result = ShouldReloadDerringer.EVENT.invoker().shouldReload(victim, killer, deathReason);
        if (result.equals(TrueFalseResult.FALSE))
            return false;
        return true;
    }

    /**
     * 击杀平民奖励时长。（this.killPlayer触发）
     * 
     * @param gameTimeComponent
     */

    public void addKillRewardTime(SREGameTimeComponent gameTimeComponent) {
        if (GameplayExtensionEvents.HANDLE_KILL_REWARD_TIME.invoker().handle(gameTimeComponent)) return;
        if (gameTimeComponent.getTime() < gameTimeComponent.getResetTime()) {
            gameTimeComponent.addKillRewardTime(GameConstants.TIME_ON_CIVILIAN_KILL);
        }
    }

    public boolean shouldRewardKillerTime(SREGameWorldComponent gamecca, Player victim, Player killer,
            ResourceLocation deathReason, boolean forceKill, boolean spawnBody) {
        var result = ShouldRewardKillerTime.EVENT.invoker().shouldRewardKillerTime(victim, killer, deathReason,
                forceKill, spawnBody);
        if (result == TrueFalseResult.TRUE)
            return true;
        if (result == TrueFalseResult.FALSE)
            return false;
        if (gamecca.isInnocent(victim)) {
            return true;
        }
        return false;
    }

    public boolean canAllPeopleSeeTime() {
        return false;
    }

    public abstract boolean canHaveMeeting();

    public abstract boolean isPlayerWinning(ServerLevel world, ServerPlayer player, SRERole playerRole,
            SREGameRoundEndComponent roundEnd,
            SREGameWorldComponent gameComponent);

    public boolean castAllSkill() {
        return false;
    }
}
