package io.wifi.starrailexpress.client.gui.screen.gamemode.draft;

import io.wifi.starrailexpress.api.RoleDisplayDisguise;
import io.wifi.starrailexpress.api.RoleTeam;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.gui.screen.WithParentScreenPauseScreen;
import io.wifi.starrailexpress.client.ui.SRETheme;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import org.agmas.noellesroles.client.NoellesrolesClient;
import org.agmas.noellesroles.client.screen.RoleIntroduceScreen;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.client.intro.IntroMarkup;
import org.agmas.noellesroles.utils.RoleUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public abstract class SpecialDraftScreen extends Screen {
    protected static final int PAD = 12;
    protected static final int GAP = 8;
    protected static final int BG_TOP = SRETheme.withAlpha(SRETheme.SCREEN_TOP, 0xF0);
    protected static final int BG_BOTTOM = SRETheme.withAlpha(SRETheme.SCREEN_BOTTOM, 0xF0);
    protected static final int PANEL_BG_TOP = SRETheme.withAlpha(SRETheme.SURFACE_TOP_SOFT, 0xD8);
    protected static final int PANEL_BG_BOTTOM = SRETheme.withAlpha(SRETheme.SURFACE_BOTTOM_ALT, 0xD8);
    protected static final int BORDER = SRETheme.BORDER;
    protected static final int GOLD = SRETheme.GOLD;
    protected static final int TEXT = SRETheme.TEXT;
    protected static final int MUTED = SRETheme.MUTED;
    protected static final int BLUE = SRETheme.BLUE;
    protected static final int GREEN = SRETheme.GREEN;
    protected static final int RED = SRETheme.RED;

    protected SpecialDraftScreen(Component title) {
        super(title);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
        g.fillGradient(0, 0, width, height, BG_TOP, BG_BOTTOM);
        g.fillGradient(0, 0, width, 34, 0xAA000000, 0x22000000);
    }

    protected void drawTitleBar(GuiGraphics g, Component titleText, Component rightStatus) {
        g.drawString(font, titleText, PAD, 10, GOLD, false);
        if (rightStatus != null) {
            g.drawString(font, rightStatus, width - PAD - font.width(rightStatus), 10, TEXT, false);
        }
        if (minecraft != null && minecraft.player != null && minecraft.player.hasEffect(ModEffects.VOICE_SILENCE)) {
            Component muted = Component.translatable("gui.sre.role_rotation.voice_muted");
            int rightWidth = rightStatus != null ? font.width(rightStatus) + 12 : 0;
            int mutedX = width - PAD - rightWidth - font.width(muted);
            if (mutedX > PAD + font.width(titleText) + 8) {
                g.drawString(font, muted, mutedX, 10, RED, false);
            }
        }
    }

    protected void drawPanel(GuiGraphics g, int x, int y, int w, int h) {
        g.fillGradient(x, y, x + w, y + h, PANEL_BG_TOP, PANEL_BG_BOTTOM);
        g.renderOutline(x, y, w, h, BORDER);
        g.fill(x + 1, y + 1, x + w - 1, y + 2, SRETheme.withAlpha(SRETheme.BRASS_BRIGHT, 0x33));
    }

    protected void drawButton(GuiGraphics g, int x, int y, int w, int h, Component label, boolean hover, boolean enabled) {
        int top = !enabled ? SRETheme.withAlpha(SRETheme.SURFACE_TOP_SOFT, 0x66)
                : (hover ? 0xFF3A2E12 : SRETheme.withAlpha(SRETheme.SURFACE_TOP_SOFT, 0xE0));
        int bottom = !enabled ? SRETheme.withAlpha(SRETheme.SURFACE_BOTTOM_ALT, 0x66)
                : (hover ? 0xFF112536 : SRETheme.withAlpha(SRETheme.SURFACE_BOTTOM_ALT, 0xE0));
        int outline = !enabled ? SRETheme.withAlpha(SRETheme.CARD_BORDER, 0x44) : (hover ? GOLD : BORDER);
        g.fillGradient(x, y, x + w, y + h, top, bottom);
        g.renderOutline(x, y, w, h, outline);
        g.drawCenteredString(font, label, x + w / 2, y + h / 2 - 4, enabled ? TEXT : MUTED);
    }

    protected void drawRoleDetailBox(GuiGraphics g, int x, int y, int w, int h, SRERole role) {
        g.fillGradient(x, y, x + w, y + h, SRETheme.withAlpha(SRETheme.SURFACE_TOP_SOFT, 0xB8),
                SRETheme.withAlpha(SRETheme.SURFACE_BOTTOM_ALT, 0xB8));
        g.renderOutline(x, y, w, h, SRETheme.CARD_BORDER);
        if (role == null) {
            return;
        }
        int innerX = x + PAD;
        int innerY = y + PAD;
        Component roleName = RoleUtils.getRoleName(role).copy()
                .withStyle(style -> style.withColor(getRoleDisplayColor(role)).withBold(true));
        Component team = getFactionName(role);
        g.drawString(font, roleName, innerX, innerY, TEXT, false);
        g.drawString(font, team, innerX + font.width(roleName) + 10, innerY, getFactionColor(role), false);

        int textY = innerY + 16;
        int wrapW = Math.max(80, w - PAD * 2);
        List<FormattedCharSequence> lines = font.split(IntroMarkup.readable(RoleUtils.getRoleSimpleDescription(role), role), wrapW);
        int visible = Math.max(1, (y + h - PAD - textY) / 11);
        for (int i = 0; i < visible && i < lines.size(); i++) {
            g.drawString(font, lines.get(i), innerX, textY + i * 11, 0xFFFFF4DC, false);
        }
    }

    protected void renderRoleTooltip(GuiGraphics g, SRERole role, int mouseX, int mouseY) {
        if (role == null)
            return;
        List<FormattedCharSequence> lines = new ArrayList<>();
        lines.add(RoleUtils.getRoleName(role).copy()
                .withStyle(style -> style.withBold(true).withColor(getRoleDisplayColor(role)))
                .getVisualOrderText());
        lines.addAll(font.split(IntroMarkup.readable(RoleUtils.getRoleSimpleDescription(role), role), 200));
        g.renderTooltip(font, lines, mouseX, mouseY);
    }

    /**
     * 由职业 id 取「界面上要展示的职业」。
     *
     * <p>各类轮抽界面（禁选 / 盲拍 / 传包 / 白象 / 双袋）里的职业卡都走这里，
     * 因此统一套用展示替身：迷航者完全按船长展示。
     */
    protected static SRERole getRoleByPath(String path) {
        if (path == null || path.isBlank())
            return null;
        ResourceLocation id = ResourceLocation.tryParse(path);
        if (id != null) {
            SRERole role = TMMRoles.ROLES.get(id);
            if (role != null)
                return RoleDisplayDisguise.display(role);
        }
        for (var entry : TMMRoles.ROLES.entrySet()) {
            if (entry.getKey().getPath().equals(path))
                return RoleDisplayDisguise.display(entry.getValue());
        }
        return null;
    }

    protected static int getFactionColor(SRERole role) {
        RoleTeam team = RoleTeam.of(role);
        return team != null ? team.color() : BLUE;
    }

    protected static int getRoleDisplayColor(SRERole role) {
        if (role.isNeutralForKiller())
            return 0xFFAA44CC;
        return role.getColor() | 0xFF000000;
    }

    protected static Component getFactionName(SRERole role) {
        RoleTeam team = RoleTeam.of(role);
        return team != null ? team.displayName() : Component.literal("Unknown").withStyle(ChatFormatting.GRAY);
    }

    protected String resolvePlayerName(UUID uuid) {
        if (minecraft != null && minecraft.getConnection() != null && uuid != null) {
            PlayerInfo info = minecraft.getConnection().getPlayerInfo(uuid);
            if (info != null) {
                return info.getProfile().getName();
            }
        }
        return uuid != null ? uuid.toString().substring(0, 8) : "?";
    }

    protected String trim(String value, int maxWidth) {
        return font.plainSubstrByWidth(value == null ? "" : value, Math.max(4, maxWidth));
    }

    protected static boolean inside(double mouseX, double mouseY, int x, int y, int w, int h) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    }

    protected void playClickSound() {
        if (minecraft != null) {
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        }
    }

    protected SRERole getInspectRole() {
        return null;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 256 && minecraft != null) {
            minecraft.setScreen(new WithParentScreenPauseScreen(this, true));
            return true;
        }
        if (NoellesrolesClient.roleIntroClientBind.matches(keyCode, scanCode) && minecraft != null) {
            SRERole role = getInspectRole();
            if (role != null) {
                minecraft.setScreen(new RoleIntroduceScreen(this, role));
            } else if (SREClient.areaComponent != null && SREClient.areaComponent.areasSettings != null) {
                minecraft.setScreen(new RoleIntroduceScreen(this, SREClient.areaComponent.areasSettings));
            }
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
