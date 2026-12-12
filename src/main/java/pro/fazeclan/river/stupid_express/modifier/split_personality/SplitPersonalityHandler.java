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

package pro.fazeclan.river.stupid_express.modifier.split_personality;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.content.item.api.SREItemProperties;
import io.wifi.starrailexpress.event.AllowPlayerDeath;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.modes.funny.SREDarkRoleGameMode;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.harpymodloader.events.ModdedRoleAssigned;
import org.agmas.noellesroles.game.roles.killer.manipulator.InControlCCA;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.utils.RoleUtils;
import pro.fazeclan.river.stupid_express.StupidExpress;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SkinSplitPersonalityComponent;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SplitPersonalityComponent;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SplitPersonalityComponent.ChoiceType;
import pro.fazeclan.river.stupid_express.network.SplitBackCamera;

import java.util.UUID;

/**
 * 双重人格死亡与分裂处理器。
 * <p>只有死亡结算（或分裂复活）时，第二人格才会脱离旁观并生成/恢复自己的独立身体。
 */
public class SplitPersonalityHandler {

    public static void init() {
        // 转成返魂义警等不适用职业时，整对双重人格都要解散。
        // 必须走带事件的移除入口，否则 SplitPersonalityComponent / InControlCCA 会残留到下一局。
        ModdedRoleAssigned.EVENT.register((player, role) -> {
            if (player == null || RoleUtils.isModifierApplicable(SEModifiers.SPLIT_PERSONALITY, role)) {
                return;
            }
            if (WorldModifierComponent.KEY.get(player.serverLevel())
                    .isModifier(player, SEModifiers.SPLIT_PERSONALITY)) {
                removeSplitPair(player);
            }
        });
        AllowPlayerDeath.EVENT.register((victim, deathReason) -> {
            if (!(victim instanceof ServerPlayer serverVictim)) {
                return true;
            }
            var worldModifierComponent = WorldModifierComponent.KEY.get(victim.level());
            if (!worldModifierComponent.isModifier(serverVictim, SEModifiers.SPLIT_PERSONALITY)) {
                return true;
            }

            var component = SplitPersonalityComponent.KEY.get(serverVictim);
            if (component == null || component.getMainPersonality() == null
                    || component.getSecondPersonality() == null) {
                resetSplitComponent(serverVictim);
                return true;
            }

            if (deathReason.getPath().equals("disconnected")) {
                if (component.isMainPersonality()) {
                    component.setMainPersonalityChoice(ChoiceType.SACRIFICE);
                } else {
                    component.setSecondPersonalityChoice(ChoiceType.SACRIFICE);
                }
            }

            // 已经处于分裂后的 60 秒临时复活阶段：各死各的，不再触发合体结算
            if (component.getTemporaryRevivalStartTick() > 0) {
                ServerPlayNetworking.send(serverVictim, new SplitBackCamera());
                resetSplitComponent(serverVictim);
                return true;
            }

            var server = serverVictim.serverLevel().getServer();
            ServerPlayer mainPlayer = server.getPlayerList().getPlayer(component.getMainPersonality());
            ServerPlayer secondPlayer = server.getPlayerList().getPlayer(component.getSecondPersonality());
            if (mainPlayer == null || secondPlayer == null) {
                if (mainPlayer != null) {
                    InControlCCA.KEY.get(mainPlayer).stopSplitPersonalityControl();
                    resetSplitComponent(mainPlayer);
                }
                if (secondPlayer != null) {
                    releaseSpectatorCamera(secondPlayer);
                    secondPlayer.setGameMode(GameType.ADVENTURE);
                    resetSplitComponent(secondPlayer);
                }
                return true;
            }

            // 先终止远程操控并释放第二人格旁观摄像头
            InControlCCA.KEY.get(mainPlayer).stopSplitPersonalityControl();
            releaseSpectatorCamera(secondPlayer);

            // 若是第二人格本身因断线等触发死亡，不阻断其退出；同时清理第一人格状态
            if (serverVictim.getUUID().equals(secondPlayer.getUUID())) {
                resetSplitComponent(mainPlayer);
                resetSplitComponent(secondPlayer);
                return true;
            }

            return resolveMergedBodyDeath(mainPlayer, secondPlayer, component);
        });
    }

    /**
     * 结算合体身体（第一人格）死亡时的双方选择结果。
     *
     * @return {@code true} 允许第一人格死亡；{@code false} 取消第一人格死亡（复活或分裂）。
     */
    public static boolean resolveMergedBodyDeath(
            ServerPlayer mainPlayer,
            ServerPlayer secondPlayer,
            SplitPersonalityComponent mainComp) {

        ChoiceType mainChoice = mainComp.getMainPersonalityChoice();
        ChoiceType secondChoice = mainComp.getSecondPersonalityChoice();
        ResourceLocation secondOriginalRoleId = mainComp.getSecondOriginalRoleId();
        SplitPersonalityComponent secondComp = SplitPersonalityComponent.KEY.get(secondPlayer);

        // 1. 双方均选择「奉献」 -> 分裂出第二人格身体，双方均复活并拥有 60 秒临时生命
        if (mainChoice == ChoiceType.SACRIFICE && secondChoice == ChoiceType.SACRIFICE) {
            splitBodyToMainLocation(mainPlayer, secondPlayer);
            copyInventoryForTempRevive(mainPlayer, secondPlayer);
            revivePlayer(mainPlayer, mainComp);
            revivePlayer(secondPlayer, secondComp);
            restoreSecondOriginalRoleIfNeeded(secondPlayer, secondOriginalRoleId);

            mainComp.setDeath(false);
            secondComp.setDeath(false);
            mainComp.setTemporaryRevivalStartTick(1200);
            secondComp.setTemporaryRevivalStartTick(1200);

            Component reviveMsg = Component.translatable("msg.stupid_express.split_personality.reviveboth");
            mainPlayer.displayClientMessage(reviveMsg, true);
            secondPlayer.displayClientMessage(reviveMsg, true);
            return false;
        }

        // 3. 第一人格「奉献」，第二人格「欺骗」 -> 第二人格分裂出独立身体并继承资产复活，第一人格死亡
        if (mainChoice == ChoiceType.SACRIFICE && secondChoice == ChoiceType.BETRAY) {
            splitBodyToMainLocation(mainPlayer, secondPlayer);
            transferInventoryAndBalanceForBetray(mainPlayer, secondPlayer);
            resetSplitComponent(mainPlayer);
            resetSplitComponent(secondPlayer);
            revivePlayer(secondPlayer, secondComp);
            restoreSecondOriginalRoleIfNeeded(secondPlayer, secondOriginalRoleId);
            secondPlayer.displayClientMessage(
                    Component.translatable("msg.stupid_express.split_personality.revive")
                            .withStyle(ChatFormatting.GREEN),
                    true);
            mainPlayer.displayClientMessage(
                    Component.translatable("msg.stupid_express.split_personality.donatedied")
                            .withStyle(ChatFormatting.RED),
                    true);
            return true;
        }

        // 其余两种情况均结束双重人格状态
        resetSplitComponent(mainPlayer);
        resetSplitComponent(secondPlayer);

        // 2. 第一人格「欺骗」，第二人格「奉献」 -> 第一人格复活，第二人格死亡
        if (mainChoice == ChoiceType.BETRAY && secondChoice == ChoiceType.SACRIFICE) {
            revivePlayer(mainPlayer, mainComp);
            mainPlayer.displayClientMessage(
                    Component.translatable("msg.stupid_express.split_personality.revive")
                            .withStyle(ChatFormatting.GREEN),
                    true);

            secondPlayer.setGameMode(GameType.ADVENTURE);
            secondPlayer.displayClientMessage(
                    Component.translatable("msg.stupid_express.split_personality.donatedied")
                            .withStyle(ChatFormatting.RED),
                    true);
            GameUtils.killPlayer(secondPlayer, false, null, StupidExpress.id("split_personality"));
            return false;
        }

        // 4. 双方均选择「欺骗」 -> 双双死亡
        Component bothDieMsg = Component.translatable("msg.stupid_express.split_personality.liebothdie")
                .withStyle(ChatFormatting.RED);
        mainPlayer.displayClientMessage(bothDieMsg, true);
        secondPlayer.displayClientMessage(bothDieMsg, true);
        secondPlayer.setGameMode(GameType.ADVENTURE);
        GameUtils.killPlayer(secondPlayer, false, null, StupidExpress.id("split_personality"));
        return true;
    }

    private static void restoreSecondOriginalRoleIfNeeded(ServerPlayer secondPlayer, ResourceLocation savedRoleId) {
        if (savedRoleId == null) {
            return;
        }
        SRERole savedRole = TMMRoles.ROLES.get(savedRoleId);
        if (savedRole == null) {
            return;
        }
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(secondPlayer.level());
        SRERole current = game.getRole(secondPlayer);
        if (current == null || !savedRoleId.equals(current.identifier())) {
            RoleUtils.changeRole(secondPlayer, savedRole, false, false, false, false, true);
        } else {
            io.wifi.starrailexpress.cca.SRERoleDataPlayerComponent.KEY.get(secondPlayer).init();
        }
    }

    private static boolean isUncopyableContractItem(ItemStack stack) {
        return stack.isEmpty()
                || stack.is(ModItems.LOAN_CONTRACT)
                || stack.getItem() instanceof SREItemProperties.DropAndClearItem;
    }

    private static void copyInventoryForTempRevive(ServerPlayer from, ServerPlayer to) {
        var fromInv = from.getInventory();
        var toInv = to.getInventory();
        toInv.clearContent();
        for (int i = 0; i < fromInv.items.size(); i++) {
            ItemStack s = fromInv.items.get(i);
            if (!isUncopyableContractItem(s)) {
                toInv.items.set(i, s.copy());
            }
        }
        for (int i = 0; i < fromInv.armor.size(); i++) {
            ItemStack s = fromInv.armor.get(i);
            if (!isUncopyableContractItem(s)) {
                toInv.armor.set(i, s.copy());
            }
        }
        for (int i = 0; i < fromInv.offhand.size(); i++) {
            ItemStack s = fromInv.offhand.get(i);
            if (!isUncopyableContractItem(s)) {
                toInv.offhand.set(i, s.copy());
            }
        }
        toInv.selected = fromInv.selected;
        to.inventoryMenu.broadcastChanges();
    }

    private static void transferInventoryAndBalanceForBetray(ServerPlayer from, ServerPlayer to) {
        var fromInv = from.getInventory();
        var toInv = to.getInventory();
        toInv.clearContent();
        for (int i = 0; i < fromInv.items.size(); i++) {
            toInv.items.set(i, fromInv.items.get(i).copy());
        }
        for (int i = 0; i < fromInv.armor.size(); i++) {
            toInv.armor.set(i, fromInv.armor.get(i).copy());
        }
        for (int i = 0; i < fromInv.offhand.size(); i++) {
            toInv.offhand.set(i, fromInv.offhand.get(i).copy());
        }
        toInv.selected = fromInv.selected;
        fromInv.clearContent();
        from.inventoryMenu.broadcastChanges();
        to.inventoryMenu.broadcastChanges();

        var fromShop = SREPlayerShopComponent.KEY.get(from);
        var toShop = SREPlayerShopComponent.KEY.get(to);
        if (fromShop != null && toShop != null && fromShop.balance > 0) {
            toShop.addToBalance(fromShop.balance);
            fromShop.setBalance(0);
        }
    }

    private static void splitBodyToMainLocation(ServerPlayer mainPlayer, ServerPlayer secondPlayer) {
        secondPlayer.stopRiding();
        secondPlayer.setCamera(secondPlayer);
        secondPlayer.setGameMode(GameType.ADVENTURE);
        secondPlayer.teleportTo(
                mainPlayer.serverLevel(),
                mainPlayer.getX(), mainPlayer.getY(), mainPlayer.getZ(),
                mainPlayer.getYRot(), mainPlayer.getXRot());
    }

    private static void releaseSpectatorCamera(ServerPlayer secondPlayer) {
        secondPlayer.setCamera(secondPlayer);
        ServerPlayNetworking.send(secondPlayer, new SplitBackCamera());
    }

    private static void resetSplitComponent(ServerPlayer player) {
        InControlCCA.KEY.get(player).stopSplitPersonalityControl();
        WorldModifierComponent.KEY.get(player.level()).removeModifier(player.getUUID(),
                SEModifiers.SPLIT_PERSONALITY);
        SplitPersonalityComponent.KEY.get(player).init();
        SkinSplitPersonalityComponent.KEY.get(player).clear();
        SkinSplitPersonalityComponent.KEY.get(player).sync();
    }

    /** 解散整对双重人格；先记下同伴再移除，避免事件回调把组件清空后取不到 UUID。 */
    private static void removeSplitPair(ServerPlayer player) {
        var component = SplitPersonalityComponent.KEY.get(player);
        UUID otherUuid = null;
        if (component != null) {
            otherUuid = component.isMainPersonality()
                    ? component.getSecondPersonality()
                    : component.getMainPersonality();
        }
        RoleUtils.removeModifier(player, SEModifiers.SPLIT_PERSONALITY);
        if (otherUuid == null || player.getServer() == null) {
            return;
        }
        ServerPlayer other = player.getServer().getPlayerList().getPlayer(otherUuid);
        if (other != null && WorldModifierComponent.KEY.get(other.serverLevel())
                .isModifier(other, SEModifiers.SPLIT_PERSONALITY)) {
            RoleUtils.removeModifier(other, SEModifiers.SPLIT_PERSONALITY);
        }
    }

    private static void revivePlayer(ServerPlayer player, SplitPersonalityComponent component) {
        player.setHealth(player.getMaxHealth());
        if (component != null) {
            component.setDeath(false);
        }
        RoleUtils.removeAllEffects(player);
        if (player.gameMode.getGameModeForPlayer() == GameType.SPECTATOR) {
            player.setGameMode(GameType.ADVENTURE);
        }
        SREDarkRoleGameMode.clearFollowVictory(player);
        player.setCamera(player);
    }

    public static ServerPlayer getOtherPersonality(ServerPlayer player) {
        var component = SplitPersonalityComponent.KEY.get(player);
        if (component == null || component.getMainPersonality() == null) {
            return null;
        }
        UUID otherUUID = component.isMainPersonality()
                ? component.getSecondPersonality()
                : component.getMainPersonality();
        if (otherUUID == null) {
            return null;
        }
        return (ServerPlayer) player.level().getPlayerByUUID(otherUUID);
    }

    public static boolean isObserver(ServerPlayer player) {
        var component = SplitPersonalityComponent.KEY.get(player);
        if (component == null) {
            return false;
        }
        return !component.isCurrentlyActive();
    }
}
