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

package io.wifi.starrailexpress.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.wifi.starrailexpress.client.DeathCinematicClient;
import io.wifi.starrailexpress.client.ReviveCinematicClient;
import io.wifi.starrailexpress.client.gui.ScopeOverlayRenderer;
import io.wifi.starrailexpress.client.gui.anim.GuiAnim;
import io.wifi.starrailexpress.util.AdventureUsable;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.level.GameType;
import org.agmas.noellesroles.client.RefugeeDesperadoClientFx;
import pro.fazeclan.river.stupid_express.client.modifier.split_personality.SplitPersonalityControlClient;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import com.mojang.blaze3d.vertex.PoseStack;


@Mixin(GameRenderer.class)
public class GameRendererMixin {
    @Shadow
    @Final
    Minecraft minecraft;

    @Inject(method = "render", at = @At("HEAD"))
    private void sre$beginGuiAnimFrame(DeltaTracker deltaTracker, boolean renderLevel, CallbackInfo ci) {
        GuiAnim.beginFrame();
    }

    // 世界已绘制且 GUI 投影已就绪；隐藏普通 HUD 时原版仍会调用 Gui.render。
    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/Gui;render(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/DeltaTracker;)V"))
    private void sre$renderRefugeeFilter(Gui gui, GuiGraphics graphics, DeltaTracker delta, Operation<Void> original) {
        RefugeeDesperadoClientFx.renderOverlay(graphics, delta);
        io.wifi.starrailexpress.client.cinematic.CinematicFeelClient.renderWorldOverlay(graphics, delta);
        if (!io.wifi.starrailexpress.SREClientConfig.instance().disableCustomLoadingScreen) {
            net.exmo.sre.loading.WorldJoinProgressHud.renderHudOverlay(graphics, delta);
        }
        original.call(gui, graphics, delta);
    }

    @WrapOperation(method = "shouldRenderBlockOutline", at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/player/Abilities;mayBuild:Z"))
    public boolean useOnBlock(Abilities instance, Operation<Boolean> original) {
        if (SplitPersonalityControlClient.isSecondControllingMain(this.minecraft))
            return true;
        if (this.minecraft.getCameraEntity() instanceof LivingEntity entity && entity.getMainHandItem().getItem() instanceof AdventureUsable)
            return true;
        return original.call(instance);
    }

    @WrapOperation(method = "renderItemInHand", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;getPlayerMode()Lnet/minecraft/world/level/GameType;"))
    private GameType sre$showFirstPersonHandWhenSplitMerged(MultiPlayerGameMode instance, Operation<GameType> original) {
        if (SplitPersonalityControlClient.isSecondMerged(this.minecraft)) {
            return GameType.ADVENTURE;
        }
        return original.call(instance);
    }

    @Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
    public void modifyFov(net.minecraft.client.Camera camera, float partialTick, boolean bobbing, CallbackInfoReturnable<Double> cir) {
        // 命令方块结局全员共享运镜 FOV 覆盖（最高优先级）
        float finaleFov = org.agmas.noellesroles.client.CommandBlockFinaleClient.getFovOverride(partialTick);
        if (finaleFov > 0f) {
            cir.setReturnValue((double) finaleFov);
            return;
        }
        if (DeathCinematicClient.isActive()) {
            cir.setReturnValue(DeathCinematicClient.modifyFov(cir.getReturnValue()));
            return;
        }
        float zoom = ScopeOverlayRenderer.getFovMultiplier();
        if (zoom < 0.999f) {
            cir.setReturnValue(cir.getReturnValue() * (double) zoom);
            return;
        }
        // 高级相机轨道的 FOV 覆盖（开镜优先级更高，故放在其后）。
        float advancedFov = net.exmo.sre.camera.client.AdvancedCameraDirector.getFovOverride(partialTick);
        if (advancedFov > 0f) {
            cir.setReturnValue((double) advancedFov);
            return;
        }
        double fov = cir.getReturnValue();
        if (bobbing) fov = io.wifi.starrailexpress.event.client.ClientGameplayEvents.WORLD_FOV
                .invoker().modify(minecraft.player, fov, partialTick);
        double finalFov = ReviveCinematicClient.modifyFov(fov)
                + io.wifi.starrailexpress.client.cinematic.CinematicFeelClient.getFovOffset(partialTick);
        cir.setReturnValue(finalFov);
    }

    @Inject(method = "bobView", at = @At("HEAD"), cancellable = true)
    private void tmm$noBobWhenScoped(PoseStack poseStack, float partialTick, CallbackInfo ci) {
        if (ScopeOverlayRenderer.getScopeProgress() > 0.2f || DeathCinematicClient.isCameraLocked()) {
            ci.cancel();
        }
    }

    @Inject(method = "renderItemInHand", at = @At("HEAD"), cancellable = true)
    private void tmm$hideHandDuringDeathCinematic(CallbackInfo ci) {
        if (DeathCinematicClient.isCameraLocked()) {
            ci.cancel();
        }
    }
}