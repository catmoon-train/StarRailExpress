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
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.wheelchair.ModularWheelchairEntity;
import org.agmas.noellesroles.wheelchair.ChairFrame;
import org.agmas.noellesroles.wheelchair.client.ChairModuleRenderer;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;

public class WheelchairEntityRenderer extends LivingEntityRenderer<WheelchairEntity, WheelchairEntityModel> {
    private final ItemRenderer items;
    private static final ResourceLocation TEXTURE = Noellesroles.id("textures/entity/wheelchair.png");

    public WheelchairEntityRenderer(EntityRendererProvider.Context context) {
        this(context,WheelchairEntityModel.LAYER_LOCATION);
    }
    public WheelchairEntityRenderer(EntityRendererProvider.Context context, net.minecraft.client.model.geom.ModelLayerLocation layer) {
        super(context,new WheelchairEntityModel(context.bakeLayer(layer)),0.5f);
        items = context.getItemRenderer();
    }

    @Override
    public void render(WheelchairEntity entity, float yaw, float delta, PoseStack pose,
                       MultiBufferSource buffers, int light) {
        if (!(entity instanceof ModularWheelchairEntity chair)) {
            super.render(entity, yaw, delta, pose, buffers, light);
            return;
        }
        var body = chair.bodyPose(delta);
        float heading = Mth.rotLerp(delta, chair.yRotO, chair.getYRot());
        pose.pushPose();
        pose.translate(0, body.height(), 0);
        pose.mulPose(Axis.YP.rotationDegrees(-heading));
        pose.mulPose(body.rotation());
        if (chair.frame() == ChairFrame.BICYCLE && !chair.isInvisible()) {
            ChairModuleRenderer.drawBicycleFrame(items, pose, buffers, light, chair.level());
        }
        // 父渲染器还会应用车体朝向。
        pose.mulPose(Axis.YP.rotationDegrees(heading));
        super.render(entity, yaw, delta, pose, buffers, light);
        pose.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(WheelchairEntity entity) {
        return TEXTURE;
    }
}