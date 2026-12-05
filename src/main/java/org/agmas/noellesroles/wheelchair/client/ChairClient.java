package org.agmas.noellesroles.wheelchair.client;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.world.phys.EntityHitResult;
import org.agmas.noellesroles.wheelchair.*;
import org.lwjgl.glfw.GLFW;

public final class ChairClient {
    private static final KeyMapping MANAGE = new KeyMapping("key.noellesroles.chair", GLFW.GLFW_KEY_KP_8, "key.categories.misc");
    private static boolean opening;
    private static int aiming = -1;
    public static boolean isAiming() { return aiming >= 0; }
    public static boolean aimInput(boolean fire) {
        if (aiming < 0) return false;
        ClientPlayNetworking.send(new ChairManagement.Request(aiming,0,fire ? "fire" : "leave_aim","",""));
        return true;
    }
    public static void register() {
        net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback.EVENT.register((g, delta) -> {
            var mc = net.minecraft.client.Minecraft.getInstance();
            if (mc.screen == null && !mc.options.hideGui && mc.hitResult instanceof EntityHitResult hit
                    && hit.getEntity() instanceof WheelchairModuleEntity part) {
                g.drawCenteredString(mc.font,part.description(),g.guiWidth()/2,g.guiHeight()/2+14,0xfff4dc);
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(ChairCannon.Aim.ID,(msg,ctx) -> aiming = msg.part());
        KeyBindingHelper.registerKeyBinding(MANAGE);
        ClientPlayNetworking.registerGlobalReceiver(ChairGuide.ID, (guide, ctx) -> ChairGuide.client = guide);
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> {
            aiming = -1;
            ChairGuide.client = new ChairGuide(java.util.Map.of(), java.util.Map.of());
        });
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (MANAGE.consumeClick()) {
                if (mc.screen == null && mc.player != null && (mc.player.isCreative() || mc.player.isSpectator())
                    && mc.hitResult instanceof EntityHitResult hit
                    && (hit.getEntity() instanceof ModularWheelchairEntity || hit.getEntity() instanceof WheelchairModuleEntity)) {
                    opening = true;
                    ClientPlayNetworking.send(new ChairManagement.Request(hit.getEntity().getId(), 0, "open", "", ""));
                }
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(ChairManagement.View.ID, (view, ctx) -> {
            var mc = ctx.client();
            if (mc.screen instanceof ChairScreen screen && screen.entity == view.entity()) {
                if (view.json().isEmpty()) mc.setScreen(null);
                else screen.update(view);
            } else if (opening && !view.json().isEmpty() && mc.screen == null) mc.setScreen(new ChairScreen(view));
            opening = false;
        });
    }
}
