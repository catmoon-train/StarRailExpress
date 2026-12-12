package org.agmas.noellesroles.client.hud.roles;

import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.utils.client.betterrender.FakeGuiGraphics;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.agmas.noellesroles.client.DirectorClientScreens;
import org.agmas.noellesroles.client.NoellesrolesClient;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import org.agmas.noellesroles.game.roles.neutral.director.DirectorScreenManager;
import org.agmas.noellesroles.game.roles.neutral.director.DirectorWeaponType;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role_data.neutral.DirectorRoleData;

import java.util.ArrayList;
import java.util.List;

/**
 * 导演专属 HUD：展示三技能独立状态与切换提示、已选主演、场上银幕数、预演名单与开幕倒计时。
 */
public final class DirectorHud {

    private static final String[] SKILL_KEYS = { "conceive", "rehearse", "opening" };

    private DirectorHud() {
    }

    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.DIRECTOR_ID, (context, tickCounter) -> {
            Minecraft client = Minecraft.getInstance();
            if (client.player == null || client.options.hideGui || SREClient.isPlayerSpectator()) {
                return;
            }
            if (!SREClient.isRole(ModRoles.DIRECTOR)) {
                return;
            }
            renderHud(context, client);
        });
    }

    private static void renderHud(FakeGuiGraphics context, Minecraft client) {
        DirectorRoleData data = RoleData.getNullable(DirectorRoleData.class, client.player);
        SREAbilityPlayerComponent ability = SREAbilityPlayerComponent.KEY.get(client.player);
        Font font = client.font;

        List<Line> lines = new ArrayList<>();
        // 1. 头部信息：主演 + 银幕 + 开幕状态
        Component actorComp = (data != null && data.selectedActorName != null && !data.selectedActorName.isEmpty())
                ? Component.literal(data.selectedActorName)
                : Component.translatable("hud.noellesroles.director.actor_none");
        int screenCount = DirectorClientScreens.getScreens().size();
        lines.add(new Line(Component.translatable("hud.noellesroles.director.actor_and_screens",
                actorComp, screenCount, DirectorScreenManager.MAX_SCREENS), SRETheme.TEXT, false));

        if (data != null) {
            int required = Math.max(1, data.requiredFilmCount);
            if (data.rehearsalList.isEmpty()) {
                lines.add(new Line(Component.translatable("hud.noellesroles.director.rehearsal_empty",
                        0, required), SRETheme.MUTED, false));
            } else {
                MutableComponent listComp = Component.empty();
                for (int i = 0; i < data.rehearsalList.size(); i++) {
                    if (i > 0) {
                        listComp.append(Component.literal(" → "));
                    }
                    DirectorWeaponType w = data.rehearsalList.get(i);
                    listComp.append(w.displayName());
                }
                lines.add(new Line(Component.translatable("hud.noellesroles.director.rehearsal_list",
                        data.rehearsalList.size(), required, listComp), SRETheme.GOLD, false));
            }

            if (data.openingActive) {
                if (data.openingPaused) {
                    lines.add(new Line(Component.translatable("hud.noellesroles.director.opening_paused",
                            data.currentActIndex, Math.max(1, data.rehearsalList.size())), 0xFFFFAA44, false));
                } else {
                    int sec = (Math.max(0, data.remainingOpeningTicks) + 19) / 20;
                    String timeStr = String.format("%d:%02d", sec / 60, sec % 60);
                    lines.add(new Line(Component.translatable("hud.noellesroles.director.opening_timer",
                            timeStr, data.currentActIndex, Math.max(1, data.rehearsalList.size())),
                            0xFFFF6677, false));
                }
            }
        }

        // 2. 切换技能按键提示
        lines.add(new Line(Component.translatable("hud.noellesroles.director.toggle_skill",
                NoellesrolesClient.nextAbilityBind.getTranslatedKeyMessage()), SRETheme.MUTED, false));

        // 3. 三个技能状态
        int selected = ability.getSelectedSkill();
        long nowGameTicks = GameUtils.getTicksFromGameStart(client.player.level());
        for (int i = 0; i < SKILL_KEYS.length; i++) {
            String key = SKILL_KEYS[i];
            boolean active = i == selected;
            Component skillName = Component.translatable("skill.noellesroles.director." + key);
            Component status = buildSkillStatus(ability, data, key, nowGameTicks);
            int color = buildSkillColor(ability, data, key, nowGameTicks);
            MutableComponent row = Component.empty()
                    .append(skillName)
                    .append(Component.literal(" · "))
                    .append(status);
            lines.add(new Line(row, active ? SRETheme.GOLD : color, active));
        }

        int maxWidth = 0;
        for (Line line : lines) {
            maxWidth = Math.max(maxWidth, font.width(line.text));
        }
        int padX = 7;
        int padY = 5;
        int rowH = font.lineHeight + 3;
        int boxW = maxWidth + padX * 2 + 10;
        int boxH = padY * 2 + lines.size() * rowH - 2;
        int right = context.guiWidth() - 8;
        int bottom = context.guiHeight() - 10;
        int x0 = right - boxW;
        int y0 = bottom - boxH;

        context.fill(x0, y0, right, bottom, 0xB0141016);
        int borderColor = 0xFFC83E4D;
        context.fill(x0, y0, right, y0 + 1, borderColor);
        context.fill(x0, bottom - 1, right, bottom, borderColor);
        context.fill(x0, y0, x0 + 1, bottom, borderColor);
        context.fill(right - 1, y0, right, bottom, borderColor);

        int curY = y0 + padY;
        for (Line line : lines) {
            int tw = font.width(line.text);
            int tx = right - padX - tw - (line.selected ? 6 : 0);
            if (line.selected) {
                context.fill(right - padX - 3, curY + 1, right - padX, curY + font.lineHeight - 1, SRETheme.GOLD);
            }
            context.drawString(font, line.text, tx, curY, line.color, true);
            curY += rowH;
        }
    }

    private static Component buildSkillStatus(SREAbilityPlayerComponent ability, DirectorRoleData data,
            String key, long nowGameTicks) {
        int cd = findCooldown(ability, key);
        if ("conceive".equals(key)) {
            if (data != null && data.isConceiveActive(nowGameTicks)) {
                int sec = (int) ((data.conceiveUntilTick - nowGameTicks + 19) / 20);
                return Component.translatable("hud.noellesroles.director.status.conceive_active", sec);
            }
            if (cd > 0) {
                return Component.translatable("hud.noellesroles.director.status.cooldown", (cd + 19) / 20);
            }
            return Component.translatable("hud.noellesroles.director.status.ready");
        }
        if ("rehearse".equals(key)) {
            if (data != null && data.openingUsed) {
                return Component.translatable("hud.noellesroles.director.status.locked");
            }
            return Component.translatable("hud.noellesroles.director.status.rehearse_hint");
        }
        // opening
        if (data != null && data.openingActive) {
            return Component.translatable("hud.noellesroles.director.status.opening_active");
        }
        if (data != null && data.openingUsed) {
            return Component.translatable("hud.noellesroles.director.status.used");
        }
        if (data != null && data.selectedActorUuid != null
                && data.rehearsalList.size() >= Math.max(1, data.requiredFilmCount)) {
            return Component.translatable("hud.noellesroles.director.status.ready");
        }
        return Component.translatable("hud.noellesroles.director.status.need_setup");
    }

    private static int buildSkillColor(SREAbilityPlayerComponent ability, DirectorRoleData data,
            String key, long nowGameTicks) {
        int cd = findCooldown(ability, key);
        if ("conceive".equals(key)) {
            if (data != null && data.isConceiveActive(nowGameTicks)) {
                return 0xFF64E8FF;
            }
            return cd > 0 ? SRETheme.RED : SRETheme.GREEN;
        }
        if ("rehearse".equals(key)) {
            return (data != null && data.openingUsed) ? SRETheme.MUTED : SRETheme.TEXT;
        }
        if (data != null && data.openingUsed) {
            return data.openingActive ? 0xFFFF8899 : SRETheme.MUTED;
        }
        if (data != null && data.selectedActorUuid != null
                && data.rehearsalList.size() >= Math.max(1, data.requiredFilmCount)) {
            return SRETheme.GREEN;
        }
        return SRETheme.MUTED;
    }

    private static int findCooldown(SREAbilityPlayerComponent ability, String key) {
        for (RoleSkill.Definition def : RoleSkill.getDefinitions(ModRoles.DIRECTOR)) {
            if (def.id().getPath().endsWith(key)) {
                return ability.getSkillState(def.id()).cooldown;
            }
        }
        return 0;
    }

    private record Line(Component text, int color, boolean selected) {
    }
}
