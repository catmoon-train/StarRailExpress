package org.agmas.noellesroles.client.hud.roles;

import io.wifi.starrailexpress.api.data.RoleData;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.CommonColors;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import org.agmas.noellesroles.game.roles.killer.serial_killer.SerialKillerRole;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role_data.killer.SerialKillerRoleData;

/**
 * 连环杀手 HUD：右下角显示当前本能透视目标（头像 + 名字），尚未锁定时显示等待提示。
 */
public abstract class SerialKillerHud {

    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.SERIAL_KILLER_ID, (context, tickCounter) -> {
            Minecraft client = Minecraft.getInstance();
            final Font renderer = client.font;
            final LocalPlayer player = client.player;
            if (player == null) {
                return;
            }
            SerialKillerRoleData component = RoleData.getNullable(SerialKillerRoleData.class, player);

            context.pose().pushPose();

            int screenWidth = context.guiWidth();
            int screenHeight = context.guiHeight();
            int yOffset = screenHeight - 28; // 右下角
            int xOffset = screenWidth - 180; // 距离右边缘

            if (component != null && component.target != null) {
                var info = player.connection.getPlayerInfo(component.target);
                if (info != null) {
                    // 显示目标头像
                    context.drawPlayerFace(info.getSkin().texture(), xOffset, yOffset, 12);
                    Component targetText = Component.translatable("hud.serial_killer.target",
                            info.getProfile().getName()).withStyle(ChatFormatting.GOLD);
                    context.drawString(renderer, targetText, xOffset + 16, yOffset + 2,
                            SerialKillerRole.TARGET_COLOR);
                }
            } else {
                Component waitingText = Component.translatable("hud.serial_killer.no_target")
                        .withStyle(ChatFormatting.GRAY);
                context.drawString(renderer, waitingText, xOffset, yOffset, CommonColors.GRAY);
            }

            context.pose().popPose();
        });
    }
}
