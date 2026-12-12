package io.wifi.starrailexpress.game.modes.funny;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.backpack.FactionCardForcing;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.modes.funny.draft.AbstractInteractiveDraftGameMode;
import io.wifi.starrailexpress.game.modes.funny.draft.WhiteElephantState;
import io.wifi.starrailexpress.game.modes.funny.rotation.RotationVoiceMute;
import io.wifi.starrailexpress.game.utils.RoleInstance;
import io.wifi.starrailexpress.network.packet.WhiteElephantActionC2SPacket;
import io.wifi.starrailexpress.network.packet.WhiteElephantSyncS2CPacket;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.harpymodloader.Harpymodloader;

import java.util.*;

public class SREWhiteElephantGameMode extends AbstractInteractiveDraftGameMode {

    private WhiteElephantState state;

    public SREWhiteElephantGameMode(ResourceLocation identifier) {
        super(identifier);
    }

    public static void registerServerPacketRecievers() {
        ServerPlayNetworking.registerGlobalReceiver(WhiteElephantActionC2SPacket.TYPE, (packet, context) -> {
            context.player().server.execute(() -> {
                ServerPlayer player = context.player();
                if (player.level() instanceof ServerLevel serverLevel) {
                    var mode = SREGameWorldComponent.getInstance(serverLevel).getGameMode();
                    if (mode instanceof SREWhiteElephantGameMode elephantMode) {
                        elephantMode.handleAction(player, packet);
                    }
                }
            });
        });
    }

    @Override
    public void initializeGame(ServerLevel world, SREGameWorldComponent gameComp, List<ServerPlayer> players) {
        prepareDraftPlayers(world, gameComp, players);
        Random random = new Random(world.getGameTime());
        List<RoleInstance> pool = buildRoundRoleInstances(world, players, Set.of());
        List<SRERole> roster = pool.stream().map(RoleInstance::role).toList();

        Map<UUID, RoleInstance> reserved = new LinkedHashMap<>();
        List<RoleInstance> available = new ArrayList<>(pool);
        for (ServerPlayer player : players) {
            UUID id = player.getUUID();
            SRERole forced = Harpymodloader.FORCED_MODDED_ROLE.get(id);
            if (forced != null) {
                for (RoleInstance ri : available) {
                    if (ri.role().equals(forced)) {
                        available.remove(ri);
                        reserved.put(id, ri);
                        break;
                    }
                }
            }
        }
        List<ServerPlayer> shuffled = new ArrayList<>(players);
        Collections.shuffle(shuffled, random);
        for (ServerPlayer player : shuffled) {
            UUID id = player.getUUID();
            if (reserved.containsKey(id) || !FactionCardForcing.hasRoleTarget(id))
                continue;
            RoleInstance match = FactionCardForcing.findAvailableTarget(id, available, roster, world, players.size());
            if (match == null) {
                FactionCardForcing.handleRoleFailure(player, id);
                continue;
            }
            available.remove(match);
            reserved.put(id, match);
        }

        List<UUID> uuids = players.stream().map(ServerPlayer::getUUID).toList();
        this.state = new WhiteElephantState(uuids, pool, reserved, WhiteElephantState.DEFAULT_MAX_STEALS,
                world.getGameTime());
        this.isInDraftPhase = true;
        this.draftTimeout = world.getGameTime() + DRAFT_SAFE_TIME;
        broadcastSync(world);
    }

    private void handleAction(ServerPlayer player, WhiteElephantActionC2SPacket packet) {
        if (!isInDraftPhase || state == null)
            return;
        boolean ok = switch (packet.actionType()) {
            case WhiteElephantActionC2SPacket.ACTION_FLIP -> state.flipSlot(player.getUUID(), packet.targetIndex());
            case WhiteElephantActionC2SPacket.ACTION_STEAL -> state.stealSlot(player.getUUID(), packet.targetIndex());
            default -> false;
        };
        if (ok) {
            if (state.isCompleted()) {
                completeDraft(player.serverLevel());
            } else {
                broadcastSync(player.serverLevel());
            }
        }
    }

    private void broadcastSync(ServerLevel world) {
        if (state == null)
            return;
        UUID active = state.getActivePlayer();
        String activeUuid = active != null ? active.toString() : "";
        String activeName = resolveName(world, active);

        List<WhiteElephantSyncS2CPacket.SlotEntry> slotEntries = new ArrayList<>(state.getSlots().size());
        for (WhiteElephantState.Slot s : state.getSlots()) {
            String roleId = s.revealed ? s.roleInstance.role().identifier().toString() : "";
            String ownerUuid = s.ownerUuid != null ? s.ownerUuid.toString() : "";
            String ownerName = s.ownerUuid != null ? resolveName(world, s.ownerUuid) : "";
            slotEntries.add(new WhiteElephantSyncS2CPacket.SlotEntry(
                    s.index, s.revealed, roleId, ownerUuid, ownerName, s.stealCount));
        }

        List<String> queueNames = new ArrayList<>();
        for (UUID uid : state.getUpcomingTurnQueue()) {
            queueNames.add(resolveName(world, uid));
        }

        WhiteElephantSyncS2CPacket packet = new WhiteElephantSyncS2CPacket(
                true,
                state.getRemainingTicks(),
                WhiteElephantState.TURN_TIME_TICKS,
                activeUuid,
                activeName,
                state.getForbiddenSlot(),
                state.getMaxSteals(),
                slotEntries,
                queueNames);
        for (ServerPlayer p : world.players()) {
            ServerPlayNetworking.send(p, packet);
        }
    }

    private String resolveName(ServerLevel world, UUID uuid) {
        if (uuid == null)
            return "";
        ServerPlayer sp = world.getServer().getPlayerList().getPlayer(uuid);
        return sp != null ? sp.getName().getString() : uuid.toString().substring(0, 8);
    }

    private void broadcastEnd(ServerLevel world) {
        WhiteElephantSyncS2CPacket endPacket = new WhiteElephantSyncS2CPacket(
                false, 0, 0, "", "", -1, 0, List.of(), List.of());
        for (ServerPlayer p : world.players()) {
            ServerPlayNetworking.send(p, endPacket);
        }
    }

    private void completeDraft(ServerLevel world) {
        if (state == null)
            return;
        Map<UUID, SRERole> finalRoles = state.getFinalRoles();
        state = null;
        broadcastEnd(world);
        SREGameWorldComponent gameComp = SREGameWorldComponent.KEY.get(world);
        finishDraftAndStartGame(world, gameComp, finalRoles, Map.of());
    }

    @Override
    public void tickServerGameLoop(ServerLevel world, SREGameWorldComponent gameComp) {
        if (!isInDraftPhase || state == null) {
            super.tickServerGameLoop(world, gameComp);
            return;
        }
        RotationVoiceMute.ensure(world, (int) Math.max(40L, draftTimeout - world.getGameTime() + 40L));
        if (world.getGameTime() >= draftTimeout) {
            state.forceFinish();
            completeDraft(world);
            return;
        }
        boolean changed = state.tick();
        if (state.isCompleted()) {
            completeDraft(world);
            return;
        }
        if (changed || world.getGameTime() % 20 == 0) {
            broadcastSync(world);
        }
    }

    @Override
    public void finalizeGame(ServerLevel world, SREGameWorldComponent gameComp) {
        state = null;
        super.finalizeGame(world, gameComp);
    }
}
