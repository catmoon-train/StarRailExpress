package org.agmas.noellesroles.game.roles.neutral.rival_blades.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.packet.RivalBladesSyncS2CPacket;
import org.agmas.noellesroles.role_data.neutral.RivalBladesRoleData;
import org.joml.Matrix4f;

/**
 * 「对立双刀」3D 战袍披风渲染层：
 * 随移动速度、疾跑与下落动态飘扬，双刃分别呈现赤红与苍蓝鎏金镶边。
 */
public class RivalBladeCloakFeatureRenderer
        extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {

    private static final ResourceLocation WHITE_TEX =
            ResourceLocation.withDefaultNamespace("textures/block/white_concrete.png");

    public RivalBladeCloakFeatureRenderer(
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
        // 只有「该玩家当前应当披战袍」时才画本层：其它情况一律不画，
        // 这样一名玩家身上永远只有战袍或原版皮肤披风中的一件。
        if (!RivalBladesClientState.shouldRenderRivalCloak(entity.getUUID())) {
            return;
        }
        RivalBladesSyncS2CPacket.Entry entry = RivalBladesClientState.getEntry(entity.getUUID());
        if (entry == null) {
            return;
        }

        double speed = entity.getDeltaMovement().horizontalDistance();
        float swingWave = Mth.sin(ageInTicks * 0.18F + limbSwing * 0.45F) * (3.5F + limbSwingAmount * 9.0F);
        float baseTilt = 10.0F + Mth.clamp((float) speed * 125.0F + limbSwingAmount * 22.0F, 0.0F, 48.0F);
        if (entity.isFallFlying() || entity.getDeltaMovement().y < -0.15D) {
            baseTilt += 16.0F;
        }
        float lowerTilt = baseTilt * 0.42F + swingWave * 0.7F;

        int mainArgb;
        int trimArgb;
        if (entry.phaseOrdinal() != RivalBladesRoleData.Phase.DUELING.ordinal()) {
            mainArgb = 0xEE1E202B;
            trimArgb = 0xE6FFD166;
        } else if (entry.side() == 1) {
            mainArgb = 0xEE14223B;
            trimArgb = 0xE63399FF;
        } else {
            mainArgb = 0xEE35121B;
            trimArgb = 0xE6FF3344;
        }

        poseStack.pushPose();
        this.getParentModel().body.translateAndRotate(poseStack);
        poseStack.translate(0.0F, 0.02F, 0.145F);

        // 肩部护领
        VertexConsumer bodyVc = bufferSource.getBuffer(RenderType.entityTranslucent(WHITE_TEX));
        drawPanel(bodyVc, poseStack, -0.30F, -0.02F, -0.02F, 0.30F, 0.09F, 0.025F, mainArgb, packedLight);

        // 上段披风
        poseStack.mulPose(Axis.XP.rotationDegrees(baseTilt + swingWave * 0.35F));
        drawPanel(bodyVc, poseStack, -0.28F, 0.04F, -0.01F, 0.28F, 0.56F, 0.022F, mainArgb, packedLight);

        // 发光镶边（上段左右侧）
        VertexConsumer glowVc = bufferSource.getBuffer(RenderType.eyes(WHITE_TEX));
        drawPanel(glowVc, poseStack, -0.29F, 0.04F, -0.012F, -0.255F, 0.56F, 0.024F, trimArgb, 0x00F000F0);
        drawPanel(glowVc, poseStack, 0.255F, 0.04F, -0.012F, 0.29F, 0.56F, 0.024F, trimArgb, 0x00F000F0);

        // 下段披风摆尾
        poseStack.translate(0.0F, 0.56F, 0.0F);
        poseStack.mulPose(Axis.XP.rotationDegrees(lowerTilt));
        bodyVc = bufferSource.getBuffer(RenderType.entityTranslucent(WHITE_TEX));
        drawPanel(bodyVc, poseStack, -0.33F, 0.0F, -0.01F, 0.33F, 0.56F, 0.02F, mainArgb, packedLight);
        glowVc = bufferSource.getBuffer(RenderType.eyes(WHITE_TEX));
        drawPanel(glowVc, poseStack, -0.34F, 0.0F, -0.012F, -0.305F, 0.56F, 0.022F, trimArgb, 0x00F000F0);
        drawPanel(glowVc, poseStack, 0.305F, 0.0F, -0.012F, 0.34F, 0.56F, 0.022F, trimArgb, 0x00F000F0);
        drawPanel(glowVc, poseStack, -0.34F, 0.52F, -0.014F, 0.34F, 0.57F, 0.024F, trimArgb, 0x00F000F0);

        poseStack.popPose();
    }

    private static void drawPanel(VertexConsumer vc, PoseStack poseStack,
            float x0, float y0, float z0, float x1, float y1, float z1, int argb, int light) {
        PoseStack.Pose pose = poseStack.last();
        Matrix4f m = pose.pose();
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
