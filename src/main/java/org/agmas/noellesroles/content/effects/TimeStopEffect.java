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

package org.agmas.noellesroles.content.effects;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.network.TriggerStatusBarPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ServerTickRateManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeMap;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.commands.BroadcastCommand;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.NRSounds;
import org.agmas.noellesroles.packet.CanMoveInTimeStopS2CPacket;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.touhou.THRedHouseRoles;

import java.awt.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class TimeStopEffect extends MobEffect {
    public static List<UUID> canMovePlayers = new ArrayList<>();
    public static Set<UUID> clientCanMovePlayers = ConcurrentHashMap.newKeySet();
    public static Map<UUID, Vec3> clientPositions = new ConcurrentHashMap<>();
    public static int freezeTime = 0;
    public static int freezeStatedTime = 0;
    public static int freezeMaxTime = 0;
    /** 时停发起者独立于可移动名单，后者可能因其他玩家死亡清理效果而被清空。 */
    public static UUID timeStopOwner;
    //
    // public static boolean hasCooldown(Player player){
    // return player.getCooldowns().isOnCooldown(Items.BIRCH_LOG);
    // }
    // public static void setCooldown (Player player, int time){
    // player.getCooldowns().addCooldown(Items.BIRCH_LOG, time);
    // }

    public TimeStopEffect() {
        super(MobEffectCategory.NEUTRAL, Color.white.getRGB());
    }

    @Override
    public boolean isEnabled(FeatureFlagSet featureFlagSet) {
        return true;
    }

    public static boolean tryTriggerStart(ServerPlayer serverPlayer, int time, Component displaySkillTitle) {
        if (serverPlayer.hasEffect(ModEffects.TIME_STOP))
            return false;
        triggerStart(serverPlayer, time, displaySkillTitle);
        return true;
    }

    public static void triggerStart(ServerPlayer serverPlayer, int time, Component displaySkillTitle) {
        timeStopOwner = serverPlayer.getUUID();
        canMovePlayers.clear();
        canMovePlayers.add(serverPlayer.getUUID());
        SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(serverPlayer.level());
        var broadcastMessage = displaySkillTitle;
        if (serverPlayer != null) {
            SRE.REPLAY_MANAGER.recordSkillUsed(serverPlayer.getUUID(), Noellesroles.id("time_stop"), false);
        }
        SREGameTimeComponent gameTimeComponent = SREGameTimeComponent.KEY.get(serverPlayer.level());
        gameTimeComponent.setTime(gameTimeComponent.time + time);
        ServerPlayNetworking.send(serverPlayer, new TriggerStatusBarPayload("Time_Stop"));
        serverPlayer.serverLevel().players().forEach(
                player -> {
                    player.stopUsingItem();
                    if (player.isSleeping()) {
                        player.stopSleeping();
                    }
                    player.playNotifySound(NRSounds.TIME_STOP, SoundSource.PLAYERS, 1.0F, 1.0F);

                    BroadcastCommand.BroadcastMessage(player, broadcastMessage);

                    if (!GameUtils.isPlayerAliveAndSurvival(player)) {
                        {
                            canMovePlayers.add(player.getUUID());
                        }
                    } else {
                        if (gameWorldComponent.isRole(player, THRedHouseRoles.MAID_SAKUYA)) {
                            canMovePlayers.add(player.getUUID());
                        }
                        if (gameWorldComponent.isRole(player, ModRoles.CLOCKMAKER)) {
                            canMovePlayers.add(player.getUUID());
                        }
                        if (gameWorldComponent.isRole(player, ModRoles.JOJO)) {
                            canMovePlayers.add(player.getUUID());
                        }
                    }
                });
        serverPlayer.serverLevel().players().forEach(
                player -> {
                    player.addEffect(new MobEffectInstance((ModEffects.TIME_STOP), time, 0, false, false, false));
                    if (!canMovePlayers.contains(player.getUUID())) {
                        player.setDeltaMovement(Vec3.ZERO);
                        player.hurtMarked = true;
                    }
                    ServerPlayNetworking.send(player, new CanMoveInTimeStopS2CPacket(canMovePlayers, time));
                });
        MinecraftServer server = serverPlayer.getServer();
        ServerTickRateManager serverTickRateManager = server.tickRateManager();

        freezeTime = time;
        serverTickRateManager.setFrozen(true);
    }

    @Override
    public boolean applyEffectTick(LivingEntity livingEntity, int i) {
        return super.applyEffectTick(livingEntity, i);
    }

    @Override
    public void removeAttributeModifiers(AttributeMap attributeMap) {
        super.removeAttributeModifiers(attributeMap);
    }

    public static int effectStatedTime = 0;

    @Override
    public void onEffectStarted(LivingEntity livingEntity, int i) {
        super.onEffectStarted(livingEntity, i);
    }

}
