package io.wifi.starrailexpress.station;

import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.client.gui.screen.MapIntroduceScreen;
import io.wifi.starrailexpress.client.gui.screen.TrainCommandManualScreen;
import io.wifi.starrailexpress.client.gui.screen.maprotation.MapRotationScreen;
import io.wifi.starrailexpress.network.MapIntroRequestPayload;
import io.wifi.starrailexpress.network.OpenStationScreenPayload;
import io.wifi.starrailexpress.station.client.*;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import org.agmas.noellesroles.client.screen.GameManagementScreen;
import org.agmas.noellesroles.client.screen.GuessRoleScreen;
import org.agmas.noellesroles.client.screen.RoleIntroduceScreen;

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

        ClientPlayNetworking.registerGlobalReceiver(OpenStationScreenPayload.ID, (payload, context) -> {
            String screenId = payload.screenId();
            context.client().execute(() -> openStationScreen(context.client(), screenId));
        });
    }

    private static void openStationScreen(Minecraft client, String screenId) {
        if (client == null || client.player == null || screenId == null) {
            return;
        }
        switch (screenId) {
            case "role_intro" -> client.setScreen(new RoleIntroduceScreen((Screen) null, null));
            case "map_intro" -> {
                client.setScreen(new MapIntroduceScreen((Screen) null));
                if (ClientPlayNetworking.canSend(MapIntroRequestPayload.ID)) {
                    ClientPlayNetworking.send(new MapIntroRequestPayload());
                }
            }
            case "map_rotation" -> client.setScreen(new MapRotationScreen());
            case "role_guess" -> client.setScreen(new GuessRoleScreen((Screen) null));
            case "command_manual" -> client.setScreen(new TrainCommandManualScreen());
            case "client_settings" ->
                    client.setScreen(SREClientConfig.HANDLER.generateGui().generateScreen(null));
            case "game_manage" -> {
                if (client.player.hasPermissions(2)) {
                    client.setScreen(new GameManagementScreen((Screen) null));
                }
            }
            default -> {
            }
        }
    }
}
