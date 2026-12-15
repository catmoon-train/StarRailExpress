package org.agmas.noellesroles.client.hud;

import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.client.ui.UiSurface;
import io.wifi.starrailexpress.client.ui.UiText;
import io.wifi.utils.client.betterrender.FakeGuiGraphics;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.client.NoellesrolesClient;
import org.agmas.noellesroles.client.event.CommonHudRenderCallback;
import org.agmas.noellesroles.client.fx.ScattererControls;
import org.agmas.noellesroles.client.fx.ScattererVoxelClientFx;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role_data.killer.ScattererRoleData;

import java.util.ArrayList;
import java.util.List;

/** 散相客扁平黄铜 HUD：右下角技能框上方状态卡与散相/夺身准星微标。 */
public final class ScattererHudRenderer {
    private static final int PANEL_BG = SRETheme.withAlpha(SRETheme.SURFACE_TOP, 0xCC);
    private static final int PANEL_BORDER = SRETheme.withAlpha(SRETheme.BORDER, 0xCC);
    private static final int TRACK_BG = SRETheme.withAlpha(SRETheme.INK, 0x90);
    private static final int CYAN = 0xFF3CF2DE;
    private static final int CRIMSON = 0xFFFF3355;
    private static final int CRIMSON_DIM = 0x668C112B;

    private static final int PAD_X = 6;
    private static final int PAD_Y = 4;
    private static final int ROW_H = 11;
    private static final int MARGIN_RIGHT = 8;

    private static float smoothedLockRadius = 11F;

    private ScattererHudRenderer() {}

    public static void register() {
        CommonHudRenderCallback.EVENT.register((graphics, delta) ->
                render(graphics, delta.getGameTimeDeltaPartialTick(false)));
    }

    private static void render(FakeGuiGraphics g, float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null || mc.options.hideGui || SREClient.gameComponent == null
                || !SREClient.gameComponent.isRunning() || !SREClient.isPlayerAliveAndInSurvival()
                || !SREClient.gameComponent.isRole(mc.player, ModRoles.SCATTERER)) {
            return;
        }
        var data = ScattererRoleData.get(mc.player);
        if (data == null) return;

        var phase = data.phase();
        renderCrosshairReticle(g, g.guiWidth() / 2, g.guiHeight() / 2, phase, partial);
        renderStatusCard(g, mc, data, phase, partial);
    }

    private static void renderCrosshairReticle(FakeGuiGraphics g, int cx, int cy,
                                               ScattererRoleData.Phase phase, float partial) {
        if (phase == ScattererRoleData.Phase.SCATTER) {
            var preview = ScattererVoxelClientFx.localLandingPreview();
            float targetRadius = switch (preview) {
                case TARGET_LOCKED -> 5.5F;
                case VALID -> 8.0F;
                case NONE -> 11.0F;
            };
            smoothedLockRadius = Mth.lerp(0.22F, smoothedLockRadius, targetRadius);
            int d = Math.round(smoothedLockRadius);
            int col = switch (preview) {
                case TARGET_LOCKED -> CRIMSON;
                case VALID -> CYAN;
                case NONE -> SRETheme.withAlpha(SRETheme.GOLD_DIM, 0x70);
            };
            int len = preview == ScattererVoxelClientFx.LandingPreview.NONE ? 2 : 3;
            g.fill(cx - d - 1, cy - d - 1, cx - d + len, cy - d, col);
            g.fill(cx - d - 1, cy - d, cx - d, cy - d + len, col);

            g.fill(cx + d - len + 1, cy - d - 1, cx + d + 2, cy - d, col);
            g.fill(cx + d + 1, cy - d, cx + d + 2, cy - d + len, col);

            g.fill(cx - d - 1, cy + d + 1, cx - d + len, cy + d + 2, col);
            g.fill(cx - d - 1, cy + d - len + 2, cx - d, cy + d + 1, col);

            g.fill(cx + d - len + 1, cy + d + 1, cx + d + 2, cy + d + 2, col);
            g.fill(cx + d + 1, cy + d - len + 2, cx + d + 2, cy + d + 1, col);

            if (preview == ScattererVoxelClientFx.LandingPreview.TARGET_LOCKED) {
                g.fill(cx - 1, cy - d - 2, cx + 1, cy - d - 1, CRIMSON);
                g.fill(cx - 1, cy + d + 2, cx + 1, cy + d + 3, CRIMSON);
            }
        } else {
            smoothedLockRadius = 11.0F;
        }

        if (phase == ScattererRoleData.Phase.SHADOW && ScattererControls.isPossessing()) {
            float p = ScattererControls.interpolatedPossessProgress(partial);
            int h = Math.round(14 * p);
            g.fill(cx - 13, cy - 7, cx - 11, cy + 7, CRIMSON_DIM);
            g.fill(cx + 11, cy - 7, cx + 13, cy + 7, CRIMSON_DIM);
            if (h > 0) {
                g.fill(cx - 13, cy + 7 - h, cx - 11, cy + 7, CRIMSON);
                g.fill(cx + 11, cy + 7 - h, cx + 13, cy + 7, CRIMSON);
            }
        }
    }

    private static void renderStatusCard(FakeGuiGraphics g, Minecraft mc, ScattererRoleData data,
                                         ScattererRoleData.Phase phase, float partial) {
        List<Row> rows = new ArrayList<>(4);

        Component formName = resolveFormLabel(data);
        Component leftPrimary = UiText.of("hud.noellesroles.scatterer.morph_label", formName);
        Component rightPrimary;
        int rightPrimaryCol;
        float progressRatio = -1F;
        int progressColor = CYAN;

        if (phase == ScattererRoleData.Phase.HUMAN) {
            if (data.isCorpseInHuman()) {
                rightPrimary = UiText.of("hud.noellesroles.scatterer.corpse_exit_short",
                        mc.options.keyJump.getTranslatedKeyMessage().getString());
                rightPrimaryCol = SRETheme.AMBER;
            } else {
                rightPrimary = UiText.of("hud.noellesroles.scatterer.phase.human");
                rightPrimaryCol = data.activeForm() == 0 ? SRETheme.MUTED : SRETheme.BRASS_BRIGHT;
            }
        } else {
            float rem = Math.max(0F, ScattererControls.interpolatedRemainingTicks(partial));
            int tot = Math.max(1, ScattererControls.totalTicks());
            progressRatio = Mth.clamp(rem / tot, 0F, 1F);
            boolean shadow = phase == ScattererRoleData.Phase.SHADOW;
            boolean urgent = rem <= 40F && (phase == ScattererRoleData.Phase.SCATTER || shadow);
            rightPrimaryCol = shadow ? CRIMSON : urgent ? SRETheme.AMBER : CYAN;
            progressColor = rightPrimaryCol;
            rightPrimary = UiText.of("hud.noellesroles.scatterer.phase." + phase.name().toLowerCase(),
                    String.format("%.1fs", rem / 20.0F));
        }
        rows.add(new Row(leftPrimary, SRETheme.TEXT, rightPrimary, rightPrimaryCol));

        int echoRem = data.clientEchoRemainingTicks();
        if (echoRem > 0) {
            int echoDelay = data.clientEchoDelayTicks();
            if (echoDelay > 0) {
                rows.add(new Row(
                        UiText.of("hud.noellesroles.scatterer.echo_charging"), SRETheme.MUTED,
                        UiText.of("hud.noellesroles.scatterer.sec", String.format("%.1fs", echoDelay / 20.0F)),
                        SRETheme.AMBER));
            } else {
                rows.add(new Row(
                        UiText.of("hud.noellesroles.scatterer.echo_active"), SRETheme.MUTED,
                        UiText.of("hud.noellesroles.scatterer.sec", String.format("%.1fs", echoRem / 20.0F)),
                        CYAN));
            }
        }

        if (phase == ScattererRoleData.Phase.SHADOW) {
            boolean intact = ScattererControls.hasShadowArmour();
            rows.add(new Row(
                    UiText.of("hud.noellesroles.scatterer.shadow_armour"), SRETheme.MUTED,
                    UiText.of(intact ? "hud.noellesroles.scatterer.armour_intact" : "hud.noellesroles.scatterer.armour_broken"),
                    intact ? SRETheme.GREEN : SRETheme.RED));
        }

        int coreCd = data.clientCoreCooldownTicks();
        if (coreCd > 0) {
            rows.add(new Row(
                    UiText.of("hud.noellesroles.scatterer.core_cooldown"), SRETheme.MUTED,
                    UiText.of("hud.noellesroles.scatterer.sec_int", (coreCd + 19) / 20),
                    SRETheme.BLUE));
        }

        if (phase == ScattererRoleData.Phase.SCATTER) {
            String abilityKey = NoellesrolesClient.abilityBind.getTranslatedKeyMessage().getString();
            String shiftKey = mc.options.keyShift.getTranslatedKeyMessage().getString();
            rows.add(new Row(
                    data.escapeOnly() ? UiText.of("hud.noellesroles.scatterer.escape_hint", abilityKey)
                            : UiText.of("hud.noellesroles.scatterer.scatter_hint", abilityKey, shiftKey, abilityKey),
                    SRETheme.MUTED, null, 0));
        }

        int maxRowW = 0;
        for (Row row : rows) {
            int w = mc.font.width(row.left) + (row.right != null ? 10 + mc.font.width(row.right) : 0);
            if (w > maxRowW) maxRowW = w;
        }
        int cardW = maxRowW + PAD_X * 2;
        int extraBarH = progressRatio >= 0F ? 4 : 0;
        int cardH = PAD_Y * 2 + rows.size() * ROW_H + extraBarH;

        int cardBottom = UnifiedSkillHud.getExtraContentBottomY(g.guiHeight(), mc.font.lineHeight) + mc.font.lineHeight;
        int baseX = g.guiWidth() - cardW - MARGIN_RIGHT;
        int baseY = cardBottom - cardH;
        int right = baseX + cardW;

        UiSurface.card(g, baseX, baseY, cardW, cardH, PANEL_BG, PANEL_BORDER, UiSurface.RADIUS_ROW);

        int curY = baseY + PAD_Y;
        for (Row row : rows) {
            int ty = curY + (ROW_H - mc.font.lineHeight) / 2;
            UiText.draw(g, mc.font, row.left, baseX + PAD_X, ty, row.leftColor);
            if (row.right != null) {
                UiText.drawRight(g, mc.font, row.right, right - PAD_X, ty, row.rightColor);
            }
            curY += ROW_H;
        }

        if (progressRatio >= 0F) {
            int trackX0 = baseX + PAD_X;
            int trackX1 = right - PAD_X;
            int trackY = baseY + cardH - PAD_Y - 1;
            g.fill(trackX0, trackY, trackX1, trackY + 2, TRACK_BG);
            int fillX1 = trackX0 + Math.round((trackX1 - trackX0) * progressRatio);
            if (fillX1 > trackX0) {
                g.fill(trackX0, trackY, fillX1, trackY + 2, progressColor);
            }
        }
    }

    private static Component resolveFormLabel(ScattererRoleData data) {
        return switch (data.displayedForm()) {
            case ScattererRoleData.FORM_SILVERFISH -> UiText.of("screen.noellesroles.scatterer.form.silverfish");
            case ScattererRoleData.FORM_PIG -> UiText.of("screen.noellesroles.scatterer.form.pig");
            case ScattererRoleData.FORM_RABBIT -> UiText.of("screen.noellesroles.scatterer.form.rabbit");
            case ScattererRoleData.FORM_CORPSE -> UiText.of("screen.noellesroles.scatterer.form.corpse");
            case ScattererRoleData.FORM_PLAYER -> {
                var uuid = data.displayedFace();
                String name = uuid != null ? data.getUnlocked().get(uuid) : null;
                yield name != null ? UiText.literal(name) : UiText.of("screen.noellesroles.scatterer.form.self");
            }
            default -> UiText.of("screen.noellesroles.scatterer.form.self");
        };
    }

    private record Row(Component left, int leftColor, Component right, int rightColor) {}
}
