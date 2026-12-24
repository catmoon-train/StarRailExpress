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
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import org.agmas.noellesroles.utils.RoleUtils;
import org.agmas.harpymodloader.Harpymodloader;

import java.util.*;

public class SREWhiteElephantGameMode extends AbstractInteractiveDraftGameMode {

    private WhiteElephantState state;
    /** 上一次轮到的玩家，用于只在「轮到自己」的瞬间播一次提示音。 */
    private UUID lastActivePlayer;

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
        lastActivePlayer = null;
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
        notifyTurnSound(world);
        // 白象抢牌全程匿名：任何客户端都收不到其他玩家的姓名与 UUID，
        // 行动者与槽位归属只回给本人，用于判断是否轮到自己、哪些职业是自己的。
        UUID active = state.getActivePlayer();
        int remainingTicks = state.getRemainingTicks();
        int forbiddenSlot = state.getForbiddenSlot();
        int maxSteals = state.getMaxSteals();
        for (ServerPlayer p : world.players()) {
            UUID id = p.getUUID();
            String myUuid = id.toString();
            List<WhiteElephantSyncS2CPacket.SlotEntry> slotEntries = new ArrayList<>(state.getSlots().size());
            for (WhiteElephantState.Slot s : state.getSlots()) {
                String roleId = s.revealed ? s.roleInstance.role().identifier().toString() : "";
                boolean mine = s.ownerUuid != null && s.ownerUuid.equals(id);
                slotEntries.add(new WhiteElephantSyncS2CPacket.SlotEntry(
                        s.index, s.revealed, roleId, mine ? myUuid : "", "", s.stealCount));
            }
            boolean myTurn = active != null && active.equals(id);
            WhiteElephantSyncS2CPacket packet = new WhiteElephantSyncS2CPacket(
                    true,
                    remainingTicks,
                    WhiteElephantState.TURN_TIME_TICKS,
                    myTurn ? myUuid : "",
                    "",
                    forbiddenSlot,
                    maxSteals,
                    slotEntries,
                    List.of());
            ServerPlayNetworking.send(p, packet);
        }
    }

    /**
     * 「轮到自己」提示音：白象抢牌轮到新的玩家行动时，给该玩家播一次 VILLAGER_YES
     * （与职业轮选 / 志愿海选保持一致）。
     */
    private void notifyTurnSound(ServerLevel world) {
        if (state == null)
            return;
        UUID active = state.getActivePlayer();
        if (active == null || active.equals(lastActivePlayer))
            return;
        lastActivePlayer = active;
        if (world.getPlayerByUUID(active) instanceof ServerPlayer player) {
            RoleUtils.playSound(player, SoundEvents.VILLAGER_YES, SoundSource.MASTER, 1.0f, 1.0f);
        }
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
