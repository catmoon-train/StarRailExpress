package org.agmas.noellesroles.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.PlayerModelPart;

import java.util.Map;

/** 独立的原版玩家骨架：脸、头发和手沿用本人皮肤，衣服、甲翅和触须跟随对应骨骼。 */
final class SouthernCockroachModel {
    private static final ResourceLocation WHITE = ResourceLocation.fromNamespaceAndPath("starrailexpress",
            "textures/entity/disguise/disguise_skin_white.png");
    private static final int COCOA = 0xFF512E2B, CHESTNUT = 0xFF955136, HAZEL = 0xFFBC7046;
    private static final int TOFFEE = 0xFFE19B60, CREAM = 0xFFFFE4AE, HONEY = 0xFFFFBA54;
    private static final int OVERLAY = OverlayTexture.NO_OVERLAY;
    private static final ModelPart CUBE = new ModelPart(CubeListBuilder.create()
            .addBox(-0.5F, -0.5F, -0.5F, 1, 1, 1).getCubes().stream().map(c -> c.bake(64, 64)).toList(), Map.of());

    private final boolean slim;
    private final PlayerModel<AbstractClientPlayer> model;

    SouthernCockroachModel(boolean slim) {
        this.slim = slim;
        model = new PlayerModel<>(LayerDefinition.create(PlayerModel.createMesh(CubeDeformation.NONE, slim),
                64, 64).bakeRoot(), slim);
        model.young = false;
    }

    void draw(AbstractClientPlayer player, PlayerSkin skin, PoseStack poses, MultiBufferSource buffers,
              float partial, int light, float flight, boolean closeUp) {
        float age = player.tickCount + partial;
        float headYaw = Mth.rotLerp(partial, player.yHeadRotO, player.yHeadRot)
                - Mth.rotLerp(partial, player.yBodyRotO, player.yBodyRot);
        model.crouching = !closeUp && player.isCrouching();
        model.attackTime = closeUp ? 0 : player.getAttackAnim(partial);
        model.setupAnim(player, player.walkAnimation.position(partial), closeUp ? 0 : player.walkAnimation.speed(partial),
                age, Mth.clamp(Mth.wrapDegrees(headYaw), -70, 70), player.getViewXRot(partial));
        if (closeUp) {
            // 突脸时看向镜头并伸手，不能用被扑玩家的朝向或皮肤。
            model.head.setRotation(0, 0, 0.09F * Mth.sin(age * 0.14F));
            model.hat.copyFrom(model.head);
            model.rightArm.setRotation(-1.82F, 0.25F, 0.35F + 0.13F * Mth.sin(age * 0.4F));
            model.leftArm.setRotation(-1.82F, -0.25F, -0.35F + 0.13F * Mth.sin(age * 0.4F));
            model.rightLeg.xRot = Mth.sin(age * 0.37F) * 0.33F;
            model.leftLeg.xRot = -model.rightLeg.xRot;
        }
        VertexConsumer face = buffers.getBuffer(RenderType.entityCutoutNoCull(skin.texture()));
        model.head.render(poses, face, light, OVERLAY);
        if (player.isModelPartShown(PlayerModelPart.HAT)) model.hat.render(poses, face, light, OVERLAY);
        model.rightArm.render(poses, face, light, OVERLAY);
        model.leftArm.render(poses, face, light, OVERLAY);

        VertexConsumer cloth = buffers.getBuffer(RenderType.entityCutoutNoCull(WHITE));
        model.body.render(poses, cloth, light, OVERLAY, CHESTNUT);
        model.rightLeg.render(poses, cloth, light, OVERLAY, COCOA);
        model.leftLeg.render(poses, cloth, light, OVERLAY, COCOA);
        poses.pushPose();
        model.body.translateAndRotate(poses);
        // 焦糖肚兜、绒领、短拉链和心形扣。
        box(poses, cloth, light, HAZEL, 0, 6.1F, -2, 6.4F, 8.8F, 0.4F);
        box(poses, cloth, light, COCOA, 0, 11, 0, 8.4F, 1.5F, 4.4F);
        box(poses, cloth, light, CREAM, 0, 0.9F, 0.35F, 8.8F, 1.8F, 5.9F);
        box(poses, cloth, light, TOFFEE, 0, 6.6F, -2.25F, 0.45F, 7.6F, 0.22F);
        box(poses, cloth, light, HONEY, 0, 3.3F, -2.5F, 1.65F, 1, 0.55F);
        box(poses, cloth, light, HONEY, 0, 3.95F, -2.5F, 0.8F, 0.6F, 0.55F);
        // 落地时甲翅合拢成一只小背包，滑翔时沿肩部展开。
        for (int side = -1; side <= 1; side += 2) {
            box(poses, cloth, light, HONEY, side * 0.67F, 2.65F, -2.5F, 1.1F, 0.75F, 0.55F);
            box(poses, cloth, light, TOFFEE, side * 2, 8.5F, -2.25F, 2.35F, 2.4F, 0.32F);
            box(poses, cloth, light, CREAM, side * 2, 7.5F, -2.45F, 2.35F, 0.45F, 0.3F);
            poses.pushPose();
            poses.translate(side * 0.1F / 16, 1.5F / 16, 2.4F / 16);
            poses.mulPose(Axis.ZP.rotation(-side * flight * (1.03F + 0.18F * Mth.sin(age * 1.7F))));
            box(poses, cloth, light, COCOA, side * 2, 5, 0.65F, 4, 10, 2.1F);
            box(poses, cloth, light, 0xFF743D2B, side * 2, 4.7F, 1.55F, 3.6F, 8.7F, 1.5F);
            box(poses, cloth, light, HAZEL, side * 2.7F, 2.8F, 2.3F, 0.65F, 3.2F, 0.28F);
            poses.popPose();
        }
        poses.popPose();
        for (int side = -1; side <= 1; side += 2) {
            poses.pushPose();
            (side < 0 ? model.rightArm : model.leftArm).translateAndRotate(poses);
            float center = side * (slim ? 0.5F : 1F), width = slim ? 3 : 4;
            box(poses, cloth, light, CHESTNUT, center, 2.4F, 0, width + 0.45F, 9.3F, 4.45F);
            box(poses, cloth, light, CREAM, center, 7, 0, width + 0.6F, 1.45F, 4.6F);
            poses.popPose();
            poses.pushPose();
            (side < 0 ? model.rightLeg : model.leftLeg).translateAndRotate(poses);
            box(poses, cloth, light, CHESTNUT, 0, 9.6F, -0.15F, 4.15F, 4.1F, 4.6F);
            box(poses, cloth, light, TOFFEE, 0, 7.9F, 0, 4.3F, 1.1F, 4.35F);
            box(poses, cloth, light, COCOA, 0, 11.55F, -0.23F, 4.22F, 0.9F, 4.85F);
            poses.popPose();
            poses.pushPose();
            model.head.translateAndRotate(poses);
            poses.translate(side * 2.35F / 16, -8F / 16, -0.8F / 16);
            poses.mulPose(Axis.ZP.rotation(side * (0.33F + 0.08F * Mth.sin(age * 0.19F + side))));
            poses.mulPose(Axis.XP.rotation(0.18F + 0.1F * Mth.cos(age * 0.17F)));
            box(poses, cloth, light, COCOA, 0, -1.8F, 0, 0.63F, 3.8F, 0.63F);
            poses.translate(0, -3.6F / 16, 0);
            poses.mulPose(Axis.ZP.rotation(side * 0.57F));
            box(poses, cloth, light, COCOA, 0, -1, 0, 0.52F, 2.25F, 0.52F);
            box(poses, cloth, light, HONEY, 0, -2.2F, 0, 1.4F, 1.4F, 1.4F);
            box(poses, cloth, light, CREAM, -0.25F, -2.48F, -0.71F, 0.5F, 0.5F, 0.12F);
            poses.popPose();
        }
    }

    /** 坐标和尺寸使用模型像素；各部件共用烘焙方块和同一张白贴图。 */
    private static void box(PoseStack poses, VertexConsumer out, int light, int color, float x, float y, float z,
                            float width, float height, float depth) {
        poses.pushPose();
        poses.translate(x / 16, y / 16, z / 16);
        poses.scale(width, height, depth);
        CUBE.render(poses, out, light, OVERLAY, color);
        poses.popPose();
    }
}
