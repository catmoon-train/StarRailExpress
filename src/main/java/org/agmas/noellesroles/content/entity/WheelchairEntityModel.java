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

package org.agmas.noellesroles.content.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;
import org.agmas.noellesroles.Noellesroles;

public class WheelchairEntityModel extends EntityModel<WheelchairEntity> {
	// This layer location should be baked with EntityRendererProvider.Context in
	// the entity renderer and passed into this model's constructor
	public static final ModelLayerLocation LAYER_LOCATION = 
        new ModelLayerLocation(Noellesroles.id("wheelchair"), "main");
    public static final ModelLayerLocation SEAT = new ModelLayerLocation(Noellesroles.id("modular_seat"), "main");
    public static LayerDefinition seatLayer() {
        return buildLayer(false);
    }
    private final ModelPart bb_main;
    private final ModelPart fourWheelFrame;
    public void showFourWheel(boolean enabled) {
        bb_main.visible = !enabled;
        if (fourWheelFrame!=null) fourWheelFrame.visible=enabled;
    }

	public WheelchairEntityModel(ModelPart root) {
		this.bb_main = root.getChild("bb_main");
        fourWheelFrame=root.hasChild("four_wheel")?root.getChild("four_wheel"):null;
        showFourWheel(false);
	}

	@SuppressWarnings("unused")
	public static LayerDefinition createBodyLayer() {
		return buildLayer(true);
	}

	private static LayerDefinition buildLayer(boolean wheels) {
		MeshDefinition meshdefinition = new MeshDefinition();
		PartDefinition partdefinition = meshdefinition.getRoot();

		CubeListBuilder frame = CubeListBuilder.create();
		if (wheels) {
			frame
				.texOffs(32, 32).addBox(6.0F, -1.0F, -2.0F, 1.0F, 1.0F, 6.0F, new CubeDeformation(0.0F))
				.texOffs(38, 46).addBox(6.0F, -7.0F, 3.0F, 1.0F, 6.0F, 1.0F, new CubeDeformation(0.0F))
				.texOffs(32, 39).addBox(6.0F, -7.0F, -3.0F, 1.0F, 1.0F, 6.0F, new CubeDeformation(0.0F))
				.texOffs(46, 40).addBox(6.0F, -6.0F, -3.0F, 1.0F, 6.0F, 1.0F, new CubeDeformation(0.0F))
				.texOffs(42, 46).addBox(-7.0F, -7.0F, 3.0F, 1.0F, 6.0F, 1.0F, new CubeDeformation(0.0F))
				.texOffs(46, 0).addBox(-7.0F, -7.0F, -3.0F, 1.0F, 1.0F, 6.0F, new CubeDeformation(0.0F))
				.texOffs(46, 7).addBox(-7.0F, -1.0F, -2.0F, 1.0F, 1.0F, 6.0F, new CubeDeformation(0.0F))
				.texOffs(46, 47).addBox(-7.0F, -6.0F, -3.0F, 1.0F, 6.0F, 1.0F, new CubeDeformation(0.0F))
				.texOffs(0, 49).addBox(-7.0F, -6.0F, 0.0F, 1.0F, 5.0F, 1.0F, new CubeDeformation(0.0F))
				.texOffs(4, 49).addBox(6.0F, -6.0F, 0.0F, 1.0F, 5.0F, 1.0F, new CubeDeformation(0.0F));
		}
		if (wheels) frame
		.texOffs(32, 30).addBox(-7.0F, -4.0F, 0.0F, 14.0F, 1.0F, 1.0F, new CubeDeformation(0.0F));
		frame.texOffs(0, 0).addBox(-5.0F, -6.0F, -7.0F, 10.0F, 2.0F, 13.0F, new CubeDeformation(0.0F));
		if (wheels) frame
		.texOffs(0, 15).addBox(5.0F, -13.0F, -6.0F, 1.0F, 2.0F, 15.0F, new CubeDeformation(0.0F))
		.texOffs(0, 32).addBox(-6.0F, -13.0F, -6.0F, 1.0F, 2.0F, 15.0F, new CubeDeformation(0.0F))
		.texOffs(32, 46).addBox(-6.0F, -11.0F, -1.0F, 1.0F, 6.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(46, 32).addBox(5.0F, -11.0F, -1.0F, 1.0F, 6.0F, 2.0F, new CubeDeformation(0.0F));
		PartDefinition bb_main = partdefinition.addOrReplaceChild("bb_main", frame, PartPose.offset(0.0F, 24.0F, 0.0F));

		if (wheels) bb_main.addOrReplaceChild("cube_r1", CubeListBuilder.create().texOffs(32, 15).addBox(-5.0F, -9.0F, -1.0F, 10.0F, 13.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, -8.0F, 7.0F, -0.3927F, 0.0F, 0.0F));

		if (wheels) bb_main.addOrReplaceChild("cube_r2", CubeListBuilder.create().texOffs(12, 49).addBox(0.0F, -1.0F, 0.0F, 1.0F, 5.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(8, 49).addBox(13.0F, -1.0F, 0.0F, 1.0F, 5.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-7.0F, -3.0F, -1.0F, 1.5708F, 0.0F, 0.0F));

        if (!wheels) {
            var rails=CubeListBuilder.create().texOffs(0,0).addBox(-7,-6,-16,14,2,32)
                .texOffs(0,16).addBox(-6,-4,-16,2,2,32)
                .texOffs(0,16).addBox(4,-4,-16,2,2,32);
            partdefinition.addOrReplaceChild("four_wheel",rails,PartPose.offset(0,24,0));
        }
		return LayerDefinition.create(meshdefinition, 64, 64);
	}

	@Override
	public void setupAnim(WheelchairEntity entity, float f, float g, float h, float i, float j) {
        showFourWheel(entity instanceof org.agmas.noellesroles.wheelchair.ModularWheelchairEntity chair && chair.isFourWheel());
        if (entity instanceof org.agmas.noellesroles.wheelchair.ModularWheelchairEntity bike
                && bike.frame() == org.agmas.noellesroles.wheelchair.ChairFrame.BICYCLE) bb_main.visible = false;
	}

	@Override
	public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer, int i, int j, int k) {
		bb_main.render(poseStack, vertexConsumer, i, j, k);
        if (fourWheelFrame!=null) fourWheelFrame.render(poseStack,vertexConsumer,i,j,k);
	}
}