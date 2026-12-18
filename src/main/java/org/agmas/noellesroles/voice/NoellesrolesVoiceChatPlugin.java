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

package org.agmas.noellesroles.voice;

import de.maxhenkel.voicechat.api.VoicechatApi;
import de.maxhenkel.voicechat.api.VoicechatConnection;
import org.agmas.noellesroles.content.effects.DreamLoopManager;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.VoicechatServerApi;
import de.maxhenkel.voicechat.api.events.*;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent.GameStatus;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.PendingDeathVoiceManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.component.PlayerVolumeComponent;
import org.agmas.noellesroles.content.effects.TimeStopEffect;
import org.agmas.noellesroles.content.item.RadioItem;
import org.agmas.noellesroles.role_data.innocence.MediumRoleData;
import org.agmas.noellesroles.role_data.killer.EmbalmerRoleData;
import org.agmas.noellesroles.game.dragon.link.DragonLink;
import org.agmas.noellesroles.game.modifier.vengeful_spirit.VengefulSpiritManager;
import org.agmas.noellesroles.role_data.killer.WraithAssassinRoleData;
import org.agmas.noellesroles.game.roles.neutral.commander.CommanderHandler;
import org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager;
import org.agmas.noellesroles.game.fake_steve.FakeSteveVoiceDetector;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role_data.neutral.PhantomSpiritRoleData;
import org.agmas.noellesroles.utils.RoleUtils;
import pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent;

import java.util.UUID;

public class NoellesrolesVoiceChatPlugin implements VoicechatPlugin {
  private static VoicechatServerApi SERVER_API;

  @Override
  public String getPluginId() {
    return Noellesroles.MOD_ID;
  }

  @Override
  public void initialize(VoicechatApi api) {
    VoicechatPlugin.super.initialize(api);
  }

  public static boolean isAlive(Player player) {
    return GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player);
  }

  /** 手工转发语音包时也要走鹈鹕肚子隔离，避免直发路径绕过 shouldBanVoice。 */
  private static boolean canForwardVoiceTo(Player sender, Player receiver) {
    return !DragonLink.relays(sender.getUUID(), receiver.getUUID())
        && !PelicanManager.shouldCancelVoice(sender.getUUID(), receiver.getUUID());
  }

  private static boolean inDeathDream(VoicechatConnection connection) {
    return connection != null && connection.getPlayer() != null && DreamLoopManager.active(connection.getPlayer().getUuid());
  }

  public static boolean shouldBanVoice(VoicechatConnection senderConnection, VoicechatConnection receiverConnection) {
    if (inDeathDream(senderConnection) || inDeathDream(receiverConnection)) return true;
    if (senderConnection != null && receiverConnection != null && senderConnection.getPlayer() != null
        && receiverConnection.getPlayer() != null && org.agmas.noellesroles.game.modes.breach.BreachVoice.blocked(
            senderConnection.getPlayer().getUuid(), receiverConnection.getPlayer().getUuid())) return true;
    if (senderConnection == null || receiverConnection == null)
      return false;
    if (!(senderConnection.getPlayer().getPlayer() instanceof Player senderPlayer))
      return false;
    if (!(receiverConnection.getPlayer().getPlayer() instanceof Player receiverPlayer))
      return false;

    // 鹈鹕语音隔离：被吞噬的玩家只能与鹈鹕和肚子里的其他玩家语音
    if (PelicanManager.shouldCancelVoice(senderPlayer.getUUID(), receiverPlayer.getUUID())) {
      return true;
    }
    // 亡命徒期间活人玩家不可听话
    if (RefugeeComponent.KEY.get(senderPlayer.level()).isAnyRevivals) {
      if (RoleUtils.isPlayerTheJob(senderPlayer, TMMRoles.LOOSE_END)
          && GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(senderPlayer)) {
        return true;
      }
      if (RoleUtils.isPlayerTheJob(receiverPlayer, TMMRoles.LOOSE_END)
          && GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(receiverPlayer)) {
        return true;
      }
    }
    if (senderPlayer.getEffect(ModEffects.TIME_STOP) != null) {
      if (!TimeStopEffect.clientCanMovePlayers.contains(senderPlayer.getUUID())) {
        return true;
      }
    }
    if (receiverPlayer.getEffect(ModEffects.TIME_STOP) != null) {
      if (!TimeStopEffect.clientCanMovePlayers.contains(receiverPlayer.getUUID())) {
        return true;
      }
    }
    if (receiverPlayer.hasEffect(ModEffects.PLAYER_ISOLATION) || senderPlayer.hasEffect(ModEffects.PLAYER_ISOLATION)) {
      return true;
    }
    // 玩家语音隔离只拦接收端：拥有者仍能说话，其它游戏声音也不受影响。
    if (receiverPlayer.hasEffect(ModEffects.PLAYER_VOICE_ISOLATION)) {
      return true;
    }
    if (receiverPlayer.hasEffect(ModEffects.DEAFNESS)) {
      return true;
    }
    if (VengefulSpiritManager.isPossessing(senderPlayer.getUUID())) {
      return !VengefulSpiritManager.isPossessingTarget(senderPlayer.getUUID(), receiverPlayer.getUUID());
    }
    // 怨灵只能听到被附身者的语音；死者频道（及其它旁观者）的语音一律拦截。
    if (VengefulSpiritManager.isPossessing(receiverPlayer.getUUID())) {
      return !VengefulSpiritManager.isPossessingTarget(receiverPlayer.getUUID(), senderPlayer.getUUID());
    }
    if (SREGameWorldComponent.KEY.get(senderPlayer.level()).isRole(senderPlayer, ModRoles.WRAITH_ASSASSIN)) {
      var wraith = RoleData.getNullable(WraithAssassinRoleData.class, senderPlayer);
      if (wraith != null && !wraith.isManifested()
          && !WraithAssassinRoleData.canPerceiveWraith(receiverPlayer)) {
        return true;
      }
    }
    if (MediumRoleData.isSeanceVoiceAllowed(senderPlayer, receiverPlayer)) {
      return false;
    }
    var deathPenalty = ModComponents.DEATH_PENALTY.get(receiverPlayer);
    if (deathPenalty.hasPenalty()) {
      // 如果任一玩家被鹈鹕吞噬（肚内/stashed），不要因为死亡惩罚把他们直接拉到死亡语音频道
      if (PelicanManager.isStashed(senderPlayer) || PelicanManager.isStashed(receiverPlayer)) {
        return false;
      }
      if (deathPenalty.limitCameraUUID != null) {
        return true;
      }
      if (deathPenalty.limitPos != null) {
        return true;
      }
    }

    if (org.agmas.noellesroles.game.modes.breach.BreachVoice.member(receiverPlayer.getUUID())) return false;
    var pvc = PlayerVolumeComponent.KEY.get(receiverPlayer);
    if (receiverPlayer.isSpectator() && pvc.vtMode) {
      if (senderPlayer.isSpectator()
          && SREGameWorldComponent.KEY.get(senderPlayer.level()).isRunning()) {
        return true;
      }
    }
    return false;
  }

  // 仅替换羁绊双方之间的实体/组语音，不取消发言者面向其他人的默认广播。
  private static boolean linkedVoice(VoicechatConnection sender, VoicechatConnection receiver) {
    return sender != null && receiver != null && sender.getPlayer() != null && receiver.getPlayer() != null
        && DragonLink.relays(sender.getPlayer().getUuid(), receiver.getPlayer().getUuid());
  }

  private static void forwardLinkedVoice(MicrophonePacketEvent event, UUID speaker) {
    var route = DragonLink.route(speaker);
    if (route == null || event.isCancelled() || net.exmo.sre.meeting.MeetingManager.isVoiceMuted(speaker)) return;
    var api = event.getVoicechat();
    var receiver = api.getConnectionOf(route.listener());
    if (receiver == null || !receiver.isConnected() || !receiver.isInstalled()
        || shouldBanVoice(event.getSenderConnection(), receiver)) return;
    var pos = route.position();
    api.sendLocationalSoundPacketTo(receiver, event.getPacket().locationalSoundPacketBuilder()
        .channelId(speaker).position(api.createPosition(pos.x, pos.y, pos.z))
        .distance((float) api.getVoiceChatDistance()).build());
  }

  public void soundEvent_Static(StaticSoundPacketEvent event) {
    // VoicechatServerApi api = event.getVoicechat();
    VoicechatConnection senderConnection = event.getSenderConnection();
    VoicechatConnection receiverConnection = event.getReceiverConnection();
    if (linkedVoice(senderConnection, receiverConnection) || shouldBanVoice(senderConnection, receiverConnection)) {
      event.cancel();
      return;
    }
  }

  public void soundEvent_Entity(EntitySoundPacketEvent event) {
    // VoicechatServerApi api = event.getVoicechat();
    VoicechatConnection senderConnection = event.getSenderConnection();
    VoicechatConnection receiverConnection = event.getReceiverConnection();
    if (linkedVoice(senderConnection, receiverConnection) || shouldBanVoice(senderConnection, receiverConnection)) {
      event.cancel();
      return;
    }
  }

  public void soundEvent_Locational(LocationalSoundPacketEvent event) {
    // VoicechatServerApi api = event.getVoicechat();
    VoicechatConnection senderConnection = event.getSenderConnection();
    VoicechatConnection receiverConnection = event.getReceiverConnection();
    if (shouldBanVoice(senderConnection, receiverConnection)) {
      event.cancel();
      return;
    }
  }

  private void forwardLoudVoice(VoicechatServerApi api, MicrophonePacketEvent event, ServerPlayer player) {
    event.cancel();
    var players = player.level().players();
    if (players == null) {
      return;
    }
    double maxDistance = api.getVoiceChatDistance() * 8.0;
    players.forEach((p) -> {
      if (p.getUUID() != player.getUUID() && player.distanceTo(p) <= maxDistance
          && canForwardVoiceTo(player, p)) {
        VoicechatConnection con = api.getConnectionOf(p.getUUID());
        if (con != null && con.isInstalled() && con.isConnected()) {
          api.sendLocationalSoundPacketTo(con, event.getPacket()
              .locationalSoundPacketBuilder()
              .position(api.createPosition(p.getX(), p.getY(), p.getZ()))
              .distance((float) api.getVoiceChatDistance())
              .build());
        }
      }
    });
  }

  public void paranoidEvent(MicrophonePacketEvent event) {
    if (inDeathDream(event.getSenderConnection())) {
      event.cancel();
      return;
    }
    VoicechatServerApi api = event.getVoicechat();
    var connection = event.getSenderConnection();
    if (connection != null && connection.isInstalled() && connection.isConnected()) {
      var vcplayer = connection.getPlayer();
      if (vcplayer != null) {
        var vctplayer = vcplayer.getPlayer();
        if (vctplayer != null) {
          var player = (ServerPlayer) vctplayer;
          // 沉默语音只依赖玩家本身，必须排在一切转发之前，否则会出现"先转发再静音"的绕过。
          if (player.hasEffect(ModEffects.VOICE_SILENCE)) {
            event.cancel();
            return;
          }
          // 嬉命人·语音互换：把声源换成交换对象（被接管时直接 return）。
          //
          // 刻意排在 CCA 判空之前：本回调跑在 SVC 语音线程，若这里取不到
          // SREGameWorldComponent，旧写法会让整段逻辑被静默跳过 —— 技能提示成功、
          // 冷却开始走，但语音完全没变化，日志里也不会留下任何错误。
          // 语音互换只依赖主线程发布的不可变路由快照，不需要游戏状态就能工作。
          if (org.agmas.noellesroles.game.modes.breach.BreachVoice.member(player.getUUID())) {
            if (!org.agmas.noellesroles.game.modes.breach.BreachVoice.ready(connection)) event.cancel();
            return;
          }
          forwardLinkedVoice(event, player.getUUID());
          if (EmbalmerVoiceSwapHook.handle(event, api, player)) {
            return;
          }
          FakeSteveVoiceDetector.onMicrophone(event, player);
          SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
          if (gameWorldComponent != null) {
            if (shouldMutePhantomSpirit(player, gameWorldComponent)) {
              event.cancel();
              return;
            }
            if (gameWorldComponent.getGameStatus().equals(GameStatus.STOPPING)
                || gameWorldComponent.getGameStatus().equals(GameStatus.STARTING)) {
              event.cancel();
              return;
            }
            // 亡魂夜额外转发真实旁观者语音；只读主线程发布的活动路由，不改变原组频道。
            org.agmas.noellesroles.game.halloween.village.VillageGhostVoice.forward(event, player.getUUID());
            // 如果发送者被鹈鹕吞噬，单独处理路由：只转发给鹈鹕和肚内玩家，避免默认逻辑忽略旁观者
            if (PelicanManager.isStashed(player)) {
              var bellyReceivers = PelicanManager.getBellyReceivers(player.getUUID());
              if (!bellyReceivers.isEmpty()) {
                // 取消默认广播，仅转发给肚内接收者（包括鹈鹕）
                event.cancel();
                for (UUID rUuid : bellyReceivers) {
                  ServerPlayer rp = player.serverLevel().getServer().getPlayerList().getPlayer(rUuid);
                  if (rp != null) {
                    VoicechatConnection con = api.getConnectionOf(rp.getUUID());
                    if (con != null && con.isInstalled() && con.isConnected()) {
                      api.sendLocationalSoundPacketTo(con, event.getPacket()
                          .locationalSoundPacketBuilder()
                          .position(api.createPosition(rp.getX(), rp.getY(), rp.getZ()))
                          .distance((float) api.getVoiceChatDistance())
                          .build());
                    }
                  }
                }
                return;
              }
            }
            UUID possessedTarget = VengefulSpiritManager.getPossessedTarget(player.getUUID());
            if (possessedTarget != null) {
              event.cancel();
              ServerPlayer rp = player.serverLevel().getServer().getPlayerList().getPlayer(possessedTarget);
              if (rp != null && canForwardVoiceTo(player, rp)) {
                VoicechatConnection con = api.getConnectionOf(rp.getUUID());
                if (con != null && con.isInstalled() && con.isConnected()) {
                  api.sendLocationalSoundPacketTo(con, event.getPacket()
                      .locationalSoundPacketBuilder()
                      .position(api.createPosition(rp.getX(), rp.getY(), rp.getZ()))
                      .distance((float) api.getVoiceChatDistance())
                      .build());
                }
              }
              return;
            }
            if (GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player)) {
              float voiceRangeMultiplier = ModEffects.getVoiceRangeMultiplier(player);
              if (voiceRangeMultiplier > 1.0f) {
                event.cancel();
                double maxDistance = api.getVoiceChatDistance() * voiceRangeMultiplier;
                var players = player.level().players();
                if (players == null) {
                  return;
                }
                players.forEach((p) -> {
                  if (p.getUUID() != player.getUUID() && player.distanceTo(p) <= maxDistance
                      && canForwardVoiceTo(player, p)) {
                    VoicechatConnection con = api.getConnectionOf(p.getUUID());
                    if (con != null && con.isInstalled() && con.isConnected()) {
                      api.sendLocationalSoundPacketTo(con, event.getPacket()
                          .locationalSoundPacketBuilder()
                          .position(api.createPosition(player.getX(), player.getY(), player.getZ()))
                          .distance((float) maxDistance)
                          .build());
                    }
                  }
                });
                return;
              }
              if (player.hasEffect(ModEffects.LOUD_VOICE)) {
                forwardLoudVoice(api, event, player);
                return;
              }
              if (gameWorldComponent.isRole(player, ModRoles.NOISEMAKER)) {
                event.cancel();
                var players = player.level().players();
                if (players == null) {
                  return;
                }
                players.forEach((p) -> {
                  if (p.getUUID() != player.getUUID()) {
                    double rangeMultiplier = 2;
                    if (player.distanceTo(p) <= api.getVoiceChatDistance() * rangeMultiplier
                        && canForwardVoiceTo(player, p)) {
                      VoicechatConnection con = api.getConnectionOf(p.getUUID());
                      if (con != null && con.isInstalled() && con.isConnected()) {
                        api.sendLocationalSoundPacketTo(con, event.getPacket()
                            .locationalSoundPacketBuilder()
                            .position(api.createPosition(p.getX(), p.getY(), p.getZ()))
                            .distance((float) api.getVoiceChatDistance())
                            .build());
                      }
                    }
                  }
                });
              } else {
                CommanderHandler.vcparanoidEvent(gameWorldComponent, player, event);
                if (event.isCancelled()) {
                  return;
                }
                RadioItem.vcparanoidEvent(gameWorldComponent, player, event);
                if (event.isCancelled()) {
                  return;
                }
              }
              // 鹈鹕语音频道：鹈鹕同时听内外，肚内玩家只能听鹈鹕和肚内（参考对讲机实现）
              {
                var bellyReceivers = PelicanManager.getBellyReceivers(player.getUUID());
                if (!bellyReceivers.isEmpty()) {
                  boolean isStashed = PelicanManager.isStashed(player);
                  // 肚内玩家：取消默认语音，只转发给鹈鹕和肚内玩家
                  if (isStashed) {
                    event.cancel();
                  }
                  // 鹈鹕或肚内玩家：转发语音给肚内接收者（不排除旁观者，肚内玩家本身就是旁观者）
                  for (UUID rUuid : bellyReceivers) {
                    ServerPlayer rp = player.serverLevel().getServer().getPlayerList().getPlayer(rUuid);
                    if (rp != null) {
                      VoicechatConnection con = api.getConnectionOf(rp.getUUID());
                      if (con != null && con.isInstalled() && con.isConnected()) {
                        api.sendLocationalSoundPacketTo(con, event.getPacket()
                            .locationalSoundPacketBuilder()
                            .position(api.createPosition(rp.getX(), rp.getY(), rp.getZ()))
                            .distance((float) api.getVoiceChatDistance())
                            .build());
                      }
                    }
                  }
                  if (isStashed) {
                    return;
                  }
                }
              }
            }
          }
        }
      }
    }

    // ServerPlayer players = ((ServerPlayer)
    // event.getSenderConnection().getPlayer().getPlayer());

    // if (players.interactionManager.getGameMode().equals(GameMode.SPECTATOR)) {

    // }
  }

  /**
   * 获取嬉命人变装时的语音音调，1.0F为正常
   */
  public static float getEmbalmerVoicePitch(Player player) {
    if (player == null)
      return 1.0F;
    return EmbalmerRoleData.getVoicePitch(player);
  }

  /**
   * 鹈鹕吞噬时调用 - 将被吞玩家移出任何语音组，防止被自动拉入死者频道
   */
  public static void onPelicanStash(UUID targetId, UUID pelicanId) {
    // 吞人之前可能刚触发死亡演出，先撤掉待加入死者语音频道任务。
    PendingDeathVoiceManager.cancel(targetId);
    if (SERVER_API == null)
      return;
    VoicechatConnection con = SERVER_API.getConnectionOf(targetId);
    if (con != null) {
      con.setGroup(null);
    }
  }

  /**
   * 鹈鹕释放时调用 - 恢复语音分组到默认
   */
  public static void onPelicanRelease(UUID targetId) {
    if (SERVER_API == null)
      return;
    VoicechatConnection con = SERVER_API.getConnectionOf(targetId);
    if (con != null) {
      con.setGroup(null);
    }
  }

  /**
   * 怨灵附身/脱离时调用 - 与鹈鹕肚内玩家一样断开默认语音组，避免被 SVC 自动拉进死者频道。
   * 附身目标收到的语音由 paranoidEvent 单独转发，不依赖语音组。
   */
  public static void resetSpiritVoiceGroup(UUID spiritId) {
    if (SERVER_API == null || spiritId == null)
      return;
    VoicechatConnection con = SERVER_API.getConnectionOf(spiritId);
    if (con != null) {
      con.setGroup(null);
    }
  }

  /**
   * 幻灵只有靠近其他玩家（或骑在头上）才能用语音交流。
   */
  private static boolean shouldMutePhantomSpirit(ServerPlayer player, SREGameWorldComponent gameWorld) {
    if (gameWorld == null || !gameWorld.isRunning() || !gameWorld.isRole(player, ModRoles.PHANTOM_SPIRIT)) {
      return false;
    }
    if (!GameUtils.isPlayerAliveAndSurvival(player)) {
      return false;
    }
    return !PhantomSpiritRoleData.canCommunicate(player);
  }

  @Override
  public void registerEvents(EventRegistration registration) {
    registration.registerEvent(VoicechatServerStartedEvent.class, event -> {
      SERVER_API = event.getVoicechat();
    });
    registration.registerEvent(MicrophonePacketEvent.class, this::paranoidEvent);

    registration.registerEvent(LocationalSoundPacketEvent.class, this::soundEvent_Locational);
    registration.registerEvent(StaticSoundPacketEvent.class, this::soundEvent_Static);
    registration.registerEvent(EntitySoundPacketEvent.class, this::soundEvent_Entity);
    VoicechatPlugin.super.registerEvents(registration);
  }
}
