package org.agmas.noellesroles.client.hud;

import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import io.wifi.starrailexpress.client.ui.UiText;
import io.wifi.utils.client.betterrender.FakeGuiGraphics;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.client.event.CommonHudRenderCallback;
import org.agmas.noellesroles.client.fx.ScattererControls;
import org.agmas.noellesroles.client.fx.ScattererVoxelClientFx;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role_data.killer.ScattererRoleData;

import java.util.List;

/** 散相客体素专属 HUD：准星相位能量格、落点锁定微标与快捷换相胶卷条。 */
public final class ScattererHudRenderer {
    private static final int CYAN = 0xFF3CF2DE;
    private static final int CYAN_DIM = 0x55158A85;
    private static final int WARN = 0xFFFF9E3D;
    private static final int CRIMSON = 0xFFFF3355;
    private static final int CRIMSON_DIM = 0x558C112B;

    private ScattererHudRenderer() {}

    public static void register() {
        CommonHudRenderCallback.EVENT.register((graphics, delta) -> render(graphics));
    }

    private static void render(FakeGuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null || SREClient.gameComponent == null
                || !SREClient.gameComponent.isRunning() || !SREClient.isPlayerAliveAndInSurvival()
                || !SREClient.gameComponent.isRole(mc.player, ModRoles.SCATTERER)) {
            return;
        }
        var data = ScattererRoleData.get(mc.player);
        if (data == null || !data.moving()) return;

        int cx = g.guiWidth() / 2;
        int cy = g.guiHeight() / 2;
        var phase = data.phase();

        renderCrosshairLock(g, cx, cy, phase);
        renderPhaseBar(g, mc, cx, cy, phase);

        if (phase == ScattererRoleData.Phase.SCATTER || phase == ScattererRoleData.Phase.TRANSITION) {
            renderMorphStrip(g, mc, cx, data);
        }
    }

    private static void renderCrosshairLock(FakeGuiGraphics g, int cx, int cy, ScattererRoleData.Phase phase) {
        if (phase == ScattererRoleData.Phase.SCATTER) {
            var preview = ScattererVoxelClientFx.localLandingPreview();
            if (preview != ScattererVoxelClientFx.LandingPreview.NONE) {
                int col = preview == ScattererVoxelClientFx.LandingPreview.TARGET_LOCKED ? CRIMSON : CYAN;
                int d = preview == ScattererVoxelClientFx.LandingPreview.TARGET_LOCKED ? 6 : 8;
                g.fill(cx - d - 2, cy - d - 2, cx - d, cy - d, col);
                g.fill(cx + d, cy - d - 2, cx + d + 2, cy - d, col);
                g.fill(cx - d - 2, cy + d, cx - d, cy + d + 2, col);
                g.fill(cx + d, cy + d, cx + d + 2, cy + d + 2, col);
            }
        }
        if (phase == ScattererRoleData.Phase.SHADOW && ScattererControls.isPossessing()) {
            float p = ScattererControls.possessProgress();
            int h = Math.round(14 * p);
            g.fill(cx - 12, cy - 7, cx - 10, cy + 7, CRIMSON_DIM);
            g.fill(cx + 10, cy - 7, cx + 12, cy + 7, CRIMSON_DIM);
            if (h > 0) {
                g.fill(cx - 12, cy + 7 - h, cx - 10, cy + 7, CRIMSON);
                g.fill(cx + 10, cy + 7 - h, cx + 12, cy + 7, CRIMSON);
            }
        }
    }

    private static void renderPhaseBar(FakeGuiGraphics g, Minecraft mc, int cx, int cy, ScattererRoleData.Phase phase) {
        int rem = ScattererControls.remainingTicks();
        int tot = Math.max(1, ScattererControls.totalTicks());
        float ratio = Mth.clamp(rem / (float) tot, 0F, 1F);
        int segs = 12;
        int filled = Mth.clamp(Math.round(ratio * segs), 0, segs);

        boolean shadow = phase == ScattererRoleData.Phase.SHADOW;
        boolean urgent = rem <= 40 && (phase == ScattererRoleData.Phase.SCATTER || shadow);
        int activeCol = shadow ? CRIMSON : urgent ? WARN : CYAN;
        int dimCol = shadow ? CRIMSON_DIM : CYAN_DIM;

        int barW = segs * 5 - 1;
        int startX = cx - barW / 2;
        int barY = cy + 16;

        g.fill(startX - 2, barY - 2, startX + barW + 2, barY + 5, 0x8810141A);
        for (int i = 0; i < segs; i++) {
            int sx = startX + i * 5;
            g.fill(sx, barY, sx + 4, barY + 3, i < filled ? activeCol : dimCol);
        }

        if (shadow) {
            int ax = startX + barW + 6;
            int ay = barY + 1;
            int armourCol = ScattererControls.hasShadowArmour() ? CRIMSON : 0x6644222A;
            g.fill(ax - 2, ay - 2, ax + 2, ay + 2, armourCol);
            g.fill(ax - 1, ay - 3, ax + 1, ay + 3, armourCol);
        }

        String sec = String.format("%.1fs", rem / 20.0F);
        Component label = Component.translatable("hud.noellesroles.scatterer.phase." + phase.name().toLowerCase(), sec);
        int lw = mc.font.width(label);
        UiText.draw(g, mc.font, label, cx - lw / 2, barY + 7, activeCol);
    }

    private static void renderMorphStrip(FakeGuiGraphics g, Minecraft mc, int cx, ScattererRoleData data) {
        List<ScattererControls.FormOption> opts = ScattererControls.buildFormOptions(data);
        int cur = ScattererControls.currentOptionIndex(opts, data.displayedForm(), data.displayedFace());

        int total = opts.size();
        int maxShow = Math.min(5, total);
        int start = total <= maxShow ? 0 : Mth.clamp(cur - maxShow / 2, 0, total - maxShow);

        int gap = 3;
        int padX = 5;
        int[] widths = new int[maxShow];
        Component[] labels = new Component[maxShow];
        int totalW = 0;
        for (int i = 0; i < maxShow; i++) {
            ScattererControls.FormOption opt = opts.get(start + i);
            labels[i] = opt.form() == 4
                    ? Component.literal(opt.label())
                    : Component.translatable("screen.noellesroles.scatterer.form." + opt.label());
            widths[i] = mc.font.width(labels[i]) + padX * 2;
            totalW += widths[i] + (i > 0 ? gap : 0);
        }

        int baseY = g.guiHeight() - 56;
        int drawX = cx - totalW / 2;
        UiSurface.card(g, drawX - 4, baseY - 3, totalW + 8, 18,
                SRETheme.withAlpha(SRETheme.SURFACE_TOP, 0xB8),
                SRETheme.withAlpha(SRETheme.BORDER, 0xB8), UiSurface.RADIUS_ROW);

        for (int i = 0; i < maxShow; i++) {
            boolean selected = (start + i) == cur;
            int w = widths[i];
            if (selected) {
                g.fill(drawX, baseY, drawX + w, baseY + 12, 0x333CF2DE);
                g.fill(drawX, baseY + 11, drawX + w, baseY + 12, CYAN);
                g.fill(drawX, baseY, drawX + w, baseY + 1, 0x883CF2DE);
            } else {
                g.fill(drawX, baseY, drawX + w, baseY + 12, 0x440D1117);
            }
            UiText.draw(g, mc.font, labels[i], drawX + padX, baseY + 2, selected ? CYAN : SRETheme.TEXT);
            drawX += w + gap;
        }

        Component hint = data.activeForm() == 3
                ? Component.translatable("hud.noellesroles.scatterer.corpse_exit_hint",
                        mc.options.keyJump.getTranslatedKeyMessage(),
                        mc.options.keyShift.getTranslatedKeyMessage())
                : Component.translatable("hud.noellesroles.scatterer.morph_hint",
                        mc.options.keyShift.getTranslatedKeyMessage());
        UiText.draw(g, mc.font, hint, cx - mc.font.width(hint) / 2, baseY - 11, SRETheme.MUTED);
    }
}
