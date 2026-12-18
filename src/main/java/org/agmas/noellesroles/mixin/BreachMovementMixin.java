package org.agmas.noellesroles.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Entity.MovementEmission;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.modes.breach.BreachAcoustics;
import org.agmas.noellesroles.game.modes.breach.BreachFootwork;
import org.agmas.noellesroles.game.modes.breach.BreachMode;
import org.agmas.noellesroles.game.modes.breach.BreachMovement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Player.class)
abstract class BreachMovementMixin implements BreachMovement.Access {
    @Unique private final BreachMovement breach$motion = new BreachMovement();

    @Override public BreachMovement breach$motion() { return breach$motion; }

    @Inject(method = "aiStep", at = @At("HEAD"))
    private void breach$step(CallbackInfo ci) {
        Player player = (Player)(Object)this;
        if (!BreachMode.controlsMovement(player)) {
            breach$motion.reset();
            return;
        }
        breach$motion.tick(player.onGround());
        if (player.isSprinting()) player.setSprinting(false);
    }

    @Unique private static boolean breach$ordinary(Player player) {
        return !player.isPassenger() && !player.isInWaterOrBubble() && !player.isInLava()
                && !player.onClimbable() && !player.isFallFlying() && !player.getAbilities().flying;
    }

    @WrapMethod(method = "jumpFromGround")
    private void breach$jump(Operation<Void> original) {
        Player player = (Player)(Object)this;
        if (!player.onGround() || !BreachMode.controlsMovement(player) || !breach$ordinary(player)) {
            original.call();
            return;
        }
        BreachFootwork feet = breach$motion.footwork;
        if (!feet.ready()) return;
        double before = player.getDeltaMovement().y;
        original.call();
        if (player.getDeltaMovement().y > Math.max(0, before)) feet.jumped();
    }

    @WrapMethod(method = "travel")
    private void breach$travel(Vec3 input, Operation<Void> original) {
        Player player = (Player)(Object)this;
        if (!player.isControlledByLocalInstance() || !BreachMode.controlsMovement(player) || !breach$ordinary(player)) {
            original.call(input);
            return;
        }
        Vec3 from = player.position();
        original.call(breach$motion.steer(player, input));
        breach$motion.moved(player, from);
    }

    // 保留原版移动事件，只替换声音（包括组合地面和紫水晶额外的响声）。
    @ModifyReturnValue(method = "getMovementEmission", at = @At("RETURN"))
    private MovementEmission breach$steps(MovementEmission original) {
        Player player = (Player)(Object)this;
        if (!original.emitsSounds() || !BreachMode.controlsMovement(player) || !breach$ordinary(player)) return original;
        return original.emitsEvents() ? MovementEmission.EVENTS : MovementEmission.NONE;
    }

    @Inject(method = "playSound(Lnet/minecraft/sounds/SoundEvent;FF)V", at = @At("HEAD"), cancellable = true)
    private void breach$fall(SoundEvent event, float volume, float pitch, CallbackInfo ci) {
        if (BreachAcoustics.replacesLanding((Player)(Object)this, event)) ci.cancel();
    }
}
