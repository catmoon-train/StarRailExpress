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
        var mesh = new MeshDefinition();
        mesh.getRoot().addOrReplaceChild("bb_main", CubeListBuilder.create()
            .texOffs(0,0).addBox(-5,-6,-7,10,2,13)
            .texOffs(0,32).addBox(-5,-17,5,10,11,2), PartPose.offset(0,24,0));
        return LayerDefinition.create(mesh,64,64);
    }
    private final ModelPart bb_main;

	public WheelchairEntityModel(ModelPart root) {
		this.bb_main = root.getChild("bb_main");
	}

	@SuppressWarnings("unused")
	public static LayerDefinition createBodyLayer() {
		MeshDefinition meshdefinition = new MeshDefinition();
		PartDefinition partdefinition = meshdefinition.getRoot();

		PartDefinition bb_main = partdefinition.addOrReplaceChild("bb_main", CubeListBuilder.create().texOffs(32, 32).addBox(6.0F, -1.0F, -2.0F, 1.0F, 1.0F, 6.0F, new CubeDeformation(0.0F))
		.texOffs(38, 46).addBox(6.0F, -7.0F, 3.0F, 1.0F, 6.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(32, 39).addBox(6.0F, -7.0F, -3.0F, 1.0F, 1.0F, 6.0F, new CubeDeformation(0.0F))
		.texOffs(46, 40).addBox(6.0F, -6.0F, -3.0F, 1.0F, 6.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(32, 30).addBox(-7.0F, -4.0F, 0.0F, 14.0F, 1.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(42, 46).addBox(-7.0F, -7.0F, 3.0F, 1.0F, 6.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(46, 0).addBox(-7.0F, -7.0F, -3.0F, 1.0F, 1.0F, 6.0F, new CubeDeformation(0.0F))
		.texOffs(46, 7).addBox(-7.0F, -1.0F, -2.0F, 1.0F, 1.0F, 6.0F, new CubeDeformation(0.0F))
		.texOffs(46, 47).addBox(-7.0F, -6.0F, -3.0F, 1.0F, 6.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(0, 49).addBox(-7.0F, -6.0F, 0.0F, 1.0F, 5.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(4, 49).addBox(6.0F, -6.0F, 0.0F, 1.0F, 5.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(0, 0).addBox(-5.0F, -6.0F, -7.0F, 10.0F, 2.0F, 13.0F, new CubeDeformation(0.0F))
		.texOffs(0, 15).addBox(5.0F, -13.0F, -6.0F, 1.0F, 2.0F, 15.0F, new CubeDeformation(0.0F))
		.texOffs(0, 32).addBox(-6.0F, -13.0F, -6.0F, 1.0F, 2.0F, 15.0F, new CubeDeformation(0.0F))
		.texOffs(32, 46).addBox(-6.0F, -11.0F, -1.0F, 1.0F, 6.0F, 2.0F, new CubeDeformation(0.0F))
		.texOffs(46, 32).addBox(5.0F, -11.0F, -1.0F, 1.0F, 6.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offset(0.0F, 24.0F, 0.0F));

		PartDefinition cube_r1 = bb_main.addOrReplaceChild("cube_r1", CubeListBuilder.create().texOffs(32, 15).addBox(-5.0F, -9.0F, -1.0F, 10.0F, 13.0F, 2.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(0.0F, -8.0F, 7.0F, -0.3927F, 0.0F, 0.0F));

		PartDefinition cube_r2 = bb_main.addOrReplaceChild("cube_r2", CubeListBuilder.create().texOffs(12, 49).addBox(0.0F, -1.0F, 0.0F, 1.0F, 5.0F, 1.0F, new CubeDeformation(0.0F))
		.texOffs(8, 49).addBox(13.0F, -1.0F, 0.0F, 1.0F, 5.0F, 1.0F, new CubeDeformation(0.0F)), PartPose.offsetAndRotation(-7.0F, -3.0F, -1.0F, 1.5708F, 0.0F, 0.0F));

		return LayerDefinition.create(meshdefinition, 64, 64);
	}

	@Override
	public void setupAnim(WheelchairEntity entity, float f, float g, float h, float i, float j) {
	}

	@Override
	public void renderToBuffer(PoseStack poseStack, VertexConsumer vertexConsumer, int i, int j, int k) {
		bb_main.render(poseStack, vertexConsumer, i, j, k);
	}
}