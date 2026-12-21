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
import com.mojang.blaze3d.shaders.FogShape;
import com.mojang.blaze3d.systems.RenderSystem;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.AreasSettings;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.gui.ScopeOverlayRenderer;
import io.wifi.starrailexpress.client.render.ShaderPackFog;
import io.wifi.starrailexpress.content.item.SniperRifleItem;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.skybox.SkyboxRenderer;
import io.wifi.starrailexpress.jiangnan.client.JiangnanRenderArea;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.world.level.material.FogType;
import org.agmas.noellesroles.game.modes.echo.client.EchoHunterFogClient;
import net.minecraft.world.effect.MobEffects;
import org.agmas.noellesroles.client.VerticalLoopingMirrorClient;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LevelRenderer.class)
public abstract class WorldRendererMixin {
    @Unique private static boolean tmm$echoFogApplied;
    @Unique private static boolean tmm$nightFogApplied;

    @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;renderSky(Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;FLnet/minecraft/client/Camera;ZLjava/lang/Runnable;)V"))
    public void tmm$disableSky(LevelRenderer instance, Matrix4f matrix4f, Matrix4f projectionMatrix, float tickDelta,
            Camera camera, boolean thickFog, Runnable fogCallback, Operation<Void> original) {
        // 天空盒与「列车是否在移动」无关：地图配置开了天空盒，就一定要画出来。
        // 进了 renderSky 之后会被 SkyboxMixin 接管并取消原版天空，所以这里不会多画一遍原版天空。
        if (!SREClient.isTrainMoving() || io.wifi.starrailexpress.skybox.SkyboxRenderer.isActive())
            original.call(instance, matrix4f, projectionMatrix, tickDelta, camera, thickFog, fogCallback);
    }

    @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/FogRenderer;setupFog(Lnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/FogRenderer$FogMode;FZF)V"))
    public void tmm$applyBlizzardFog(Camera camera, FogRenderer.FogMode fogType, float viewDistance, boolean thickFog,
            float tickDelta, Operation<Void> original) {
        if (SRE.isLobby) {
            tmm$echoFogApplied = false;
            tmm$nightFogApplied = false;
            io.wifi.starrailexpress.client.render.ShaderPackFog.beginFrame();
            original.call(camera, fogType, viewDistance, thickFog, tickDelta);
            return;
        }
        boolean night = org.agmas.noellesroles.game.night.NightEvent.isActive(Minecraft.getInstance().level);
        if (tmm$nightFogApplied && !night) {
            original.call(camera, fogType, viewDistance, thickFog, tickDelta);
            tmm$nightFogApplied = false;
        }
        try {
            tmm$applyExistingFog(camera, fogType, viewDistance, thickFog, tickDelta, original);
        } finally {
            // 在现有地图雾、视野迷雾及液体雾之后统一封顶；F1、夜视、旁观均不能放宽上限。
            if (night) {
                tmm$nightFogApplied = true;
                float end = org.agmas.noellesroles.game.night.NightRoundState.fogEnd(RenderSystem.getShaderFogEnd());
                float start = org.agmas.noellesroles.game.night.NightRoundState.fogStart(RenderSystem.getShaderFogStart(), end);
                tmm$doFog(start, end);
            }
            if (fogType == FogRenderer.FogMode.FOG_TERRAIN
                    && io.wifi.starrailexpress.skybox.SkyboxRenderer.isSkyBlockedByEffects(camera)) {
                // 地图未启用自定义雾时，Iris 也需要捕获原版的失明、黑暗地形雾。
                io.wifi.starrailexpress.client.render.ShaderPackFog.capture();
            } else {
                io.wifi.starrailexpress.client.render.ShaderPackFog.refreshCapturedFog();
            }
        }
    }

    @Unique
    private void tmm$applyExistingFog(Camera camera, FogRenderer.FogMode fogType, float viewDistance, boolean thickFog,
                                     float tickDelta, Operation<Void> original) {
        if (VerticalLoopingMirrorClient.applyBottomFog(camera)) {
            io.wifi.starrailexpress.client.render.ShaderPackFog.capture();
            return;
        }
        float echoRadius=EchoHunterFogClient.radius(camera);
        if(echoRadius>0F) {
            tmm$echoFogApplied=true;
            LocalPlayer hunter=Minecraft.getInstance().player;
            // 底部镜像雾已经优先处理；液体/细雪交还原版及其既有 mixin。
            if(camera.getFluidInCamera()!=FogType.NONE) {
                original.call(camera,fogType,viewDistance,thickFog,tickDelta); return;
            }
            var vision=hunter.getEffect(ModEffects.VISION_FOG);
            if(vision!=null) {
                float end=EchoHunterFogClient.visionEnd(echoRadius,ModEffects.getVisionFogDistance(vision.getAmplifier()));
                tmm$doFog(Math.max(0F,end-2F),end); return;
            }
            if(hunter.hasEffect(MobEffects.BLINDNESS) || hunter.hasEffect(MobEffects.DARKNESS)) {
                original.call(camera,fogType,viewDistance,thickFog,tickDelta); return;
            }
            // 与 VISION_FOG 共用 2 格渐变、球形距离和 RenderSystem 世界雾，不画 HUD 暗角。
            tmm$doFog(Math.max(0F,echoRadius-2F),echoRadius); return;
        }
        if(tmm$echoFogApplied) {
            // 旁观/退出后的旧路径可能不设置雾，先明确还原再让原有地图/效果雾覆盖。
            original.call(camera,fogType,viewDistance,thickFog,tickDelta);
            tmm$echoFogApplied=false;
        }
        var level = Minecraft.getInstance().level;
        var areas = level == null ? null : AreasWorldComponent.KEY.get(level);
        boolean outsideJiangnan = areas != null && JiangnanRenderArea.isOutsideJiangnan(areas, level, camera);
        if (SREClient.shouldRenderVanillaHud()) {
            if (outsideJiangnan || SREClient.isGameRunning()) {
                original.call(camera, fogType, viewDistance, thickFog, tickDelta);
                sre$applySwastFog(camera);
            }
            return;
        }
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null)
            return;
        if (player.hasEffect(ModEffects.VISION_FOG)) {
            var instance = player.getEffect(ModEffects.VISION_FOG);
            float end = ModEffects.getVisionFogDistance(instance.getAmplifier());
            float start = Math.max(0.0f, end - 2.0f);
            tmm$doFog(start, end);
            return;
        }
        if (outsideJiangnan) {
            original.call(camera, fogType, viewDistance, thickFog, tickDelta);
            sre$applySwastFog(camera);
            return;
        }
        {
            if (SREClient.isPlayerAliveAndInSurvival() && SREClient.isGameRunning()) {
                AreasSettings settings = areas == null ? null : areas.areasSettings;
                if ((SREClient.trainComponent != null
                        && SREClient.trainComponent.isFoggy() && SREClient.isTrainMoving())
                        || (settings != null && settings.fogEnabled)) {

                    if (player.hasEffect(ModEffects.OTHERWORLD_AURA)) {
                        if (SREClient.gameComponent == null || !SREClient.gameComponent.canUseKillerFeatures(player)) {
                            tmm$doFog(0, 17);
                            return;
                        }
                    }
                    if (player.hasEffect(MobEffects.BLINDNESS)) {
                        if (player.hasEffect(ModEffects.TAROT_ASSEMBLY)) {
                            tmm$doFog(0, 20);
                            return;
                        }
                        tmm$doFog(0, 7);
                        return;
                    }
                    // 如果地图未自定义 fogEnd，则使用原默认值100
                    tmm$doFog(0,
                            settings == null ? 100.0F : settings.fogEnd,
                            settings == null ? AreasSettings.FogShape.SPHERE : settings.fogShape);
                } else {
                    original.call(camera, fogType, viewDistance, thickFog, tickDelta);
                }
                sre$applySwastFog(camera);
            }

        }
    }

    /** 仅调整本帧刚设置的普通地图雾或原版距离雾；特殊视野限制和夜间封顶仍优先。 */
    @Unique
    private static void sre$applySwastFog(Camera camera) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || camera.getEntity() != player || camera.getFluidInCamera() != FogType.NONE
                || !SREClient.isGameRunning() || !SREClient.isPlayerAliveAndInSurvival()
                || !SREClient.isRole(ModRoles.SWAST) || SkyboxRenderer.isSkyBlockedByEffects(camera)
                || org.agmas.noellesroles.game.night.NightEvent.isActive(player.level())
                || player.hasEffect(ModEffects.VISION_FOG) || player.hasEffect(ModEffects.OTHERWORLD_AURA)) return;

        var held = player.getMainHandItem();
        if (ScopeOverlayRenderer.isWantScoped() && held.is(TMMItems.SNIPER_RIFLE)
                && SniperRifleItem.hasScopeAttached(held)) {
            RenderSystem.setShaderFogStart(1_000_000F);
            RenderSystem.setShaderFogEnd(1_000_001F);
            // 丢弃地图雾已捕获的参数，防止 Iris 合成后再次覆盖镜内画面。
            ShaderPackFog.beginFrame();
        } else {
            RenderSystem.setShaderFogStart(RenderSystem.getShaderFogStart() * 1.5F);
            RenderSystem.setShaderFogEnd(RenderSystem.getShaderFogEnd() * 1.5F);
        }
    }

    @Unique
    private static void tmm$doFog(float fogStart, float fogEnd) {
        tmm$doFog(fogStart, fogEnd, AreasSettings.FogShape.SPHERE);
    }

    @Unique
    private static void tmm$doFog(float fogStart, float fogEnd, AreasSettings.FogShape fogShape) {
        FogRenderer.FogData fogData = new FogRenderer.FogData(FogRenderer.FogMode.FOG_SKY);

        fogData.start = fogStart;
        fogData.end = fogEnd;

        FogShape shape = FogShape.SPHERE;
        if (AreasSettings.FogShape.CYLINDER.equals(fogShape)) {
            shape = FogShape.CYLINDER;
        }
        fogData.shape = shape;

        RenderSystem.setShaderFogStart(fogData.start);
        RenderSystem.setShaderFogEnd(fogData.end);
        RenderSystem.setShaderFogShape(fogData.shape);
        io.wifi.starrailexpress.client.render.ShaderPackFog.capture();
    }

}
