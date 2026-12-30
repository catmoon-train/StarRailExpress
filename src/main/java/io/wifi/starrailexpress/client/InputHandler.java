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

package io.wifi.starrailexpress.client;
import io.wifi.utils.SreI18n;

import io.wifi.starrailexpress.cca.MapVotingComponent;
import io.wifi.starrailexpress.client.fourthroom.FourthRoomCameraDirector;
import io.wifi.starrailexpress.client.fourthroom.FourthRoomClientState;
import io.wifi.starrailexpress.client.gui.ScopeOverlayRenderer;
import io.wifi.starrailexpress.client.gui.screen.CommandMacroScreen;
import io.wifi.starrailexpress.client.gui.screen.MapVoteScreen;
import io.wifi.starrailexpress.client.gui.screen.NianSpawnClient;
import io.wifi.starrailexpress.client.gui.screen.ingame.FourthRoomBattleScreen;
import io.wifi.starrailexpress.client.gui.screen.ingame.FourthRoomPeekDeckScreen;
import io.wifi.starrailexpress.content.item.SniperRifleItem;
import io.wifi.starrailexpress.content.vote.client.ClientVoteCache;
import io.wifi.starrailexpress.content.vote.client.GameModeVoteScreen;
import io.wifi.starrailexpress.content.vote.client.RolePoolVoteScreen;
import io.wifi.starrailexpress.content.vote.client.VoteScreen;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.network.RequestOpenClueArchivePayload;
import net.exmo.sre.meeting.client.MeetingClientHandler;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

public class InputHandler {
    private static boolean wasRightDown = false;

    public static KeyMapping openVotingScreenKeybind = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.starrailexpress.open_voting_screen",
            GLFW.GLFW_KEY_M,
            "category.starrailexpress.keybinds"));
    public static KeyMapping openFourthRoomScreenKeybind = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.starrailexpress.open_fourth_room_screen",
            GLFW.GLFW_KEY_UNKNOWN,
            "category.starrailexpress.keybinds"));
    public static KeyMapping openFourthRoomPeekScreenKeybind = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.starrailexpress.open_fourth_room_peek_screen",
            GLFW.GLFW_KEY_UNKNOWN,
            "category.starrailexpress.keybinds"));
    public static KeyMapping openCommandMacroScreenKeybind = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.starrailexpress.open_command_macro_screen",
            GLFW.GLFW_KEY_UNKNOWN,
            "category.starrailexpress.keybinds"));
    public static KeyMapping openClueArchiveKeybind = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.starrailexpress.open_clue_archive",
            GLFW.GLFW_KEY_UNKNOWN,
            "category.starrailexpress.keybinds"));
    public static KeyMapping sniperReloadKeybind = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.starrailexpress.sniper_reload",
            GLFW.GLFW_KEY_R,
            "category.starrailexpress.keybinds"));
    /** 装填 / 卸载倍镜的独立按键，默认 Z，可在原版按键设置里改键。 */
    public static KeyMapping sniperScopeKeybind = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.starrailexpress.sniper_scope_mount",
            GLFW.GLFW_KEY_Z,
            "category.starrailexpress.keybinds"));

    public static void initialize() {

        ClientTickEvents.END_CLIENT_TICK.register(InputHandler::onClientTick);
    }

    public static KeyMapping getOpenVotingScreenKeybind() {
        return openVotingScreenKeybind;
    }

    public static KeyMapping getOpenClueArchiveKeybind() {
        return openClueArchiveKeybind;
    }

    /** 按投票类型选界面：模式 / 职业池投票用专用界面，其余用通用投票界面。 */
    private static Screen createVoteScreen() {
        if (ClientVoteCache.isRolePoolVote()) {
            return new RolePoolVoteScreen();
        }
        return ClientVoteCache.isGameModeVote() ? new GameModeVoteScreen() : new VoteScreen();
    }

    private static boolean isVoteScreenOpen(Screen screen) {
        return screen instanceof VoteScreen || screen instanceof GameModeVoteScreen
                || screen instanceof RolePoolVoteScreen;
    }

    private static boolean canOpenFourthRoomTableUi(Minecraft client) {
        var lookedTable = FourthRoomCameraDirector.getLookedTable(client);
        return lookedTable != null && lookedTable.linkedRoomId() == FourthRoomClientState.snapshot().viewer().roomId();
    }

    private static void onClientTick(Minecraft client) {
        if (client == null)
            return;
        if (client.level == null)
            return;

        // 检查玩家是否持有狙击枪，如果不持有则关闭瞄准镜
        if (ScopeOverlayRenderer.isInScopeView() && client.player != null) {
            ItemStack mainHandItem = client.player.getMainHandItem();
            if (!mainHandItem.is(TMMItems.SNIPER_RIFLE)) {
                ScopeOverlayRenderer.forceClose();
            }
        }

        // 每 tick 都消费一次按键，避免刚拿起狙击枪时把之前攒下的点击一次性触发；GUI 打开时不生效。
        boolean scopeToggle = sniperScopeKeybind.consumeClick() && client.screen == null && client.player != null;

        // 狙击枪操作
        if (client.player != null && client.player.getMainHandItem().is(TMMItems.SNIPER_RIFLE)) {
            ItemStack mainHandItem = client.player.getMainHandItem();
            // 右键开镜/关镜（兜底检测，防止 use() 未触发）
            if (SniperRifleItem.hasScopeAttached(mainHandItem)) {
                boolean rightDown = org.lwjgl.glfw.GLFW.glfwGetMouseButton(
                        client.getWindow().getWindow(), GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS;
                if (rightDown && !wasRightDown) {
                    ScopeOverlayRenderer.setInScopeView(!ScopeOverlayRenderer.isWantScoped());
                }
                wasRightDown = rightDown;
            }
            if (sniperReloadKeybind.consumeClick()) {
                SniperRifleItem.tryReloadFromKeybind(client.player);
            }
            if (scopeToggle) {
                SniperRifleItem.tryToggleScopeFromKeybind(client.player);
            }
        } else {
            wasRightDown = false;
        }

        if (openVotingScreenKeybind.consumeClick()) {
            // 会议投票阶段：打开玩家投票界面
            if (MeetingClientHandler.phase == 3 && ClientVoteCache.isActive()) {
                client.setScreen(createVoteScreen());
                return;
            }
            // 地图投票阶段
            final MapVotingComponent mapVotingComponent = MapVotingComponent.KEY.get(client.level);
            if (mapVotingComponent.isVotingActive()) {
                client.setScreen(MapVoteScreen.create());
            } else if (NianSpawnClient.reopen(client)) {
                return;
            } else if (org.agmas.noellesroles.game.modes.echo.client.EchoFacilityMapClient.inMatch()) {
                if (client.screen == null) client.setScreen(new org.agmas.noellesroles.client.screen.AreaMapScreen());
                else if (client.screen instanceof org.agmas.noellesroles.client.screen.AreaMapScreen) client.screen.onClose();
            } else if (ClientVoteCache.canReOpen() && !isVoteScreenOpen(client.screen)) {
                client.setScreen(createVoteScreen());
            }
        }

        if (openClueArchiveKeybind.consumeClick()) {

            if (client.screen != null) {
                return;
            }
            if (client.getConnection() != null) {
                ClientPlayNetworking.send(RequestOpenClueArchivePayload.INSTANCE);
            }
        }

        if (openFourthRoomScreenKeybind.consumeClick()) {
            if (client.screen instanceof FourthRoomPeekDeckScreen peekScreen) {
                peekScreen.onClose();
                return;
            }
            if (client.screen instanceof FourthRoomBattleScreen) {
                client.setScreen(null);
                return;
            }
            if (FourthRoomClientState.snapshot().active()) {
                if (canOpenFourthRoomTableUi(client)) {
                    client.setScreen(new FourthRoomBattleScreen());
                } else if (client.player != null) {
                    client.player.displayClientMessage(Component.literal(SreI18n.tr("sre.auto.65618b022b23")), true);
                }
            }
        }


        if (openCommandMacroScreenKeybind.consumeClick()) {
            if (!(client.screen instanceof CommandMacroScreen)) {
                client.setScreen(new CommandMacroScreen());
            }
        }

        if (openFourthRoomPeekScreenKeybind.consumeClick()) {
            if (client.screen instanceof FourthRoomPeekDeckScreen peekScreen) {
                peekScreen.onClose();
                return;
            }
            if (!FourthRoomClientState.snapshot().active()) {
                return;
            }
            if (FourthRoomClientState.snapshot().viewer().peekCards().isEmpty()) {
                if (client.player != null) {
                    client.player.displayClientMessage(Component.literal(SreI18n.tr("sre.auto.6b716f111348")), true);
                }
                return;
            }
            if (canOpenFourthRoomTableUi(client) || client.screen instanceof FourthRoomBattleScreen) {
                client.setScreen(new FourthRoomPeekDeckScreen(client.screen));
            } else if (client.player != null) {
                client.player.displayClientMessage(Component.literal(SreI18n.tr("sre.auto.65618b022b23")), true);
            }
        }
    }
}
