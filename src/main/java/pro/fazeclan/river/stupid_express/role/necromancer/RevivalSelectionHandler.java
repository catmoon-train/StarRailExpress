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

package pro.fazeclan.river.stupid_express.role.necromancer;

import de.maxhenkel.voicechat.api.VoicechatConnection;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.*;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.modes.funny.SREDarkRoleGameMode;
import io.wifi.starrailexpress.game.modes.funny.SREEvilWarGameMode;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;
import org.agmas.harpymodloader.commands.RoleCountManager;
import org.agmas.harpymodloader.modded_murder.RoleAssignmentPool;
import org.agmas.noellesroles.role.bouns.BounsRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.NotNull;
import pro.fazeclan.river.stupid_express.constants.SERoles;
import pro.fazeclan.river.stupid_express.role.necromancer.cca.NecromancerComponent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.UUID;

import static io.wifi.starrailexpress.compat.TrainVoicePlugin.SERVER_API;

public class RevivalSelectionHandler {
    /** 按实际阵营限制存活杀手数，复制平民的克隆博士仍占用杀手名额。 */
    private static boolean hasKillerSlot(ServerLevel level, SREGameWorldComponent game) {
        // 邪恶战争按独立规则分配大量杀手，不适用普通模式的杀手人数上限
        if (game.gameMode instanceof SREEvilWarGameMode) {
            return true;
        }
        int limit = RoleCountManager.getKillerCount(game.getStartingPlayerCount());
        long aliveKillers = level.players().stream()
                .filter(GameUtils::isPlayerAliveAndSurvival)
                .filter(game::canUseKillerFeatures)
                .count();
        return aliveKillers < limit;
    }

    public static void removeVoice(@NotNull UUID player) {
        io.wifi.starrailexpress.game.PendingDeathVoiceManager.cancel(player);
        if (SERVER_API == null) {
            return;
        }
        VoicechatConnection connection = SERVER_API.getConnectionOf(player);
        if (connection != null) {
            connection.setGroup(null);
        }

    }

    public static void init() {
        UseEntityCallback.EVENT.register(((player, level, interactionHand, entity, entityHitResult) -> {

            if (!(player instanceof ServerPlayer interacting)) {
                return InteractionResult.PASS;
            }
            if (!GameUtils.isPlayerAliveAndSurvival(interacting)) {
                return InteractionResult.PASS;
            }
            SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
            if (!gameWorldComponent.isRole(player, BounsRoles.CAT_NECROMANCER)) {
                return InteractionResult.PASS;
            }
            if (!(entity instanceof PlayerBodyEntity body)) {
                return InteractionResult.PASS;
            }
            // 检查是否是葬仪伪造的尸体，不能复活伪造的尸体
            if (PlayerBodyEntityComponent.KEY.get(body).isFakeBody) {
                player.displayClientMessage(
                        Component.translatable("message.stupid_express.necromancer.cannot_revive_fake_body")
                                .withStyle(ChatFormatting.RED),
                        true);
                return InteractionResult.PASS;
            }
            // 主人即将被复活的尸体不可交互
            if (PlayerBodyEntityComponent.KEY.get(body).nonInteractable) {
                return InteractionResult.CONSUME;
            }
            if (!gameWorldComponent.isSkillAvailable) {
                // 技能不可用
                player.displayClientMessage(
                        Component.translatable("message.stupid_express.generic.skill_not_available")
                                .withStyle(ChatFormatting.RED),
                        true);
                return InteractionResult.PASS;
            }
            var serverLevel = (ServerLevel) level;

            // check if the selected body can be revived
            var revived = (ServerPlayer) serverLevel.getPlayerByUUID(body.getPlayerUuid());
            if (revived == null) {
                return InteractionResult.PASS;
            }

            if (!revived.isSpectator()) {
                return InteractionResult.PASS;
            }
            if (org.agmas.noellesroles.game.roles.innocence.decree.DecreeService.blocksRevival(player, revived)
                    || org.agmas.noellesroles.game.roles.innocence.decree.DecreeService.isRestrictedAt(body.level(), body.position(),
                            org.agmas.noellesroles.game.roles.innocence.decree.Decree.REVIVAL)) return InteractionResult.FAIL;
            var nc = NecromancerComponent.KEY.get(serverLevel);
            if (nc.getAvailableRevives() < 1 || !hasKillerSlot(serverLevel, gameWorldComponent)) {
                return InteractionResult.PASS;
            }

            // activate cooldown
            SREAbilityPlayerComponent cooldown = SREAbilityPlayerComponent.KEY.get(player);
            if (cooldown.hasCooldown()) {
                return InteractionResult.PASS;
            }
            // 1分半钟cd
            cooldown.setCooldown(120 * 20);
            nc.decreaseAvailableRevives();
            nc.sync();

            // get random killer role
            var roles = new ArrayList<SRERole>();
            roles.add(BounsRoles.CAT_KILLER);
            Collections.shuffle(roles);

            // revive player and give them the role
            var selectedRole = roles.getFirst();

            serverLevel.players().forEach(
                    a -> {
                        a.playNotifySound(SoundEvents.TOTEM_USE, revived.getSoundSource(), 1.2f, 1.5f);
                        a.displayClientMessage(Component.translatable("hud.stupid_express.necromancer.revived_player",
                                RoleUtils.getRoleOrModifierNameWithColor(BounsRoles.CAT_NECROMANCER),
                                RoleUtils.getRoleOrModifierNameWithColor(selectedRole))
                                .withStyle(ChatFormatting.DARK_RED), true);
                    });
            revived.getInventory().clearContent();
            revived.teleportTo(body.getX(), body.getY(), body.getZ());
            revived.setGameMode(GameType.ADVENTURE);
            removeVoice(revived.getUUID());
            body.remove(Entity.RemovalReason.DISCARDED); // like it never existed

            RoleUtils.changeRole(revived, selectedRole);
            SREDarkRoleGameMode.clearFollowVictory(revived);
            SRE.REPLAY_MANAGER.recordPlayerRevival(revived.getUUID(), selectedRole);

            revived.updateFluidOnEyes();
            revived.updateInWaterStateAndDoFluidPushing();

            SREPlayerShopComponent playerShopComponent = SREPlayerShopComponent.KEY.get(revived);
            playerShopComponent.setBalance(200);

            RoleUtils.sendWelcomeAnnouncement(revived);
            var psychoCCA = SREPlayerPsychoComponent.KEY.get(revived);

            // 使用默认时长 * 1.1
            psychoCCA.startPsycho_time((int) ((double) GameConstants.getPsychoTimer() * 1.1), 1, true);

            return InteractionResult.CONSUME;
        }));

        UseEntityCallback.EVENT.register(((player, level, interactionHand, entity, entityHitResult) -> {

            if (!(player instanceof ServerPlayer interacting)) {
                return InteractionResult.PASS;
            }
            if (!GameUtils.isPlayerAliveAndSurvival(interacting)) {
                return InteractionResult.PASS;
            }
            SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
            if (!gameWorldComponent.isRole(player, SERoles.NECROMANCER)) {
                return InteractionResult.PASS;
            }
            if (!(entity instanceof PlayerBodyEntity body)) {
                return InteractionResult.PASS;
            }
            // 检查是否是葬仪伪造的尸体，不能复活伪造的尸体
            if (PlayerBodyEntityComponent.KEY.get(body).isFakeBody) {
                player.displayClientMessage(
                        Component.translatable("message.stupid_express.necromancer.cannot_revive_fake_body")
                                .withStyle(ChatFormatting.RED),
                        true);
                return InteractionResult.PASS;
            }
            // 主人即将被复活的尸体不可交互
            if (PlayerBodyEntityComponent.KEY.get(body).nonInteractable) {
                return InteractionResult.CONSUME;
            }
            if (!gameWorldComponent.isSkillAvailable) {
                // 技能不可用
                player.displayClientMessage(
                        Component.translatable("message.stupid_express.generic.skill_not_available")
                                .withStyle(ChatFormatting.RED),
                        true);
                return InteractionResult.PASS;
            }
            var serverLevel = (ServerLevel) level;

            // check if the selected body can be revived
            var revived = (ServerPlayer) serverLevel.getPlayerByUUID(body.getPlayerUuid());
            if (revived == null) {
                return InteractionResult.PASS;
            }

            if (!revived.isSpectator()) {
                return InteractionResult.PASS;
            }
            if (org.agmas.noellesroles.game.roles.innocence.decree.DecreeService.blocksRevival(player, revived)
                    || org.agmas.noellesroles.game.roles.innocence.decree.DecreeService.isRestrictedAt(body.level(), body.position(),
                            org.agmas.noellesroles.game.roles.innocence.decree.Decree.REVIVAL)) return InteractionResult.FAIL;
            var nc = NecromancerComponent.KEY.get(serverLevel);
            if (nc.getAvailableRevives() < 1 || !hasKillerSlot(serverLevel, gameWorldComponent)) {
                return InteractionResult.PASS;
            }

            // activate cooldown
            SREAbilityPlayerComponent cooldown = SREAbilityPlayerComponent.KEY.get(player);
            if (cooldown.hasCooldown()) {
                return InteractionResult.PASS;
            }
            cooldown.setCooldown(3 * 60 * 20);
            nc.decreaseAvailableRevives();
            nc.sync();

            // get random killer role
            var roles = new ArrayList<SRERole>();
            // 邪恶战争模式可以复活随机杀手
            if (gameWorldComponent.gameMode instanceof SREEvilWarGameMode evilWarGameMode) {
                RoleAssignmentPool evilWarKillerPool = evilWarGameMode.createEvilWarRolePool(level);
                SRERole role = evilWarKillerPool.selectRole();
                if (role != null)
                    roles.add(role);
            }
            if (roles.isEmpty())
                roles.add(TMMRoles.KILLER);
            Collections.shuffle(roles);

            // revive player and give them the role
            var selectedRole = roles.getFirst();

            serverLevel.players().forEach(
                    a -> {
                        a.playNotifySound(SoundEvents.TOTEM_USE, revived.getSoundSource(), 1.2f, 1.5f);
                        a.displayClientMessage(Component.translatable("hud.stupid_express.necromancer.revived_player",
                                RoleUtils.getRoleOrModifierNameWithColor(SERoles.NECROMANCER),
                                RoleUtils.getRoleOrModifierNameWithColor(selectedRole))
                                .withStyle(ChatFormatting.DARK_RED), true);
                    });
            revived.getInventory().clearContent();
            revived.teleportTo(body.getX(), body.getY(), body.getZ());
            revived.setGameMode(GameType.ADVENTURE);
            removeVoice(revived.getUUID());
            body.remove(Entity.RemovalReason.DISCARDED); // like it never existed

            RoleUtils.changeRole(revived, selectedRole);
            SREDarkRoleGameMode.clearFollowVictory(revived);
            SRE.REPLAY_MANAGER.recordPlayerRevival(revived.getUUID(), selectedRole);

            
            revived.updateFluidOnEyes();
            revived.updateInWaterStateAndDoFluidPushing();
            
            SREPlayerShopComponent playerShopComponent = SREPlayerShopComponent.KEY.get(revived);
            playerShopComponent.setBalance(200);

            // 邪恶战争模式时复活会给予专属物品
            if (gameWorldComponent.gameMode instanceof SREEvilWarGameMode) {
                SREEvilWarGameMode.addEvilWarItemsByRole(revived, selectedRole);
            }

            RoleUtils.sendWelcomeAnnouncement(revived);

            return InteractionResult.CONSUME;
        }));
    }

}
