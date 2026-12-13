package org.agmas.noellesroles.mixin.client.general;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.agmas.noellesroles.client.dream.TrueDreamClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientLevel.class)
public abstract class TrueDreamDoorSyncMixin {
    @Inject(method = "setServerVerifiedBlockState", at = @At("HEAD"))
    private void noellesroles$forgetDreamDoor(BlockPos pos, BlockState state, int flags, CallbackInfo ci) {
        TrueDreamClient.onServerBlockUpdate((ClientLevel) (Object) this, pos);
    }
}
