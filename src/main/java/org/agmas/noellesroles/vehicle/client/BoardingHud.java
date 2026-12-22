package org.agmas.noellesroles.vehicle.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.vehicle.VehicleEntity;
import org.agmas.noellesroles.vehicle.VehicleNetwork;
import org.lwjgl.glfw.GLFW;

/** 请求只发送给车内的持钥匙人。聊天和其他界面不截获按键。 */
public final class BoardingHud {
    private static VehicleNetwork.Prompt prompt;
    private static long deadline;
    private static int held;

    static void register() {
        ClientPlayNetworking.registerGlobalReceiver(VehicleNetwork.Prompt.ID, (p, ctx) -> {
            if (p.count() == 0 && prompt != null && p.vehicle() != prompt.vehicle()) return;
            prompt = p.count() > 0 ? p : null;
            deadline = Util.getMillis() + p.ticks() * 50L;
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> { prompt = null; held = 0; });
    }

    private static boolean visible(Minecraft mc) {
        if (prompt == null) return false;
        if (mc.player == null || !(mc.player.getVehicle() instanceof VehicleEntity car)
                || car.getId() != prompt.vehicle() || Util.getMillis() >= deadline) {
            prompt = null;
            return false;
        }
        return mc.screen == null && !mc.options.hideGui && mc.isWindowActive();
    }

    public static boolean key(long window, int key, int action) {
        if (key != GLFW.GLFW_KEY_Y && key != GLFW.GLFW_KEY_N) return false;
        Minecraft mc = Minecraft.getInstance();
        if (window != mc.getWindow().getWindow()) return false;
        if (action == GLFW.GLFW_RELEASE) { if (held == key) held = 0; return false; }
        if (action == GLFW.GLFW_REPEAT) return key == held && mc.screen == null;
        if (!visible(mc)) return false;
        held = key;
        ClientPlayNetworking.send(new VehicleNetwork.Answer(prompt.vehicle(), prompt.ticket(), key == GLFW.GLFW_KEY_Y));
        prompt = null;
        return true;
    }

    static void draw(GuiGraphics g, Minecraft mc) {
        if (!visible(mc)) return;
        long left = Math.max(0, deadline - Util.getMillis());
        var name = Component.translatable("vehicle.lock.request", prompt.name(), prompt.count());
        var keys = Component.translatable("vehicle.lock.answer", (left + 999) / 1000);
        int x = g.guiWidth() / 2, y = 33;
        int w = Math.max(mc.font.width(name), mc.font.width(keys)) / 2 + 9;
        g.fill(x - w, y, x + w, y + 29, 0xe111202c);
        g.fill(x - w, y + 27, x - w + (int)(2 * w * left / 15000), y + 29, 0xff67e8c7);
        g.drawCenteredString(mc.font, name, x, y + 4, 0xffffff);
        g.drawCenteredString(mc.font, keys, x, y + 16, left < 3000 ? 0xffae76 : 0x86eedb);
    }
}
