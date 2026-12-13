package org.agmas.noellesroles.client.rolescreen;

import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen;
import io.wifi.starrailexpress.client.gui.screen.ingame.RoleInventoryScreenExtension;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import io.wifi.starrailexpress.client.ui.UiText;
import io.wifi.starrailexpress.client.util.ClientSkinCache;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.packet.ScattererFormC2SPayload;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role_data.killer.ScattererRoleData;

import java.util.*;

/** 散相客的背包常驻变形台：扁平黄铜风格，第一排切换基础形态，第二排直选已击杀玩家头像。 */
public final class ScattererRoleScreenExtension implements RoleInventoryScreenExtension {
    private static final String KEY = "screen.noellesroles.scatterer.form.";
    private static final String[] FORMS = {"self", "silverfish", "pig", "rabbit", "corpse"};
    private static final int[] FORM_BADGES = {0xFF3CF2DE, 0xFF8A9BA8, 0xFFE895A3, 0xFFCFA27A, 0xFF9FB4C2};
    private static final int PANEL_W = 264;
    private static final int PANEL_H = 82;
    private static final int PAD_X = 8;
    private static final int PAD_Y = 6;
    private static final int FORM_H = 20;
    private static final int FORM_GAP = 4;
    private static final int FACE_SIZE = 24;
    private static final int FACE_GAP = 4;
    private static final int FACES_PER_PAGE = 6;

    private final List<MorphCardButton> formButtons = new ArrayList<>();
    private final List<TargetFaceButton> faceButtons = new ArrayList<>();
    private PanelBackdropWidget backdropWidget;
    private Button prevPageBtn;
    private Button nextPageBtn;

    private Map<UUID, String> unlocked = Map.of();
    private List<UUID> targets = List.of();
    private int page = 0;
    private int panelX, panelY;

    @Override
    public void onInventoryScreenInitTail(LimitedInventoryScreen screen) {
        formButtons.clear();
        faceButtons.clear();

        panelX = (screen.width - PANEL_W) / 2;
        panelY = screen.height / 2 + 22;

        backdropWidget = new PanelBackdropWidget(panelX, panelY, PANEL_W, PANEL_H, this);
        screen.addRoleWidget(backdropWidget);

        int innerW = PANEL_W - PAD_X * 2;
        int row1Y = panelY + PAD_Y + 13;
        int cellW = (innerW - FORM_GAP * (FORMS.length - 1)) / FORMS.length;

        for (int i = 0; i < FORMS.length; i++) {
            int form = i;
            int bx = panelX + PAD_X + i * (cellW + FORM_GAP);
            int bw = (i == FORMS.length - 1) ? (panelX + PANEL_W - PAD_X - bx) : cellW;
            MorphCardButton btn = new MorphCardButton(screen, bx, row1Y, bw, FORM_H,
                    Component.translatable(KEY + FORMS[i]), form, () -> sendForm(form, null));
            btn.setTooltip(Tooltip.create(Component.translatable(KEY + FORMS[i] + ".desc")));
            formButtons.add(btn);
            screen.addRoleWidget(btn);
        }

        int row2Y = row1Y + FORM_H + 6;
        int arrowW = 14;
        int facesTotalW = FACES_PER_PAGE * FACE_SIZE + (FACES_PER_PAGE - 1) * FACE_GAP;
        int facesStartX = panelX + (PANEL_W - facesTotalW) / 2;

        prevPageBtn = new NavMiniButton(facesStartX - arrowW - 3, row2Y, arrowW, FACE_SIZE,
                Component.literal("<"), b -> stepPage(-1));
        nextPageBtn = new NavMiniButton(facesStartX + facesTotalW + 3, row2Y, arrowW, FACE_SIZE,
                Component.literal(">"), b -> stepPage(1));
        screen.addRoleWidget(prevPageBtn);
        screen.addRoleWidget(nextPageBtn);

        for (int slot = 0; slot < FACES_PER_PAGE; slot++) {
            int fx = facesStartX + slot * (FACE_SIZE + FACE_GAP);
            TargetFaceButton faceBtn = new TargetFaceButton(fx, row2Y, FACE_SIZE, FACE_SIZE);
            faceButtons.add(faceBtn);
            screen.addRoleWidget(faceBtn);
        }
        syncUnlocked(RoleData.getNullable(ScattererRoleData.class, screen.player));
    }

    @Override
    public void onInventoryScreenRender(LimitedInventoryScreen screen, GuiGraphics graphics, int mouseX, int mouseY,
                                        float delta) {
        var game = SREClient.gameComponent;
        ScattererRoleData data = game != null && game.isRunning() && game.isRole(screen.player, ModRoles.SCATTERER)
                && SREClient.isPlayerAliveAndInSurvival() ? RoleData.getNullable(ScattererRoleData.class, screen.player) : null;
        boolean visible = data != null && !screen.isMenuOpen;
        boolean enabled = visible && data.canChooseForm();

        if (visible) syncUnlocked(data);

        if (backdropWidget != null) {
            backdropWidget.visible = visible;
            if (visible) {
                boolean pending = data.phase() == ScattererRoleData.Phase.SCATTER || data.phase() == ScattererRoleData.Phase.TRANSITION;
                backdropWidget.updateState(
                        pending ? Component.translatable("screen.noellesroles.scatterer.scatter_pending_hint")
                                : currentFormSummary(data),
                        pending ? 0xFF3CF2DE : SRETheme.TEXT,
                        targets.isEmpty());
            }
        }

        int curForm = visible ? data.displayedForm() : -1;
        UUID curFace = visible ? data.displayedFace() : null;

        for (MorphCardButton btn : formButtons) {
            btn.visible = visible;
            btn.active = enabled;
            btn.selected = visible && curForm == btn.form;
        }

        int totalPages = Math.max(1, (targets.size() + FACES_PER_PAGE - 1) / FACES_PER_PAGE);
        page = Mth.clamp(page, 0, totalPages - 1);
        boolean showPaging = visible && targets.size() > FACES_PER_PAGE;
        if (prevPageBtn != null) {
            prevPageBtn.visible = showPaging;
            prevPageBtn.active = showPaging && page > 0;
        }
        if (nextPageBtn != null) {
            nextPageBtn.visible = showPaging;
            nextPageBtn.active = showPaging && page < totalPages - 1;
        }

        for (int i = 0; i < faceButtons.size(); i++) {
            TargetFaceButton btn = faceButtons.get(i);
            int idx = page * FACES_PER_PAGE + i;
            if (visible && idx < targets.size()) {
                UUID targetId = targets.get(idx);
                String name = unlocked.getOrDefault(targetId, "?");
                btn.visible = true;
                btn.active = enabled;
                btn.bind(targetId, name, curForm == ScattererRoleData.FORM_PLAYER && Objects.equals(targetId, curFace));
            } else {
                btn.visible = false;
                btn.active = false;
                btn.bind(null, "", false);
            }
        }
    }

    private void syncUnlocked(ScattererRoleData data) {
        if (data == null || data.getUnlocked().equals(unlocked)) return;
        unlocked = Map.copyOf(data.getUnlocked());
        targets = unlocked.keySet().stream()
                .sorted((a, b) -> {
                    int cmp = unlocked.get(a).compareToIgnoreCase(unlocked.get(b));
                    return cmp != 0 ? cmp : a.compareTo(b);
                }).toList();
    }

    private Component currentFormSummary(ScattererRoleData data) {
        return switch (data.displayedForm()) {
            case ScattererRoleData.FORM_SILVERFISH -> Component.translatable(KEY + "silverfish");
            case ScattererRoleData.FORM_PIG -> Component.translatable(KEY + "pig");
            case ScattererRoleData.FORM_RABBIT -> Component.translatable(KEY + "rabbit");
            case ScattererRoleData.FORM_CORPSE -> Component.translatable(KEY + "corpse");
            case ScattererRoleData.FORM_PLAYER -> {
                UUID face = data.displayedFace();
                String name = face != null ? unlocked.get(face) : null;
                yield name != null ? Component.literal(name) : Component.translatable(KEY + "self");
            }
            default -> Component.translatable(KEY + "self");
        };
    }

    private void stepPage(int delta) {
        int totalPages = Math.max(1, (targets.size() + FACES_PER_PAGE - 1) / FACES_PER_PAGE);
        page = Mth.clamp(page + delta, 0, totalPages - 1);
    }

    private static void sendForm(int form, UUID target) {
        if (ClientPlayNetworking.canSend(ScattererFormC2SPayload.ID)) {
            ClientPlayNetworking.send(new ScattererFormC2SPayload(form, target));
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null) mc.player.playSound(SoundEvents.AMETHYST_CLUSTER_STEP, 0.38F, 1.35F);
        }
    }

    private static ResourceLocation resolveSkin(UUID uuid) {
        var mc = Minecraft.getInstance();
        var conn = mc.getConnection();
        var info = conn == null ? null : conn.getPlayerInfo(uuid);
        if (info == null) info = ClientSkinCache.getCachedPlayerInfo(uuid);
        return info != null ? info.getSkin().texture() : DefaultPlayerSkin.get(uuid).texture();
    }

    /** 在 super.render 期间于按钮之下绘制面板底板与文字，同时参与训练按钮等界面的自动避让边界计算。 */
    private static final class PanelBackdropWidget extends AbstractWidget {
        private Component statusText = Component.empty();
        private int statusColor = SRETheme.TEXT;
        private boolean showEmptyHint;

        PanelBackdropWidget(int x, int y, int w, int h, ScattererRoleScreenExtension owner) {
            super(x, y, w, h, Component.empty());
            this.active = false;
        }

        void updateState(Component statusText, int statusColor, boolean showEmptyHint) {
            this.statusText = statusText;
            this.statusColor = statusColor;
            this.showEmptyHint = showEmptyHint;
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float delta) {
            UiSurface.card(g, getX(), getY(), width, height,
                    SRETheme.withAlpha(SRETheme.SURFACE_TOP, 0xDF), SRETheme.BORDER, UiSurface.RADIUS_CARD);
            Font font = Minecraft.getInstance().font;
            UiText.draw(g, font, Component.translatable("screen.noellesroles.scatterer.panel_title"),
                    getX() + PAD_X, getY() + PAD_Y, SRETheme.TITLE);
            UiText.drawRight(g, font, statusText, getX() + width - PAD_X, getY() + PAD_Y, statusColor);
            if (showEmptyHint) {
                int emptyY = getY() + PAD_Y + 13 + FORM_H + 6 + (FACE_SIZE - font.lineHeight) / 2;
                UiText.drawCentered(g, font, Component.translatable(KEY + "no_target"),
                        getX() + width / 2, emptyY, SRETheme.MUTED);
            }
        }

        @Override public boolean mouseClicked(double mouseX, double mouseY, int button) { return false; }
        @Override protected void updateWidgetNarration(NarrationElementOutput output) {}
    }

    private static final class MorphCardButton extends Button {
        final LimitedInventoryScreen screen;
        final int form;
        boolean selected;
        private float hoverAnim;

        MorphCardButton(LimitedInventoryScreen screen, int x, int y, int w, int h,
                        Component label, int form, Runnable action) {
            super(x, y, w, h, label, b -> action.run(), DEFAULT_NARRATION);
            this.screen = screen;
            this.form = form;
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float delta) {
            hoverAnim = Mth.clamp(hoverAnim + (this.isHovered() ? 0.18F : -0.18F), 0F, 1F);
            int fill = selected ? SRETheme.SELECTED_TOP : (this.isHovered() ? SRETheme.CARD_BG_HOVER : SRETheme.CARD_BG);
            int border = selected ? SRETheme.BRASS_BRIGHT : (this.isHovered() ? SRETheme.BRASS : SRETheme.CARD_BORDER);
            UiSurface.buttonCard(g, getX(), getY(), width, height, fill, border, hoverAnim, active);
            if (selected) {
                g.fill(getX() + 3, getY() + height - 2, getX() + width - 3, getY() + height - 1, 0xFF3CF2DE);
            }
            int iconX = getX() + 4;
            int iconY = getY() + (height - 8) / 2;
            if (form == 0 && screen.player != null) {
                PlayerFaceRenderer.draw(g, screen.player.getSkin().texture(), iconX, iconY, 8);
            } else {
                g.fill(iconX, iconY, iconX + 3, iconY + 8, FORM_BADGES[form]);
            }
            Font font = Minecraft.getInstance().font;
            int textColor = !active ? SRETheme.MUTED : (selected ? SRETheme.TITLE : SRETheme.TEXT);
            int padLeft = form == 0 ? 12 : 7;
            UiText.drawCentered(g, font, getMessage(), getX() + padLeft + (width - padLeft) / 2,
                    getY() + (height - font.lineHeight) / 2, textColor);
        }

        @Override public void renderString(GuiGraphics g, Font font, int color) {}
    }

    private static final class TargetFaceButton extends Button {
        private UUID targetId;
        private String targetName = "";
        private boolean selected;
        private float hoverAnim;

        TargetFaceButton(int x, int y, int w, int h) {
            super(x, y, w, h, Component.empty(), b -> {
                if (b instanceof TargetFaceButton tf && tf.targetId != null) sendForm(ScattererRoleData.FORM_PLAYER, tf.targetId);
            }, DEFAULT_NARRATION);
        }

        void bind(UUID id, String name, boolean selected) {
            boolean changed = !Objects.equals(this.targetId, id);
            this.targetId = id;
            this.targetName = name == null ? "" : name;
            this.selected = selected;
            if (changed) {
                setTooltip(id != null ? Tooltip.create(Component.translatable(KEY + "player_tip", this.targetName)) : null);
            }
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float delta) {
            if (targetId == null) return;
            hoverAnim = Mth.clamp(hoverAnim + (this.isHovered() ? 0.18F : -0.18F), 0F, 1F);
            int fill = selected ? SRETheme.SELECTED_TOP : (this.isHovered() ? SRETheme.CARD_BG_HOVER : SRETheme.CARD_BG);
            int border = selected ? 0xFF3CF2DE : (this.isHovered() ? SRETheme.BRASS_BRIGHT : SRETheme.CARD_BORDER);
            UiSurface.buttonCard(g, getX(), getY(), width, height, fill, border, hoverAnim, active);
            PlayerFaceRenderer.draw(g, resolveSkin(targetId), getX() + 4, getY() + 4, 16);
            if (selected) {
                g.fill(getX() + 2, getY() + 2, getX() + 5, getY() + 5, 0xFF3CF2DE);
            }
        }

        @Override public void renderString(GuiGraphics g, Font font, int color) {}
    }

    private static final class NavMiniButton extends Button {
        NavMiniButton(int x, int y, int w, int h, Component msg, OnPress press) {
            super(x, y, w, h, msg, press, DEFAULT_NARRATION);
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float delta) {
            int fill = !active ? SRETheme.SURFACE_BOTTOM_ALT : (isHovered() ? SRETheme.CARD_BG_HOVER : SRETheme.CARD_BG);
            int border = !active ? SRETheme.CARD_BORDER : (isHovered() ? SRETheme.BRASS_BRIGHT : SRETheme.BORDER);
            UiSurface.card(g, getX(), getY(), width, height, fill, border, UiSurface.RADIUS_CHIP);
            Font font = Minecraft.getInstance().font;
            UiText.drawCentered(g, font, getMessage(), getX() + width / 2,
                    getY() + (height - font.lineHeight) / 2, active ? SRETheme.TITLE : SRETheme.MUTED);
        }

        @Override public void renderString(GuiGraphics g, Font font, int color) {}
    }
}
