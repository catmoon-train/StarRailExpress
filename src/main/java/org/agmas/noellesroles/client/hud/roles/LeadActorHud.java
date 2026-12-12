package org.agmas.noellesroles.client.hud.roles;

import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.utils.client.betterrender.FakeGuiGraphics;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import org.agmas.noellesroles.client.hud.UnifiedSkillHud;
import org.agmas.noellesroles.game.roles.neutral.director.DirectorWeaponType;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role_data.neutral.LeadActorRoleData;

import java.util.ArrayList;
import java.util.List;

/**
 * 主演独特 HUD：显示当前演绎武器、演绎间隔倒计时（"下一次演绎将在 x 秒后分配"）与演绎进度。
 */
public final class LeadActorHud {

    private LeadActorHud() {
    }

    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.LEAD_ACTOR_ID, (context, tickCounter) -> {
            Minecraft client = Minecraft.getInstance();
            if (client.player == null || client.options.hideGui || SREClient.isPlayerSpectator()) {
                return;
            }
            if (!SREClient.isRole(ModRoles.LEAD_ACTOR)) {
                return;
            }
            LeadActorRoleData data = RoleData.getNullable(LeadActorRoleData.class, client.player);
            if (data == null) {
                return;
            }

            Font font = client.font;
            List<Line> lines = new ArrayList<>();

            // 1. 当前需要演绎的内容
            DirectorWeaponType weapon = data.getCurrentWeapon();
            if (data.intervalTicks > 0 || weapon == null) {
                lines.add(new Line(Component.translatable("hud.noellesroles.lead_actor.current_waiting"),
                        SRETheme.MUTED));
            } else {
                lines.add(new Line(Component.translatable("hud.noellesroles.lead_actor.current_weapon",
                        weapon.displayName()), SRETheme.GOLD));
            }

            // 2. 演绎间隔时间："下一次演绎将在 x 秒后分配"
            if (data.intervalTicks > 0) {
                int sec = (data.intervalTicks + 19) / 20;
                lines.add(new Line(Component.translatable("hud.noellesroles.lead_actor.next_interval", sec),
                        0xFF66E0FF));
            } else {
                lines.add(new Line(Component.translatable("hud.noellesroles.lead_actor.interval_ready"),
                        SRETheme.GREEN));
            }

            // 3. 演绎进度 + 开幕时刻剩余倒计时
            lines.add(new Line(Component.translatable("hud.noellesroles.lead_actor.progress",
                    data.completedCount, Math.max(1, data.totalCount)), SRETheme.TEXT));

            if (data.pausedForDesperado) {
                lines.add(new Line(Component.translatable("hud.noellesroles.lead_actor.paused"),
                        0xFFFFAA44));
            } else if (data.remainingOpeningTicks > 0) {
                int sec = (data.remainingOpeningTicks + 19) / 20;
                String timeStr = String.format("%d:%02d", sec / 60, sec % 60);
                lines.add(new Line(Component.translatable("hud.noellesroles.lead_actor.time_left", timeStr),
                        0xFFFF7788));
            }

            int maxWidth = 0;
            for (Line l : lines) {
                maxWidth = Math.max(maxWidth, font.width(l.text));
            }
            int padX = 7;
            int padY = 5;
            int rowH = font.lineHeight + 3;
            int boxW = maxWidth + padX * 2;
            int boxH = padY * 2 + lines.size() * rowH - 2;
            int right = context.guiWidth() - 8;
            int bottom = UnifiedSkillHud.getExtraContentBottomY(context.guiHeight(), font.lineHeight)
                    + font.lineHeight - 2;
            int x0 = right - boxW;
            int y0 = bottom - boxH;

            context.fill(x0, y0, right, bottom, 0xB0101820);
            int borderColor = 0xFF2FA4B8;
            context.fill(x0, y0, right, y0 + 1, borderColor);
            context.fill(x0, bottom - 1, right, bottom, borderColor);
            context.fill(x0, y0, x0 + 1, bottom, borderColor);
            context.fill(right - 1, y0, right, bottom, borderColor);

            int curY = y0 + padY;
            for (Line l : lines) {
                int tx = right - padX - font.width(l.text);
                context.drawString(font, l.text, tx, curY, l.color, true);
                curY += rowH;
            }
        });
    }

    private record Line(Component text, int color) {
    }
}
