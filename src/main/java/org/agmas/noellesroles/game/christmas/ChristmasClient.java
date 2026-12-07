package org.agmas.noellesroles.game.christmas;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import org.joml.Vector3f;

/** 客户端仅显示服务端授权的内容，标记粒子不发送网络包。 */
@Environment(EnvType.CLIENT)
public final class ChristmasClient {
    private static final DustParticleOptions RED_FROST = new DustParticleOptions(new Vector3f(1f, .12f, .2f), .85f);
    private static ChristmasNetwork.Snapshot state;
    private static ClientLevel world;
    private static long receivedAt;
    private static boolean registered;
    private ChristmasClient() {}

    public static void register() {
        if (registered) return;
        registered = true;
        ClientPlayNetworking.registerGlobalReceiver(ChristmasNetwork.Snapshot.ID, (packet, context) ->
                context.client().execute(() -> {
                    ClientLevel level = context.client().level;
                    if (level == null || !level.dimension().location().equals(packet.dimension())) return;
                    if (!packet.active()) { clear(); return; }
                    world = level;
                    state = packet;
                    receivedAt = level.getGameTime();
                }));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clear());
        ClientTickEvents.END_CLIENT_TICK.register(ChristmasClient::tick);
        HudRenderCallback.EVENT.register((graphics, delta) -> render(graphics));
    }

    private static void clear() { world = null; state = null; }

    private static boolean valid(Minecraft client) {
        if (state == null) return false;
        if (client.level != world || client.player == null || client.player.isSpectator()
                || !client.player.isAlive() || world.getGameTime() - receivedAt > 60) {
            clear();
            return false;
        }
        return true;
    }

    private static void tick(Minecraft client) {
        if (!valid(client) || world.getGameTime() % 4 != 0) return;
        for (BlockPos pos : state.fakeGifts()) {
            if (!pos.closerThan(client.player.blockPosition(), 48)) continue;
            for (int i = 0; i < 4; i++) {
                double angle = world.getGameTime() * .12 + i * Math.PI / 2;
                world.addParticle(RED_FROST, pos.getX() + .5 + .48 * Math.cos(angle),
                        pos.getY() + .85, pos.getZ() + .5 + .48 * Math.sin(angle), 0, .015, 0);
            }
        }
    }

    private static void render(GuiGraphics graphics) {
        Minecraft client = Minecraft.getInstance();
        if (!valid(client) || client.options.hideGui) return;
        int width = graphics.guiWidth();
        if (state.bombTicks() > 0) {
            // 服务端每次同步真实剩余时间；不由客户端决定爆炸时机。
            Component text = Component.translatable("hud.noellesroles.christmas.bomb", (state.bombTicks() + 19) / 20);
            graphics.drawCenteredString(client.font, text, width / 2, graphics.guiHeight() / 2 + 40, 0xFFFF5555);
        }
        if (!state.wishes().isEmpty()) {
            int y = 24;
            graphics.drawString(client.font, Component.translatable("hud.noellesroles.christmas.wishlist"), 8, y, 0xFFFFD980);
            for (var wish : state.wishes()) {
                y += 11;
                if (y > graphics.guiHeight() - 50) break;
                String direction = wish.position() == null ? "?" : direction(client, wish.position());
                graphics.drawString(client.font, Component.literal(direction + " " + wish.name()), 8, y, 0xFFFFFFFF);
            }
        }
    }

    private static String direction(Minecraft client, BlockPos position) {
        double dx = position.getX() + .5 - client.player.getX();
        double dz = position.getZ() + .5 - client.player.getZ();
        if (dx * dx + dz * dz < 1) return "•";
        double relative = Math.toDegrees(Math.atan2(-dx, dz)) - client.player.getYRot();
        String[] arrows = {"↑", "↗", "→", "↘", "↓", "↙", "←", "↖"};
        return arrows[Math.floorMod((int) Math.round(relative / 45), 8)];
    }
}
