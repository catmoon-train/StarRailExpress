package io.wifi.starrailexpress.mixin.compat.sodium;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.caffeinemc.mods.sodium.client.world.cloned.ClonedChunkSection;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.chunk.DataLayer;
import org.agmas.noellesroles.client.FlashlightLight;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = ClonedChunkSection.class, remap = false)
public abstract class FlashlightChunkLightMixin {
    @ModifyReturnValue(method = "copyLightArray", at = @At("RETURN"))
    private static DataLayer sre$copyFlashlightBlockLight(DataLayer original, Level level, LightLayer layer, SectionPos pos) {
        return layer == LightLayer.BLOCK ? FlashlightLight.mergeSection(level, pos, original) : original;
    }
}
