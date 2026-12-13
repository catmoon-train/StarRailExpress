package org.agmas.noellesroles.client.hud.roles;

import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.utils.client.betterrender.FakeGuiGraphics;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import org.agmas.noellesroles.client.hud.UnifiedSkillHud;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role_data.neutral.CockroachRoleData;

/** 南方大蟑螂附身期间的移动提示。 */
public final class SouthernCockroachHud {
    private SouthernCockroachHud() {
    }

    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.SOUTHERN_COCKROACH.identifier(),
                (graphics, delta) -> render(graphics));
    }

    private static void render(FakeGuiGraphics graphics) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.player.isSpectator() || client.options.hideGui || client.screen != null) return;
        CockroachRoleData data = RoleData.getNullable(CockroachRoleData.class, client.player);
        if (data == null || !data.crawling()) return;

        int right = graphics.guiWidth() - 10;
        int bottom = UnifiedSkillHud.getExtraContentBottomY(graphics.guiHeight(), client.font.lineHeight);
        Component state = Component.translatable("hud.noellesroles.cockroach.attached", data.remainingSeconds());
        var keys = client.options;
        Component controls = Component.translatable("hud.noellesroles.cockroach.controls",
                keys.keyLeft.getTranslatedKeyMessage(), keys.keyRight.getTranslatedKeyMessage(),
                keys.keyUp.getTranslatedKeyMessage(), keys.keyDown.getTranslatedKeyMessage());
        graphics.drawString(client.font, state, right - client.font.width(state), bottom, 0xFFE0A15B, true);
        graphics.drawString(client.font, controls, right - client.font.width(controls),
                bottom - client.font.lineHeight - 2, 0xFFFFFFFF, true);
    }
}
