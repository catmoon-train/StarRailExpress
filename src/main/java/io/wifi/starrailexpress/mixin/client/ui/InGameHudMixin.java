/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package io.wifi.starrailexpress.mixin.client.ui;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.doctor4t.ratatouille.client.lib.render.helpers.Easing;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.client.DeathCinematicClient;
import io.wifi.starrailexpress.client.ReporterTerminalClient;
import io.wifi.starrailexpress.client.ReviveCinematicClient;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.SansRenderer;
import io.wifi.starrailexpress.client.StaminaRenderer;
import io.wifi.starrailexpress.client.StatusBarHUD;
import io.wifi.starrailexpress.client.gui.CrosshairRenderer;
import io.wifi.starrailexpress.client.gui.OpeningPresentationCoordinator;
import io.wifi.starrailexpress.client.hud.HeldItemTooltipHud;
import io.wifi.starrailexpress.game.GameConstants;
import net.exmo.sre.camera.client.AdvancedCameraDirector;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.client.hud.MapStatusBarHudRenderer;
import org.jetbrains.annotations.NotNull;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.awt.*;

@Mixin(Gui.class)
public class InGameHudMixin {
    @Shadow
    @Final
    private Minecraft minecraft;
    @Unique
    private static final ResourceLocation TMM_HOTBAR_TEXTURE = SRE.watheId("hud/hotbar");
    @Unique
    private static final ResourceLocation TMM_HOTBAR_SELECTION_TEXTURE = SRE.watheId("hud/hotbar_selection");

    @Inject(method = "renderHotbarAndDecorations", at = @At("TAIL"))
    private void tmm$renderHud(GuiGraphics trueContext, DeltaTracker tickCounter, CallbackInfo ci) {

        if (SREClient.isInLobby)
            return;
        if (SREClient.gameComponent == null)
            return;
        if (!SREClient.shouldUseTrainHud()) {
            return;
        }
        LocalPlayer player = this.minecraft.player;
        if (player == null)
            return;
        // Font renderer = Minecraft.getInstance().font;

        StatusBarHUD.getInstance().render(trueContext, tickCounter.getRealtimeDeltaTicks());
        // 状态条与文字信息共用一套底部排版（TrainBottomHudLayout）：
        // 先画条，再往上排手持物品提示，两者不会互相压字。
        MapStatusBarHudRenderer.render(trueContext);
        StaminaRenderer.renderHud(player, trueContext, tickCounter.getGameTimeDeltaPartialTick(true));
        HeldItemTooltipHud.render(trueContext);
        SansRenderer.instance.tick(player, trueContext, tickCounter.getGameTimeDeltaPartialTick(true));
    }

    /**
     * 列车 HUD 接管「选中物品名」：原版那一行会固定画在 {@code guiHeight - 59}，
     * 正好压在状态条 / 体力条上，这里改由 {@link HeldItemTooltipHud} 统一排版。
     */
    @Inject(method = "renderSelectedItemName", at = @At("HEAD"), cancellable = true)
    private void tmm$replaceSelectedItemName(GuiGraphics context, CallbackInfo ci) {
        if (!HeldItemTooltipHud.replacesVanillaSelectedItemName()) {
            return;
        }
        if (this.minecraft.player == null || this.minecraft.player.isSpectator()) {
            return;
        }
        ci.cancel();
    }


    @WrapMethod(method = "renderHotbarAndDecorations")
    private void tmm$hideHotbarDuringCinematic(GuiGraphics context, DeltaTracker tickCounter,
            Operation<Void> original) {
        // 高级运镜动画期间整体跳过物品栏与装饰（含血量 / 经验 / 选中物品名 / 自定义火车 HUD），
        // 呈现与原版 F1 一致的纯净运镜画面。
        // 记者终端视角同理：只保留监控台/终端自己的画面，不显示自己的物品栏。
        if (AdvancedCameraDirector.shouldHideHudForCamera()
                || ReporterTerminalClient.isActive()
                || DeathCinematicClient.shouldHideHud()
                || org.agmas.noellesroles.client.CommandBlockFinaleClient.isActive()) {
            return;
        }
        original.call(context, tickCounter);
    }

    @WrapMethod(method = "renderCrosshair")
    private void tmm$renderHud(GuiGraphics context, DeltaTracker tickCounter, Operation<Void> original) {
        // 运镜动画期间、以及记者终端视角里都不绘制准星。
        if (AdvancedCameraDirector.shouldHideHudForCamera()
                || ReporterTerminalClient.isActive()
                || DeathCinematicClient.shouldHideHud()
                || org.agmas.noellesroles.client.CommandBlockFinaleClient.isActive()) {
            return;
        }
        if (SREClient.isInLobby) {
            original.call(context, tickCounter);
            return;
        }
        if (SREClient.shouldRenderVanillaHud()) {
            original.call(context, tickCounter);
            return;
        }

        // 因为wathe资源包的缘故，原版的攻击指示器基本上坏的
        LocalPlayer player = this.minecraft.player;
        if (player == null)
            return;
        CrosshairRenderer.renderCrosshair(this.minecraft, player, context, tickCounter);
    }

    @WrapMethod(method = "renderPlayerHealth")
    private void tmm$removeStatusBars(GuiGraphics context, Operation<Void> original) {
        if (DeathCinematicClient.shouldHideHud()
                || org.agmas.noellesroles.client.CommandBlockFinaleClient.isActive()) {
            return;
        }
        if (SREClient.shouldRenderVanillaHud()) {
            original.call(context);
        }
    }

    @WrapMethod(method = "renderExperienceBar")
    private void tmm$removeExperienceBar(GuiGraphics context, int x, Operation<Void> original) {
        if (DeathCinematicClient.shouldHideHud()
                || org.agmas.noellesroles.client.CommandBlockFinaleClient.isActive()) {
            return;
        }
        if (SREClient.shouldRenderVanillaHud()) {
            original.call(context, x);
        }
    }

    @WrapMethod(method = "renderTabList")
    private void tmm$removePlayerList(GuiGraphics context, DeltaTracker tickCounter, Operation<Void> original) {
        if (DeathCinematicClient.shouldHideHud()
                || org.agmas.noellesroles.client.CommandBlockFinaleClient.isActive()) {
            return;
        }
        if (SREClient.shouldRenderVanillaHud()) {
            original.call(context, tickCounter);
            return;
        }
        if (SREClient.gameComponent == null || (!SREClient.gameComponent.isRunning() && (SREClient.cached_player == null
                || SREClient.cached_player.isShiftKeyDown()))) {
            original.call(context, tickCounter);
            return;
        }
    }

    @WrapMethod(method = "renderExperienceLevel")
    private void tmm$removeExperienceLevel(GuiGraphics context, DeltaTracker tickCounter, Operation<Void> original) {
        if (DeathCinematicClient.shouldHideHud()
                || org.agmas.noellesroles.client.CommandBlockFinaleClient.isActive()) {
            return;
        }
        if (SREClient.shouldRenderVanillaHud()) {
            original.call(context, tickCounter);
        }
    }

    @WrapOperation(method = "renderItemHotbar", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lnet/minecraft/resources/ResourceLocation;IIII)V", ordinal = 0))
    private void tmm$overrideHotbarTexture(GuiGraphics instance, ResourceLocation texture, int x, int y, int width,
            int height, @NotNull Operation<Void> original) {
        if (SREClient.shouldRenderVanillaHud()) {
            original.call(instance, texture, x, y, width,
                    height);
            return;
        }
        original.call(instance, TMM_HOTBAR_TEXTURE, x, y, width,
                height);
    }

    @WrapOperation(method = "renderItemHotbar", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lnet/minecraft/resources/ResourceLocation;IIII)V", ordinal = 1))
    private void tmm$overrideHotbarSelectionTexture(GuiGraphics instance, ResourceLocation texture, int x, int y,
            int width, int height, @NotNull Operation<Void> original) {
        if (SREClient.shouldRenderVanillaHud()) {
            original.call(instance, texture, x, y, width,
                    height);
            return;
        }
        original.call(instance, TMM_HOTBAR_SELECTION_TEXTURE, x, y,
                width, height);
    }

    @WrapMethod(method = "renderCameraOverlays")
    private void tmm$moveSleepOverlayToUnderUI(GuiGraphics context, DeltaTracker tickCounter,
            Operation<Void> original) {
        // sleep overlay
        if (SREClient.shouldRenderVanillaHud()) {
            original.call(context, tickCounter);
            return;
        }
        if (this.minecraft.player != null && this.minecraft.player.getSleepTimer() > 0) {
            this.minecraft.getProfiler().push("sleep");

            float f = (float) this.minecraft.player.getSleepTimer();

            float g = Math.min(1, f / 30f);

            if (f > 100f) {
                g = 1 - (f - 100f) / 10f;
            }

            float fadeAlpha = Mth.lerp(Mth.clamp(Easing.SINE_IN.ease(g, 0, 1, 1), 0, 1), 0f, 1f);
            Color color = new Color(0.04f, 0f, 0.08f, fadeAlpha);
            context.fill(RenderType.guiOverlay(), 0, 0, context.guiWidth(), context.guiHeight(), color.getRGB());

            this.minecraft.getProfiler().pop();
        }
    }

    @WrapMethod(method = "renderSleepOverlay")
    private void tmm$removeSleepOverlayAndDoGameFade(GuiGraphics context, DeltaTracker tickCounter,
            Operation<Void> original) {
        if (SRE.isLobby) {
            original.call(context, tickCounter);
            return;
        }
        if (SREClient.gameComponent != null) {
            if (!OpeningPresentationCoordinator.shouldSuppressWorldFade()) {
                // game start / stop fade in / out
                float fadeIn = SREClient.gameComponent.getFade();
                if (fadeIn >= 0) {
                    this.minecraft.getProfiler().push("tmmFade");
                    float fadeAlpha = Mth.lerp(Math.min(fadeIn / GameConstants.FADE_TIME, 1), 0f, 1f);
                    Color color = new Color(0f, 0f, 0f, fadeAlpha);

                    context.fill(RenderType.guiOverlay(), 0, 0, context.guiWidth(), context.guiHeight(), color.getRGB());
                    this.minecraft.getProfiler().pop();
                }
            }
        }
        DeathCinematicClient.renderOverlay(context);
        ReviveCinematicClient.renderOverlay(context);
    }
}
