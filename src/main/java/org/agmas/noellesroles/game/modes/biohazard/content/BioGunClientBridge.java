package org.agmas.noellesroles.game.modes.biohazard.content;

import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.game.modes.biohazard.combat.BiohazardGunSpec;

public final class BioGunClientBridge {
    @FunctionalInterface
    public interface ClientHandler {
        void onAction(Player player, BiohazardGunSpec spec, boolean isReload);
    }

    private static volatile ClientHandler handler = (player, spec, isReload) -> {};

    private BioGunClientBridge() {}

    public static void setHandler(ClientHandler clientHandler) {
        if (clientHandler != null) {
            handler = clientHandler;
        }
    }

    public static void requestFire(Player player, BiohazardGunSpec spec) {
        handler.onAction(player, spec, false);
    }

    public static void requestReload(Player player, BiohazardGunSpec spec) {
        handler.onAction(player, spec, true);
    }
}
