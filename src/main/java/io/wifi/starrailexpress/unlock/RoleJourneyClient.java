package io.wifi.starrailexpress.unlock;

import java.util.List;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.unlock.JourneyPackets.Action;
import io.wifi.starrailexpress.unlock.JourneyPackets.Change;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;

public final class RoleJourneyClient {
    private static JourneyPackets.Sync notice;
    private static long started;
    private RoleJourneyClient() {}

    public static JourneyState state() { return RoleJourney.clientState; }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(JourneyPackets.Sync.TYPE, (packet, ctx) -> ctx.client().execute(() -> {
            RoleJourney.clientState = packet.state();
            if (!packet.state().enabled()) notice = null;
            if (packet.showReward()) {
                notice = packet;
                started = 0;
            }
        }));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            RoleJourney.clientState = JourneyState.EMPTY;
            notice = null;
        });
        HudRenderCallback.EVENT.register((graphics, delta) -> render(graphics));
    }

    public static void settings(boolean enabled, int interval, boolean forceVote, boolean includeBase) {
        ClientPlayNetworking.send(new Change(Action.SETTINGS, enabled, interval, forceVote, includeBase, "", "", List.of()));
    }

    public static void savePool(String id, String name, List<String> paths) {
        ClientPlayNetworking.send(new Change(Action.SAVE, false, 0, false, false, id, name, List.copyOf(paths)));
    }

    public static void setVotable(String id, boolean enabled) {
        ClientPlayNetworking.send(new Change(Action.SET_VOTABLE, enabled, 0, false, false, id, "", List.of()));
    }

    public static void resetPool(String id) {
        ClientPlayNetworking.send(new Change(Action.RESET, false, 0, false, false, id, "", List.of()));
    }

    private static void render(GuiGraphics g) {
        if (notice == null) return;
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || mc.screen != null) return;
        long now = Util.getMillis();
        boolean earned = !notice.reward().isEmpty();
        if (started == 0) {
            started = now;
            if (earned) mc.player.playSound(SoundEvents.PLAYER_LEVELUP, 0.55f, 1.25f);
        }
        long age = now - started;
        int duration = earned ? 6500 : 4200;
        if (age >= duration) {
            notice = null;
            return;
        }
        JourneyState s = notice.state();
        int total = s.eligible().size(), current = total - s.locked().size();
        var role = earned ? TMMRoles.ROLES.get(ResourceLocation.parse(notice.reward())) : null;
        Component title = earned ? Component.translatable("journey.reward",
                role == null ? Component.literal(notice.reward()) : role.getName().copy().withColor(role.color()))
                : Component.translatable("journey.next", s.interval() - s.progress());
        Component detail = Component.translatable("journey.count", current, total, s.games());
        int accent = earned ? 0xFFFFD16C : 0xFF59E5CD;
        int width = Math.min(g.guiWidth() - 16, Math.max(196, Math.max(mc.font.width(title), mc.font.width(detail)) + 24));
        int x = (g.guiWidth() - width) / 2;
        float slide = Math.min(1f, Math.min(age / 320f, (duration - age) / 350f));
        int y = 18 - (int) (64 * (1 - slide) * (1 - slide));
        g.fillGradient(x, y, x + width, y + 42, 0xF5223043, 0xF50D1421);
        g.fill(x, y, x + 3, y + 42, accent);
        g.fill(x + 10, y + 34, x + width - 10, y + 37, 0xFF364357);
        float ratio = earned ? current / (float)Math.max(1, total) : s.progress() / (float)s.interval();
        int fill = (int)((width - 20) * ratio * Math.min(1, age / 700f));
        g.fill(x + 10, y + 34, x + 10 + fill, y + 37, accent);
        g.drawCenteredString(mc.font, title, g.guiWidth() / 2, y + 7, accent);
        g.drawCenteredString(mc.font, detail, g.guiWidth() / 2, y + 20, 0xFFD6E5F2);
    }
}
