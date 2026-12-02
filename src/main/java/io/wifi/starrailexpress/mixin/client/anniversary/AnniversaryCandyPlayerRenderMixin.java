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

package io.wifi.starrailexpress.mixin.client.anniversary;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.wifi.starrailexpress.content.anniversary.AnniversaryCandySyncPayload.PlayerCandyState;
import io.wifi.starrailexpress.content.anniversary.client.AnniversaryCandyClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 周年庆糖果玩家实体渲染增强：
 * <ul>
 *     <li>青色糖果：皮肤五彩斑斓变色</li>
 *     <li>白色糖果：升天期间逐渐发白</li>
 *     <li>橙色糖果：浑身发出亮光</li>
 *     <li>紫色糖果：在其他玩家视野内高速如直升机般旋转</li>
 * </ul>
 */
@Mixin(LivingEntityRenderer.class)
public abstract class AnniversaryCandyPlayerRenderMixin {

    @Unique
    private static final String RENDER_DESC =
            "(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;"
                    + "Lnet/minecraft/client/renderer/MultiBufferSource;I)V";

    @Unique
    private static final ThreadLocal<LivingEntity> SRE$CANDY_ENTITY = new ThreadLocal<>();

    @Inject(method = "render" + RENDER_DESC, at = @At("HEAD"))
    private void sre$captureEntity(LivingEntity entity, float entityYaw, float partialTicks,
            PoseStack poseStack, MultiBufferSource buffer, int packedLight, CallbackInfo ci) {
        SRE$CANDY_ENTITY.set(entity);
    }

    @Inject(method = "render" + RENDER_DESC, at = @At("RETURN"))
    private void sre$releaseEntity(LivingEntity entity, float entityYaw, float partialTicks,
            PoseStack poseStack, MultiBufferSource buffer, int packedLight, CallbackInfo ci) {
        SRE$CANDY_ENTITY.remove();
    }

    @WrapOperation(
            method = "render" + RENDER_DESC,
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/model/EntityModel;renderToBuffer("
                            + "Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V"))
    private void sre$applyCandyTint(EntityModel<?> instance, PoseStack poseStack, VertexConsumer buffer,
            int packedLight, int packedOverlay, int color, Operation<Void> original) {
        LivingEntity entity = SRE$CANDY_ENTITY.get();
        int outColor = color;
        int outLight = packedLight;
        if (entity instanceof Player player) {
            PlayerCandyState s = AnniversaryCandyClient.getState(player.getUUID());
            if (s != null) {
                if (s.cyanRainbowTicks() > 0) {
                    float hue = ((System.currentTimeMillis() % 2400L) / 2400.0F);
                    int rgb = Mth.hsvToRgb(hue, 0.85F, 1.0F);
                    outColor = (color & 0xFF000000) | (rgb & 0x00FFFFFF);
                } else if (s.whiteAscendTicks() > 0) {
                    float t = Mth.clamp(1.0F - (s.whiteAscendTicks() / 90.0F), 0.15F, 1.0F);
                    outColor = lerpTint(outColor, 0xFFFFFFFF, t);
                    outLight = 0x00F000F0;
                } else if (s.orangeGlowTicks() > 0) {
                    outColor = lerpTint(outColor, 0xFFFFD88A, 0.55F);
                    outLight = 0x00F000F0;
                }
            }
        }
        original.call(instance, poseStack, buffer, outLight, packedOverlay, outColor);
    }

    @Inject(method = "setupRotations(Lnet/minecraft/world/entity/LivingEntity;Lcom/mojang/blaze3d/vertex/PoseStack;FFFF)V", at = @At("TAIL"))
    private void sre$purpleHelicopterSpin(LivingEntity entity, PoseStack poseStack, float bob, float bodyYaw,
            float partialTick, float scale, CallbackInfo ci) {
        if (!(entity instanceof Player player)) {
            return;
        }
        PlayerCandyState s = AnniversaryCandyClient.getState(player.getUUID());
        if (s == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        boolean isSelf = mc != null && player == mc.player;
        if (s.pinkSpiralTicks() > 0) {
            float deg = ((player.tickCount + partialTick) * 32.0F) % 360.0F;
            poseStack.mulPose(Axis.YP.rotationDegrees(deg));
        } else if (!isSelf && s.purpleHeliTicks() > 0) {
            float deg = ((player.tickCount + partialTick) * 36.0F) % 360.0F;
            poseStack.mulPose(Axis.YP.rotationDegrees(deg));
        }
    }

    @Unique
    private static int lerpTint(int argbA, int rgbB, float t) {
        int a = (argbA >>> 24) & 0xFF;
        int ar = (argbA >> 16) & 0xFF, ag = (argbA >> 8) & 0xFF, ab = argbA & 0xFF;
        int br = (rgbB >> 16) & 0xFF, bg = (rgbB >> 8) & 0xFF, bb = rgbB & 0xFF;
        int r = Mth.clamp((int) Mth.lerp(t, ar, br), 0, 255);
        int g = Mth.clamp((int) Mth.lerp(t, ag, bg), 0, 255);
        int b = Mth.clamp((int) Mth.lerp(t, ab, bb), 0, 255);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }
}
