package org.agmas.noellesroles.client.rolescreen;

import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen;
import io.wifi.starrailexpress.client.gui.screen.ingame.RoleInventoryScreenExtension;
import io.wifi.starrailexpress.client.gui.widget.SreButton;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.content.item.RivalDuelWeaponItem;
import org.agmas.noellesroles.content.item.RivalDuelWeaponItem.Kind;
import org.agmas.noellesroles.packet.RivalWeaponSelectC2SPacket;
import org.agmas.noellesroles.role_data.neutral.RivalBladesRoleData;

import java.util.EnumMap;

/** 背包内的决斗武器选择，当前项以服务端同步的物品为准。 */
public final class RivalWeaponScreenExtension implements RoleInventoryScreenExtension {
    private final EnumMap<Kind, Button> buttons = new EnumMap<>(Kind.class);

    @Override
    public void onInventoryScreenInitTail(LimitedInventoryScreen screen) {
        buttons.clear();
        for (Kind kind : Kind.values()) {
            int index = kind.ordinal();
            int x = screen.width / 2 - 100 + index % 2 * 101;
            int y = screen.height / 2 + 22 + index / 2 * 20;
            String key = kind.item().getDescriptionId();
            Button button = SreButton.create(Component.translatable(key), b -> {
                if (ClientPlayNetworking.canSend(RivalWeaponSelectC2SPacket.ID)) {
                    ClientPlayNetworking.send(new RivalWeaponSelectC2SPacket(index));
                }
            }).bounds(x, y, 99, 18).build();
            button.setTooltip(Tooltip.create(Component.translatable(key + (kind == Kind.LONGBLADE
                    ? ".tooltip.combo" : ".tooltip"))));
            button.visible = false;
            buttons.put(kind, screen.addRoleWidget(button));
        }
    }

    @Override
    public void onInventoryScreenRender(LimitedInventoryScreen screen, GuiGraphics graphics, int mouseX, int mouseY,
            float delta) {
        var data = RoleData.getNullable(RivalBladesRoleData.class, screen.player);
        Kind equipped = null;
        if (!screen.isMenuOpen && SREClient.isPlayerAliveAndInSurvival() && data != null
                && data.phase == RivalBladesRoleData.Phase.DUELING && data.rivalUuid != null && !data.tournamentCandidate) {
            var inventory = screen.player.getInventory();
            for (int i = 0; i < inventory.getContainerSize(); i++) {
                var stack = inventory.getItem(i);
                if (RivalDuelWeaponItem.isAwakenedDuelWeapon(stack)) {
                    equipped = RivalDuelWeaponItem.kindOf(stack);
                    break;
                }
            }
        }
        for (var entry : buttons.entrySet()) {
            Button button = entry.getValue();
            button.visible = equipped != null;
            button.active = button.visible && equipped != entry.getKey() && !data.inClash && !screen.player.isUsingItem();
        }
    }
}
