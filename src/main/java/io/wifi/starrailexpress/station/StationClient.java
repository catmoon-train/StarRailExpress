package io.wifi.starrailexpress.station;

import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.client.gui.screen.MapIntroduceScreen;
import io.wifi.starrailexpress.client.gui.screen.NianSkinScreen;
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

import java.util.UUID;
import java.util.regex.Pattern;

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
                NianSkinRequest request = NianSkinRequest.parse(screenId);
                if (request == null) {
                    return;
                }
                var connection = client.player.connection;
                client.setScreen(new NianSkinScreen(request.currentBackvoice(), backvoice -> {
                    if (client.player != null && client.player.connection == connection) {
                        client.player.connection.sendCommand(request.command(backvoice));
                    }
                }));
            }
        }
    }

    record NianSkinRequest(UUID roundId, boolean currentBackvoice) {
        // UUID.fromString 也接受缩写，先限定完整格式；回传时不复用原始报文中的字符串。
        private static final Pattern ID = Pattern.compile(
                "nian_skin:([0-9a-fA-F]{8}(?:-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}):(classic|backvoice)");

        static NianSkinRequest parse(String screenId) {
            var match = ID.matcher(screenId);
            return match.matches()
                    ? new NianSkinRequest(UUID.fromString(match.group(1)), "backvoice".equals(match.group(2)))
                    : null;
        }

        String command(boolean backvoice) {
            return "sre:nianskin select " + roundId + (backvoice ? " backvoice" : " classic");
        }
    }
}
