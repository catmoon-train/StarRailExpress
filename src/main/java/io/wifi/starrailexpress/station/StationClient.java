package io.wifi.starrailexpress.station;

import io.wifi.starrailexpress.station.client.*;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;

/**
 * 客户端初始化入口：注册全息/星空 Shader、穹顶玻璃透明层、世界光环特效与 4 类空间站方块实体渲染器。
 */
public final class StationClient {

    private StationClient() {
    }

    public static void initialize() {
        StationShaders.register();
        BlockRenderLayerMap.INSTANCE.putBlock(StationBlocks.STAR_DOME_GLASS, RenderType.translucent());
        BlockEntityRenderers.register(StationBlocks.HOLO_SCREEN_ENTITY, HoloScreenBlockEntityRenderer::new);
        BlockEntityRenderers.register(StationBlocks.HOLO_ARMILLARY_ENTITY, HoloArmillaryBlockEntityRenderer::new);
        BlockEntityRenderers.register(StationBlocks.WARP_PAD_ENTITY, WarpPadBlockEntityRenderer::new);
        BlockEntityRenderers.register(StationBlocks.TECH_TERMINAL_ENTITY, TechTerminalBlockEntityRenderer::new);
        BlockEntityRenderers.register(StationBlocks.START_CRYSTAL_ENTITY, StartCrystalBlockEntityRenderer::new);
        ClientTickEvents.END_CLIENT_TICK.register(mc -> StationAtmosphereClient.tickClient());
        WorldRenderEvents.AFTER_TRANSLUCENT.register(StationAtmosphereClient::renderWorldEffects);
    }
}
