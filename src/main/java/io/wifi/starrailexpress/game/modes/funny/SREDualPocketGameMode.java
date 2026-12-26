package io.wifi.starrailexpress.game.modes.funny;

import io.wifi.starrailexpress.api.RoleTeam;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.backpack.BackpackManager;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.cca.SRERoleWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.RoundOverrides;
import io.wifi.starrailexpress.game.modes.SREMurderGameMode;
import io.wifi.starrailexpress.game.modes.funny.draft.DraftRoleConstraints;
import io.wifi.starrailexpress.game.modes.funny.draft.DualPocketState;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.network.packet.DualPocketLockC2SPacket;
import io.wifi.starrailexpress.network.packet.DualPocketSyncS2CPacket;
import io.wifi.starrailexpress.util.SREItemUtils;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.harpymodloader.SREDisableManager;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.harpymodloader.events.ModdedRoleAssigned;
import org.agmas.harpymodloader.events.ModdedRoleRemoved;
import org.agmas.harpymodloader.events.ModifierAssigned;
import org.agmas.harpymodloader.events.ModifierRemoved;
import org.agmas.harpymodloader.modifiers.HMLModifiers;
import org.agmas.harpymodloader.modifiers.ModifierOpposingHelper;
import org.agmas.harpymodloader.modifiers.SREModifier;
import org.agmas.noellesroles.content.item.LetterItem;
import org.agmas.noellesroles.game.roles.killer.navigator.NavigatorRole;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.utils.RoleUtils;

import java.util.*;

public class SREDualPocketGameMode extends SREMurderGameMode {

    private DualPocketState state;
    private final Set<UUID> pendingPlayers = new HashSet<>();
    private final Set<UUID> swappedPlayers = new HashSet<>();

    @Override
    protected void assignOpeningModifiers(ServerLevel world, SREGameWorldComponent gameComp, List<ServerPlayer> players) {
        pendingPlayers.clear();
        swappedPlayers.clear();
        players.forEach(player -> pendingPlayers.add(player.getUUID()));
    }

    public SREDualPocketGameMode(ResourceLocation identifier) {
        super(identifier);
    }

    public static void registerServerPacketRecievers() {
        ServerPlayNetworking.registerGlobalReceiver(DualPocketLockC2SPacket.TYPE, (packet, context) -> {
            context.player().server.execute(() -> {
                ServerPlayer player = context.player();
                if (player.level() instanceof ServerLevel serverLevel) {
                    var mode = SREGameWorldComponent.getInstance(serverLevel).getGameMode();
                    if (mode instanceof SREDualPocketGameMode dualMode) {
                        dualMode.handleLock(player, packet.choice());
                    }
                }
            });
        });
    }

    @Override
    public void initializeGame(ServerLevel world, SREGameWorldComponent gameComp, List<ServerPlayer> players) {
        super.initializeGame(world, gameComp, players);
        DualPocketState nextState = new DualPocketState();
        List<SRERole> allPrimaryRoles = new ArrayList<>(players.size());
        for (ServerPlayer player : players) {
            SRERole role = gameComp.getRole(player);
            if (role != null) {
                allPrimaryRoles.add(role);
            }
        }
        List<SRERole> reservedBackups = new ArrayList<>();
        Map<ResourceLocation, Integer> roleMaxLookup = new HashMap<>(Harpymodloader.ROLE_MAX);
        Set<ResourceLocation> mapEnabled = new HashSet<>(Harpymodloader.MAP_ENABLED_ROLES);

        for (ServerPlayer player : players) {
            SRERole primary = gameComp.getRole(player);
            if (!DraftRoleConstraints.isPrimaryEligibleForDualPocket(primary))
                continue;
            SRERole secondary = pickBackupRole(world, players.size(), primary, allPrimaryRoles, reservedBackups,
                    roleMaxLookup, mapEnabled, world.getGameTime() ^ player.getUUID().getLeastSignificantBits());
            if (secondary == null)
                continue;
            reservedBackups.add(secondary);
            nextState.put(player.getUUID(), primary, secondary);
            DualPocketState.Entry entry = nextState.getEntry(player.getUUID());
            if (entry != null) {
                ServerPlayNetworking.send(player, new DualPocketSyncS2CPacket(
                        true,
                        nextState.getRemainingTicks(),
                        DualPocketState.WINDOW_TICKS,
                        entry.primary.identifier().toString(),
                        entry.secondary.identifier().toString(),
                        false));
            }
        }
        this.state = nextState;
    }

    private SRERole pickBackupRole(ServerLevel world, int playerCount, SRERole primary,
            List<SRERole> allPrimaryRoles, List<SRERole> reservedBackups,
            Map<ResourceLocation, Integer> roleMaxLookup, Set<ResourceLocation> mapEnabled, long seed) {
        List<SRERole> candidates = new ArrayList<>();
        for (SRERole r : TMMRoles.ROLES.values()) {
            if (!DraftRoleConstraints.isAllowedAsRandomBackup(r, world, playerCount))
                continue;
            if (!DraftRoleConstraints.isBackupCandidateCompatible(r, primary, allPrimaryRoles, reservedBackups,
                    roleMaxLookup, mapEnabled))
                continue;
            candidates.add(r);
        }
        if (candidates.isEmpty())
            return null;
        return candidates.get(new Random(seed).nextInt(candidates.size()));
    }

    private void handleLock(ServerPlayer player, int choice) {
        if (state == null || !state.isActive() || !GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player))
            return;
        DualPocketState.Entry entry = state.getEntry(player.getUUID());
        if (entry == null)
            return;
        SRERole newRole = state.lockChoice(player.getUUID(), choice);
        if (newRole == null)
            return;

        if (choice == 1 && !newRole.equals(entry.primary)) {
            ServerLevel world = player.serverLevel();
            SREGameWorldComponent gameComp = SREGameWorldComponent.KEY.get(world);
            List<SRERole> otherLiveRoles = new ArrayList<>();
            for (var roleEntry : gameComp.getRoles().entrySet()) {
                if (!roleEntry.getKey().equals(player.getUUID()) && roleEntry.getValue() != null) {
                    otherLiveRoles.add(roleEntry.getValue());
                }
            }
            int aliveCount = world.getPlayers(GameUtils::isPlayerAliveAndSurvivalIgnoreShitSplit).size();
            boolean stillLegal = !DraftRoleConstraints.conflictsWithAny(newRole, otherLiveRoles)
                    && DraftRoleConstraints.isAllowedAsRandomBackup(newRole, world, aliveCount);
            if (stillLegal) {
                SREItemUtils.clearItem(player, (stack) -> !stack.is(TMMItems.KEY)
                        && !stack.is(TMMItems.LETTER)
                        && !stack.is(ModItems.AREA_MAP)
                        && !(stack.getItem() instanceof LetterItem));
                RoleUtils.removeAllEffects(player);
                RoleUtils.removeAllPlayerAttributes(player);
                ModdedRoleRemoved.EVENT.invoker().removeModdedRole(player, entry.primary);
                gameComp.addRole(player, newRole, false);
                SRERoleWorldComponent.KEY.get(world).syncNow();
                if (newRole.canUseKiller()) {
                    SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(player);
                    if (shop.balance < RoundOverrides.startingMoney()) {
                        shop.setBalance(RoundOverrides.startingMoney());
                    }
                }
                ModdedRoleAssigned.EVENT.invoker().assignModdedRole(player, newRole);
                reconcileModifiersForSwappedRole(world, player, entry.primary, newRole);
                RoleUtils.sendWelcomeAnnouncement(player);
            }
        }

        ServerPlayNetworking.send(player, new DualPocketSyncS2CPacket(
                false,
                0,
                DualPocketState.WINDOW_TICKS,
                entry.primary.identifier().toString(),
                entry.secondary.identifier().toString(),
                true));
    }

    private void reconcileModifiersForSwappedRole(ServerLevel world, ServerPlayer player,
            SRERole oldRole, SRERole newRole) {
        WorldModifierComponent modComp = WorldModifierComponent.KEY.get(world);
        UUID uuid = player.getUUID();
        boolean changed = false;
        for (SREModifier mod : new HashSet<>(modComp.getModifiers(uuid))) {
            // 阵营限制按实际阵营判定（潜伏中的迷途船长 = 杀手）
            if (NavigatorRole.blocksTeamScopedModifier(player, mod)
                    || !RoleUtils.isModifierApplicable(mod, newRole,
                    SREGameWorldComponent.KEY.get(world).getAllegianceRole(player))
                    || mod.boundRoles.contains(oldRole)) {
                modComp.removeModifier(uuid, mod, false);
                ModifierRemoved.EVENT.invoker().removeModifier(player, mod);
                changed = true;
            }
        }
        if (changed) {
            modComp.syncNow();
        }
        swappedPlayers.add(uuid);
    }

    private void addMissingBoundModifiers(ServerLevel world, ServerPlayer player, SRERole newRole) {
        WorldModifierComponent modComp = WorldModifierComponent.KEY.get(world);
        UUID uuid = player.getUUID();
        boolean changed = false;
        for (SREModifier mod : HMLModifiers.MODIFIERS) {
            if (mod == null || !mod.boundRoles.contains(newRole) || SREDisableManager.isModifierDisabled(mod))
                continue;
            // 绑定职业只是「必然补发」，不能绕过修饰符自己的适用性限制（白名单 / 黑名单 / 阵营限制…），
            // 口径与 reconcileModifiersForSwappedRole 里移除旧修饰符的判定保持一致
            if (NavigatorRole.blocksTeamScopedModifier(player, mod)
                    || !RoleUtils.isModifierApplicable(mod, newRole,
                    SREGameWorldComponent.KEY.get(world).getAllegianceRole(player)))
                continue;
            if (modComp.isModifier(uuid, mod))
                continue;
            Set<SREModifier> current = modComp.getModifiers(uuid);
            // 互斥判定统一走 ModifierOpposingHelper（与随机分配阶段同一口径：双向判定）
            if (ModifierOpposingHelper.hasOpposingModifier(mod, current))
                continue;
            modComp.addModifier(uuid, mod, false);
            ModifierAssigned.EVENT.invoker().assignModifier(player, mod);
            changed = true;
        }
        if (changed) {
            modComp.syncNow();
        }
    }

    private void broadcastInactive(ServerLevel world) {
        DualPocketSyncS2CPacket endPacket = new DualPocketSyncS2CPacket(
                false, 0, DualPocketState.WINDOW_TICKS, "", "", true);
        for (ServerPlayer p : world.players()) {
            ServerPlayNetworking.send(p, endPacket);
        }
    }

    @Override
    public void tickServerGameLoop(ServerLevel world, SREGameWorldComponent gameComp) {
        if (state != null) {
            boolean expired = state.tick();
            if (expired || state.allLocked()) {
                broadcastInactive(world);
                state = null;
            } else if (state.getRemainingTicks() % 20 == 0) {
                for (ServerPlayer p : world.players()) {
                    DualPocketState.Entry entry = state.getEntry(p.getUUID());
                    if (entry != null && !entry.locked) {
                        ServerPlayNetworking.send(p, new DualPocketSyncS2CPacket(
                                true,
                                state.getRemainingTicks(),
                                DualPocketState.WINDOW_TICKS,
                                entry.primary.identifier().toString(),
                                entry.secondary.identifier().toString(),
                                false));
                    }
                }
            }
        }
        // 全员提前锁定只关闭选职界面，安全时间结束后才按最终职业抽取一次。
        if (state == null && !pendingPlayers.isEmpty()) {
            List<ServerPlayer> alive = world.getPlayers(p -> pendingPlayers.contains(p.getUUID())
                    && GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(p));
            if (alive.stream().noneMatch(p -> p.hasEffect(ModEffects.SAFE_TIME))) {
                pendingPlayers.clear();
                for (ServerPlayer player : alive) {
                    if (swappedPlayers.contains(player.getUUID())) {
                        addMissingBoundModifiers(world, player, gameComp.getRole(player));
                    }
                }
                swappedPlayers.clear();
                super.assignOpeningModifiers(world, gameComp, alive);
            }
        }
        super.tickServerGameLoop(world, gameComp);
    }

    @Override
    public void finalizeGame(ServerLevel serverWorld, SREGameWorldComponent gameWorldComponent) {
        state = null;
        if (!pendingPlayers.isEmpty()) {
            Harpymodloader.clearAllForcedModifiers();
            pendingPlayers.clear();
        }
        swappedPlayers.clear();
        broadcastInactive(serverWorld);
        super.finalizeGame(serverWorld, gameWorldComponent);
    }
}
