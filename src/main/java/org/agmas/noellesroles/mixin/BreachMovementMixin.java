package org.agmas.noellesroles.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.modes.breach.BreachFootwork;
import org.agmas.noellesroles.game.modes.breach.BreachMode;
import org.agmas.noellesroles.game.modes.breach.BreachSprint;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 包住列车已计算好的步行、疾跑及技能修正，避免基础属性被覆盖或重复减速。 */
@Mixin(Player.class)
abstract class BreachMovementMixin implements BreachSprint.Access {
    @Unique private final BreachSprint breach$motion = new BreachSprint();

    @Override public BreachSprint breach$sprint() { return breach$motion; }

    @Inject(method = "aiStep", at = @At("HEAD"))
    private void breach$accelerate(CallbackInfo ci) {
        Player player = (Player)(Object)this;
        if (!BreachMode.controlsMovement(player)) {
            breach$motion.reset();
            return;
        }
        breach$motion.footwork.tick(player.onGround());
        boolean sprinting = player.isSprinting();
        if (!breach$motion.advance(player.tickCount, sprinting) && sprinting) player.setSprinting(false);
    }

    @WrapMethod(method = "jumpFromGround")
    private void breach$jump(Operation<Void> original) {
        Player player = (Player)(Object)this;
        if (!BreachMode.controlsMovement(player) || !player.onGround() || player.isPassenger()
                || player.isInWaterOrBubble() || player.isInLava() || player.onClimbable()) {
            original.call();
            return;
        }
        BreachFootwork feet = breach$motion.footwork;
        if (!feet.ready()) return;
        Vec3 before = player.getDeltaMovement();
        original.call();
        Vec3 after = player.getDeltaMovement();
        if (after.y <= 0 || after.y <= before.y) return;
        feet.jumped();
        double factor = feet.movement();
        // 首跳不变。后续跳跃不再叠加原版疾跑起跳的水平推力，保留原始跳高。
        if (factor < 1) player.setDeltaMovement(before.x*factor, after.y, before.z*factor);
    }

    @ModifyVariable(method = "travel", at = @At("HEAD"), argsOnly = true)
    private Vec3 breach$footwork(Vec3 input) {
        Player player = (Player)(Object)this;
        if (!player.isControlledByLocalInstance() || !BreachMode.controlsMovement(player) || player.isPassenger()
                || player.isInWaterOrBubble() || player.isInLava() || player.onClimbable() || player.isFallFlying()) return input;
        Vec3 velocity = player.getDeltaMovement();
        if (player.onGround() && BreachFootwork.braking(velocity, input, player.getYRot())) {
            float friction = player.level().getBlockState(player.getBlockPosBelowThatAffectsMyMovement()).getBlock().getFriction();
            double brake = BreachFootwork.brakeFactor(friction);
            player.setDeltaMovement(velocity.multiply(brake, 1, brake));
        }
        return breach$motion.footwork.scaleInput(input);
    }

    @WrapMethod(method = "getSpeed")
    private float breach$movement(Operation<Float> original) {
        float speed = original.call();
        Player player = (Player)(Object)this;
        float factor = BreachMode.movementFactor(player);
        if (factor != 1f && player.isSprinting()) factor *= breach$motion.speedFactor();
        return speed * factor;
    }
}
