package org.agmas.noellesroles.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

/** 趴伏的小蟑螂，头朝 -Z，双翼从胸背交界处展开。 */
final class SouthernCockroachModel extends EntityModel<Entity> {
    private final ModelPart root;
    private final ModelPart head;
    private final ModelPart eyes;
    private final ModelPart leftAntenna;
    private final ModelPart rightAntenna;
    private final ModelPart leftWing;
    private final ModelPart rightWing;

    SouthernCockroachModel() {
        root = layer().bakeRoot();
        head = root.getChild("head");
        eyes = head.getChild("eyes");
        leftAntenna = head.getChild("left_antenna");
        rightAntenna = head.getChild("right_antenna");
        leftWing = root.getChild("wing_left");
        rightWing = root.getChild("wing_right");
    }

    private static LayerDefinition layer() {
        MeshDefinition mesh = new MeshDefinition();
        var root = mesh.getRoot();
        root.addOrReplaceChild("abdomen", CubeListBuilder.create().texOffs(0, 0)
                .addBox(-5, -5, -9, 10, 4, 16)
                .texOffs(0, 0).addBox(-4, -4.8F, 7, 8, 3.6F, 2), PartPose.ZERO);
        root.addOrReplaceChild("wing_left", CubeListBuilder.create().texOffs(0, 24)
                .addBox(-4.5F, -1, 0, 4.5F, 2, 12), PartPose.offset(-0.1F, -5.1F, -5));
        root.addOrReplaceChild("wing_right", CubeListBuilder.create().texOffs(0, 24).mirror()
                .addBox(0, -1, 0, 4.5F, 2, 12), PartPose.offset(0.1F, -5.1F, -5));
        root.addOrReplaceChild("pronotum", CubeListBuilder.create().texOffs(32, 0)
                .addBox(-4, -1, -2, 8, 2, 4), PartPose.offset(0, -5, -8));
        var head = root.addOrReplaceChild("head", CubeListBuilder.create().texOffs(32, 8)
                .addBox(-4, -2.75F, -3, 8, 5.5F, 5)
                .texOffs(0, 48).addBox(-0.6F, 1.15F, -3.12F, 1.2F, 0.32F, 0.2F),
                PartPose.offset(0, -5, -11));
        // 贴图底部四块纯色依次用于眼睛、高光、腮红和触角尖。
        var eyes = CubeListBuilder.create();
        for (int side : new int[]{-1, 1}) {
            float cx = side * 2F;
            eyes.texOffs(0, 48).addBox(cx - 0.95F, -1.15F, 0, 1.9F, 2.3F, 0.55F)
                    .texOffs(12, 48).addBox(cx - 0.62F, -0.9F, -0.1F, 0.78F, 0.78F, 0.2F)
                    .texOffs(12, 48).addBox(cx + 0.26F, 0.48F, -0.1F, 0.36F, 0.36F, 0.2F);
            head.addOrReplaceChild("cheek_" + side, CubeListBuilder.create()
                    .texOffs(24, 48).addBox(-0.72F, 0, -0.15F, 1.44F, 0.65F, 0.25F)
                    .texOffs(0, 48).addBox(-side * 2.12F - 0.16F, -0.18F, -0.12F, 0.32F, 0.45F, 0.2F),
                    PartPose.offset(side * 2.8F, 1, -3));
            for (int pair = 0; pair < 3; pair++) {
                float z = -6 + pair * 6;
                float x = side > 0 ? 0 : -7;
                root.addOrReplaceChild("leg_" + side + "_" + pair, CubeListBuilder.create()
                                .texOffs(32, 16).addBox(x, -0.5F, -0.7F, 7, 1, 1.4F)
                                .texOffs(48, 24).addBox(side > 0 ? 6.2F : -7, 0, -0.45F, 0.8F, 3, 0.9F),
                        PartPose.offsetAndRotation(side * 4, -3, z, 0, side * (1 - pair) * 0.48F, 0));
            }
        }
        head.addOrReplaceChild("eyes", eyes, PartPose.offset(0, -0.5F, -3.45F));
        head.addOrReplaceChild("left_antenna", antenna(), PartPose.offset(-1.45F, -2.4F, -1));
        head.addOrReplaceChild("right_antenna", antenna(), PartPose.offset(1.45F, -2.4F, -1));
        return LayerDefinition.create(mesh, 64, 64);
    }

    private static CubeListBuilder antenna() {
        return CubeListBuilder.create().texOffs(36, 16).addBox(-0.35F, -0.35F, -7, 0.7F, 0.7F, 7)
                .texOffs(36, 48).addBox(-0.72F, -0.72F, -7.6F, 1.44F, 1.44F, 1.44F);
    }

    @Override
    public void setupAnim(Entity entity, float walk, float flight, float age, float yaw, float pitch) {
        // 世界模型和目标面前的小蟑螂共用实例，每次绘制都从当前状态计算姿势。
        float beat = Mth.sin(age * 2.25F);
        leftWing.yRot = -1.05F * flight;
        rightWing.yRot = -leftWing.yRot;
        leftWing.zRot = (0.54F + beat * 0.44F) * flight;
        rightWing.zRot = -leftWing.zRot;
        root.y = flight * (-0.9F + 0.23F * beat);
        head.zRot = 0.075F * Mth.sin(age * 0.105F);
        eyes.yScale = Mth.clamp(Math.abs((age + entity.getId() % 71) % 71F - 2F), 0.1F, 1F);
        leftAntenna.yRot = 0.48F + Mth.sin(age * 0.18F) * 0.1F;
        rightAntenna.yRot = -leftAntenna.yRot;
        leftAntenna.xRot = -0.54F + Mth.sin(age * 0.25F) * 0.09F;
        rightAntenna.xRot = -0.54F + Mth.sin(age * 0.25F + 1.4F) * 0.09F;
    }

    @Override
    public void renderToBuffer(PoseStack poses, VertexConsumer consumer, int light, int overlay, int color) {
        root.render(poses, consumer, light, overlay, color);
    }
}
