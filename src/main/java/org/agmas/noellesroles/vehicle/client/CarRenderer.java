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
        // 炮镜相机在炮管上方，向下瞄准时不能让本车炮管盖住落点标记。
        if (TankSight.zoomed() && TankSight.gunner() == car) return;
        pose.pushPose();
        shadowRadius = (float) car.model().width * .66f;
        orient(car, delta, pose);
        CarModel.render(car.spec(), car, car.flags(), car.tickCount, delta, pose, buffers, light, 0);
        pose.popPose();
        super.render(car, yaw, delta, pose, buffers, light);
    }

    // 剑刃残影与车模必须使用相同的插值、悬挂和倾角。
    static void orient(VehicleEntity car, float delta, PoseStack pose) {
        pose.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(delta, car.yRotO, car.getYRot())));
        if (car.model().bike()) {
            pose.translate(0, car.bounce, 0);
            pose.mulPose(Axis.ZP.rotationDegrees(car.bank(delta)));
            return;
        }
        pose.translate(0, car.model().cushion + car.bounce, 0);
        pose.mulPose(Axis.XP.rotationDegrees(car.pitch));
        pose.mulPose(Axis.ZP.rotationDegrees(car.bank(delta)));
        pose.translate(0, -car.model().cushion, 0);
    }

    @Override public ResourceLocation getTextureLocation(VehicleEntity car) { return CarModel.TEXTURE; }
}
