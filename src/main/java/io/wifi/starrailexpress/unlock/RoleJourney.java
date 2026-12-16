package io.wifi.starrailexpress.unlock;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.harpymodloader.commands.ListRolesCommand;
import org.agmas.harpymodloader.config.HarpyModLoaderConfig;
import org.agmas.harpymodloader.events.GameInitializeEvent;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREGameRoundEndComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.vote.RolePoolVote;
import io.wifi.starrailexpress.content.vote.network.RolePoolSyncS2CPacket;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.voting.MapVotingManager;
import io.wifi.starrailexpress.roster.pool.RolePoolLoader;
import io.wifi.starrailexpress.roster.pool.RolePoolRegistry;
import io.wifi.starrailexpress.roster.pool.RolePoolSyncServer;
import io.wifi.starrailexpress.training.TrainingRules;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** 世界共享解锁。所有写入在服务端线程进行，发牌热路径只读不可变集合。 */
public final class RoleJourney {
    private static volatile RolePoolLoader.Snapshot defaults;
    private static volatile JourneyState serverState;
    static volatile JourneyState clientState = JourneyState.EMPTY;
    private static Set<UUID> participants = Set.of();
    private static volatile boolean dirty;

    private RoleJourney() {}

    public static boolean locked(String id) {
        JourneyState state = serverState;
        return (state == null ? clientState : state).locked().contains(id);
    }

    public static boolean shouldVote() {
        return SREConfig.instance().enableRoster && (serverState == null
                ? SREConfig.instance().enableRolePoolVote : serverState.shouldVote());
    }

    public static boolean isVotable(String id) {
        JourneyState state = serverState;
        return (state == null ? JourneyState.EMPTY : state).isVotable(id);
    }

    public static boolean includeBase() {
        return serverState == null || serverState.includeBase();
    }

    public static void reloadPools(RolePoolLoader.Snapshot snapshot) {
        defaults = snapshot;
        if (serverState == null) RolePoolRegistry.reload(snapshot);
        // 运行中的服务器等数据包和自定义职业全部完成重载后再合并存档覆盖。
    }

    public static void syncSoon() { dirty = true; }

    public static void register() {
        ServerLifecycleEvents.SERVER_STARTED.register(RoleJourney::refreshPools);
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, manager, success) -> {
            if (success) refreshPools(server);
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            serverState = null;
            editors.clear();
            participants = Set.of();
            dirty = false;
            defaults = null;
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            // 预设、单职业热更新和 /op 不一定经过本模块。低频比对，只有变化才发包。
            if (!dirty && server.getTickCount() % 40 == 0) {
                var current = snapshot(JourneyData.get(server));
                dirty = !current.equals(serverState);
                if (!dirty) {
                    for (var player : server.getPlayerList().getPlayers()) {
                        if (player.hasPermissions(2) != editors.contains(player.getUUID()))
                            send(player, current, false, "");
                    }
                }
            }
            if (dirty) publish(server, Set.of(), "");
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> editors.remove(handler.player.getUUID()));
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayNetworking.send(handler.player, new RolePoolSyncS2CPacket(RolePoolRegistry.snapshotJson()));
            send(handler.player, snapshot(JourneyData.get(server)), false, "");
        });
        ServerPlayNetworking.registerGlobalReceiver(JourneyPackets.Change.TYPE, (packet, ctx) ->
                ctx.server().execute(() -> edit(ctx.player(), packet)));
        GameInitializeEvent.EVENT.register((level, game, players) -> participants = players.stream()
                .map(ServerPlayer::getUUID).collect(Collectors.toUnmodifiableSet()));
        OnGameEnd.EVENT.register((level, game) -> {
            Set<UUID> played = participants;
            participants = Set.of();
            var server = level.getServer();
            if (played.isEmpty() || TrainingRules.isTrainingServer(server)) return;
            var win = SREGameRoundEndComponent.KEY.get(level).getWinStatus();
            if (win == null || win == GameUtils.WinStatus.NONE || win == GameUtils.WinStatus.NO_PLAYER
                    || win == GameUtils.WinStatus.NOT_MODIFY) return;
            JourneyData data = JourneyData.get(server);
            if (!data.enabled) return;
            var locked = snapshot(data).locked();
            if (locked.isEmpty()) return;
            String reward = data.finish(locked, ThreadLocalRandom.current());
            if (!reward.isEmpty()) enable(Set.of(reward));
            publish(server, played, reward);
        });
    }

    private static final Set<UUID> editors = new HashSet<>();

    private static JourneyState snapshot(JourneyData data) {
        var base = RolePoolRegistry.basePool();
        Set<String> initial = base == null ? Set.of() : Set.copyOf(base.rolePaths());
        Set<String> eligible = new HashSet<>(), locked = new HashSet<>();
        for (var role : TMMRoles.ROLES.values()) {
            // 原版兜底身份与其他模式专属身份不能被职业池锁死。
            if (role.isOtherModeRole() || Harpymodloader.VANNILA_ROLES.contains(role)) continue;
            String id = role.identifier().toString();
            eligible.add(id);
            if (data.enabled && !data.earned.contains(id) && !initial.contains(role.identifier().getPath())
                    && (base == null || !base.allRoles())) locked.add(id);
        }
        return new JourneyState(data.enabled, data.games, data.interval, data.progress, data.forceVote,
                data.includeBase, SREConfig.instance().enableRoster && SREConfig.instance().enableRolePoolVote, locked,
                Set.copyOf(HarpyModLoaderConfig.HANDLER.instance().getDisabled()), eligible, data.excludedPools,
                false, data.latest);
    }

    private static void refreshPools(MinecraftServer server) {
        if (defaults == null) defaults = RolePoolLoader.load(server.getResourceManager());
        RolePoolRegistry.reload(JourneyData.get(server).overlay(defaults));
        RolePoolSyncServer.sendToAll();
        publish(server, Set.of(), "");
    }

    private static void publish(MinecraftServer server, Set<UUID> played, String reward) {
        dirty = false;
        serverState = snapshot(JourneyData.get(server));
        for (var player : server.getPlayerList().getPlayers()) {
            send(player, serverState, played.contains(player.getUUID()), reward);
        }
        ListRolesCommand.syncRoleInfoToOps(server);
    }

    private static void send(ServerPlayer player, JourneyState s, boolean show, String reward) {
        if (player.hasPermissions(2)) {
            editors.add(player.getUUID());
            s = new JourneyState(s.enabled(), s.games(), s.interval(), s.progress(), s.forceVote(), s.includeBase(),
                    s.voteEnabled(), s.locked(), s.disabled(), s.eligible(), s.excludedPools(), true, s.latest());
        } else {
            editors.remove(player.getUUID());
        }
        ServerPlayNetworking.send(player, new JourneyPackets.Sync(s, show, show ? reward : ""));
    }

    private static boolean busy(MinecraftServer server) {
        return GameUtils.isStartingGame || SREGameWorldComponent.KEY.get(server.overworld()).isRunning()
                || RolePoolVote.isRunning() || MapVotingManager.getInstance().isVotingActive();
    }

    private static void edit(ServerPlayer player, JourneyPackets.Change p) {
        var server = player.server;
        if (!player.hasPermissions(2) || busy(server)) {
            player.sendSystemMessage(Component.translatable("journey.busy"));
            return;
        }
        JourneyData data = JourneyData.get(server);
        boolean ok = switch (p.action()) {
            case SETTINGS -> {
                if (p.interval() < 1 || p.interval() > 100 || (p.forceVote() && !SREConfig.instance().enableRoster))
                    yield false;
                data.enabled = p.enabled();
                data.interval = p.interval();
                data.progress = Math.min(data.progress, data.interval - 1);
                data.includeBase = p.includeBase();
                data.forceVote = p.forceVote();
                yield true;
            }
            case SAVE -> savePool(data, p);
            case SET_VOTABLE -> {
                if (RolePoolRegistry.BASE_POOL_ID.equals(p.id()) || RolePoolRegistry.byId(p.id()) == null) yield false;
                if (p.enabled()) data.excludedPools.remove(p.id());
                else data.excludedPools.add(p.id());
                yield true;
            }
            case RESET -> {
                if (data.edits.remove(p.id()) == null) yield false;
                if (defaults.pools().stream().noneMatch(pool -> pool.id().equals(p.id())))
                    data.excludedPools.remove(p.id());
                yield true;
            }
        };
        if (ok) {
            data.setDirty();
            if (p.action() == JourneyPackets.Action.SETTINGS || p.action() == JourneyPackets.Action.SET_VOTABLE)
                publish(server, Set.of(), "");
            else refreshPools(server);
        }
        player.displayClientMessage(Component.translatable(ok ? "journey.saved" : "journey.invalid"), true);
    }

    private static boolean savePool(JourneyData data, JourneyPackets.Change p) {
        String id = p.id();
        var old = RolePoolRegistry.byId(id);
        if (RolePoolRegistry.BASE_POOL_ID.equals(id) || (old != null && old.allRoles())) return false;
        String name = old == null ? p.name().strip() : old.fallbackName();
        if (old == null && (!id.matches("[a-z0-9_]{1,32}") || name.isBlank() || name.length() > 32
                || name.chars().anyMatch(c -> c == '§' || Character.isISOControl(c)))) return false;
        if (!data.edits.containsKey(id) && data.edits.size() >= 64) return false;
        if (p.paths().isEmpty() || p.paths().size() > 1024) return false;
        List<String> paths = p.paths().stream().distinct().toList();
        if (paths.stream().anyMatch(path -> TMMRoles.getRoleByPath(path) == null
                && (old == null || !old.rolePaths().contains(path)))) return false;
        var previous = data.edits.put(id, new JourneyData.Edit(id, name, paths));
        if (data.overlay(defaults).json().length() <= 500_000) return true;
        if (previous == null) data.edits.remove(id);
        else data.edits.put(id, previous);
        return false;
    }

    private static void enable(Set<String> ids) {
        if (HarpyModLoaderConfig.HANDLER.instance().disabled.removeIf(ids::contains))
            HarpyModLoaderConfig.HANDLER.save();
    }

    public static void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("roleunlock").requires(source -> source.hasPermission(2))
                .then(Commands.literal("all").executes(ctx -> change(ctx.getSource(), null, 0)))
                .then(Commands.literal("enabled").then(Commands.argument("value", BoolArgumentType.bool())
                        .executes(ctx -> change(ctx.getSource(), BoolArgumentType.getBool(ctx, "value"), 0))))
                .then(Commands.literal("interval").then(Commands.argument("games", IntegerArgumentType.integer(1, 100))
                        .executes(ctx -> change(ctx.getSource(), null, IntegerArgumentType.getInteger(ctx, "games"))))));
    }

    private static int change(CommandSourceStack source, Boolean enabled, int interval) {
        MinecraftServer server = source.getServer();
        if (busy(server)) {
            source.sendFailure(Component.translatable("journey.busy"));
            return 0;
        }
        JourneyData data = JourneyData.get(server);
        if (enabled != null) data.enabled = enabled;
        else if (interval > 0) {
            data.interval = interval;
            data.progress = Math.min(data.progress, interval - 1);
        } else {
            if (!data.enabled) {
                source.sendFailure(Component.translatable("journey.off"));
                return 0;
            }
            JourneyState state = snapshot(data);
            enable(state.locked());
            data.earned.addAll(state.eligible());
            data.progress = 0;
        }
        data.setDirty();
        publish(server, Set.of(), "");
        source.sendSuccess(() -> Component.translatable(enabled == null && interval == 0
                ? "journey.all" : "journey.saved"), false);
        return 1;
    }
}
