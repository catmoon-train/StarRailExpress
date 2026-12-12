package org.agmas.noellesroles.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.world.entity.Entity;

/** 趴伏姿态的蟑螂外壳、头部、触角与六足模型；坐标以模型像素为单位。 */
final class SouthernCockroachModel extends EntityModel<Entity> {
    private final ModelPart root;
    private final ModelPart leftAntenna;
    private final ModelPart rightAntenna;

    SouthernCockroachModel() {
        root = layer().bakeRoot();
        leftAntenna = root.getChild("left_antenna");
        rightAntenna = root.getChild("right_antenna");
    }

    private static LayerDefinition layer() {
        MeshDefinition mesh = new MeshDefinition();
        var root = mesh.getRoot();
        // 身体横贴地面，头朝模型前方（-Z）；模型不借用人形骨架。
        root.addOrReplaceChild("abdomen", CubeListBuilder.create().texOffs(0, 0)
                .addBox(-5, -5, -9, 10, 4, 18), PartPose.ZERO);
        root.addOrReplaceChild("wing_left", CubeListBuilder.create().texOffs(0, 24)
                .addBox(-4.5F, -6, -5, 4.5F, 2, 12), PartPose.ZERO);
        root.addOrReplaceChild("wing_right", CubeListBuilder.create().texOffs(0, 24)
                .addBox(0, -6, -5, 4.5F, 2, 12), PartPose.ZERO);
        root.addOrReplaceChild("pronotum", CubeListBuilder.create().texOffs(32, 0)
                .addBox(-4, -1, -2, 8, 2, 4), PartPose.offset(0, -5, -8));
        root.addOrReplaceChild("head", CubeListBuilder.create().texOffs(32, 8)
                .addBox(-3, -2, -3, 6, 4, 5)
                .texOffs(48, 8).addBox(-2.5F, -2.5F, -2.3F, 1.4F, 1.2F, 1)
                .texOffs(53, 8).addBox(1.1F, -2.5F, -2.3F, 1.4F, 1.2F, 1),
                PartPose.offset(0, -5, -11));
        for (int side : new int[]{-1, 1}) {
            for (int pair = 0; pair < 3; pair++) {
                float z = -6 + pair * 6;
                float x = side > 0 ? 0 : -7;
                root.addOrReplaceChild("leg_" + side + "_" + pair, CubeListBuilder.create()
                                .texOffs(32, 16).addBox(x, -0.5F, -0.7F, 7, 1, 1.4F)
                                .texOffs(48, 24).addBox(side > 0 ? 6.2F : -7, 0, -0.45F, 0.8F, 3, 0.9F),
                        PartPose.offsetAndRotation(side * 4, -3, z, 0, side * (1 - pair) * 0.48F, 0));
            }
        }
        root.addOrReplaceChild("left_antenna", antenna(), PartPose.offsetAndRotation(-1.2F, -6, -13, 0, 0.32F, 0));
        root.addOrReplaceChild("right_antenna", antenna(), PartPose.offsetAndRotation(1.2F, -6, -13, 0, -0.32F, 0));
        return LayerDefinition.create(mesh, 64, 64);
    }

    private static CubeListBuilder antenna() {
        return CubeListBuilder.create().texOffs(36, 16).addBox(-0.45F, -0.45F, -10, 0.9F, 0.9F, 11);
    }

    @Override
    public void setupAnim(Entity entity, float walk, float speed, float age, float yaw, float pitch) {
        leftAntenna.xRot = (float) Math.sin(age * 0.08F) * 0.04F;
        rightAntenna.xRot = -leftAntenna.xRot;
    }

    @Override
    public void renderToBuffer(PoseStack poses, VertexConsumer consumer, int light, int overlay, int color) {
        root.render(poses, consumer, light, overlay, color);
    }
}
