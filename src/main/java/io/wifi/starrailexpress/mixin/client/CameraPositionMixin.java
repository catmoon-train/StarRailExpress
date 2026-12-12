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

package io.wifi.starrailexpress.mixin.client;

import io.wifi.starrailexpress.client.ReporterTerminalClient;
import io.wifi.starrailexpress.client.SecurityCameraClientState;
import net.minecraft.client.Camera;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
public abstract class CameraPositionMixin {


    @Shadow public abstract void setPosition(Vec3 vec3);

    @Shadow @Final private BlockPos.MutableBlockPos blockPosition;

//    @Inject(method = "setPosition(Lnet/minecraft/world/phys/Vec3;)V", at = @At("HEAD"), cancellable = true)
//    private void setPosition(Vec3 vec3, CallbackInfo ci) {
//
//        if (CameraViewHandler.isInSecurityMode()) {
//            BlockPos cameraPos = CameraViewHandler.getCurrentCameraPos();
//            if (cameraPos != null) {
//                // 将相机位置设置为摄像头位置
//                this.blockPosition.set(cameraPos.getX() + 0.5, cameraPos.getY() - 1.2, cameraPos.getZ() + 0.5);
//                ci.cancel();
//
//
//            }
//        }
//    }

    @Inject(method = "setup", at = @At(value = "INVOKE",
            shift = At.Shift.BEFORE,
            target = "Lnet/minecraft/world/entity/Entity;getViewYRot(F)F"),
            cancellable = true)
    public void setupCamera(BlockGetter blockGetter, Entity entity, boolean bl, boolean bl2, float f, CallbackInfo ci) {
        // 记者终端优先：查看戴摄像头盔玩家的视角
        if (ReporterTerminalClient.setupCamera((Camera) (Object) this, f)) {
            ci.cancel();
            return;
        }
        if (org.agmas.noellesroles.client.ZhangAngelLampClient.setupCamera((Camera) (Object) this, blockGetter, f)) {
            ci.cancel();
            return;
        }
        if (SecurityCameraClientState.setupCameraMod((Camera) (Object) this, blockGetter, entity, bl, bl2, f)) {
            ci.cancel();
        }
    }

}