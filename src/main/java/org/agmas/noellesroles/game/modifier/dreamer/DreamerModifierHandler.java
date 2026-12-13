package org.agmas.noellesroles.game.modifier.dreamer;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.item.SleepingBagManager;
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
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.content.effects.TrueDreamManager;
import org.agmas.noellesroles.content.effects.TrueDreamPolicy;
import org.agmas.noellesroles.game.modifier.NRModifiers;
import org.agmas.noellesroles.utils.RoleUtils;

import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 梦者：起床或持续步行时可能无缝进入梦境。
 */
public final class DreamerModifierHandler {
    private static final long WAKE_RETRIGGER_COOLDOWN_TICKS = 300L;
    private static final int SAMPLE_TICKS = 5;
    private static final Map<UUID, Walk> WALKS = new ConcurrentHashMap<>();
    private record Walk(ResourceKey<Level> dimension, Vec3 position, int movingTicks) {}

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
            WALKS.remove(handler.player.getUUID());
            PENDING_WAKE.remove(handler.player.getUUID());
        });
        OnGameEnd.EVENT.register((level, game) -> clear());
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> clear());
    }

    private static void tickPending(MinecraftServer server) {
        if (server.getTickCount() % SAMPLE_TICKS == 0) {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                sampleWalk(player);
            }
        }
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

    private static void sampleWalk(ServerPlayer player) {
        UUID id = player.getUUID();
        if (!player.isAlive() || player.isSpectator() || player.isCreative()
                || !RoleUtils.isPlayerTheModifier(player, NRModifiers.DREAMER)
                || !SREGameWorldComponent.KEY.get(player.level()).isRunning()
                || player.hasEffect(ModEffects.TRUE_DREAM) || PENDING_WAKE.containsKey(id)) {
            WALKS.remove(id);
            return;
        }
        long lastWake = TrueDreamManager.getLastWakeGameTime(id);
        if (lastWake != Long.MIN_VALUE && player.level().getGameTime() - lastWake < 90 * 20L) {
            WALKS.remove(id);
            return;
        }
        var dimension = player.level().dimension();
        Walk previous = WALKS.get(id);
        Vec3 pos = player.position();
        int ticks = 0;
        if (previous != null && previous.dimension() == dimension) {
            ticks = previous.movingTicks();
            double distance = pos.subtract(previous.position()).horizontalDistanceSqr();
            if (distance > 0.04 && distance < 6.25 && player.onGround() && !player.isInWaterOrBubble()
                    && !player.isPassenger() && !player.isSleeping() && !player.isUsingItem()
                    && !player.getAbilities().flying && !SleepingBagManager.isSleeping(id)
                    && player.hurtTime == 0 && player.containerMenu == player.inventoryMenu
                    && !ModEffects.isInAnyDomain(player)) {
                ticks += SAMPLE_TICKS;
                if (ticks >= 20 * 20) {
                    ticks = 0;
                    if (player.getRandom().nextFloat() < 0.12F) {
                        TrueDreamManager.startWalkingDream(player, TrueDreamPolicy.dreamerBedDurationTicks(player.getRandom().nextInt()));
                    }
                }
            }
        }
        WALKS.put(id, new Walk(dimension, pos, ticks));
    }

    private static void clear() {
        WALKS.clear();
        SLUMBER_BEDS.clear();
        PENDING_WAKE.clear();
    }
}
