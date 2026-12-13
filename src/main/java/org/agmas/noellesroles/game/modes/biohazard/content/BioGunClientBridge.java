package org.agmas.noellesroles.game.modes.biohazard.content;

import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.game.modes.biohazard.combat.BiohazardGunSpec;

import java.util.function.BiConsumer;

public final class BioGunClientBridge {
    @FunctionalInterface
    public interface ClientHandler {
        void onAction(Player player, BiohazardGunSpec spec, boolean isReload);
    }

    @FunctionalInterface
    public interface FireHandler {
        void onFire(Player player, BiohazardGunSpec spec, boolean ads);
    }

    private static volatile ClientHandler handler = (player, spec, isReload) -> {};
    private static volatile FireHandler fireHandler = (player, spec, ads) -> handler.onAction(player, spec, false);
    private static volatile BiConsumer<Player, BiohazardGunSpec> dryFireHandler = (player, spec) -> {};

    private BioGunClientBridge() {}

    public static void setHandler(ClientHandler clientHandler) {
        if (clientHandler != null) {
            handler = clientHandler;
        }
    }

    public static void setFireHandler(FireHandler handlerIn) {
        if (handlerIn != null) {
            fireHandler = handlerIn;
        }
    }

    public static void setDryFireHandler(BiConsumer<Player, BiohazardGunSpec> handlerIn) {
        if (handlerIn != null) {
            dryFireHandler = handlerIn;
        }
    }

    public static void requestFire(Player player, BiohazardGunSpec spec) {
        requestFire(player, spec, false);
    }

    public static void requestFire(Player player, BiohazardGunSpec spec, boolean ads) {
        fireHandler.onFire(player, spec, ads);
    }

    public static void requestReload(Player player, BiohazardGunSpec spec) {
        handler.onAction(player, spec, true);
    }

    public static void notifyDryFire(Player player, BiohazardGunSpec spec) {
        dryFireHandler.accept(player, spec);
    }
}
