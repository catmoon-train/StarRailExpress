package io.wifi.starrailexpress.client.post;

import com.mojang.blaze3d.pipeline.RenderTarget;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;

@Environment(EnvType.CLIENT)
public record PostProcessContext(
        Minecraft client,
        RenderTarget mainTarget,
        float partialTick,
        PostProcessStage stage) {
}
