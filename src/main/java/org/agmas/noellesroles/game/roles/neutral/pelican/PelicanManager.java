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

package org.agmas.noellesroles.game.roles.neutral.pelican;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.replay.GameReplayUtils;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.cca.SREPlayerPoisonComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetCameraPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;

import org.agmas.noellesroles.commands.BroadcastCommand;
import org.agmas.noellesroles.component.DeathPenaltyComponent;
import org.agmas.noellesroles.component.DefibrillatorComponent;
import org.agmas.noellesroles.component.InfectedPlayerComponent;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.role_data.killer.ExecutionerRoleData;
import org.agmas.noellesroles.role_data.neutral.PelicanRoleData;
import io.wifi.starrailexpress.api.data.RoleData;
import org.agmas.noellesroles.game.roles.neutral.infected.InfectedWinChecker;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.content.item.RadioItem;
import org.agmas.noellesroles.voice.NoellesrolesVoiceChatPlugin;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public final class PelicanManager {
    private static final Map<UUID, UUID> pelicanByStashed = new ConcurrentHashMap<>();
    private static final Map<UUID, Deque<UUID>> stashedByPelican = new ConcurrentHashMap<>();
    private static final Map<UUID, GameType> stashedPreviousGameMode = new ConcurrentHashMap<>();
    // 标记在鹈鹕肚内死亡的玩家，防止后续释放逻辑把他们复活
    private static final Set<UUID> stashedDead = ConcurrentHashMap.newKeySet();
    private static int stashedStateSyncTicker = 0;
    private static final int STASHED_STATE_SYNC_INTERVAL_TICKS = 10;

    private PelicanManager() {
    }

    public static void register() {
        ServerTickEvents.END_WORLD_TICK.register(PelicanManager::tick);
        // 被吞状态只存在于本文件的静态 Map 里（不落 NBT），服务器不重启就一直有效。
        // 如果不处理重连，玩家退出重进后 tick() 会把他重新拉回鹈鹕身边（旁观 + 锁定鹈鹕视角 +
        // 只能与鹈鹕/肚内玩家通信），等于「卡在肚子里」。这里在加入时直接解除。
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayer player = handler.getPlayer();
            if (isStashed(player)) {
                onStashedPlayerReconnect(player);
            }
        });
        registerEvents();
    }

    /**
     * 被吞玩家重连：解除被吞状态，让他回到正常的死亡（旁观）频道。
     *
     * <p>不能复用 {@link #releasePlayer}，那条路径会把玩家恢复成 {@link GameType#ADVENTURE}（复活）；
     * 这里要的是「被吞过、但已经死了」的状态，所以参照 {@link #onStashedPlayerDeath} 的做法：
     * 保留死亡/旁观，只清掉肚内身份带来的旁观锁定、禁聊、禁技能与语音隔离。
     */
    public static void onStashedPlayerReconnect(ServerPlayer target) {
        if (target == null) {
            return;
        }
        UUID targetId = target.getUUID();
        if (!pelicanByStashed.containsKey(targetId)) {
            return;
        }

        // 从追踪映射中摘除，pelicanByStashed 是 isStashed 的唯一依据，摘掉即视为不再是肚内玩家
        UUID pelicanId = pelicanByStashed.remove(targetId);
        if (pelicanId != null) {
            Deque<UUID> belly = stashedByPelican.get(pelicanId);
            if (belly != null) {
                belly.remove(targetId);
                if (belly.isEmpty()) {
                    stashedByPelican.remove(pelicanId);
                }
            }
        }
        stashedPreviousGameMode.remove(targetId);
        // 重连即视为已在肚内死亡，避免后续任何释放流程把他复活
        stashedDead.remove(targetId);

        // 清除吞人时套上的死亡惩罚（内部会把第三人称相机还给自己）与起搏器保护
        DeathPenaltyComponent.KEY.get(target).init();
        DefibrillatorComponent.KEY.get(target).init();

        // 清除吞人时添加的禁用技能 / 禁聊天栏 / 禁用物品
        target.removeEffect(ModEffects.SKILL_BANED);
        target.removeEffect(ModEffects.CHAT_BAN);
        target.removeEffect(ModEffects.USED_BANED);

        target.setInvisible(false);
        // 正常死亡频道：旁观者。已死亡玩家不应被恢复成冒险模式。
        if (target.gameMode.getGameModeForPlayer() != GameType.SPECTATOR) {
            target.setGameMode(GameType.SPECTATOR);
        }
        GameUtils.normalizeSpectatorFlightAbilities(target);
        // 解开锁定在鹈鹕身上的第三人称相机
        target.connection.send(new ClientboundSetCameraPacket(target));

        // 重连的肚内玩家同样要退出对讲机频道，避免继续被当作频道成员（含误导性的退出提示）
        RadioItem.leaveRadio(target, false);

        NoellesrolesVoiceChatPlugin.onPelicanRelease(targetId);

        // 同步清理鹈鹕组件里的肚内列表，避免 HUD 仍显示"肚子里有该玩家"
        if (pelicanId != null) {
            ServerPlayer pelican = target.getServer().getPlayerList().getPlayer(pelicanId);
            if (pelican != null) {
                PelicanRoleData comp = RoleData.getNullable(PelicanRoleData.class, pelican);
                if (comp != null) {
                    comp.bellyPlayerIds.remove(targetId);
                    comp.sync();
                }
            }
        }
    }

    private static void tick(ServerLevel world) {
        if (world.dimension() != Level.OVERWORLD)
            return;
        if (pelicanByStashed.isEmpty())
            return;

        boolean syncCamera = false;
        if (stashedStateSyncTicker-- <= 0) {
            stashedStateSyncTicker = STASHED_STATE_SYNC_INTERVAL_TICKS;
            syncCamera = true;
        }

        MinecraftServer server = world.getServer();
        for (Map.Entry<UUID, UUID> entry : List.copyOf(pelicanByStashed.entrySet())) {
            UUID targetId = entry.getKey();
            UUID pelicanId = entry.getValue();
            ServerPlayer target = server.getPlayerList().getPlayer(targetId);
            ServerPlayer pelican = server.getPlayerList().getPlayer(pelicanId);
            if (target == null) {
                // 目标离线：把映射一并清掉。否则玩家重连后仍被 tick() 判定为肚内玩家，
                // 会被重新拉回鹈鹕身边（旁观 + 视角锁定 + 语音隔离），等于退出重进就卡在肚子里。
                pelicanByStashed.remove(targetId, pelicanId);
                stashedPreviousGameMode.remove(targetId);
                stashedDead.remove(targetId);
                Deque<UUID> offlineBelly = stashedByPelican.get(pelicanId);
                if (offlineBelly != null) {
                    offlineBelly.remove(targetId);
                    if (offlineBelly.isEmpty()) {
                        stashedByPelican.remove(pelicanId);
                    }
                }
                continue;
            }
            if (pelican == null || !GameUtils.isPlayerAliveAndSurvival(pelican)) {
                releasePlayer(target);
                continue;
            }
            if (target.gameMode.getGameModeForPlayer() != GameType.SPECTATOR) {
                target.setGameMode(GameType.SPECTATOR);
            }
            target.setInvisible(true);
            if (target.level() != pelican.level() || target.distanceToSqr(pelican) > 4.0D) {
                target.teleportTo(pelican.serverLevel(), pelican.getX(), pelican.getY(), pelican.getZ(),
                        pelican.getYRot(), pelican.getXRot());
                syncCamera = true;
            }
            if (syncCamera) {
                target.connection.send(new ClientboundSetCameraPacket(pelican));
            }
        }
    }

    public static void registerEvents() {
        registerChatEvents();
    }

    public static void registerChatEvents() {
        // PelicanManager.isStashed
        ServerMessageEvents.ALLOW_CHAT_MESSAGE.register((message, serverPlayer, bound) -> {
            SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(serverPlayer.level());
            if (!GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(serverPlayer)) {
                return true;
            }
            if (gameWorldComponent.isRole(serverPlayer, ModRoles.PELICAN)) {
                { // pelican->肚子里的人
                    var broadcastMessage = Component
                            .translatable("message.pelican.broadcast_prefix",
                                    Component.literal("").append(serverPlayer.getDisplayName())
                                            .withStyle(ChatFormatting.GREEN),
                                    Component.literal(message.signedContent()).withStyle(ChatFormatting.WHITE))
                            .withStyle(ChatFormatting.YELLOW);

                    BroadcastCommand.BroadcastMessage(serverPlayer, broadcastMessage);
                    // 只发给同一只鹈鹕肚子里的人，不能跨鹈鹕/跨肚子串听。
                    for (UUID receiverId : PelicanManager.getBellyReceivers(serverPlayer.getUUID())) {
                        ServerPlayer receiver = serverPlayer.server.getPlayerList().getPlayer(receiverId);
                        if (receiver == null)
                            continue;
                        BroadcastCommand.BroadcastMessage(receiver, broadcastMessage);
                        receiver.displayClientMessage(broadcastMessage, false);
                    }
                }
            }
            return true;
        });
        // 肚中人说话
        ServerMessageEvents.ALLOW_CHAT_MESSAGE.register((message, serverPlayer, bound) -> {
            SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(serverPlayer.level());
            if (gameWorldComponent.isRole(serverPlayer, ModRoles.PELICAN))
                return true;
            if (!PelicanManager.isStashed(serverPlayer)) {
                return true;
            }
            var broadcastMessage = Component
                    .translatable("message.pelican.recieve_broadcast_prefix",
                            Component.literal("").append(serverPlayer.getDisplayName())
                                    .withStyle(ChatFormatting.GREEN),
                            Component.literal(message.signedContent()).withStyle(ChatFormatting.WHITE))
                    .withStyle(ChatFormatting.DARK_PURPLE);
            // 回显给自己：被吞玩家是带死亡惩罚的旁观者，聊天栏被隐藏、消息体也会被
            // CHAT_BAN 的拦截器丢弃，不回显就完全看不到自己打出的字（表现为「说话没反应」）。
            // 这里与其余接收者一样走顶部广播（BroadcasterHud），不受聊天栏可用性影响。
            BroadcastCommand.BroadcastMessage(serverPlayer, broadcastMessage);
            // 只发给自己的鹈鹕和同一肚子里的其他玩家。
            for (UUID receiverId : PelicanManager.getBellyReceivers(serverPlayer.getUUID())) {
                ServerPlayer receiver = serverPlayer.server.getPlayerList().getPlayer(receiverId);
                if (receiver != null) {
                    BroadcastCommand.BroadcastMessage(receiver, broadcastMessage);
                }
            }
            return true;

        });
    }

    public static void stashPlayer(ServerPlayer pelican, ServerPlayer target) {
        UUID pelicanId = pelican.getUUID();
        UUID targetId = target.getUUID();

        // 被吞玩家必须立刻退出对讲机频道：他变成旁观者后仍是频道成员，
        // 对讲机转发/羁绊链路会继续把他当作频道成员；同时 GS 定时清理「旁观者离开对讲机」
        // 会给他弹一条误导性的退出提示。退出后他只会处在鹈鹕肚子频道里（由本类单独路由）。
        RadioItem.leaveRadio(target, true);

        stashedPreviousGameMode.put(targetId, target.gameMode.getGameModeForPlayer());
        pelicanByStashed.put(targetId, pelicanId);
        stashedByPelican.computeIfAbsent(pelicanId, id -> new ArrayDeque<>()).addLast(targetId);
        redirectExecutionerTargetsToPelican(targetId, pelican);

        target.stopRiding();
        target.setShiftKeyDown(false);
        target.setInvisible(true);
        target.setGameMode(GameType.SPECTATOR);
        target.teleportTo(pelican.serverLevel(), pelican.getX(), pelican.getY(), pelican.getZ(),
                pelican.getYRot(), pelican.getXRot());
        target.connection.send(new ClientboundSetCameraPacket(pelican));

        // 被吞噬玩家进入 DeathPenalty，视角锁定在鹈鹕身上；清除可能存在的起搏器保护
        DeathPenaltyComponent.KEY.get(target).setPenaltyWithCameraLimit(-1, pelican, true);
        DefibrillatorComponent.KEY.get(target).init();

        // 添加很长时间的禁用技能、禁用聊天栏和禁用使用物品药水效果
        target.addEffect(new MobEffectInstance(ModEffects.SKILL_BANED, Integer.MAX_VALUE, 0, false, false, false));
        target.addEffect(new MobEffectInstance(ModEffects.CHAT_BAN, Integer.MAX_VALUE, 0, false, false, false));
        target.addEffect(new MobEffectInstance(ModEffects.USED_BANED, Integer.MAX_VALUE, 0, false, false, false));

        // 如果目标处于疯狂模式（psycho），立刻结束
        SREPlayerPsychoComponent psychoComp = SREPlayerPsychoComponent.KEY.get(target);
        if (psychoComp.getPsychoTicks() > 0) {
            psychoComp.stopPsychoAndSync();
        }

        // 如果目标中毒，立刻治愈
        SREPlayerPoisonComponent poisonComp = SREPlayerPoisonComponent.KEY.get(target);
        if (poisonComp.poisonTicks > 0) {
            poisonComp.cure(pelican);
        }

        // 如果目标被感染，立刻治愈
        InfectedPlayerComponent infectedComp = ModComponents.INFECTED.get(target);
        if (infectedComp.infectedTicks > 0) {
            infectedComp.cure();
        }

        // 如果疫使被鹈鹕吃了，治愈场上所有玩家的感染状态
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(target.level());
        if (gameWorld != null && gameWorld.isRole(target, ModRoles.INFECTED)) {
            for (ServerPlayer p : target.serverLevel().players()) {
                InfectedPlayerComponent otherInfected = ModComponents.INFECTED.get(p);
                if (otherInfected.infectedTicks > 0) {
                    otherInfected.cure();
                }
            }
        }

        NoellesrolesVoiceChatPlugin.onPelicanStash(targetId, pelicanId);

        // 记录回放：鹈鹕吞噬玩家
        SRE.REPLAY_MANAGER.recordCustomEvent(Component.translatable("replay.pelican.eat",
                GameReplayUtils.getReplayPlayerDisplayText(pelican, true),
                GameReplayUtils.getReplayPlayerDisplayText(target, true)));
    }

    private static void redirectExecutionerTargetsToPelican(UUID stashedTargetId, ServerPlayer pelican) {
        SREGameWorldComponent pelicanWorld = SREGameWorldComponent.KEY.get(pelican.level());
        if (pelicanWorld == null
                || !pelicanWorld.isRole(pelican, ModRoles.PELICAN)
                || !GameUtils.isPlayerAliveAndSurvival(pelican)
                || PelicanManager.isStashed(pelican)) {
            return;
        }
        for (ServerPlayer candidate : pelican.getServer().getPlayerList().getPlayers()) {
            SREGameWorldComponent candidateWorld = SREGameWorldComponent.KEY.get(candidate.level());
            if (candidateWorld == null || !candidateWorld.isRole(candidate, ModRoles.EXECUTIONER)) {
                continue;
            }
            ExecutionerRoleData executioner = RoleData.getNullable(ExecutionerRoleData.class, candidate);
            if (executioner != null && stashedTargetId.equals(executioner.target)) {
                executioner.target = pelican.getUUID();
                executioner.targetSelected = true;
                executioner.sync();
            }
        }
    }

    public static void releasePlayer(ServerPlayer target) {
        UUID targetId = target.getUUID();
        UUID pelicanId = pelicanByStashed.remove(targetId);
        if (pelicanId != null) {
            Deque<UUID> belly = stashedByPelican.get(pelicanId);
            if (belly != null) {
                belly.remove(targetId);
                if (belly.isEmpty())
                    stashedByPelican.remove(pelicanId);
            }
        }
        GameType restoreMode = stashedPreviousGameMode.getOrDefault(targetId, GameType.ADVENTURE);
        stashedPreviousGameMode.remove(targetId);

        // 恢复聊天并清除 DeathPenalty/起搏器
        DeathPenaltyComponent.KEY.get(target).init();
        DefibrillatorComponent.KEY.get(target).init();

        // 清除被吞噬时添加的禁用技能、禁用聊天栏和禁用使用物品效果
        target.removeEffect(ModEffects.SKILL_BANED);
        target.removeEffect(ModEffects.CHAT_BAN);
        target.removeEffect(ModEffects.USED_BANED);

        // 如果该玩家在被释放前已经在肚内死亡，则不尝试复活/改变其游戏模式或传送，
        // 以免后续释放（例如鹈鹕死亡）将其复活。仅清理跟踪状态并触发语音释放。
        if (stashedDead.contains(targetId)) {
            stashedDead.remove(targetId);
            target.setInvisible(false);
            target.connection.send(new ClientboundSetCameraPacket(target));
            NoellesrolesVoiceChatPlugin.onPelicanRelease(targetId);
            return;
        }

        target.setGameMode(restoreMode == GameType.SPECTATOR ? GameType.ADVENTURE : restoreMode);
        target.setInvisible(false);
        target.teleportTo(target.serverLevel(), target.getX(), target.getY(), target.getZ(),
                target.getYRot(), target.getXRot());
        target.connection.send(new ClientboundSetCameraPacket(target));

        // 肚内旁观期间客户端仍按「存活」处理（ALIVE_OVERRIDE），本地理智副本会继续被扣减；
        // 而服务端在肚内一直把理智强制回满值却从不同步，出来后会残留低理智后处理滤镜
        // （与疯狂模式同一套着色器）。吐出时补一次同步，把客户端理智对齐回服务端。
        SREPlayerMoodComponent.KEY.sync(target);

        // 如果被释放的是疫使，重新检查疫使时刻的触发条件
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(target.level());
        if (gameWorld != null && gameWorld.isRole(target, ModRoles.INFECTED)) {
            InfectedWinChecker.onInfectedReleasedFromPelican((ServerLevel) target.level());
        }

        NoellesrolesVoiceChatPlugin.onPelicanRelease(targetId);
    }

    // private static void releasePlayerFromTick(ServerPlayer target) {
    // // Deprecated: tick now calls releasePlayer directly. Keep method as shim to
    // // preserve compatibility but delegate to releasePlayer.
    // releasePlayer(target);
    // }

    public static void releaseAllForPelican(UUID pelicanId, MinecraftServer server) {
        releaseAllForPelican(pelicanId, server, null);
    }

    /**
     * 强制吐出鹈鹕肚内所有玩家；replayKey 非空时，对每个被吐出者记录回放事件（用于区分亡命徒时刻 / 其它场景）。
     */
    public static void releaseAllForPelican(UUID pelicanId, MinecraftServer server, String replayKey) {
        Deque<UUID> belly = stashedByPelican.get(pelicanId);
        if (belly == null || belly.isEmpty())
            return;
        ServerPlayer pelican = server.getPlayerList().getPlayer(pelicanId);
        for (UUID targetId : new ArrayList<>(belly)) {
            ServerPlayer target = server.getPlayerList().getPlayer(targetId);
            if (target != null) {
                releasePlayer(target);
                if (replayKey != null) {
                    SRE.REPLAY_MANAGER.recordCustomEvent(Component.translatable(replayKey,
                            GameReplayUtils.getReplayPlayerDisplayText(pelican, true),
                            GameReplayUtils.getReplayPlayerDisplayText(target, true)));
                }
            } else {
                pelicanByStashed.remove(targetId);
                belly.remove(targetId);
            }
        }
        if (belly.isEmpty())
            stashedByPelican.remove(pelicanId);

        // 同步清理鹈鹕组件中的肚内玩家列表，防止再次按技能键时重复显示"吐出玩家"
        if (pelican != null) {
            PelicanRoleData comp = RoleData.getNullable(PelicanRoleData.class, pelican);
            if (comp != null) {
                comp.bellyPlayerIds.clear();
                comp.bellyNames.clear();
                comp.sync();
            }
        }

        // 如果被释放的玩家中有疫使，重新检查疫使时刻触发条件
        ServerLevel overworld = server.overworld();
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(overworld);
        if (gameWorld != null) {
            InfectedWinChecker.onInfectedReleasedFromPelican(overworld);
        }
    }

    public static void releaseAllInWorld(ServerLevel world) {
        for (UUID pelicanId : List.copyOf(stashedByPelican.keySet())) {
            releaseAllForPelican(pelicanId, world.getServer());
        }
    }

    public static boolean isStashed(Player player) {
        return player != null && isStashed(player.getUUID());
    }

    public static boolean isStashed(UUID playerId) {
        return playerId != null && pelicanByStashed.containsKey(playerId);
    }

    /**
     * 鹈鹕与肚内玩家不参与其它职业的私密频道（指挥官/杀手频道、蜜蜂频道等）。
     * 被吞玩家是旁观者，会被“死者可见”逻辑误判为合法接收者；鹈鹕本身是中立职业，
     * 也不应收到这些频道的内容。肚子频道由本类单独处理，不走这个判断。
     */
    public static boolean isExcludedFromOtherRoleChannels(Player player, SREGameWorldComponent gameWorld) {
        if (isStashed(player)) {
            return true;
        }
        return gameWorld != null && gameWorld.isRole(player, ModRoles.PELICAN);
    }

    public static UUID getPelicanForStashed(UUID playerId) {
        return pelicanByStashed.get(playerId);
    }

    public static Set<UUID> getBellyReceivers(UUID senderId) {
        if (senderId == null)
            return Set.of();
        UUID pelicanId = pelicanByStashed.get(senderId);
        if (pelicanId != null) {
            Set<UUID> receivers = ConcurrentHashMap.newKeySet();
            receivers.add(pelicanId);
            Deque<UUID> belly = stashedByPelican.get(pelicanId);
            if (belly != null)
                receivers.addAll(belly);
            receivers.remove(senderId);
            return receivers;
        }
        Deque<UUID> belly = stashedByPelican.get(senderId);
        if (belly == null || belly.isEmpty())
            return Set.of();
        return Set.copyOf(belly);
    }

    public static boolean shouldCancelVoice(UUID senderId, UUID receiverId) {
        if (senderId == null || receiverId == null || senderId.equals(receiverId))
            return false;
        UUID senderPelican = pelicanByStashed.get(senderId);
        if (senderPelican != null) {
            return !receiverId.equals(senderPelican) && !senderPelican.equals(pelicanByStashed.get(receiverId));
        }
        UUID receiverPelican = pelicanByStashed.get(receiverId);
        if (receiverPelican != null) {
            return !senderId.equals(receiverPelican);
        }
        return false;
    }

    public static void clearAll() {
        pelicanByStashed.clear();
        stashedByPelican.clear();
        stashedPreviousGameMode.clear();
        // 肚内死亡标记同样要清：否则换局后残留的 UUID 会让新一局里对应的释放流程
        // 误判「该玩家已在肚内死亡」而跳过复活/改模式。
        stashedDead.clear();
    }

    /**
     * 处理被吞噬玩家死亡 - 清理鹈鹕数据并恢复玩家状态，使其正常进入死亡
     */
    public static void onStashedPlayerDeath(ServerPlayer target) {
        UUID targetId = target.getUUID();
        UUID pelicanId = pelicanByStashed.remove(targetId);
        if (pelicanId != null) {
            Deque<UUID> belly = stashedByPelican.get(pelicanId);
            if (belly != null) {
                belly.remove(targetId);
                if (belly.isEmpty())
                    stashedByPelican.remove(pelicanId);
            }
        }
        stashedPreviousGameMode.remove(targetId);

        // 标记该玩家在肚内已死亡，后续任何释放流程都不应尝试复活或改变其死亡状态
        stashedDead.add(targetId);

        // 恢复聊天并清除 DeathPenalty/起搏器
        DeathPenaltyComponent.KEY.get(target).init();
        DefibrillatorComponent.KEY.get(target).init();

        // 清除被吞噬时添加的禁用技能、禁用聊天栏和禁用使用物品效果
        target.removeEffect(ModEffects.SKILL_BANED);
        target.removeEffect(ModEffects.CHAT_BAN);
        target.removeEffect(ModEffects.USED_BANED);

        // 不要在死亡处理期间强制改变玩家为冒险模式，允许死亡流程将玩家置为旁观者
        target.setInvisible(false);
        target.connection.send(new ClientboundSetCameraPacket(target));

        NoellesrolesVoiceChatPlugin.onPelicanRelease(targetId);
    }

    public static void onPelicanDeath(ServerPlayer pelican) {
        UUID pelicanId = pelican.getUUID();
        Deque<UUID> belly = stashedByPelican.get(pelicanId);
        if (belly == null || belly.isEmpty())
            return;
        for (UUID targetId : new ArrayList<>(belly)) {
            ServerPlayer target = pelican.getServer().getPlayerList().getPlayer(targetId);
            // 无论玩家是否在线，都必须从追踪映射中移除，防止离线玩家重连后被意外复活
            pelicanByStashed.remove(targetId);
            stashedPreviousGameMode.remove(targetId);
            if (target != null) {

                // 恢复聊天并清除 DeathPenalty/起搏器
                DeathPenaltyComponent.KEY.get(target).init();
                DefibrillatorComponent.KEY.get(target).init();
                // 清除被吞噬时添加的禁用技能、禁用聊天栏和禁用使用物品效果
                target.removeEffect(ModEffects.SKILL_BANED);
                target.removeEffect(ModEffects.CHAT_BAN);
                target.removeEffect(ModEffects.USED_BANED);
                // 如果该玩家在肚内已死亡，跳过复活/改模式/传送。
                if (stashedDead.contains(targetId)) {
                    stashedDead.remove(targetId);
                    target.setInvisible(false);
                    target.connection.send(new ClientboundSetCameraPacket(target));
                    NoellesrolesVoiceChatPlugin.onPelicanRelease(targetId);
                    target.displayClientMessage(
                            Component.translatable("message.noellesroles.pelican.spat_out_dead"),
                            true);
                } else {
                    target.setGameMode(GameType.ADVENTURE);
                    target.setInvisible(false);
                    target.teleportTo(pelican.serverLevel(), pelican.getX(), pelican.getY(), pelican.getZ(),
                            pelican.getYRot(), pelican.getXRot());
                    target.connection.send(new ClientboundSetCameraPacket(target));
                    NoellesrolesVoiceChatPlugin.onPelicanRelease(targetId);
                    target.displayClientMessage(
                            Component.translatable("message.noellesroles.pelican.spat_out_dead"),
                            true);
                    // 记录回放：鹈鹕死亡，肚内玩家被吐出
                    SRE.REPLAY_MANAGER.recordCustomEvent(Component.translatable("replay.pelican.spit_death",
                            GameReplayUtils.getReplayPlayerDisplayText(pelican, true),
                            GameReplayUtils.getReplayPlayerDisplayText(target, true)));
                }
            }
            belly.remove(targetId);
        }
        stashedByPelican.remove(pelicanId);

        // 如果被释放的玩家中有疫使，重新检查疫使时刻触发条件
        ServerLevel overworld = pelican.serverLevel();
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(overworld);
        if (gameWorld != null) {
            InfectedWinChecker.onInfectedReleasedFromPelican(overworld);
        }
    }

    public static void onLastStand(ServerLevel world) {
        for (UUID pelicanId : List.copyOf(stashedByPelican.keySet())) {
            releaseAllForPelican(pelicanId, world.getServer(), "replay.pelican.spit_desperado");
        }
    }

    /** 获取所有鹈鹕→肚内玩家映射（只读） */
    public static Map<UUID, Deque<UUID>> getStashedByPelican() {
        return Collections.unmodifiableMap(stashedByPelican);
    }

    /** 标记某玩家已在肚内死亡，防止释放时复活 */
    public static void markStashedDead(UUID playerId) {
        stashedDead.add(playerId);
    }
}
