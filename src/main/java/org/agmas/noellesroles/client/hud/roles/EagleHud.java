package org.agmas.noellesroles.client.hud.roles;

import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.client.SREClient;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role_data.neutral.EagleRoleData;

/** 老鹰专属右下角 HUD：显示充能进度与技能解锁状态。 */
public final class EagleHud {
    private EagleHud() {
    }

    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.EAGLE_ID, (context, tickCounter) -> {
            if (SREClient.isPlayerSpectator()) {
                return;
            }
            var player = Minecraft.getInstance().player;
            if (player == null) {
                return;
            }
            var dataOpt = RoleData.getOptional(EagleRoleData.class, player);
            if (dataOpt.isEmpty()) {
                return;
            }
            EagleRoleData data = dataOpt.get();
            int x = context.guiWidth() - 180;
            int y = context.guiHeight() - 58;
            var font = Minecraft.getInstance().font;

            context.drawString(font, Component.translatable(data.unlocked
                    ? "hud.noellesroles.eagle.unlocked" : "hud.noellesroles.eagle.locked"),
                    x, y, data.unlocked ? 0xE2A23E : 0xAAAAAA, false);
            context.drawString(font, Component.translatable("hud.noellesroles.eagle.charge",
                    data.charge, data.requiredCharges), x, y + 12, 0xFFD9A0, false);

            int width = 120;
            int needed = Math.max(1, data.requiredCharges);
            int filled = (int) (width * Math.min(1.0F, Math.max(0, data.charge) / (float) needed));
            context.fill(x, y + 25, x + width, y + 31, 0x55301A);
            context.fill(x, y + 25, x + filled, y + 31, data.unlocked ? 0xE2A23E : 0xB97A32);

            if (data.flaming) {
                context.drawString(font, Component.translatable("hud.noellesroles.eagle.flaming"),
                        x, y + 36, 0xFF6A20, false);
            }
        });
    }
}
