package org.agmas.noellesroles.game.modes.breach.client;

import io.wifi.starrailexpress.rules.ChatHudRules;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.game.modes.breach.BreachNet.Action;

final class BreachChat {
    private static boolean global;
    static void reset() { global = false; }

    private static boolean inside(int width, int height, double x, double y) {
        return x >= width-84 && x < width-4 && y >= height-37 && y < height-19;
    }

    static void register() {
        ChatHudRules.canUseChatHudPlayer.add(player -> BreachClient.active());
        ScreenEvents.AFTER_INIT.register((mc, screen, width, height) -> {
            if (!(screen instanceof ChatScreen)) return;
            ScreenEvents.afterRender(screen).register((s, g, x, y, partial) -> {
                if (!BreachClient.active()) return;
                int color = global ? 0xffffc968 : 0xff79baff;
                g.fill(width-84,height-37,width-4,height-19,inside(width,height,x,y) ? 0xff28415d : 0xec101e30);
                g.fill(width-84,height-37,width-82,height-19,color);
                var label = Component.translatable(global ? "breach.chat.all" : "breach.chat.team");
                g.drawCenteredString(mc.font, label.getString()+"  ↔",width-44,height-32,color);
            });
            ScreenMouseEvents.allowMouseClick(screen).register((s, x, y, button) -> {
                if (!BreachClient.active() || button != 0 || !inside(width,height,x,y)) return true;
                global = !global;
                BreachClient.send(Action.CHANNEL, global ? 1 : 0);
                return false;
            });
        });
    }
}
