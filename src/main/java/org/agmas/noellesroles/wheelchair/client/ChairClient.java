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
    private static ChairCannon.Aim aim;
    public static boolean isAiming() { return aim != null; }
    public static boolean aimInput(boolean fire) {
        if (!isAiming()) return false;
        ClientPlayNetworking.send(new ChairManagement.Request(aim.part(),0,fire ? "fire" : "leave_aim","",""));
        return true;
    }
    public static void register() {
        net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback.EVENT.register((g, delta) -> {
            var mc = net.minecraft.client.Minecraft.getInstance();
            if (mc.screen != null || mc.options.hideGui || mc.level == null) return;
            if (isAiming()) {
                int x = g.guiWidth()/2, y = g.guiHeight()/2+14;
                var status = aim.round().isEmpty() ? net.minecraft.network.chat.Component.translatable("chair.cannon_empty")
                    : net.minecraft.network.chat.Component.translatable("chair.cannon_loaded",aim.round().getHoverName());
                g.drawCenteredString(mc.font,status,x,y,0xfff4dc);
                if (aim.loadStart() >= 0) {
                    long elapsed = mc.level.getGameTime() - aim.loadStart();
                    int fill = (int)Math.clamp(elapsed,0L,(long)ChairCannon.LOAD_TICKS) * 64 / ChairCannon.LOAD_TICKS;
                    g.fill(x-32,y+12,x+32,y+16,0xff403b36);
                    g.fill(x-32,y+12,x-32+fill,y+16,0xffffcc68);
                }
                return;
            }
            if (mc.hitResult instanceof EntityHitResult hit
                    && hit.getEntity() instanceof WheelchairModuleEntity part) {
                g.drawCenteredString(mc.font,part.description(),g.guiWidth()/2,g.guiHeight()/2+14,0xfff4dc);
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(ChairCannon.Aim.ID,(msg,ctx) -> aim = msg.part() < 0 ? null : msg);
        KeyBindingHelper.registerKeyBinding(MANAGE);
        ClientPlayNetworking.registerGlobalReceiver(ChairGuide.ID, (guide, ctx) -> ChairGuide.client = guide);
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> {
            aim = null;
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
