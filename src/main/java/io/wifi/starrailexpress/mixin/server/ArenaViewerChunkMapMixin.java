package io.wifi.starrailexpress.mixin.server;

import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.game.roles.neutral.rival_blades.RivalBladesArenaViewer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChunkMap.class)
public abstract class ArenaViewerChunkMapMixin {
    @Inject(method = "updateChunkTracking", at = @At("HEAD"), cancellable = true)
    private void sre$keepArenaViewerChunks(ServerPlayer player, CallbackInfo ci) {
        if (RivalBladesArenaViewer.overridesChunkTracking(player)) ci.cancel();
    }
}
