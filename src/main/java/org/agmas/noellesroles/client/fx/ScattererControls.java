package org.agmas.noellesroles.client.fx;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import org.agmas.noellesroles.game.roles.killer.scatterer.ScattererInput;
import org.agmas.noellesroles.role_data.killer.ScattererRoleData;

/** 复用方向键，只在角色正在散相、重组或控制黑影时发送。 */
public final class ScattererControls {
    private ScattererControls() {}
    public static void register() {
        var standard = io.wifi.starrailexpress.client.StatusInit.getStatusBar("Psycho");
        io.wifi.starrailexpress.client.StatusInit.statusBars.put("Psycho",
                new io.wifi.starrailexpress.client.StatusInit.StatusBar(standard.id(), standard.name(), () -> {
                    var player = net.minecraft.client.Minecraft.getInstance().player;
                    if (player == null) return 0F;
                    var data = ScattererRoleData.get(player);
                    if (data == null || !data.shadow()) return standard.progressSupplier().get();
                    var psycho = io.wifi.starrailexpress.cca.SREPlayerPsychoComponent.KEY.get(player);
                    return Math.clamp(psycho.getPsychoTicks() / (float) ScattererRoleData.SHADOW_TICKS, 0F, 1F);
                }));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            var p = client.player;
            if (p == null) return;
            var data = ScattererRoleData.get(p);
            if (data == null || !data.moving() || !ClientPlayNetworking.canSend(ScattererInput.TYPE)) return;
            float side = 0, forward = 0;
            if (client.screen == null) {
                var opts = client.options;
                side = (opts.keyLeft.isDown() ? 1 : 0) - (opts.keyRight.isDown() ? 1 : 0);
                forward = (opts.keyUp.isDown() ? 1 : 0) - (opts.keyDown.isDown() ? 1 : 0);
            }
            ClientPlayNetworking.send(new ScattererInput(side, forward, p.getYRot(), p.getXRot()));
        });
    }
}
