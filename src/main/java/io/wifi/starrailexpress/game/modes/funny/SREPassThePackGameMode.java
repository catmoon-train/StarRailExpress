package io.wifi.starrailexpress.game.modes.funny;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.backpack.FactionCardForcing;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.modes.funny.draft.AbstractInteractiveDraftGameMode;
import io.wifi.starrailexpress.game.modes.funny.draft.PassThePackState;
import io.wifi.starrailexpress.game.modes.funny.rotation.RotationVoiceMute;
import io.wifi.starrailexpress.game.utils.RoleInstance;
import io.wifi.starrailexpress.network.packet.PassThePackPickC2SPacket;
import io.wifi.starrailexpress.network.packet.PassThePackSyncS2CPacket;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.harpymodloader.Harpymodloader;

import java.util.*;

public class SREPassThePackGameMode extends AbstractInteractiveDraftGameMode {

    private PassThePackState state;

    public SREPassThePackGameMode(ResourceLocation identifier) {
        super(identifier);
    }

    public static void registerServerPacketRecievers() {
        ServerPlayNetworking.registerGlobalReceiver(PassThePackPickC2SPacket.TYPE, (packet, context) -> {
            context.player().server.execute(() -> {
                ServerPlayer player = context.player();
                if (player.level() instanceof ServerLevel serverLevel) {
                    var mode = SREGameWorldComponent.getInstance(serverLevel).getGameMode();
                    if (mode instanceof SREPassThePackGameMode packMode) {
                        packMode.handlePick(player, packet.candidateIndex());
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
                RoleInstance match = findMatching(available, forced);
                if (match != null) {
                    available.remove(match);
                    reserved.put(id, match);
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
        this.state = new PassThePackState(uuids, pool, reserved, world.getGameTime());
        this.isInDraftPhase = true;
        this.draftTimeout = world.getGameTime() + DRAFT_SAFE_TIME;
        broadcastSync(world);
    }

    private static RoleInstance findMatching(List<RoleInstance> list, SRERole role) {
        for (RoleInstance ri : list) {
            if (ri.role().equals(role))
                return ri;
        }
        return null;
    }

    private void handlePick(ServerPlayer player, int candidateIndex) {
        if (!isInDraftPhase || state == null)
            return;
        if (state.processPick(player.getUUID(), candidateIndex)) {
            broadcastSync(player.serverLevel());
            if (state.allCompleted()) {
                completeDraft(player.serverLevel());
            }
        }
    }

    private void broadcastSync(ServerLevel world) {
        if (state == null)
            return;
        for (ServerPlayer p : world.players()) {
            UUID id = p.getUUID();
            PassThePackState.PackGroup group = state.getGroupOf(id);
            if (group == null)
                continue;
            boolean myTurn = id.equals(group.activePlayer());
            List<String> packIds = myTurn
                    ? group.remainingPack.stream().map(ri -> ri.role().identifier().toString()).toList()
                    : List.of();
            SRERole picked = state.getPickedRoles().get(id);
            List<String> memberNames = new ArrayList<>(group.seats.size());
            for (UUID seat : group.seats) {
                ServerPlayer member = world.getServer().getPlayerList().getPlayer(seat);
                memberNames.add(member != null ? member.getName().getString() : seat.toString().substring(0, 8));
            }
            ServerPlayNetworking.send(p, new PassThePackSyncS2CPacket(
                    true,
                    Math.min(group.currentSeatIndex + 1, group.seats.size()),
                    group.seats.size(),
                    group.remainingTicks,
                    PassThePackState.STEP_TIME_TICKS,
                    packIds,
                    picked != null ? picked.identifier().toString() : "",
                    state.getCompletedCount(),
                    state.getTotalPlayers(),
                    memberNames));
        }
    }

    private void broadcastEnd(ServerLevel world) {
        PassThePackSyncS2CPacket endPacket = new PassThePackSyncS2CPacket(
                false, 0, 0, 0, 0, List.of(), "", 0, 0, List.of());
        for (ServerPlayer p : world.players()) {
            ServerPlayNetworking.send(p, endPacket);
        }
    }

    private void completeDraft(ServerLevel world) {
        if (state == null)
            return;
        Map<UUID, SRERole> finalRoles = new LinkedHashMap<>(state.getPickedRoles());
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
        if (state.allCompleted()) {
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
