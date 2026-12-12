package org.agmas.noellesroles.mixin.client.director;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.mortuusars.exposure.world.entity.CameraStandEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.agmas.noellesroles.client.DirectorClientScreens;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 导演相机架在未触发拍摄前仅对导演可见，触发拍摄后对所有玩家显示。
 */
@Mixin(EntityRenderDispatcher.class)
public abstract class DirectorCameraStandRenderMixin {

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private <E extends Entity> void sre$hideUnrevealedDirectorCameraStand(E entity, double x, double y, double z,
            float yaw, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int light,
            CallbackInfo ci) {
        if (entity instanceof CameraStandEntity stand && !DirectorClientScreens.shouldRenderCameraStand(stand)) {
            ci.cancel();
        }
    }
}
