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

package org.agmas.noellesroles.role.bouns.roles;

import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.game.modifier.NRModifiers;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.packet.RefreshDimensionsS2CPacket;
import org.agmas.noellesroles.role.bouns.BounsRoles;
import org.agmas.noellesroles.utils.MoneyUtils;
import org.agmas.noellesroles.utils.RoleUtils;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.CustomWinnerRole;
import io.wifi.starrailexpress.api.EggRoleInterface;
import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.api.replay.GameReplayUtils;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.OnGameServerTick;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.GameUtils.WinStatus;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;

import org.jetbrains.annotations.Nullable;

public class RabbitWansuiRole extends CustomWinnerRole implements EggRoleInterface {

    private static final int COST = 25;

    /** 锁局判定间隔（tick）：无需每 tick 扫描全场 */
    private static final int LOCK_GLOW_CHECK_INTERVAL_TICKS = 5;

    /** 锁局发光的持续时长（tick）：锁局解除后自然消退 */
    private static final int LOCK_GLOW_DURATION_TICKS = 40;

    /** 剩余时长低于该值时才续期，避免每次续期都触发发包 */
    private static final int LOCK_GLOW_REFRESH_TICKS = 20;

    public RabbitWansuiRole(ResourceLocation identifier, int color, io.wifi.starrailexpress.api.RoleTeam roleType, MoodType moodType,
            int maxSprintTime, boolean canSeeTime) {
        super(identifier, color, roleType, moodType, maxSprintTime, canSeeTime);
        // 避免游戏结束
        this.canIncreaseSurvivingInnocents = true;
        this.canIncreaseSurvivingKillers = true;
    }

    @Override
    public WinStatus checkWin(ServerPlayer player, WinStatus winStatus) {
        if (!GameUtils.isPlayerAliveAndSurvival(player))
            return WinStatus.NOT_MODIFY;
        final var players = player.serverLevel().getPlayers(p -> GameUtils.isPlayerAliveAndSurvival(p)
                && (p.getUUID().equals(player.getUUID())
                        || !io.wifi.starrailexpress.api.VictoryExclusionApi.isExcluded(p, this.identifier())));
        int count = 0, totalCount = players.size();
        var wmcca = WorldModifierComponent.KEY.get(player.level());
        for (var p : players) {
            if (p.getUUID().equals(player.getUUID()))
                continue;
            if (wmcca.isModifier(p, NRModifiers.RABBIT_SHAPE)) {
                count++;
            }
        }
        if (count >= totalCount - 1 && totalCount >= 1)
            return WinStatus.CUSTOM;
        return WinStatus.NOT_MODIFY;
    };

    @Override
    public void onDeath(Player victim, boolean spawnBody, @Nullable Player killer, ResourceLocation deathReason,
            boolean forceDeath) {
        if (victim instanceof ServerPlayer player) {
            var wmcca = WorldModifierComponent.KEY.get(player.level());
            final var players = player.serverLevel().getPlayers(GameUtils::isPlayerAliveAndSurvival);
            for (var p : players) {
                if (wmcca.isModifier(p, NRModifiers.RABBIT_SHAPE)) {
                    SRE.REPLAY_MANAGER.recordCustomEvent(
                            Component.translatable("replay.event.rabbit.restore",
                                    GameReplayUtils.getReplayPlayerDisplayText(p, true)));
                    RoleUtils.removeModifier(p, NRModifiers.RABBIT_SHAPE);
                }
            }
        }
        return;
    }

    /**
     * 全场常规结算只被兔兔万岁的双重计数挡住时，让兔兔万岁与兔兔持续发光。
     *
     * <p>
     * 兔兔万岁同时计入好人与杀手两侧：只要有一方除了兔兔万岁以外无人存活，
     * 原本的阵营胜负就不会产生；所有存活者都是兔兔万岁时同样如此。
     */
    private static void tickLockGlow(ServerLevel level) {
        if (level.getGameTime() % LOCK_GLOW_CHECK_INTERVAL_TICKS != 0) {
            return;
        }
        var game = SREGameWorldComponent.KEY.get(level);
        if (game.getGameStatus() != SREGameWorldComponent.GameStatus.ACTIVE) {
            return;
        }
        boolean rabbitAlive = false;
        boolean innocentAlive = false;
        boolean killerAlive = false;
        for (ServerPlayer player : level.getPlayers(GameUtils::isPlayerAliveAndSurvival)) {
            if (game.getAllegianceRole(player) == BounsRoles.RABBIT_WANSUI) {
                rabbitAlive = true;
                continue;
            }
            if (game.canIncreaseSurvivingInnocents(player)) {
                innocentAlive = true;
            }
            if (game.canIncreaseSurvivingKillers(player)) {
                killerAlive = true;
            }
        }
        if (!rabbitAlive || innocentAlive && killerAlive) {
            return;
        }
        var wmcca = WorldModifierComponent.KEY.get(level);
        for (ServerPlayer player : level.getPlayers(GameUtils::isPlayerAliveAndSurvival)) {
            if (game.getAllegianceRole(player) != BounsRoles.RABBIT_WANSUI
                    && !game.isRole(player, BounsRoles.RABBIT_WANSUI)
                    && !wmcca.isModifier(player, NRModifiers.RABBIT_SHAPE)) {
                continue;
            }
            MobEffectInstance glow = player.getEffect(MobEffects.GLOWING);
            if (glow != null && glow.getDuration() >= LOCK_GLOW_REFRESH_TICKS) {
                continue;
            }
            player.addEffect(new MobEffectInstance(MobEffects.GLOWING, LOCK_GLOW_DURATION_TICKS, 0, false, false));
        }
    }

    public static void registerEvents() {
        OnGameServerTick.EVENT.register(RabbitWansuiRole::tickLockGlow);
        RoleSkill.register(BounsRoles.RABBIT_WANSUI,
                RoleSkill.skill(SRE.id("rabbit_wansui/target"), "skill.noellesroles.rabbit_wansui.target", (ctx) -> {
                    final var player = ctx.player();

                    final var target = ctx.getTargetAsPlayer();
                    var wmcca = WorldModifierComponent.KEY.get(player.level());
                    if (target == null || wmcca.isModifier(target, NRModifiers.RABBIT_SHAPE)
                            || RoleUtils.isPlayerTheJob(target, BounsRoles.RABBIT_WANSUI)) {
                        ctx.displayNoTargetMessage();
                        return false;
                    }
                    if (!MoneyUtils.cost(player, COST)) {
                        MoneyUtils.sendNotEnoughtMoneyMessage(player, COST);
                        return false;
                    }
                    target.displayClientMessage(Component.translatable("skill.noellesroles.rabbit_wansui.target.tip")
                            .withStyle(ChatFormatting.AQUA), true);
                    target.addEffect(ModEffects.of(MobEffects.DARKNESS, 5 * 20, 0, false, false, true));
                    target.addEffect(ModEffects.of(MobEffects.BLINDNESS, 5 * 20, 0, false, false, true));
                    target.addEffect(ModEffects.of(ModEffects.USED_BANED, 15 * 20, 0, false, false, true));
                    target.addEffect(ModEffects.of(ModEffects.SKILL_BANED, 30 * 20, 0, false, false, true));
                    target.addEffect(ModEffects.of(ModEffects.MOVE_BANED, 5 * 20, 0, false, false, true));
                    target.addEffect(ModEffects.of(ModEffects.JUMP_DECREASE, 5 * 20, 10, false, false, true));
                    target.addEffect(ModEffects.of(ModEffects.CHAT_BAN, 30 * 20, 10, false, false, true));
                    target.addEffect(ModEffects.of(ModEffects.VOICE_SILENCE, 30 * 20, 10, false, false, true));
                    target.addEffect(ModEffects.of(ModEffects.NO_INSTINCT, 120 * 20, 10, false, false, true));
                    target.addEffect(ModEffects.of(ModEffects.INVENTORY_BANED, 30 * 20, 10, false, false, true));
                    target.addEffect(ModEffects.of(ModEffects.NO_STAMINA, 60 * 20, 10, false, false, true));
                    RoleUtils.addModifier(target, NRModifiers.RABBIT_SHAPE);
                    return true;
                })
                        .withTarget()
                        .recordReplay()
                        .showOnHud(true)
                        .cooldownSeconds(30)
                        .announceToSelf().build(),
                RoleSkill.skill(SRE.id("rabbit_wansui/self"), "skill.noellesroles.rabbit_wansui.self", (ctx) -> {
                    final var player = ctx.player();
                    var wmcca = WorldModifierComponent.KEY.get(player.level());
                    if (wmcca.isModifier(player, NRModifiers.RABBIT_SHAPE))
                        wmcca.removeModifier(player, NRModifiers.RABBIT_SHAPE);
                    else
                        wmcca.addModifier(player, NRModifiers.RABBIT_SHAPE);

                    ServerPlayNetworking.send(player, new RefreshDimensionsS2CPacket());
                    player.refreshDimensions();
                    return true;
                })
                        .showOnHud(true)
                        .cooldownSeconds(2)
                        .announceToSelf().build());
    }
}
