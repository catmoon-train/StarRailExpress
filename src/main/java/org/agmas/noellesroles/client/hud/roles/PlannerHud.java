package org.agmas.noellesroles.client.hud.roles;

import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREPlayerTaskComponent;
import io.wifi.starrailexpress.cca.SREPlayerTaskComponent.Task;
import io.wifi.starrailexpress.cca.SREPlayerTaskComponent.TrainTask;
import io.wifi.starrailexpress.client.ui.SRETheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import org.agmas.noellesroles.client.hud.UnifiedSkillHud;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role_data.innocence.PlannerRoleData;

import java.util.Locale;

/**
 * 规划大师 HUD：显示被动「预知」的下一个任务种类与刷新倒计时。
 *
 * <p>
 * 位置压在 {@link UnifiedSkillHud} 的技能面板之上（{@code getExtraContentBottomY}），
 * 与默认统一技能 HUD 结合显示，不另行绘制技能冷却。
 * </p>
 */
public class PlannerHud {

    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.PLANNER_ID, (context, deltaTracker) -> {
            Minecraft client = Minecraft.getInstance();
            LocalPlayer player = client.player;
            if (player == null) {
                return;
            }
            PlannerRoleData data = RoleData.getNullable(PlannerRoleData.class, player);
            if (data == null) {
                return;
            }
            Font font = client.font;
            int x = client.getWindow().getGuiScaledWidth() - 10;
            int lineStep = font.lineHeight + 1;
            int bottomY = UnifiedSkillHud.getExtraContentBottomY(
                    client.getWindow().getGuiScaledHeight(), font.lineHeight);

            Component previewText;
            Task preview = PlannerRoleData.previewTaskOf(data);
            if (preview != null) {
                previewText = Component.translatable("hud.noellesroles.planner.preview",
                        taskDisplayName(preview));
            } else {
                previewText = Component.translatable("hud.noellesroles.planner.preview_none");
            }
            context.drawString(font, previewText, x - font.width(previewText), bottomY, SRETheme.GOLD);

            int seconds = Math.max(0, data.previewRemainingTicks) / 20;
            String clock = String.format("%02d:%02d", seconds / 60, seconds % 60);
            Component timerText = Component.translatable("hud.noellesroles.planner.timer", clock);
            context.drawString(font, timerText, x - font.width(timerText), bottomY - lineStep, 0xAAAAAA);
        });
    }

    /** 把任务种类映射成任务栏里同样的显示名（{@code task.<name>}）。 */
    private static Component taskDisplayName(Task task) {
        TrainTask fresh = SREPlayerTaskComponent.createFreshTask(task);
        if (fresh != null) {
            return SREPlayerTaskComponent.getTaskDisplayComponent(fresh);
        }
        return Component.translatable("task." + task.name().toLowerCase(Locale.ROOT));
    }
}
