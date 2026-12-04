package io.wifi.starrailexpress.station;

import io.wifi.starrailexpress.station.client.*;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;

/**
 * 客户端初始化入口：注册全息 Shader 与 4 类空间站科技方块实体渲染器。
 */
public final class StationClient {

    private StationClient() {
    }

    public static void initialize() {
        StationShaders.register();
        BlockEntityRenderers.register(StationBlocks.HOLO_SCREEN_ENTITY, HoloScreenBlockEntityRenderer::new);
        BlockEntityRenderers.register(StationBlocks.HOLO_ARMILLARY_ENTITY, HoloArmillaryBlockEntityRenderer::new);
        BlockEntityRenderers.register(StationBlocks.WARP_PAD_ENTITY, WarpPadBlockEntityRenderer::new);
        BlockEntityRenderers.register(StationBlocks.TECH_TERMINAL_ENTITY, TechTerminalBlockEntityRenderer::new);
    }
}
