package org.agmas.noellesroles.mixin.effects;

import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.content.effects.TrueDreamChunkLoader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChunkMap.class)
public abstract class TrueDreamChunkMapMixin {
    @Inject(method = "updateChunkTracking", at = @At("HEAD"), cancellable = true)
    private void noellesroles$keepDreamFocus(ServerPlayer player, CallbackInfo ci) {
        if (TrueDreamChunkLoader.maintainTracking(player)) ci.cancel();
    }
}
