package io.wifi.starrailexpress.game.modes.funny;

import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.backpack.FactionCardForcing;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.modes.funny.draft.AbstractInteractiveDraftGameMode;
import io.wifi.starrailexpress.game.modes.funny.draft.BlindAuctionState;
import io.wifi.starrailexpress.game.modes.funny.rotation.RotationVoiceMute;
import io.wifi.starrailexpress.game.utils.RoleInstance;
import io.wifi.starrailexpress.network.packet.BlindAuctionBidC2SPacket;
import io.wifi.starrailexpress.network.packet.BlindAuctionSyncS2CPacket;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.harpymodloader.Harpymodloader;

import java.util.*;

public class SREBlindAuctionGameMode extends AbstractInteractiveDraftGameMode {

    private BlindAuctionState state;

    public SREBlindAuctionGameMode(ResourceLocation identifier) {
        super(identifier);
    }

    public static void registerServerPacketRecievers() {
        ServerPlayNetworking.registerGlobalReceiver(BlindAuctionBidC2SPacket.TYPE, (packet, context) -> {
            context.player().server.execute(() -> {
                ServerPlayer player = context.player();
                if (player.level() instanceof ServerLevel serverLevel) {
                    var mode = SREGameWorldComponent.getInstance(serverLevel).getGameMode();
                    if (mode instanceof SREBlindAuctionGameMode auctionMode) {
                        auctionMode.handleBid(player, packet.lotIndex(), packet.amount());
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
        this.state = new BlindAuctionState(uuids, pool, reserved, world.getGameTime());
        if (this.state.finished) {
            completeDraft(world);
            return;
        }
        this.isInDraftPhase = true;
        this.draftTimeout = world.getGameTime() + DRAFT_SAFE_TIME;
        broadcastSync(world);
    }

    private void handleBid(ServerPlayer player, int lotIndex, int amount) {
        if (!isInDraftPhase || state == null)
            return;
        if (state.submitBid(player.getUUID(), lotIndex, amount)) {
            if (state.allEligibleResponded()) {
                state.settleCurrentBatch();
            }
            broadcastSync(player.serverLevel());
        }
    }

    private void broadcastSync(ServerLevel world) {
        if (state == null)
            return;
        List<BlindAuctionSyncS2CPacket.LotEntry> lots = new ArrayList<>();
        for (BlindAuctionState.Lot lot : state.getCurrentBatch()) {
            String winnerName = state.resultPhase && lot.winner != null ? resolveName(world, lot.winner) : "";
            int winningBid = state.resultPhase ? lot.winningBid : 0;
            lots.add(new BlindAuctionSyncS2CPacket.LotEntry(
                    lot.lotIndex,
                    lot.roleInstance.role().identifier().toString(),
                    winningBid,
                    winnerName));
        }

        Map<String, String> wonMap = new LinkedHashMap<>();
        for (Map.Entry<UUID, SRERole> entry : state.getFinalRoles().entrySet()) {
            wonMap.put(resolveName(world, entry.getKey()), entry.getValue().identifier().toString());
        }

        int timeLimit = state.resultPhase ? BlindAuctionState.RESULT_TIME_TICKS : BlindAuctionState.BID_TIME_TICKS;
        for (ServerPlayer p : world.players()) {
            UUID id = p.getUUID();
            BlindAuctionState.BidEntry bid = state.getBidOf(id);
            ServerPlayNetworking.send(p, new BlindAuctionSyncS2CPacket(
                    true,
                    state.resultPhase,
                    state.batchIndex + 1,
                    Math.max(1, state.getTotalBatches()),
                    state.remainingTicks,
                    timeLimit,
                    state.getChips(id),
                    bid.lotIndex(),
                    bid.amount(),
                    lots,
                    wonMap));
        }
    }

    private String resolveName(ServerLevel world, UUID uuid) {
        ServerPlayer sp = world.getServer().getPlayerList().getPlayer(uuid);
        return sp != null ? sp.getName().getString() : uuid.toString().substring(0, 8);
    }

    private void broadcastEnd(ServerLevel world) {
        BlindAuctionSyncS2CPacket endPacket = new BlindAuctionSyncS2CPacket(
                false, false, 0, 0, 0, 0, 0, -1, 0, List.of(), Map.of());
        for (ServerPlayer p : world.players()) {
            ServerPlayNetworking.send(p, endPacket);
        }
    }

    private void completeDraft(ServerLevel world) {
        if (state == null)
            return;
        Map<UUID, SRERole> finalRoles = new LinkedHashMap<>(state.getFinalRoles());
        Map<UUID, Integer> bonusGold = state.getBonusGoldMap();
        state = null;
        broadcastEnd(world);
        SREGameWorldComponent gameComp = SREGameWorldComponent.KEY.get(world);
        finishDraftAndStartGame(world, gameComp, finalRoles, bonusGold);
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
        if (state.finished) {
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
