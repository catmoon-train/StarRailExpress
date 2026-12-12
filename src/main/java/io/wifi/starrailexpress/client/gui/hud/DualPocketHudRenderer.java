package io.wifi.starrailexpress.client.gui.hud;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.content.vote.client.DualPocketClientCache;
import io.wifi.starrailexpress.network.packet.DualPocketSyncS2CPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.utils.RoleUtils;

public final class DualPocketHudRenderer {

    private DualPocketHudRenderer() {
    }

    public static void render(Minecraft client, Font font, GuiGraphics g) {
        if (client == null || client.screen != null || !DualPocketClientCache.isAvailable())
            return;
        DualPocketSyncS2CPacket state = DualPocketClientCache.getState();
        if (state == null)
            return;

        SRERole backup = resolveRole(state.secondaryRoleId());
        Component backupName = backup != null
                ? RoleUtils.getRoleName(backup).copy().withStyle(s -> s.withColor(backup.getColor() | 0xFF000000))
                : Component.literal(state.secondaryRoleId());
        String keyName = SREClient.dualPocketKeybind != null
                ? SREClient.dualPocketKeybind.getTranslatedKeyMessage().getString()
                : "V";
        int seconds = Math.max(0, state.remainingTicks() / 20);
        Component tip = Component.translatable("hud.sre.dual_pocket.prompt", backupName, keyName, seconds)
                .withStyle(ChatFormatting.GOLD);
        int x = g.guiWidth() / 2;
        g.drawCenteredString(font, tip, x, 10, 0xFFFFD166);
    }

    private static SRERole resolveRole(String path) {
        if (path == null || path.isBlank())
            return null;
        ResourceLocation id = ResourceLocation.tryParse(path);
        return id != null ? TMMRoles.ROLES.get(id) : null;
    }
}
