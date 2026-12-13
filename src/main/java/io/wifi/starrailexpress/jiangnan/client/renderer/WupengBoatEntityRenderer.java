package io.wifi.starrailexpress.jiangnan.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.wifi.starrailexpress.cca.SREWorldBlackoutComponent;
import io.wifi.starrailexpress.jiangnan.client.mesh.JiangnanMeshPrimitives;
import io.wifi.starrailexpress.jiangnan.entity.WupengBoatEntity;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

public class WupengBoatEntityRenderer extends EntityRenderer<WupengBoatEntity> {
    public WupengBoatEntityRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 0.85f;
    }

    @Override
    public ResourceLocation getTextureLocation(WupengBoatEntity entity) {
        return JiangnanMeshPrimitives.WHITE_TEXTURE;
    }

    @Override
    public void render(WupengBoatEntity boat, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight) {
        poseStack.pushPose();
        float yaw = Mth.lerp(partialTick, boat.yRotO, boat.getYRot());
        float bob = Mth.sin((boat.tickCount + partialTick) * 0.09f) * 0.03f;
        float roll = Mth.cos((boat.tickCount + partialTick) * 0.07f) * 1.4f;
        poseStack.translate(0.0, bob, 0.0);
        poseStack.mulPose(Axis.YP.rotationDegrees(-yaw));
        poseStack.mulPose(Axis.ZP.rotationDegrees(roll));

        VertexConsumer vc = bufferSource.getBuffer(JiangnanMeshPrimitives.SOLID_PAINT);
        JiangnanMeshPrimitives.submitQuads(poseStack, vc, JiangnanMeshPrimitives.WUPENG_HULL, packedLight);

        // 船尾摇摆木橹
        float oar = boat.isDocked() ? 0.0f : Mth.sin(boat.getOarPhase()) * 22.0f;
        poseStack.pushPose();
        poseStack.translate(0.32f, 0.42f, -1.35f);
        poseStack.mulPose(Axis.YP.rotationDegrees(oar));
        poseStack.mulPose(Axis.XP.rotationDegrees(-18.0f));
        JiangnanMeshPrimitives.drawBoxImmediate(poseStack, vc, -0.035f, -0.035f, -1.15f, 0.035f, 0.035f, 0.25f,
                0.36f, 0.24f, 0.14f, 1.0f, packedLight);
        poseStack.popPose();

        // 船头朱砂红灯笼（随停电/黑夜事件同步熄灭）
        boolean lit = true;
        SREWorldBlackoutComponent blackout = SREWorldBlackoutComponent.KEY.get(boat.level());
        if (blackout != null && (blackout.blackOutRemainingTicks > 0 || blackout.isNightEventActive())) {
            lit = false;
        }
        int lanternLight = lit ? LightTexture.FULL_BRIGHT : packedLight;
        float swing = Mth.sin((boat.tickCount + partialTick) * 0.11f) * 5.0f;
        poseStack.pushPose();
        poseStack.translate(0.0f, 1.02f, 1.40f);
        poseStack.mulPose(Axis.ZP.rotationDegrees(swing));
        JiangnanMeshPrimitives.drawBoxImmediate(poseStack, vc, -0.10f, -0.32f, -0.10f, 0.10f, -0.06f, 0.10f,
                lit ? 0.96f : 0.38f, lit ? 0.28f : 0.36f, lit ? 0.18f : 0.36f, 1.0f, lanternLight);
        poseStack.popPose();

        // 水面水墨涟漪
        float ripple = (boat.tickCount + partialTick) * 0.04f % 1.0f;
        JiangnanMeshPrimitives.drawWaveRing(poseStack, vc, 0.04f, 0.95f + ripple * 0.35f, 1.05f + ripple * 0.35f,
                0.88f, 0.91f, 0.90f, (1.0f - ripple) * 0.38f, 16);

        poseStack.popPose();
        super.render(boat, entityYaw, partialTick, poseStack, bufferSource, packedLight);
    }
}
