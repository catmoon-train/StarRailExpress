package org.agmas.noellesroles.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.role.ModRoles;
import org.joml.Matrix4f;

/**
 * Him 专属「纯白辉光双瞳」渲染层。
 * 使用加色发光渲染类型，无视场景光照，在黑暗中呈现出刺眼纯白双瞳与微脉动横向圣光耀斑。
 */
@Environment(EnvType.CLIENT)
public class HimEyesFeatureRenderer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {

    public HimEyesFeatureRenderer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
            AbstractClientPlayer entity, float limbSwing, float limbSwingAmount,
            float partialTicks, float ageInTicks, float netHeadYaw, float headPitch) {
        if (entity == null || entity.isSpectator() || entity.isInvisible() || entity.level() == null) {
            return;
        }
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(entity.level());
        if (game == null || !game.isRole(entity, ModRoles.HIM)) {
            return;
        }

        float pulse = 0.85F + 0.15F * Mth.sin(ageInTicks * 0.22F);

        poseStack.pushPose();
        this.getParentModel().head.translateAndRotate(poseStack);

        VertexConsumer vc = buffer.getBuffer(RenderType.lightning());
        Matrix4f mat = poseStack.last().pose();

        // Minecraft 玩家头部模型：宽 8px (-0.25..0.25)，高 8px (-0.5..0)，前表面在 z = -0.25
        // 左右眼位于 y ≈ -0.25..-0.1875，x ≈ ±0.0625..±0.1875
        float zCore = -0.253F;
        float zGlow = -0.256F;
        float zFlare = -0.259F;

        for (int side : new int[] { -1, 1 }) {
            float cx = side * 0.125F;
            float cy = -0.218F;

            // 1. 纯白高亮核心瞳孔
            quad(vc, mat, cx - 0.058F, cy - 0.028F, cx + 0.058F, cy + 0.028F, zCore, 255, 255, 255, 255);
            // 2. 外溢青白辉光层
            quad(vc, mat, cx - 0.088F * pulse, cy - 0.048F * pulse, cx + 0.088F * pulse, cy + 0.048F * pulse,
                    zGlow, 185, 232, 255, 135);
            // 3. 横向细长圣光耀斑（神明威压拉丝感）
            quad(vc, mat, cx - 0.175F * pulse, cy - 0.012F, cx + 0.175F * pulse, cy + 0.012F,
                    zFlare, 225, 245, 255, 110);
        }

        poseStack.popPose();
    }

    private static void quad(VertexConsumer vc, Matrix4f mat, float x0, float y0, float x1, float y1, float z,
            int r, int g, int b, int a) {
        vc.addVertex(mat, x0, y0, z).setColor(r, g, b, a);
        vc.addVertex(mat, x0, y1, z).setColor(r, g, b, a);
        vc.addVertex(mat, x1, y1, z).setColor(r, g, b, a);
        vc.addVertex(mat, x1, y0, z).setColor(r, g, b, a);
        // 背面双面可见，避免视角裁剪
        vc.addVertex(mat, x1, y0, z).setColor(r, g, b, a);
        vc.addVertex(mat, x1, y1, z).setColor(r, g, b, a);
        vc.addVertex(mat, x0, y1, z).setColor(r, g, b, a);
        vc.addVertex(mat, x0, y0, z).setColor(r, g, b, a);
    }
}
