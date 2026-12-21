package org.agmas.noellesroles.vehicle.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.vehicle.VehicleEntity;

final class CarRenderer extends EntityRenderer<VehicleEntity> {
    CarRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 1.35f;
    }

    @Override public void render(VehicleEntity car, float yaw, float delta, PoseStack pose, MultiBufferSource buffers, int light) {
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(delta, car.yRotO, car.getYRot())));
        CarModel.render(car.spec(), car, car.flags(), car.tickCount, delta, pose, buffers, light);
        pose.popPose();
        super.render(car, yaw, delta, pose, buffers, light);
    }

    @Override public ResourceLocation getTextureLocation(VehicleEntity car) { return CarModel.TEXTURE; }
}
