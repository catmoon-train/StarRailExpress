package org.agmas.noellesroles.client.rolescreen;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen;
import io.wifi.starrailexpress.client.gui.screen.ingame.RoleScreenHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.client.widget.DirectorPlayerWidget;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role_data.neutral.DirectorRoleData;

import java.awt.Point;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 导演背包选人扩展：排除不可被随机的职业，允许未开幕前选择/更改主演。
 */
public final class DirectorRoleScreenExtension extends PlayerListRoleScreenExtension<PlayerInfo> {

    public DirectorRoleScreenExtension() {
    }

    @Override
    protected RoleScreenHelper<PlayerInfo> createHelper(LocalPlayer player) {
        RoleScreenHelper<PlayerInfo> h = new RoleScreenHelper<>(
                player,
                ModRoles.DIRECTOR,
                this::createWidget,
                TEXT_PROVIDER,
                this::drawHint,
                this::getEligiblePlayers);
        h.setNameExtractor(info -> info.getProfile().getName());
        return h;
    }

    private DirectorPlayerWidget createWidget(LimitedInventoryScreen screen, int x, int y,
            PlayerInfo info, int index) {
        DirectorPlayerWidget widget = new DirectorPlayerWidget(screen, x, y, info);
        screen.addRoleWidget(widget);
        return widget;
    }

    private void drawHint(GuiGraphics context, Point point) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) {
            return;
        }
        DirectorRoleData data = RoleData.getNullable(DirectorRoleData.class, client.player);
        Component text = (data != null && data.openingUsed)
                ? Component.translatable("hud.noellesroles.director.selection_locked")
                : Component.translatable("hud.noellesroles.director.player_selection");
        int width = client.font.width(text);
        context.drawString(client.font, text, point.x - width / 2, point.y + 40, ModRoles.DIRECTOR.color());
    }

    private List<PlayerInfo> getEligiblePlayers() {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || client.player == null || client.getConnection() == null) {
            return List.of();
        }
        DirectorRoleData data = RoleData.getNullable(DirectorRoleData.class, client.player);
        UUID selfId = client.player.getUUID();

        return client.getConnection().getListedOnlinePlayers().stream()
                .filter(info -> {
                    UUID targetId = info.getProfile().getId();
                    if (targetId.equals(selfId)) {
                        return false;
                    }
                    if (data != null && data.excludedActorUuids.contains(targetId)) {
                        return false;
                    }
                    if (SREClient.gameComponent != null) {
                        SRERole visibleRole = SREClient.gameComponent.getRole(targetId);
                        if (visibleRole != null && !visibleRole.canBeRandomedDefination()) {
                            return false;
                        }
                    }
                    return true;
                })
                .collect(Collectors.toList());
    }
}
