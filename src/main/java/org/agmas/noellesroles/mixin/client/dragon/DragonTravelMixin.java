package org.agmas.noellesroles.mixin.client.dragon;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.dragon.DragonData;
import org.agmas.noellesroles.game.dragon.DragonFlight;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** 只替换驾驶者的飞行加速度，保留原版移动、碰撞和位置同步。 */
@Mixin(Player.class)
public abstract class DragonTravelMixin {
    @ModifyVariable(method = "travel", at = @At("HEAD"), argsOnly = true)
    private Vec3 dragon$steer(Vec3 input) {
        if (!((Object) this instanceof LocalPlayer pilot) || !DragonData.isFlying(pilot)
                || !DragonData.isDragon(pilot) || pilot.isSpectator() || pilot.isPassenger()
                || !pilot.getAbilities().mayfly) return input;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != pilot || mc.getCameraEntity() != pilot) return input;
        pilot.getAbilities().flying = true;
        int lift = (pilot.input.jumping ? 1 : 0) - (pilot.input.shiftKeyDown ? 1 : 0);
        pilot.setDeltaMovement(DragonFlight.steer(pilot.getDeltaMovement(), pilot.getYRot(), input.z, input.x,
                lift, mc.options.keySprint.isDown(), DragonFlight.clearance(pilot), pilot.getY(),
                DragonFlight.maxFeetY(pilot)));
        return Vec3.ZERO;
    }
}
