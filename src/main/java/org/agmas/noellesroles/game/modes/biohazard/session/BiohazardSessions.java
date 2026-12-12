package org.agmas.noellesroles.game.modes.biohazard.session;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.game.modes.biohazard.BiohazardGameMode;
import org.agmas.noellesroles.game.modes.biohazard.roguelike.BiohazardCardId;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class BiohazardSessions {
    private static final Map<ServerLevel, BiohazardSession> SESSIONS = new ConcurrentHashMap<>();

    private BiohazardSessions() {}

    public static @Nullable BiohazardSession active(ServerLevel level) {
        if (level == null) return null;
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);
        if (!game.isRunning() || !(game.getGameMode() instanceof BiohazardGameMode)) {
            return null;
        }
        return SESSIONS.get(level);
    }

    public static @Nullable BiohazardSession getRaw(ServerLevel level) {
        return level == null ? null : SESSIONS.get(level);
    }

    public static BiohazardSession create(ServerLevel level) {
        BiohazardSession session = new BiohazardSession();
        SESSIONS.put(level, session);
        return session;
    }

    public static void remove(ServerLevel level) {
        if (level != null) {
            SESSIONS.remove(level);
        }
    }

    public static void pickDraft(ServerPlayer player, int slotIndex) {
        BiohazardSession session = active(player.serverLevel());
        if (session != null) {
            session.pickDraft(player, slotIndex);
        }
    }

    public static boolean canClientAwakenHunter(Player player) {
        if (player == null) return false;
        if (player.level().isClientSide) {
            return BioClientStateBridge.client().canAwakenHunter();
        }
        if (player instanceof ServerPlayer sp) {
            BiohazardSession s = active(sp.serverLevel());
            return s != null && s.phase() == BiohazardSession.Phase.CLIMAX;
        }
        return false;
    }

    public static boolean clientHasCard(Player player, BiohazardCardId card) {
        if (player == null) return false;
        if (player.level().isClientSide) {
            return BioClientStateBridge.client().hasCard(card);
        }
        if (player instanceof ServerPlayer sp) {
            BiohazardSession s = active(sp.serverLevel());
            return s != null && s.hasCard(sp.getUUID(), card);
        }
        return false;
    }

    public static boolean clientIsEvolved(Player player) {
        if (player == null) return false;
        if (player.level().isClientSide) {
            return BioClientStateBridge.client().isEvolved();
        }
        if (player instanceof ServerPlayer sp) {
            BiohazardSession s = active(sp.serverLevel());
            return s != null && s.isEvolved(sp.getUUID());
        }
        return false;
    }
}
