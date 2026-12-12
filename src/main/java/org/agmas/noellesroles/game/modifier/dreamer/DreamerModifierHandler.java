package org.agmas.noellesroles.game.modifier.dreamer;

import io.wifi.starrailexpress.event.OnGameEnd;
import net.fabricmc.fabric.api.entity.event.v1.EntitySleepEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.content.effects.TrueDreamManager;
import org.agmas.noellesroles.content.effects.TrueDreamPolicy;
import org.agmas.noellesroles.game.modifier.NRModifiers;
import org.agmas.noellesroles.utils.RoleUtils;

import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 梦者（平民专属 5% 修饰符）：睡觉时有概率陷入梦乡，在从床上起来的瞬间无缝坠入真实梦境。
 */
public final class DreamerModifierHandler {
    private static final long WAKE_RETRIGGER_COOLDOWN_TICKS = 300L;

    private record PendingWakeDream(UUID playerUuid, ResourceKey<Level> dimension, BlockPos bedPos) {
    }

    private static final Map<UUID, BlockPos> SLUMBER_BEDS = new ConcurrentHashMap<>();
    private static final Map<UUID, PendingWakeDream> PENDING_WAKE = new ConcurrentHashMap<>();
    private static boolean registered;

    private DreamerModifierHandler() {
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;

        EntitySleepEvents.START_SLEEPING.register((entity, sleepingPos) -> {
            if (!(entity instanceof ServerPlayer player) || sleepingPos == null) {
                return;
            }
            if (!player.isAlive() || player.isSpectator()) {
                return;
            }
            if (!RoleUtils.isPlayerTheModifier(player, NRModifiers.DREAMER)) {
                return;
            }
            if (TrueDreamManager.isImmersed(player)) {
                return;
            }
            long lastWake = TrueDreamManager.getLastWakeGameTime(player.getUUID());
            if (lastWake != Long.MIN_VALUE
                    && player.serverLevel().getGameTime() - lastWake < WAKE_RETRIGGER_COOLDOWN_TICKS) {
                return;
            }
            if (player.getRandom().nextFloat() < TrueDreamPolicy.SLUMBER_CHANCE) {
                SLUMBER_BEDS.put(player.getUUID(), sleepingPos.immutable());
            }
        });

        EntitySleepEvents.STOP_SLEEPING.register((entity, sleepingPos) -> {
            if (!(entity instanceof ServerPlayer player)) {
                return;
            }
            BlockPos slumberBed = SLUMBER_BEDS.remove(player.getUUID());
            if (slumberBed == null || !player.isAlive() || player.isSpectator() || player.hurtTime > 0) {
                return;
            }
            if (!RoleUtils.isPlayerTheModifier(player, NRModifiers.DREAMER)) {
                return;
            }
            if (player.getRandom().nextFloat() < TrueDreamPolicy.WAKE_INTO_DREAM_CHANCE) {
                PENDING_WAKE.put(player.getUUID(), new PendingWakeDream(
                        player.getUUID(), player.level().dimension(), slumberBed));
            }
        });

        ServerTickEvents.END_SERVER_TICK.register(DreamerModifierHandler::tickPending);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            SLUMBER_BEDS.remove(handler.player.getUUID());
            PENDING_WAKE.remove(handler.player.getUUID());
        });
        OnGameEnd.EVENT.register((level, game) -> clear());
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> clear());
    }

    private static void tickPending(MinecraftServer server) {
        if (PENDING_WAKE.isEmpty()) {
            return;
        }
        Iterator<Map.Entry<UUID, PendingWakeDream>> it = PENDING_WAKE.entrySet().iterator();
        while (it.hasNext()) {
            PendingWakeDream pending = it.next().getValue();
            it.remove();
            ServerPlayer player = server.getPlayerList().getPlayer(pending.playerUuid());
            if (player == null || !player.isAlive() || player.isSpectator()
                    || player.level().dimension() != pending.dimension()) {
                continue;
            }
            int duration = TrueDreamPolicy.dreamerBedDurationTicks(player.getRandom().nextInt());
            TrueDreamManager.startSeamlessBedDream(player, pending.bedPos(), player.position(), duration);
        }
    }

    private static void clear() {
        SLUMBER_BEDS.clear();
        PENDING_WAKE.clear();
    }
}
