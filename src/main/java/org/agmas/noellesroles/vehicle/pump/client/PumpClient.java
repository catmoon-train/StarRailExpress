package org.agmas.noellesroles.vehicle.pump.client;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import org.agmas.noellesroles.vehicle.pump.FuelPump;
import org.agmas.noellesroles.vehicle.pump.PumpSettings.Edit;

public final class PumpClient {
    private static boolean held;

    private PumpClient() {
    }

    public static void register() {
        BlockEntityRenderers.register(FuelPump.BLOCK_ENTITY, context -> new PumpDisplay());
        // 只在按下时让 Fabric 发送一次原版右键包；长按、副手和物品自身的交互不再触发。
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (!level.isClientSide || !level.getBlockState(hit.getBlockPos()).is(FuelPump.BLOCK)) {
                return InteractionResult.PASS;
            }
            if (held || hand != InteractionHand.MAIN_HAND || player.isSpectator()) return InteractionResult.FAIL;
            held = true;
            return InteractionResult.SUCCESS;
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (!client.options.keyUse.isDown()) held = false;
        });
        ClientPlayNetworking.registerGlobalReceiver(Edit.ID, (packet, context) -> context.client().execute(() -> {
            var client = context.client();
            if (client.player != null && client.player.isCreative() && client.level != null
                    && client.level.getBlockState(packet.pos()).is(FuelPump.BLOCK) && client.screen == null) {
                client.setScreen(new PumpScreen(packet));
            }
        }));
    }
}
