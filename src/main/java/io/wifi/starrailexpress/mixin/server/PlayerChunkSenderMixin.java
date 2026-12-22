package io.wifi.starrailexpress.mixin.server;

import io.wifi.starrailexpress.util.PendingChunkSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.server.network.PlayerChunkSender;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerChunkSender.class)
public abstract class PlayerChunkSenderMixin {
    @Shadow @Final @Mutable private LongSet pendingChunks;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void sre$protectPendingChunks(boolean memoryConnection, CallbackInfo ci) {
        pendingChunks = new PendingChunkSet(pendingChunks);
    }
}
