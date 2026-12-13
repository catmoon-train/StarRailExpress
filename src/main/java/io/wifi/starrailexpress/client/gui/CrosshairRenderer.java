package io.wifi.starrailexpress.client.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.client.cinematic.BlackoutCinematicClient;
import io.wifi.starrailexpress.client.gui.DynamicCrosshairState.TargetKind;
import io.wifi.starrailexpress.client.gui.crosshair.CrosshairConfigData;
import io.wifi.starrailexpress.client.gui.crosshair.CrosshairConfigData.CrosshairMode;
import io.wifi.starrailexpress.client.gui.crosshair.CrosshairConfigData.ParametricShape;
import io.wifi.starrailexpress.client.gui.crosshair.CrosshairPixelCanvas;
import io.wifi.starrailexpress.client.gui.crosshair.CustomCrosshairTextureCache;
import io.wifi.starrailexpress.client.hud.BlockInteractionHintHud;
import io.wifi.starrailexpress.client.ui.SRETheme;
import io.wifi.starrailexpress.content.block.DoorPartBlock;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.event.client.ClientGameplayEvents;
import net.minecraft.client.AttackIndicatorStatus;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.jetbrains.annotations.Nullable;

/**
 * 动态/定制/自由手绘准星统一渲染器：纯整数几何与近邻 GPU 动态纹理渲染，零图集出血。
 */
public class CrosshairRenderer {
    private static final DynamicCrosshairState STATE = new DynamicCrosshairState();
    private static final int PURE_WHITE_RGB = 0xFFFFFF;
    private static final int COMBAT_RED_RGB = 0xE86A6A;
    private static final int KILL_GOLD_RGB = 0xFFE29A;
    private static final int HALO_SHADOW_RGB = 0x080A10;

    private static long lastFrameNanos;

    public static void triggerHitmarker(boolean kill) {
        STATE.triggerHit(kill, System.nanoTime());
    }

    public static void reset() {
        STATE.reset();
        lastFrameNanos = 0L;
    }

    public static void renderCrosshair(Minecraft client, LocalPlayer player, GuiGraphics context, DeltaTracker tickCounter) {
        if (client == null || player == null || context == null || client.options.hideGui) {
            return;
        }
        if (!client.options.getCameraType().isFirstPerson()) {
            return;
        }
        if (player.isSpectator() && !canRenderCrosshairForSpectator(client)) {
            return;
        }
        // 外部玩法自带准星时让出本模组准星，避免同屏画两套
        if (!ClientGameplayEvents.ALLOW_CROSSHAIR_RENDER.invoker().allow(player)) {
            return;
        }

        CrosshairConfigData cfg = safeConfig();
        int cx = context.guiWidth() / 2 + cfg.offsetX;
        int cy = context.guiHeight() / 2 + cfg.offsetY;

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        boolean cinematicOn = SREClientConfig.instance().cinematicFeel;
        if (!cinematicOn && cfg.mode == CrosshairMode.DYNAMIC_DEFAULT) {
            // 默认模式使用紧凑准心，不绘制攻击指示条，避免中心下方出现额外像素。
            renderDynamicDefault(context, cx, cy, cfg, TargetKind.NONE, 1.0f, 0.0f, 0.0f);
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            return;
        }

        long now = System.nanoTime();
        float dt = lastFrameNanos == 0L ? 0.016f : Mth.clamp((now - lastFrameNanos) / 1_000_000_000.0f, 0.0f, 0.05f);
        lastFrameNanos = now;

        TargetKind targetKind = resolveTargetKind(client);
        STATE.update(dt, targetKind, player.isSprinting(), now);
        boolean suppressExpansion = suppressDynamicExpansion(client, player);
        renderReticleAt(
                context,
                cx,
                cy,
                cfg,
                null,
                targetKind,
                cfg.sprintFade ? (suppressExpansion ? 1.0f : STATE.getSprintAlphaFactor()) : 1.0f,
                suppressExpansion ? 0.0f : STATE.getExpand(),
                suppressExpansion ? 0.0f : STATE.getTargetWeight(),
                STATE.getHitFlash(),
                STATE.getKillFlash());

        if (cfg.showAttackIndicator) {
            float alphaFactor = cfg.sprintFade ? STATE.getSprintAlphaFactor() : 1.0f;
            renderAttackIndicator(client, player, context, cx, cy, alphaFactor);
        }
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /** 可被 HUD 与 ESC 准心工作台实时预览窗复用的纯渲染入口。 */
    public static void renderReticleAt(
            GuiGraphics context,
            int cx,
            int cy,
            CrosshairConfigData cfg,
            @Nullable CrosshairPixelCanvas liveCanvas,
            TargetKind targetKind,
            float sprintAlpha,
            float expand,
            float targetWeight,
            float hitFlash,
            float killFlash) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        float effectiveExpand = cfg.dynamicExpand ? expand : 0.0f;
        float effectiveTargetWeight = cfg.dynamicExpand ? targetWeight : (targetKind != TargetKind.NONE ? 1.0f : 0.0f);

        switch (cfg.mode) {
            case DYNAMIC_DEFAULT -> renderDynamicDefault(
                    context, cx, cy, cfg, targetKind, sprintAlpha, effectiveExpand, effectiveTargetWeight);
            case PARAMETRIC -> renderParametric(
                    context, cx, cy, cfg, targetKind, sprintAlpha, effectiveExpand, effectiveTargetWeight);
            case PIXEL_CANVAS, HYBRID -> renderPixelCanvas(
                    context, cx, cy, cfg, liveCanvas, targetKind, sprintAlpha, effectiveExpand, effectiveTargetWeight);
        }

        if (cfg.showHitmarker && (hitFlash > 0.01f || killFlash > 0.01f)) {
            renderHitmarker(context, cx, cy, hitFlash, killFlash);
        }
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private static void renderDynamicDefault(
            GuiGraphics context,
            int cx,
            int cy,
            CrosshairConfigData cfg,
            TargetKind targetKind,
            float sprintAlpha,
            float expand,
            float targetWeight) {
        boolean scaled = Math.abs(cfg.scale - 1.0f) > 0.01f;
        if (scaled) {
            var pose = context.pose();
            pose.pushPose();
            pose.translate(cx + 0.5F, cy + 0.5F, 0.0F);
            pose.scale(cfg.scale, cfg.scale, 1.0F);
            pose.translate(-0.5F, -0.5F, 0.0F);
            drawDynamicDefaultCentered(context, 0, 0, cfg, targetKind, sprintAlpha, expand, targetWeight);
            pose.popPose();
        } else {
            drawDynamicDefaultCentered(context, cx, cy, cfg, targetKind, sprintAlpha, expand, targetWeight);
        }
    }

    private static void drawDynamicDefaultCentered(
            GuiGraphics context,
            int cx,
            int cy,
            CrosshairConfigData cfg,
            TargetKind targetKind,
            float sprintAlpha,
            float expand,
            float targetWeight) {
        int activeArgb = resolveActiveColor(cfg, targetKind, targetWeight);
        int baseAlpha = (activeArgb >>> 24) & 0xFF;
        float clampedSprint = Mth.clamp(sprintAlpha, 0.0f, 1.0f);
        int dotAlpha = Math.round(baseAlpha * clampedSprint);
        int dotColor = (dotAlpha << 24) | (activeArgb & 0x00FFFFFF);
        // 极简 1×1 纯色微点，不叠加暗边光晕
        context.fill(cx, cy, cx + 1, cy + 1, dotColor);

        if (cfg.dynamicExpand) {
            float ringVis = Math.max(targetWeight, Math.min(1.0f, expand * 0.7f));
            if (ringVis > 0.03f) {
                int gap = 1 + Math.round(expand * 0.75f);
                int arm = 1;
                int tickAlpha = Math.round(baseAlpha * 0.85f * ringVis * clampedSprint);
                drawOuterMicroTicks(context, cx, cy, gap, arm, activeArgb & 0x00FFFFFF, tickAlpha, false);
            }
        }
    }

    private static void renderParametric(
            GuiGraphics context,
            int cx,
            int cy,
            CrosshairConfigData cfg,
            TargetKind targetKind,
            float sprintAlpha,
            float expand,
            float targetWeight) {
        int activeColor = resolveActiveColor(cfg, targetKind, targetWeight);
        int baseAlpha = (activeColor >>> 24) & 0xFF;
        int finalAlpha = Math.round(baseAlpha * Mth.clamp(sprintAlpha, 0.0f, 1.0f));
        int fillColor = (finalAlpha << 24) | (activeColor & 0x00FFFFFF);
        int outlineColor = withAlpha(HALO_SHADOW_RGB, Math.round(cfg.outlineAlpha * sprintAlpha));

        int dynGap = cfg.centerGap + (cfg.dynamicExpand ? Math.round(expand * 2.0f) : 0);
        boolean drawOutline = cfg.outline && cfg.outlineAlpha > 2;

        boolean scaled = Math.abs(cfg.scale - 1.0f) > 0.01f;
        var pose = context.pose();
        if (scaled) {
            pose.pushPose();
            pose.translate(cx + 0.5F, cy + 0.5F, 0.0F);
            pose.scale(cfg.scale, cfg.scale, 1.0F);
            pose.translate(-0.5F, -0.5F, 0.0F);
            cx = 0;
            cy = 0;
        }

        if (drawOutline) {
            drawParametricGeometry(context, cx, cy, cfg, dynGap, outlineColor, true);
        }
        drawParametricGeometry(context, cx, cy, cfg, dynGap, fillColor, false);

        if (scaled) {
            pose.popPose();
        }
    }

    private static void drawParametricGeometry(
            GuiGraphics g,
            int cx,
            int cy,
            CrosshairConfigData cfg,
            int gap,
            int color,
            boolean outlinePass) {
        int expandPx = outlinePass ? 1 : 0;
        int thick = cfg.armThickness;
        int tHalf = thick / 2;
        int odd = thick & 1;
        int len = cfg.armLength;

        if (cfg.centerDot || cfg.parametricShape == ParametricShape.DOT_ONLY) {
            int dot = cfg.dotSize;
            int dHalf = dot / 2;
            g.fill(cx - dHalf - expandPx, cy - dHalf - expandPx,
                    cx - dHalf + dot + expandPx, cy - dHalf + dot + expandPx, color);
        }

        switch (cfg.parametricShape) {
            case DOT_ONLY -> {
            }
            case TACTICAL_CROSS, T_CROSS -> {
                if (cfg.parametricShape == ParametricShape.TACTICAL_CROSS) {
                    g.fill(cx - tHalf - expandPx, cy - gap - len - expandPx,
                            cx - tHalf + thick + expandPx, cy - gap + expandPx, color);
                }
                g.fill(cx - tHalf - expandPx, cy + odd + gap - expandPx,
                        cx - tHalf + thick + expandPx, cy + odd + gap + len + expandPx, color);
                g.fill(cx - gap - len - expandPx, cy - tHalf - expandPx,
                        cx - gap + expandPx, cy - tHalf + thick + expandPx, color);
                g.fill(cx + odd + gap - expandPx, cy - tHalf - expandPx,
                        cx + odd + gap + len + expandPx, cy - tHalf + thick + expandPx, color);
            }
            case DIAGONAL_X -> {
                var pose = g.pose();
                pose.pushPose();
                pose.translate(cx, cy, 0.0F);
                pose.mulPose(Axis.ZP.rotationDegrees(45.0F));
                g.fill(-tHalf - expandPx, -gap - len - expandPx, -tHalf + thick + expandPx, -gap + expandPx, color);
                g.fill(-tHalf - expandPx, odd + gap - expandPx, -tHalf + thick + expandPx, odd + gap + len + expandPx, color);
                g.fill(-gap - len - expandPx, -tHalf - expandPx, -gap + expandPx, -tHalf + thick + expandPx, color);
                g.fill(odd + gap - expandPx, -tHalf - expandPx, odd + gap + len + expandPx, -tHalf + thick + expandPx, color);
                pose.popPose();
            }
            case HOLLOW_BOX -> {
                int r = Math.max(2, gap + len / 2);
                g.fill(cx - r - expandPx, cy - r - expandPx, cx + odd + r + expandPx, cy - r + thick + expandPx, color);
                g.fill(cx - r - expandPx, cy + odd + r - thick - expandPx, cx + odd + r + expandPx, cy + odd + r + expandPx, color);
                g.fill(cx - r - expandPx, cy - r + thick - expandPx, cx - r + thick + expandPx, cy + odd + r - thick + expandPx, color);
                g.fill(cx + odd + r - thick - expandPx, cy - r + thick - expandPx, cx + odd + r + expandPx, cy + odd + r - thick + expandPx, color);
            }
            case CIRCLE_RING -> {
                int r = Math.max(3, gap + len / 2);
                drawPixelCircle(g, cx, cy, r, Math.min(3, thick), expandPx, color);
            }
            case BRACKETS -> {
                int rx = Math.max(3, gap + 2);
                int ry = Math.max(3, len);
                int serif = Math.max(2, len / 2);
                g.fill(cx - rx - thick - expandPx, cy - ry - expandPx, cx - rx + expandPx, cy + odd + ry + expandPx, color);
                g.fill(cx - rx - expandPx, cy - ry - expandPx, cx - rx + serif + expandPx, cy - ry + thick + expandPx, color);
                g.fill(cx - rx - expandPx, cy + odd + ry - thick - expandPx, cx - rx + serif + expandPx, cy + odd + ry + expandPx, color);
                g.fill(cx + odd + rx - expandPx, cy - ry - expandPx, cx + odd + rx + thick + expandPx, cy + odd + ry + expandPx, color);
                g.fill(cx + odd + rx - serif - expandPx, cy - ry - expandPx, cx + odd + rx + expandPx, cy - ry + thick + expandPx, color);
                g.fill(cx + odd + rx - serif - expandPx, cy + odd + ry - thick - expandPx, cx + odd + rx + expandPx, cy + odd + ry + expandPx, color);
            }
        }
    }

    private static void drawPixelCircle(GuiGraphics g, int cx, int cy, int r, int thickness, int expandPx, int color) {
        for (int t = 0; t < thickness; t++) {
            int rad = Math.max(1, r - t);
            int x = rad;
            int y = 0;
            int err = 1 - rad;
            while (x >= y) {
                plotOctants(g, cx, cy, x, y, expandPx, color);
                y++;
                if (err < 0) {
                    err += 2 * y + 1;
                } else {
                    x--;
                    err += 2 * (y - x) + 1;
                }
            }
        }
    }

    private static void plotOctants(GuiGraphics g, int cx, int cy, int x, int y, int ep, int color) {
        g.fill(cx + x - ep, cy + y - ep, cx + x + 1 + ep, cy + y + 1 + ep, color);
        g.fill(cx + y - ep, cy + x - ep, cx + y + 1 + ep, cy + x + 1 + ep, color);
        g.fill(cx - y - ep, cy + x - ep, cx - y + 1 + ep, cy + x + 1 + ep, color);
        g.fill(cx - x - ep, cy + y - ep, cx - x + 1 + ep, cy + y + 1 + ep, color);
        g.fill(cx - x - ep, cy - y - ep, cx - x + 1 + ep, cy - y + 1 + ep, color);
        g.fill(cx - y - ep, cy - x - ep, cx - y + 1 + ep, cy - x + 1 + ep, color);
        g.fill(cx + y - ep, cy - x - ep, cx + y + 1 + ep, cy - x + 1 + ep, color);
        g.fill(cx + x - ep, cy - y - ep, cx + x + 1 + ep, cy - y + 1 + ep, color);
    }

    private static void renderPixelCanvas(
            GuiGraphics context,
            int cx,
            int cy,
            CrosshairConfigData cfg,
            @Nullable CrosshairPixelCanvas liveCanvas,
            TargetKind targetKind,
            float sprintAlpha,
            float expand,
            float targetWeight) {
        CustomCrosshairTextureCache.TextureView view = liveCanvas != null
                ? CustomCrosshairTextureCache.bindLiveCanvas(liveCanvas, cfg.pixelAutoOutline)
                : CustomCrosshairTextureCache.bindProfile(cfg.activeProfile(), cfg.pixelAutoOutline);

        float pulseScale = cfg.scale * (1.0f + (cfg.dynamicExpand ? expand * 0.08f : 0.0f));
        float r = 1.0f;
        float gCol = 1.0f;
        float b = 1.0f;
        if (cfg.dynamicColorTint && targetKind != TargetKind.NONE && targetWeight > 0.01f) {
            int targetRgb = targetKind == TargetKind.COMBAT ? cfg.combatColor : cfg.interactColor;
            int blended = SRETheme.blendColors(0xFFFFFFFF, (0xFF << 24) | (targetRgb & 0xFFFFFF), targetWeight);
            r = ((blended >> 16) & 0xFF) / 255.0f;
            gCol = ((blended >> 8) & 0xFF) / 255.0f;
            b = (blended & 0xFF) / 255.0f;
        }
        RenderSystem.setShaderColor(r, gCol, b, Mth.clamp(sprintAlpha, 0.0f, 1.0f));

        int intScale = Math.round(pulseScale);
        if (intScale >= 1 && Math.abs(pulseScale - intScale) < 0.01f) {
            int drawSize = view.size() * intScale;
            int x0 = cx - drawSize / 2;
            int y0 = cy - drawSize / 2;
            context.blit(view.textureId(), x0, y0, drawSize, drawSize,
                    0.0F, 0.0F, view.size(), view.size(), view.size(), view.size());
        } else {
            var pose = context.pose();
            pose.pushPose();
            pose.translate(cx, cy, 0.0F);
            pose.scale(pulseScale, pulseScale, 1.0F);
            float half = view.size() / 2.0F;
            pose.translate(-half, -half, 0.0F);
            context.blit(view.textureId(), 0, 0, view.size(), view.size(),
                    0.0F, 0.0F, view.size(), view.size(), view.size(), view.size());
            pose.popPose();
        }
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

        if (cfg.mode == CrosshairMode.HYBRID && cfg.dynamicExpand) {
            float ringVis = Math.max(targetWeight, Math.min(1.0f, expand * 0.7f));
            if (ringVis > 0.03f) {
                int halfSpan = Math.max(3, Math.round((view.size() * pulseScale) * 0.5f) + 1);
                int arm = targetKind == TargetKind.COMBAT ? 2 : 1;
                int activeArgb = resolveActiveColor(cfg, targetKind, targetWeight);
                int tickAlpha = Math.round(((activeArgb >>> 24) & 0xFF) * 0.85f * ringVis * Mth.clamp(sprintAlpha, 0.0f, 1.0f));
                drawOuterMicroTicks(context, cx, cy, halfSpan, arm, activeArgb & 0x00FFFFFF, tickAlpha, cfg.pixelAutoOutline);
            }
        }
    }

    private static int resolveActiveColor(CrosshairConfigData cfg, TargetKind targetKind, float targetWeight) {
        int activeColor = cfg.primaryColor;
        if (cfg.dynamicColorTint && targetWeight > 0.01f) {
            if (targetKind == TargetKind.INTERACTABLE) {
                activeColor = SRETheme.blendColors(cfg.primaryColor, cfg.interactColor, targetWeight);
            } else if (targetKind == TargetKind.COMBAT) {
                activeColor = SRETheme.blendColors(cfg.primaryColor, cfg.combatColor, targetWeight);
            }
        }
        return activeColor;
    }

    private static void drawOuterMicroTicks(
            GuiGraphics context,
            int cx,
            int cy,
            int gap,
            int arm,
            int rgb,
            int tickAlpha,
            boolean withShadow) {
        if (tickAlpha <= 0) {
            return;
        }
        int tickColor = withAlpha(rgb, tickAlpha);
        int tickShadow = withShadow ? withAlpha(HALO_SHADOW_RGB, Math.round(tickAlpha * 0.35f)) : 0;

        if (withShadow) {
            context.fill(cx - gap - arm - 1, cy - 1, cx - gap + 1, cy + 2, tickShadow);
            context.fill(cx + 1 + gap - 1, cy - 1, cx + 1 + gap + arm + 1, cy + 2, tickShadow);
            context.fill(cx - 1, cy - gap - arm - 1, cx + 2, cy - gap + 1, tickShadow);
            context.fill(cx - 1, cy + 1 + gap - 1, cx + 2, cy + 1 + gap + arm + 1, tickShadow);
        }
        context.fill(cx - gap - arm, cy, cx - gap, cy + 1, tickColor);
        context.fill(cx + 1 + gap, cy, cx + 1 + gap + arm, cy + 1, tickColor);
        context.fill(cx, cy - gap - arm, cx + 1, cy - gap, tickColor);
        context.fill(cx, cy + 1 + gap, cx + 1, cy + 1 + gap + arm, tickColor);
    }

    private static void renderHitmarker(GuiGraphics context, int cx, int cy, float hitFlash, float killFlash) {
        boolean isKill = killFlash > 0.01f;
        float intensity = Math.max(hitFlash, killFlash);
        int gap = Math.round(3.0f + (1.0f - intensity) * 2.5f);
        int len = isKill ? 5 : 4;
        int rgb = isKill ? (killFlash > 0.55f ? COMBAT_RED_RGB : KILL_GOLD_RGB) : PURE_WHITE_RGB;
        int color = withAlpha(rgb, Math.round(0xF0 * intensity));
        int shadow = withAlpha(HALO_SHADOW_RGB, Math.round(0x64 * intensity));

        var pose = context.pose();
        pose.pushPose();
        pose.translate(cx, cy, 0.0F);
        pose.mulPose(Axis.ZP.rotationDegrees(45.0F));
        drawTickH(context, -gap - len, 0, len, shadow, color);
        drawTickH(context, gap, 0, len, shadow, color);
        drawTickV(context, 0, -gap - len, len, shadow, color);
        drawTickV(context, 0, gap, len, shadow, color);
        pose.popPose();
    }

    private static void renderAttackIndicator(Minecraft client, LocalPlayer player, GuiGraphics context,
            int cx, int cy, float alphaFactor) {
        if (client.options.attackIndicator().get() != AttackIndicatorStatus.CROSSHAIR) {
            return;
        }
        float charge = player.getAttackStrengthScale(0.0F);
        if (charge < 1.0F) {
            int barW = 14;
            int left = cx - barW / 2;
            int top = cy + 8;
            int fillW = Math.round(charge * barW);
            context.fill(left - 1, top - 1, left + barW + 1, top + 2, withAlpha(HALO_SHADOW_RGB, Math.round(0x78 * alphaFactor)));
            context.fill(left, top, left + barW, top + 1, withAlpha(0x3A342C, Math.round(0x88 * alphaFactor)));
            if (fillW > 0) {
                context.fill(left, top, left + fillW, top + 1, withAlpha(PURE_WHITE_RGB, Math.round(0xE8 * alphaFactor)));
            }
        } else if (client.crosshairPickEntity instanceof LivingEntity living && living.isAlive()
                && !(living instanceof PlayerBodyEntity)) {
            int top = cy + 8;
            context.fill(cx - 2, top, cx + 2, top + 1, withAlpha(PURE_WHITE_RGB, Math.round(0xD8 * alphaFactor)));
        }
    }

    private static TargetKind resolveTargetKind(Minecraft client) {
        if (BlockInteractionHintHud.isLookingAtInteractableBlock(client)) {
            return TargetKind.INTERACTABLE;
        }
        Entity picked = client.crosshairPickEntity;
        if (picked instanceof PlayerBodyEntity) {
            return TargetKind.INTERACTABLE;
        }
        if (picked instanceof LivingEntity living && living.isAlive()) {
            return TargetKind.COMBAT;
        }
        HitResult hit = client.hitResult;
        if (hit instanceof EntityHitResult ehr) {
            Entity entity = ehr.getEntity();
            if (entity instanceof PlayerBodyEntity) {
                return TargetKind.INTERACTABLE;
            }
            if (entity instanceof LivingEntity living && living.isAlive()) {
                return TargetKind.COMBAT;
            }
        } else if (hit instanceof BlockHitResult bhr && client.level != null) {
            BlockPos pos = bhr.getBlockPos();
            BlockState state = client.level.getBlockState(pos);
            if (state.getBlock() instanceof DoorPartBlock || state.getMenuProvider(client.level, pos) != null) {
                return TargetKind.INTERACTABLE;
            }
        }
        return TargetKind.NONE;
    }

    private static boolean canRenderCrosshairForSpectator(Minecraft client) {
        if (client.gameMode != null && client.gameMode.getPlayerMode() != GameType.SPECTATOR) {
            return true;
        }
        HitResult hit = client.hitResult;
        if (hit instanceof EntityHitResult) {
            return true;
        }
        if (hit instanceof BlockHitResult bhr && client.level != null) {
            BlockPos pos = bhr.getBlockPos();
            return client.level.getBlockState(pos).getMenuProvider(client.level, pos) != null;
        }
        return false;
    }

    private static boolean suppressDynamicExpansion(Minecraft client, LocalPlayer player) {
        if (client == null || player == null || client.level == null) {
            return true;
        }
        if (player.hasEffect(MobEffects.BLINDNESS) || player.hasEffect(MobEffects.DARKNESS)) {
            return true;
        }
        BlockPos eye = BlockPos.containing(player.getEyePosition());
        int blockLight = client.level.getBrightness(LightLayer.BLOCK, eye);
        int skyLight = client.level.getBrightness(LightLayer.SKY, eye);
        return (blockLight <= 1 && skyLight <= 2) || BlackoutCinematicClient.hasLightModulation()
                || io.wifi.starrailexpress.client.DeathCinematicClient.isActive();
    }

    private static CrosshairConfigData safeConfig() {
        try {
            return SREClientConfig.instance().crosshairConfig();
        } catch (Throwable ignored) {
            return new CrosshairConfigData();
        }
    }

    private static void drawTickH(GuiGraphics g, int x, int cy, int len, int shadow, int color) {
        g.fill(x - 1, cy - 1, x + len + 1, cy + 1, shadow);
        g.fill(x, cy, x + len, cy + 1, color);
    }

    private static void drawTickV(GuiGraphics g, int cx, int y, int len, int shadow, int color) {
        g.fill(cx - 1, y - 1, cx + 1, y + len + 1, shadow);
        g.fill(cx, y, cx + 1, y + len, color);
    }

    private static int withAlpha(int rgb, int alpha) {
        return (Mth.clamp(alpha, 0, 255) << 24) | (rgb & 0x00FFFFFF);
    }
}
