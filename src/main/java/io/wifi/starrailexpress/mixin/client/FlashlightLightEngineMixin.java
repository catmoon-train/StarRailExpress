package io.wifi.starrailexpress.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.lighting.BlockLightEngine;
import net.minecraft.world.level.lighting.LightEngine;
import org.agmas.noellesroles.client.FlashlightLight;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** 原版网格的方块光查询；不改天光、光传播或服务端光照。 */
@Mixin(LightEngine.class)
public abstract class FlashlightLightEngineMixin {
    @Shadow @Final protected LightChunkGetter chunkSource;

    @ModifyReturnValue(method = "getLightValue", at = @At("RETURN"))
    private int sre$flashlightBlockLight(int original, BlockPos pos) {
        if (original == 15 || !((Object) this instanceof BlockLightEngine)
                || !(chunkSource instanceof ClientChunkCache)) return original;
        return Math.max(original, FlashlightLight.blockLight(chunkSource.getLevel(), pos));
    }
}
