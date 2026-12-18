package org.agmas.noellesroles.mixin.client.breach;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.agmas.noellesroles.game.modes.biohazard.client.BioGunClientAnimState;
import org.agmas.noellesroles.game.modes.biohazard.content.BioGunItem;
import org.agmas.noellesroles.game.modes.breach.Arsenal;
import org.agmas.noellesroles.game.modes.breach.BreachOptics;
import org.agmas.noellesroles.game.modes.breach.client.BreachClient;
import org.spongepowered.asm.mixin.Mixin;

/** getFov 的 WORLD_FOV 只在开启视角晃动时触发，不能依赖它缩放狙击镜。 */
@Mixin(GameRenderer.class)
abstract class BreachFovMixin {
    @WrapMethod(method = "getFov")
    private double breach$zoom(Camera camera, float partial, boolean bobbing, Operation<Double> original) {
        double fov = original.call(camera, partial, bobbing);
        var mc = Minecraft.getInstance();
        if (!BreachClient.active() || mc.player == null || camera.getEntity() != mc.player
                || mc.player.isSpectator()
                || !(mc.player.getMainHandItem().getItem() instanceof BioGunItem gun)) return fov;
        float ads = BioGunClientAnimState.localAdsProgress();
        if (ads <= .002f) return fov;
        return fov * BreachOptics.zoom(ads, Arsenal.kindOf(gun.spec()).zoom);
    }
}
