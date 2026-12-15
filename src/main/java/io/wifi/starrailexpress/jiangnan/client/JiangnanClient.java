package io.wifi.starrailexpress.jiangnan.client;

import io.wifi.starrailexpress.jiangnan.JiangnanBlocks;
import io.wifi.starrailexpress.jiangnan.JiangnanEntities;
import io.wifi.starrailexpress.jiangnan.client.renderer.*;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;

public final class JiangnanClient {
    private JiangnanClient() {
    }

    public static void initialize() {
        JiangnanWorldShaderController.registerCoreShaders();
        QingxiRedSun.register();
        JiangnanLandscapeRenderer.register();

        BlockEntityRenderers.register(JiangnanBlocks.ARCH_BE, JiangnanArchBlockEntityRenderer::new);
        BlockEntityRenderers.register(JiangnanBlocks.NATURE_BE, JiangnanNatureBlockEntityRenderer::new);
        BlockEntityRenderers.register(JiangnanBlocks.PROP_BE, JiangnanPropBlockEntityRenderer::new);
        BlockEntityRenderers.register(JiangnanBlocks.BRONZE_BELL_BE, JiangnanInteractiveRenderers.BronzeBell::new);
        BlockEntityRenderers.register(JiangnanBlocks.CULVERT_BE, JiangnanInteractiveRenderers.Culvert::new);
        BlockEntityRenderers.register(JiangnanBlocks.FOLK_TASK_BE, JiangnanInteractiveRenderers.FolkTask::new);

        EntityRendererRegistry.register(JiangnanEntities.WUPENG_BOAT, WupengBoatEntityRenderer::new);
    }
}
