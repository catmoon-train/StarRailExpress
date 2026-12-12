package org.agmas.noellesroles.client.hud.roles;

import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.client.SREClient;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import org.agmas.noellesroles.client.hud.UnifiedSkillHud;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role_data.neutral.Agent47RoleData;

/**
 * 代号47 HUD：在默认技能 HUD 上方显示目标进度与目标分布。
 */
public final class Agent47Hud {
    private Agent47Hud() {
    }

    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.AGENT47_ID, (context, tickCounter) -> {
            if (SREClient.isPlayerSpectator()) {
                return;
            }
            Minecraft mc = Minecraft.getInstance();
            var player = mc.player;
            if (player == null) {
                return;
            }
            Agent47RoleData data = RoleData.getNullable(Agent47RoleData.class, player);
            if (data == null) {
                return;
            }

            int rightX = context.guiWidth() - 10;
            int lineH = mc.font.lineHeight;
            int bottomY = UnifiedSkillHud.getExtraContentBottomY(context.guiHeight(), lineH);

            Component bottomLine;
            int bottomColor;
            int topColor;
            if (data.hasMetKillGoal()) {
                bottomLine = Component.translatable("hud.noellesroles.agent47.sleep_to_win");
                bottomColor = 0xFFD54F;
                topColor = 0x66BB6A;
            } else {
                bottomLine = Component.translatable("hud.noellesroles.agent47.target_breakdown",
                        Integer.toString(data.explicitTargets.size()),
                        Integer.toString(data.hiddenTargets.size()));
                bottomColor = 0xCCCCCC;
                topColor = 0xE55353;
            }

            Component topLine = Component.translatable("hud.noellesroles.agent47.progress",
                    Integer.toString(data.killedTargets),
                    Integer.toString(data.requiredKills));

            context.drawString(mc.font, bottomLine, rightX - mc.font.width(bottomLine), bottomY, bottomColor);
            context.drawString(mc.font, topLine, rightX - mc.font.width(topLine), bottomY - lineH - 2, topColor);
        });
    }
}
