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
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.event.RenderClientLightLevel;
import org.agmas.noellesroles.client.CommandBlockSkyLight;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.util.Mth;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

@Mixin(LightTexture.class)
public abstract class TrueDarknessLightmapTextureManagerMixin {
    @WrapOperation(method = "updateLightTexture", at = @At(value = "INVOKE", target = "Lorg/joml/Vector3f;lerp(Lorg/joml/Vector3fc;F)Lorg/joml/Vector3f;", ordinal = 0))
    private Vector3f tmm$fuckYourBlueAssHueMojang(Vector3f instance, Vector3fc other, float t,
            Operation<Vector3f> original) {
        Vector3f sky = original.call(instance, other, t);
        CommandBlockSkyLight.tintSkyLight(sky);
        return sky;
    }

    @WrapOperation(method = "updateLightTexture", at = @At(value = "INVOKE", target = "Lorg/joml/Vector3f;lerp(Lorg/joml/Vector3fc;F)Lorg/joml/Vector3f;", ordinal = 6))
    private Vector3f tmm$trueDarknessAndSunLight(Vector3f instance, Vector3fc other, float t,
            Operation<Vector3f> original) {
        // 命令方块结局演出期间提供明亮通透的影院环境光，避免黑夜地图过暗看不清建筑与地形
        if (org.agmas.noellesroles.client.CommandBlockFinaleClient.isActive()) {
            return original.call(instance, new Vector3f(0.92f, 0.90f, 0.96f), 0.78f);
        }
        // 终末星空列车空间站处于深空黑夜时，保持柔和微暖中性白照明并保留明暗立体层次
        if (io.wifi.starrailexpress.station.client.StationAtmosphereClient.isActive()) {
            float amt = 0.62f * io.wifi.starrailexpress.station.client.StationAtmosphereClient.getIntensity();
            return original.call(instance, new Vector3f(0.94f, 0.94f, 0.96f), amt);
        }
        Minecraft client = Minecraft.getInstance();
        ClientLevel world = client.level;
        float light = RenderClientLightLevel.EVENT.invoker().renderClientLightLevel(instance, other, t);
        if (light >= 0) {
            return original.call(instance, new Vector3f(.8f, .8f, .8f), light);
        }
        if (client.player != null && world != null) {
            if (SREClient.isPlayerSpectatingOrCreative() && !client.player.isCreative()) {
                return original.call(instance, new Vector3f(.8f, .8f, .8f), 0.75f);
            } else {
                float amount = Mth.lerp(Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false),
                        SREClient.prevInstinctLightLevel, SREClient.instinctLightLevel);
                return original.call(instance, new Vector3f(.8f, .8f, .8f), amount);
            }
        }

        return original.call(instance, other, t);
    }

    /**
     * 每次光照贴图刷新前先算好本轮的停电压暗参数（逐像素重复判定豁免角色太浪费）。
     */
    @Inject(method = "updateLightTexture", at = @At("HEAD"))
    private void sre$prepareBlackoutDarken(float partialTicks, CallbackInfo ci) {
        io.wifi.starrailexpress.client.cinematic.BlackoutCinematicClient.beginLightmapUpdate();
    }

    /**
     * 【停电】压暗只作用在世界像素上，HUD 全亮像素 (15,15) 原样保留。
     *
     * <p>原版 UI（文字、物品图标）统一采样光照贴图的 (15,15) 像素，
     * 若跟着一起压暗，关灯时整个 HUD 与字体会变成近黑色。
     */
    @ModifyArgs(method = "updateLightTexture", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/platform/NativeImage;setPixelRGBA(III)V"))
    private void sre$darkenWorldPixelsOnly(Args args) {
        int x = (Integer) args.get(0);
        int y = (Integer) args.get(1);
        int color = (Integer) args.get(2);
        args.set(2, io.wifi.starrailexpress.client.cinematic.BlackoutCinematicClient
                .applyDarkenToLightPixel(x, y, color));
    }

    @ModifyVariable(method = "updateLightTexture", at = @At(value = "STORE"), ordinal = 2)
    private float tmm$keepSkylight(float value) {
        return value;
    }
}
