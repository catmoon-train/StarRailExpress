package org.agmas.noellesroles.mixin.client.shinjuku;

import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import org.agmas.noellesroles.game.roles.shinjuku.client.ShinjukuMonitor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 在通用固定机位接管之前，只有正在观看新宿的客户端改用跟拍。 */
@Mixin(value = Camera.class, priority = 1200)
abstract class DuelMonitorMixin {
    @Inject(method = "setup", at = @At(value = "FIELD", target = "Lnet/minecraft/client/Camera;partialTickTime:F",
            opcode = org.objectweb.asm.Opcodes.PUTFIELD, shift = At.Shift.AFTER), cancellable = true)
    private void shinjuku$monitor(BlockGetter level, Entity entity, boolean detached, boolean reverse,
                                  float partial, CallbackInfo ci) {
        if (ShinjukuMonitor.setup((Camera)(Object)this, partial)) ci.cancel();
    }
}
