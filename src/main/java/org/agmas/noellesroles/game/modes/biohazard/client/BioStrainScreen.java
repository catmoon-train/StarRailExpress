package org.agmas.noellesroles.game.modes.biohazard.client;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.game.modes.biohazard.BioStrain;
import org.agmas.noellesroles.game.modes.biohazard.BiohazardRules;
import org.agmas.noellesroles.game.modes.biohazard.network.BiohazardPayloads;
import org.lwjgl.glfw.GLFW;

import java.util.List;

@Environment(EnvType.CLIENT)
public final class BioStrainScreen extends Screen {
    private static final String PREFIX = "biohazard.strain.";
    private static final int PANEL_H = 222;
    private static final int BODY_Y = 44;
    private static final int ROW_H = 26;
    private static final int GAP = 3;
    private static final int BODY_H = 5 * ROW_H + 4 * GAP;
    private static final int BUTTON_Y = BODY_Y + BODY_H + 6;
    private static final int BUTTON_H = 22;
    private static final int GOLD = 0xFFEBCB8B;
    private static final int CYAN = 0xFF88C0D0;
    private static final int TEXT = 0xFFE5E9F0;
    private static final int MUTED = 0xFFAAB4C0;

    private final List<BioStrain> strains;
    private final int players;
    private final int initialSeconds;
    private BioStrain selected;
    private boolean submitted;
    private int left, top, panelW, listW;
    private float scale;

    public BioStrainScreen(boolean mother, int players) {
        super(Component.translatable(PREFIX + (mother ? "mother" : "infected")));
        this.players = players;
        strains = BioStrain.pool(mother);
        selected = strains.get(0);
        initialSeconds = Math.max(1, BiohazardClientState.strainSeconds());
    }

    @Override
    protected void init() {
        // 优先收窄面板，只有最小布局也放不下时才同步缩放绘制和鼠标坐标。
        panelW = Mth.clamp(width - 12, 304, 448);
        listW = (panelW - 16) / 3;
        scale = Math.min(1.0F, Math.min(width / (panelW + 8.0F), height / (PANEL_H + 8.0F)));
        left = Math.round((width - panelW * scale) / 2);
        top = Math.round((height - PANEL_H * scale) / 2);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void tick() {
        if (minecraft != null && minecraft.screen == this && BiohazardClientState.strainSeconds() <= 0) {
            onClose();
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        int seconds = Math.max(0, BiohazardClientState.strainSeconds());
        int protection = BiohazardClientState.transformationTicks();
        int timerColor = protection > 0 ? 0xFF79EDB6 : 0xFFFF9C78;
        double mx = (mouseX - left) / scale;
        double my = (mouseY - top) / scale;
        g.fill(0, 0, width, height, 0x88090C10);
        g.pose().pushPose();
        g.pose().translate(left, top, 0);
        g.pose().scale(scale, scale, 1);
        g.fill(0, 0, panelW, PANEL_H, 0xEE0D121A);
        g.renderOutline(0, 0, panelW, PANEL_H, 0xFF394557);
        label(g, title, 8, 8, panelW - 16, GOLD, true);
        Component timer = protection > 0 ? Component.translatable(PREFIX + "protected", Math.ceilDiv(protection, 20), seconds)
                : Component.translatable(PREFIX + "timeout", seconds);
        label(g, timer, 8, 22, panelW - 16, timerColor, true);
        float remaining = protection > 0 ? protection / (float) BiohazardRules.INFECTION_COCOON_TICKS : seconds / (float) initialSeconds;
        int progress = Math.round((panelW - 16) * Math.min(1.0F, remaining));
        g.fill(8, 35, panelW - 8, 38, 0xFF303B4C);
        g.fill(8, 35, 8 + progress, 38, timerColor);

        int hovered = submitted ? -1 : rowAt(mx, my);
        for (int i = 0; i < strains.size(); i++) {
            BioStrain strain = strains.get(i);
            int y = BODY_Y + i * (ROW_H + GAP);
            boolean chosen = strain == selected;
            int accent = strain.color;
            g.fill(8, y, 8 + listW, y + ROW_H, chosen ? 0xFF293447 : hovered == i ? 0xFF222A38 : 0xFF161C26);
            g.renderOutline(8, y, listW, ROW_H, hovered == i ? 0xFFFFFFFF : chosen ? accent : 0xFF303B4C);
            g.fill(9, y + 1, 12, y + ROW_H - 1, accent);
            g.drawString(font, "[" + (i + 1) + "]", 16, y + 9, chosen ? accent : MUTED, true);
            label(g, Component.translatable(strain.key() + ".name"), 36, y + 9, listW - 34,
                    chosen ? accent : TEXT, false);
        }
        renderDetails(g);

        boolean hover = !submitted && overConfirm(mx, my);
        int buttonX = panelW - 8 - listW;
        int color = submitted ? MUTED : GOLD;
        label(g, Component.translatable(PREFIX + "hint"), 8, BUTTON_Y + 7, buttonX - 16, MUTED, false);
        g.fill(buttonX, BUTTON_Y, panelW - 8, BUTTON_Y + BUTTON_H, hover ? 0xFF333746 : 0xFF161C26);
        g.renderOutline(buttonX, BUTTON_Y, listW, BUTTON_H, hover ? 0xFFFFFFFF : color);
        label(g, Component.translatable(PREFIX + "confirm"), buttonX + 4, BUTTON_Y + 7, listW - 8, color, true);
        g.pose().popPose();
    }

    private void renderDetails(GuiGraphics g) {
        int x = 8 + listW + 6;
        int w = panelW - 8 - x;
        g.fill(x, BODY_Y, x + w, BODY_Y + BODY_H, 0xFF141820);
        g.renderOutline(x, BODY_Y, w, BODY_H, selected.color);
        g.fill(x + 1, BODY_Y + 1, x + w - 1, BODY_Y + 4, selected.color);
        x += 8;
        w -= 16;
        label(g, Component.translatable(selected.key() + ".name"), x, BODY_Y + 10, w, selected.color, true);
        Component stats = Component.translatable(PREFIX + "stats", selected.baseHp(players, false),
                selected.damage(false) + "/" + selected.damage(true), selected.clawTicks / 20.0F);
        label(g, stats, x, BODY_Y + 25, w, TEXT, true);
        g.fill(x, BODY_Y + 39, x + w, BODY_Y + 40, 0xFF303B4C);

        // 两段说明共用剩余高度，按实际换行数排版，长译文不挤占确认区。
        List<FormattedCharSequence> passive = font.split(Component.translatable(selected.key() + ".passive"), w);
        List<FormattedCharSequence> active = font.split(Component.translatable(selected.key() + ".active"), w);
        int lineH = font.lineHeight + 1;
        int textH = 32 + (passive.size() + active.size()) * lineH;
        float fit = Math.min(1.0F, (BODY_H - 52.0F) / textH);
        g.pose().pushPose();
        g.pose().translate(x, BODY_Y + 46, 0);
        g.pose().scale(fit, fit, 1);
        label(g, Component.translatable(PREFIX + "passive"), 0, 0, w, CYAN, false);
        int y = 12;
        for (FormattedCharSequence line : passive) {
            g.drawString(font, line, 0, y, TEXT, false);
            y += lineH;
        }
        y += 8;
        label(g, Component.translatable(PREFIX + "active", selected.cooldownSeconds), 0, y, w, GOLD, false);
        y += 12;
        for (FormattedCharSequence line : active) {
            g.drawString(font, line, 0, y, TEXT, false);
            y += lineH;
        }
        g.pose().popPose();
    }

    private void label(GuiGraphics g, Component text, int x, int y, int width, int color, boolean centered) {
        int length = font.width(text);
        float fit = length > width ? width / (float) length : 1.0F;
        if (centered) x += (width - Math.round(length * fit)) / 2;
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(fit, fit, 1);
        g.drawString(font, text, 0, 0, color, true);
        g.pose().popPose();
    }

    private int rowAt(double x, double y) {
        if (x < 8 || x >= 8 + listW || y < BODY_Y || y >= BODY_Y + BODY_H) return -1;
        int offset = (int) y - BODY_Y;
        return offset % (ROW_H + GAP) < ROW_H ? offset / (ROW_H + GAP) : -1;
    }

    private boolean overConfirm(double x, double y) {
        return x >= panelW - 8 - listW && x < panelW - 8 && y >= BUTTON_Y && y < BUTTON_Y + BUTTON_H;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            double x = (mouseX - left) / scale;
            double y = (mouseY - top) / scale;
            int row = rowAt(x, y);
            if (row >= 0) {
                select(row);
                return true;
            }
            if (overConfirm(x, y)) {
                confirm();
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode >= GLFW.GLFW_KEY_1 && keyCode <= GLFW.GLFW_KEY_5) {
            select(keyCode - GLFW.GLFW_KEY_1);
            return true;
        }
        if (keyCode >= GLFW.GLFW_KEY_KP_1 && keyCode <= GLFW.GLFW_KEY_KP_5) {
            select(keyCode - GLFW.GLFW_KEY_KP_1);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            confirm();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void select(int index) {
        if (submitted || selected == strains.get(index)) return;
        selected = strains.get(index);
        if (minecraft != null && minecraft.player != null) {
            minecraft.player.playSound(SoundEvents.UI_BUTTON_CLICK.value(), 0.28F, 1.35F);
        }
    }

    private void confirm() {
        if (!BiohazardClientState.isActive() || submitted || minecraft == null || minecraft.screen != this || BiohazardClientState.strainSeconds() <= 0) return;
        // 保持锁定直到服务端同步结束，避免旧的倒计时触发重复开屏或重复提交。
        submitted = true;
        ClientPlayNetworking.send(new BiohazardPayloads.PickStrain((byte) selected.ordinal()));
    }
}
