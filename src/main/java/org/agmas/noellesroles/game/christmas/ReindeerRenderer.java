package org.agmas.noellesroles.game.christmas;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.wifi.starrailexpress.SRE;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;

/** 冲刺外观：蹄底为原点，头朝 -Z。复用纯白贴图，按部位着色。 */
@Environment(EnvType.CLIENT)
public final class ReindeerRenderer {
    private static final RenderType TYPE = RenderType.entityCutoutNoCull(SRE.id("textures/block/white.png"));
    private static final ModelPart MODEL = buildModel();
    private static final int CHESTNUT = 0xFF965431, CREAM = 0xFFFFE6BC, RED = 0xFFD52D32;

    private ReindeerRenderer() {}

    private static ModelPart buildModel() {
        MeshDefinition mesh = new MeshDefinition();
        var root = mesh.getRoot();
        root.addOrReplaceChild("body", CubeListBuilder.create()
                .addBox(-4.5F, -19, -8, 9, 9, 17)
                .addBox(-3.5F, -23, -10, 7, 9, 6), PartPose.ZERO);
        root.addOrReplaceChild("bib", CubeListBuilder.create()
                .addBox(-3.6F, -20, -10.2F, 7.2F, 7, 3)
                .addBox(-3.8F, -13, -7, 7.6F, 3.4F, 14)
                .addBox(-1.5F, -18, 8, 3, 4, 4), PartPose.ZERO);
        root.addOrReplaceChild("collar", CubeListBuilder.create().addBox(-3.8F, -21, -10.5F, 7.6F, 2, 7), PartPose.ZERO);
        root.addOrReplaceChild("bell", CubeListBuilder.create().addBox(-1.2F, -19.4F, -11.5F, 2.4F, 2.4F, 2), PartPose.ZERO);
        var head = CubeListBuilder.create().addBox(-3.5F, -5, -5, 7, 7, 7);
        var antlers = CubeListBuilder.create();
        var eyes = CubeListBuilder.create();
        for (int side : new int[]{-1, 1}) {
            head.addBox(side * 4.5F - 1.5F, -5, -1, 3, 2, 2);
            eyes.addBox(side * 3 - .65F, -3, -5.1F, 1.3F, 1.5F, 1.6F);
            antlers.addBox(side * 2 - .65F, -9, -1, 1.3F, 5, 1.3F)
                    .addBox(side * 4 - 2.5F, -9, -1, 5, 1.3F, 1.3F)
                    .addBox(side * 6 - .65F, -13, -1, 1.3F, 5, 1.3F)
                    .addBox(side * 3.5F - .6F, -11.5F, -1, 1.2F, 3, 1.3F);
        }
        root.addOrReplaceChild("head", head, PartPose.ZERO);
        root.addOrReplaceChild("antlers", antlers, PartPose.ZERO);
        root.addOrReplaceChild("eyes", eyes, PartPose.ZERO);
        root.addOrReplaceChild("muzzle", CubeListBuilder.create().addBox(-2.5F, -1, -8, 5, 3, 4), PartPose.ZERO);
        root.addOrReplaceChild("nose", CubeListBuilder.create().addBox(-1.3F, -1.8F, -9, 2.6F, 2, 2), PartPose.ZERO);
        root.addOrReplaceChild("leg", CubeListBuilder.create().addBox(-1.35F, 0, -1.35F, 2.7F, 11, 2.7F), PartPose.ZERO);
        root.addOrReplaceChild("hoof", CubeListBuilder.create().addBox(-1.5F, 10, -1.8F, 3, 2, 3.3F), PartPose.ZERO);
        return LayerDefinition.create(mesh, 64, 64).bakeRoot();
    }

    public static void render(AbstractClientPlayer player, float partial, PoseStack poses, MultiBufferSource buffers, int light) {
        VertexConsumer out = buffers.getBuffer(TYPE);
        float yaw = Mth.rotLerp(partial, player.yBodyRotO, player.yBodyRot);
        float stride = player.walkAnimation.position(partial) * .85F;
        float swing = Mth.cos(stride) * player.walkAnimation.speed(partial) * .8F;
        poses.pushPose();
        poses.mulPose(Axis.YP.rotationDegrees(180 - yaw));
        float scale = player.getScale() * .88F;
        poses.scale(-scale, -scale, scale);
        poses.translate(0, -Math.abs(swing) * .07F, 0);
        draw("body", CHESTNUT, poses, out, light);
        draw("bib", CREAM, poses, out, light);
        draw("collar", RED, poses, out, light);
        draw("bell", 0xFFFFC43D, poses, out, light);
        for (int i = 0; i < 4; i++) {
            poses.pushPose();
            poses.translate((i % 2 == 0 ? -3F : 3F) / 16, -12F / 16, (i < 2 ? -6F : 7F) / 16);
            poses.mulPose(Axis.XP.rotation(i == 0 || i == 3 ? swing : -swing));
            draw("leg", 0xFF784023, poses, out, light);
            draw("hoof", 0xFF392721, poses, out, light);
            poses.popPose();
        }
        poses.translate(0, -22F / 16, -9F / 16);
        float turn = Mth.wrapDegrees(Mth.rotLerp(partial, player.yHeadRotO, player.yHeadRot) - yaw);
        poses.mulPose(Axis.YP.rotationDegrees(-Mth.clamp(turn, -45F, 45F)));
        float pitch = Mth.lerp(partial, player.xRotO, player.getXRot());
        poses.mulPose(Axis.XP.rotationDegrees(Mth.clamp(pitch, -25F, 25F)));
        draw("head", CHESTNUT, poses, out, light);
        draw("antlers", 0xFFE8B775, poses, out, light);
        draw("eyes", 0xFF211818, poses, out, light);
        draw("muzzle", CREAM, poses, out, light);
        draw("nose", RED, poses, out, light);
        poses.popPose();
    }

    private static void draw(String part, int color, PoseStack poses, VertexConsumer out, int light) {
        MODEL.getChild(part).render(poses, out, light, OverlayTexture.NO_OVERLAY, color);
    }
}
