package io.wifi.starrailexpress.game.modes.funny;

import io.wifi.starrailexpress.api.RoleTeam;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.backpack.BackpackManager;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.modes.funny.draft.BanPickState;
import io.wifi.starrailexpress.game.modes.funny.draft.DraftRoleConstraints;
import io.wifi.starrailexpress.game.modes.funny.rotation.RotationVoiceMute;
import io.wifi.starrailexpress.game.roles.SpecialGameModeRoles;
import io.wifi.starrailexpress.network.packet.BanPickSubmitC2SPacket;
import io.wifi.starrailexpress.network.packet.BanPickSyncS2CPacket;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.harpymodloader.SREDisableManager;
import org.agmas.noellesroles.init.ModEffects;

import java.util.*;

public class SREBanPickDraftGameMode extends SRERoleRotationGameMode {

    private static final int BAN_PREP_SAFE_TIME = 5 * 60 * 20;
    private BanPickState banPickState;
    private List<ServerPlayer> initialPlayers = new ArrayList<>();

    public SREBanPickDraftGameMode(ResourceLocation identifier) {
        this(identifier, false);
    }

    public SREBanPickDraftGameMode(ResourceLocation identifier, boolean hideSelectedRoles) {
        super(identifier, hideSelectedRoles, false);
    }

    public static void registerServerPacketRecievers() {
        ServerPlayNetworking.registerGlobalReceiver(BanPickSubmitC2SPacket.TYPE, (packet, context) -> {
            context.player().server.execute(() -> {
                ServerPlayer player = context.player();
                if (player.level() instanceof ServerLevel serverLevel) {
                    var mode = SREGameWorldComponent.getInstance(serverLevel).getGameMode();
                    if (mode instanceof SREBanPickDraftGameMode banPickMode) {
                        banPickMode.handleBanSubmit(player, packet.roleId());
                    }
                }
            });
        });
    }

    @Override
    public void initializeGame(ServerLevel world, SREGameWorldComponent gameComp, List<ServerPlayer> players) {
        gameComp.clearRoleMap(false);
        SREGameTimeComponent.KEY.get(world).setTimeFrozen(true);
        for (ServerPlayer p : players) {
            gameComp.addRole(p, SpecialGameModeRoles.CUSTOM_PENDING, false);
            p.addEffect(new MobEffectInstance(ModEffects.SAFE_TIME, BAN_PREP_SAFE_TIME + 40, 10, true, false, false));
            p.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, BAN_PREP_SAFE_TIME + 40, 10, true, false, false));
            p.addEffect(new MobEffectInstance(ModEffects.MOVE_BANED, BAN_PREP_SAFE_TIME + 40, 10, true, false, false));
            p.addEffect(new MobEffectInstance(ModEffects.SKILL_BANED, BAN_PREP_SAFE_TIME + 40, 10, true, false, false));
            p.addEffect(new MobEffectInstance(ModEffects.CCA_FREEZED, BAN_PREP_SAFE_TIME + 40, 10, true, false, false));
        }
        RotationVoiceMute.apply(world, BAN_PREP_SAFE_TIME + 40);

        this.initialPlayers = new ArrayList<>(players);
        List<ResourceLocation> candidates = collectBanCandidates(world, players.size());
        int maxBans = Math.min(3, Math.max(1, candidates.size() / 6));
        List<UUID> participantIds = players.stream().map(ServerPlayer::getUUID).toList();
        this.banPickState = new BanPickState(participantIds, candidates, maxBans, world.getGameTime());
        broadcastBanSync(world);
    }

    private static List<ResourceLocation> collectBanCandidates(ServerLevel world, int playerCount) {
        List<SRERole> roles = new ArrayList<>();
        for (SRERole role : TMMRoles.ROLES.values()) {
            if (role == null || role == TMMRoles.CIVILIAN)
                continue;
            if (!DraftRoleConstraints.isAllowedByMapAndLobby(role, world, playerCount))
                continue;
            if (!BackpackManager.isDraftSelectable(role) || !role.canBeRandomed(world))
                continue;
            if (Harpymodloader.MAP_FORCED_ROLES != null && Harpymodloader.MAP_FORCED_ROLES.contains(role.identifier()))
                continue;
            roles.add(role);
        }
        roles.sort(Comparator
                .comparingInt((SRERole r) -> {
                    RoleTeam team = RoleTeam.of(r);
                    return team != null ? team.ordinal() : 99;
                })
                .thenComparing(r -> r.identifier().toString()));
        List<ResourceLocation> ids = new ArrayList<>(roles.size());
        for (SRERole r : roles) {
            ids.add(r.identifier());
        }
        return ids;
    }

    private void handleBanSubmit(ServerPlayer player, String roleIdStr) {
        if (banPickState == null)
            return;
        ResourceLocation roleId = ResourceLocation.tryParse(roleIdStr);
        if (roleId != null && banPickState.submitBan(player.getUUID(), roleId)) {
            if (banPickState.allVoted()) {
                banPickState.settleBans();
            }
            broadcastBanSync(player.serverLevel());
        }
    }

    private void broadcastBanSync(ServerLevel world) {
        if (banPickState == null)
            return;
        List<String> candidateIds = banPickState.getCandidateRoles().stream().map(ResourceLocation::toString).toList();
        Map<String, Integer> votes = new LinkedHashMap<>();
        if (banPickState.resultPhase) {
            banPickState.getVoteCounts().forEach((k, v) -> votes.put(k.toString(), v));
        }
        List<String> bannedIds = banPickState.getBannedRoles().stream().map(ResourceLocation::toString).toList();
        for (ServerPlayer p : world.players()) {
            ResourceLocation myVote = banPickState.getVoteOf(p.getUUID());
            ServerPlayNetworking.send(p, new BanPickSyncS2CPacket(
                    true,
                    banPickState.remainingTicks,
                    banPickState.resultPhase ? BanPickState.RESULT_SHOW_TICKS : BanPickState.BAN_TIME_TICKS,
                    candidateIds,
                    votes,
                    myVote != null ? myVote.toString() : "",
                    banPickState.getVotedCount(),
                    banPickState.getParticipantCount(),
                    banPickState.resultPhase,
                    bannedIds));
        }
    }

    private void broadcastBanEnd(ServerLevel world) {
        BanPickSyncS2CPacket endPacket = new BanPickSyncS2CPacket(
                false, 0, 0, List.of(), Map.of(), "", 0, 0, false, List.of());
        for (ServerPlayer p : world.players()) {
            ServerPlayNetworking.send(p, endPacket);
        }
    }

    @Override
    public void tickServerGameLoop(ServerLevel world, SREGameWorldComponent gameComp) {
        if (banPickState != null) {
            RotationVoiceMute.ensure(world, BAN_PREP_SAFE_TIME + 40);
            banPickState.remainingTicks--;
            if (!banPickState.resultPhase) {
                if (banPickState.remainingTicks <= 0 || banPickState.allVoted()) {
                    banPickState.settleBans();
                    broadcastBanSync(world);
                } else if (banPickState.remainingTicks % 20 == 0) {
                    broadcastBanSync(world);
                }
            } else {
                if (banPickState.remainingTicks <= 0) {
                    Set<ResourceLocation> banned = banPickState.getBannedRoleSet();
                    banPickState = null;
                    broadcastBanEnd(world);
                    List<ServerPlayer> active = new ArrayList<>();
                    for (ServerPlayer p : initialPlayers) {
                        ServerPlayer online = world.getServer().getPlayerList().getPlayer(p.getUUID());
                        if (online != null && !online.isRemoved()) {
                            active.add(online);
                        }
                    }
                    if (active.isEmpty()) {
                        active.addAll(world.players());
                    }
                    startRotationDraft(world, gameComp, active, banned);
                }
            }
            return;
        }
        super.tickServerGameLoop(world, gameComp);
    }

    @Override
    public GameUtils.WinStatus allowGameEnd(ServerLevel world, GameUtils.WinStatus winStatus, boolean looseEnds,
            SREGameWorldComponent gameComp) {
        if (banPickState != null)
            return GameUtils.WinStatus.NONE;
        return super.allowGameEnd(world, winStatus, looseEnds, gameComp);
    }

    @Override
    public void finalizeGame(ServerLevel world, SREGameWorldComponent gameComp) {
        banPickState = null;
        initialPlayers.clear();
        super.finalizeGame(world, gameComp);
    }
}
