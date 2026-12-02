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

package io.wifi.starrailexpress.content.anniversary.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.wifi.starrailexpress.content.anniversary.AnniversaryCandySyncPayload.PlayerCandyState;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * 渲染白色糖果升天后的「头顶两侧小翅膀」以及橙色糖果「自身亮光光环」。
 */
@Environment(EnvType.CLIENT)
public class AnniversaryCandyFeatureLayer
        extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {

    private static final ResourceLocation WHITE_TEX =
            ResourceLocation.withDefaultNamespace("textures/block/white_concrete.png");

    public AnniversaryCandyFeatureLayer(
            RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> renderer) {
        super(renderer);
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource bufferSource, int packedLight,
            AbstractClientPlayer entity, float limbSwing, float limbSwingAmount,
            float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        if (entity.isInvisible() || entity.isSpectator()) {
            return;
        }
        PlayerCandyState state = AnniversaryCandyClient.getState(entity.getUUID());
        if (state == null) {
            return;
        }

        if (state.whiteWingsTicks() > 0) {
            renderHeadWings(poseStack, bufferSource, entity, ageInTicks);
        }
        if (state.orangeGlowTicks() > 0) {
            renderOrangeHalo(poseStack, bufferSource, ageInTicks);
        }
    }

    private void renderHeadWings(PoseStack poseStack, MultiBufferSource bufferSource,
            AbstractClientPlayer entity, float ageInTicks) {
        VertexConsumer vc = bufferSource.getBuffer(RenderType.entityTranslucent(WHITE_TEX));
        float flap = Mth.sin(ageInTicks * 0.42F) * 22.0F;

        for (int side = -1; side <= 1; side += 2) {
            poseStack.pushPose();
            this.getParentModel().getHead().translateAndRotate(poseStack);
            poseStack.translate(side * 0.27F, -0.34F, 0.02F);
            poseStack.mulPose(Axis.YP.rotationDegrees(side * (18.0F + flap)));
            poseStack.mulPose(Axis.ZP.rotationDegrees(side * -14.0F));

            // 主羽翼 + 外侧羽尖 + 淡金饰边
            drawBox(vc, poseStack,
                    side > 0 ? 0.0F : -0.26F, -0.10F, -0.025F,
                    side > 0 ? 0.26F : 0.0F, 0.10F, 0.025F,
                    0xFFFDF8E8);
            drawBox(vc, poseStack,
                    side > 0 ? 0.22F : -0.40F, -0.16F, -0.02F,
                    side > 0 ? 0.40F : -0.22F, 0.04F, 0.02F,
                    0xFFFFF4D2);
            drawBox(vc, poseStack,
                    side > 0 ? 0.02F : -0.24F, -0.13F, -0.02F,
                    side > 0 ? 0.24F : -0.02F, -0.09F, 0.02F,
                    0xFFFFD878);
            poseStack.popPose();
        }
    }

    private void renderOrangeHalo(PoseStack poseStack, MultiBufferSource bufferSource, float ageInTicks) {
        VertexConsumer vc = bufferSource.getBuffer(RenderType.eyes(WHITE_TEX));
        float pulse = 0.85F + 0.15F * Mth.sin(ageInTicks * 0.35F);
        int r = Mth.clamp((int) (255 * pulse), 0, 255);
        int g = Mth.clamp((int) (185 * pulse), 0, 255);
        int b = Mth.clamp((int) (80 * pulse), 0, 255);
        int col = (0x88 << 24) | (r << 16) | (g << 8) | b;

        poseStack.pushPose();
        this.getParentModel().body.translateAndRotate(poseStack);
        poseStack.mulPose(Axis.YP.rotationDegrees(ageInTicks * 3.5F));
        drawBox(vc, poseStack, -0.42F, 0.02F, -0.42F, 0.42F, 0.08F, -0.36F, col);
        drawBox(vc, poseStack, -0.42F, 0.02F, 0.36F, 0.42F, 0.08F, 0.42F, col);
        drawBox(vc, poseStack, -0.42F, 0.02F, -0.36F, -0.36F, 0.08F, 0.36F, col);
        drawBox(vc, poseStack, 0.36F, 0.02F, -0.36F, 0.42F, 0.08F, 0.36F, col);
        poseStack.popPose();
    }

    private static void drawBox(VertexConsumer vc, PoseStack poseStack,
            float x0, float y0, float z0, float x1, float y1, float z1, int argb) {
        PoseStack.Pose pose = poseStack.last();
        Matrix4f m = pose.pose();
        int light = 0x00F000F0;
        int overlay = OverlayTexture.NO_OVERLAY;

        face(vc, m, pose, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, 0, 1, 0, argb, overlay, light);
        face(vc, m, pose, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, 0, -1, 0, argb, overlay, light);
        face(vc, m, pose, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, 0, 0, -1, argb, overlay, light);
        face(vc, m, pose, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, 0, 0, 1, argb, overlay, light);
        face(vc, m, pose, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, -1, 0, 0, argb, overlay, light);
        face(vc, m, pose, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, 1, 0, 0, argb, overlay, light);
    }

    private static void face(VertexConsumer vc, Matrix4f m, PoseStack.Pose pose,
            float x0, float y0, float z0, float x1, float y1, float z1,
            float x2, float y2, float z2, float x3, float y3, float z3,
            float nx, float ny, float nz, int argb, int overlay, int light) {
        vc.addVertex(m, x0, y0, z0).setColor(argb).setUv(0, 0).setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
        vc.addVertex(m, x1, y1, z1).setColor(argb).setUv(1, 0).setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
        vc.addVertex(m, x2, y2, z2).setColor(argb).setUv(1, 1).setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
        vc.addVertex(m, x3, y3, z3).setColor(argb).setUv(0, 1).setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
    }
}
