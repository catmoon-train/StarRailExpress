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

package io.wifi.starrailexpress.mixin.client.scenery;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.systems.RenderSystem;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.AreasSettings;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.jiangnan.client.JiangnanRenderArea;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.util.CubicSampler;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.client.YouluFreeCamClient;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.awt.*;

@Mixin(FogRenderer.class)
public class BackgroundRendererMixin {
    @Shadow
    private static float fogRed;
    @Shadow
    private static float fogGreen;
    @Shadow
    private static float fogBlue;

    @Unique
    private static String sre_cachedFogColorSpec = null;
    @Unique
    private static float[] sre_cachedFogColorRgb = null;

    @WrapOperation(method = "setupColor", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/CubicSampler;gaussianSampleVec3(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/util/CubicSampler$Vec3Fetcher;)Lnet/minecraft/world/phys/Vec3;"))
    private static Vec3 tmm$overrideFogColor(Vec3 pos, CubicSampler.Vec3Fetcher rgbFetcher, Operation<Vec3> original,
            @Local(argsOnly = true) ClientLevel world, @Local(argsOnly = true) Camera camera) {
        if (!SRE.isLobby) {
            float[] customRgb = sre_resolveCustomFogColor(world, camera);
            if (customRgb != null) {
                return new Vec3(customRgb[0], customRgb[1], customRgb[2]);
            }
        }
        if (SREClient.isTrainMoving() && world.getDayTime() == 18000) {
            Color color = new Color(0xE406060B, true);
            return new Vec3(color.getRed() / 255f, color.getGreen() / 255f, color.getBlue() / 255f);
        }

        return original.call(pos, rgbFetcher);
    }

    @Inject(method = "setupColor", at = @At("TAIL"))
    private static void sre$applyCustomFogColor(Camera camera, float partialTick, ClientLevel level,
            int renderDistance, float darkenWorldAmount, CallbackInfo ci) {
        if (SRE.isLobby || camera.getFluidInCamera() != FogType.NONE || YouluFreeCamClient.shouldBlackenFog()) {
            return;
        }
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || player.hasEffect(MobEffects.BLINDNESS) || player.hasEffect(MobEffects.DARKNESS)) {
            return;
        }
        float[] customRgb = sre_resolveCustomFogColor(level, camera);
        if (customRgb == null) {
            return;
        }
        fogRed = customRgb[0];
        fogGreen = customRgb[1];
        fogBlue = customRgb[2];
        RenderSystem.clearColor(customRgb[0], customRgb[1], customRgb[2], 0.0F);
    }

    @Unique
    @Nullable
    private static float[] sre_resolveCustomFogColor(ClientLevel level, Camera camera) {
        var areas = AreasWorldComponent.KEY.get(level);
        if (JiangnanRenderArea.isOutsideJiangnan(areas, level, camera)) {
            return null;
        }
        AreasSettings settings = areas.areasSettings;
        if (settings == null || settings.fogColor == null) {
            return null;
        }
        String spec = settings.fogColor.trim();
        if (spec.isEmpty()) {
            sre_cachedFogColorSpec = "";
            sre_cachedFogColorRgb = null;
            return null;
        }
        if (spec.equals(sre_cachedFogColorSpec)) {
            return sre_cachedFogColorRgb;
        }
        float[] parsed = sre_parseHexRgb(spec);
        sre_cachedFogColorSpec = spec;
        sre_cachedFogColorRgb = parsed;
        return parsed;
    }

    @Unique
    @Nullable
    private static float[] sre_parseHexRgb(String raw) {
        String s = raw.trim();
        if (s.startsWith("#")) {
            s = s.substring(1);
        } else if (s.startsWith("0x") || s.startsWith("0X")) {
            s = s.substring(2);
        }
        if (s.length() != 6) {
            return null;
        }
        for (int i = 0; i < 6; i++) {
            if (Character.digit(s.charAt(i), 16) < 0) {
                return null;
            }
        }
        try {
            int rgb = Integer.parseUnsignedInt(s, 16);
            return new float[] {
                    ((rgb >> 16) & 0xFF) / 255.0F,
                    ((rgb >> 8) & 0xFF) / 255.0F,
                    (rgb & 0xFF) / 255.0F
            };
        } catch (NumberFormatException ignored) {
            return null;
        }
    }
}
