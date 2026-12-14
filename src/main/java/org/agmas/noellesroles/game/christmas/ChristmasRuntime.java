package org.agmas.noellesroles.game.christmas;

import io.wifi.starrailexpress.api.AreasSettingUtils.MapSpecialFeatures;
import io.wifi.starrailexpress.api.AreasSettings;
import io.wifi.starrailexpress.api.RoleTeam;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.GameplayExtensionEvents;
import io.wifi.starrailexpress.event.OnGameStarted;
import io.wifi.starrailexpress.event.OnTrainAreaHaveReseted;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.modes.SREMurderGameMode;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.agmas.harpymodloader.events.OnGamePlayerRolesConfirm;
import org.agmas.noellesroles.game.christmas.gift.*;
import org.agmas.noellesroles.game.christmas.online.ChristmasOnlineSync;
import org.agmas.noellesroles.game.christmas.role.*;

import java.util.*;
import java.util.function.Predicate;

/** 圣诞活动的世界级会话；所有服务端状态仅在主线程访问。 */
public final class ChristmasRuntime {
    private static final Map<ServerLevel, Session> SESSIONS = new IdentityHashMap<>();
    private static final Map<ServerLevel, Set<UUID>> STARTING = new IdentityHashMap<>();
    private static boolean registered;

    private ChristmasRuntime() {}

    public static final class Session {
        public final long started;
        public final Set<UUID> participants;
        public final ChristmasConfig config;
        public final ChristmasTier difficulty;
        public final ChristmasConfig.TierConfig tier;
        public final GiftBoxManager gifts;
        public final ChristmasTreeManager trees;
        public final CoalBombTracker bombs;

        private Session(ServerLevel level, Set<UUID> participants, ChristmasConfig config) {
            this.started = level.getGameTime();
            this.participants = Set.copyOf(participants);
            this.config = config;
            difficulty = ChristmasTier.forPlayers(participants.size());
            tier = config.tier(difficulty);
            gifts = new GiftBoxManager(level, tier, config);
            trees = new ChristmasTreeManager(level, tier, config);
            bombs = new CoalBombTracker(level, tier);
        }
    }

    public static Session session(ServerLevel level) { return SESSIONS.get(level); }

    public static boolean isChristmasMap(String mapId, AreasSettings settings) {
        if (settings == null || !settings.christmasEventEnabled) return false;
        return SRERole.getMapFeatures(mapId, settings).contains(MapSpecialFeatures.CHRISTMAS);
    }

    public static boolean isMapEnabled(Level level) {
        if (level == null) return false;
        var areas = AreasWorldComponent.KEY.get(level).areasSettings;
        return isChristmasMap(AreasWorldComponent.KEY.get(level).mapName, areas)
                && SREGameWorldComponent.KEY.get(level).gameMode instanceof SREMurderGameMode;
    }

    public static boolean isEnabled(Level level) {
        return isMapEnabled(level) && (level.isClientSide || SESSIONS.containsKey(level))
                && SREGameWorldComponent.KEY.get(level).getGameStatus() == SREGameWorldComponent.GameStatus.ACTIVE;
    }

    public static boolean eligible(ServerPlayer player) {
        Session session = session(player.serverLevel());
        return session != null && isEnabled(player.level()) && session.participants.contains(player.getUUID())
                && GameUtils.isPlayerAliveAndSurvival(player)
                && !SREGameTimeComponent.KEY.get(player.level()).isTimeFrozen();
    }

    public static void reward(ServerPlayer player, int amount) {
        Session session = session(player.serverLevel());
        if (session != null && session.participants.contains(player.getUUID())) ChristmasOnlineSync.reward(player, amount);
    }

    public static void register() {
        if (registered) return;
        registered = true;
        ChristmasItems.initialize();
        ChristmasNetwork.register();
        ChristmasOnlineSync.register();
        SantaHandler.register();
        GoblinHandler.register();
        ReindeerHandler.register();
        OnGamePlayerRolesConfirm.EVENT.register(ChristmasRuntime::assignRoles);
        OnGameStarted.EVENT.register(ChristmasRuntime::start);
        OnTrainAreaHaveReseted.EVENT.register(level -> {
            Session session = session(level);
            if (session == null || session.started != level.getGameTime()) clear(level);
        });
        ServerWorldEvents.UNLOAD.register((server, level) -> clear(level));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            for (ServerLevel level : Set.copyOf(SESSIONS.keySet())) if (level.getServer() == server) clear(level);
            STARTING.keySet().removeIf(level -> level.getServer() == server);
        });
        ServerTickEvents.END_WORLD_TICK.register(ChristmasRuntime::tick);
        GameplayExtensionEvents.AFTER_QUEST.register((player, quest, streak, parallel) -> {
            if (player instanceof ServerPlayer serverPlayer) taskReward(serverPlayer);
        });
        GameplayExtensionEvents.MINIGAME_COMPLETED.register((player, pos, reward, id) -> taskReward(player));
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (hand != InteractionHand.MAIN_HAND || !(player instanceof ServerPlayer serverPlayer)
                    || !eligible(serverPlayer)) return InteractionResult.PASS;
            Session session = session(serverPlayer.serverLevel());
            InteractionResult result = session.gifts.interact(serverPlayer, hit.getBlockPos());
            if (result != InteractionResult.PASS) return result;
            // ChristmasTreeLogBlock 自身已覆写 useItemOn/useWithoutItem；此处仅兼容配置在 christmas.json 中的非方块树坐标。
            if (!(level.getBlockState(hit.getBlockPos()).getBlock() instanceof ChristmasTreeLogBlock)
                    && session.trees.hasConfiguredTree(hit.getBlockPos())) {
                result = session.trees.interact(serverPlayer, hit.getBlockPos());
                if (result != InteractionResult.PASS) return result;
            }
            ItemStack stack = serverPlayer.getMainHandItem();
            boolean coal = stack.is(ChristmasItems.COAL_BOMB_GIFT_BOX);
            if ((coal || stack.is(ChristmasItems.PRANK_GIFT_BOX))
                    && session.gifts.place(serverPlayer, hit.getBlockPos().relative(hit.getDirection()), coal)) {
                stack.shrink(1);
                return InteractionResult.CONSUME;
            }
            return InteractionResult.PASS;
        });
    }

    private static void assignRoles(ServerLevel level, Map<Player, SRERole> roles) {
        STARTING.remove(level);
        if (!isMapEnabled(level) || roles.isEmpty()) return;
        STARTING.put(level, roles.keySet().stream().map(Player::getUUID).collect(java.util.stream.Collectors.toUnmodifiableSet()));
        SRERole goblin = TMMRoles.ROLES.get(GoblinRole.ID);
        SRERole reindeer = TMMRoles.ROLES.get(ReindeerRole.ID);
        SRERole santa = TMMRoles.ROLES.get(SantaRole.ID);
        keepUnique(roles, goblin, TMMRoles.KILLER);
        keepUnique(roles, reindeer, TMMRoles.CIVILIAN);
        keepUnique(roles, santa, TMMRoles.CIVILIAN);
        replace(level, roles, goblin, RoleTeam::isKiller);
        replace(level, roles, reindeer, role -> RoleTeam.CIVILIAN.matches(role));
        if (!replace(level, roles, santa, role -> role != goblin && RoleTeam.isNeutralTeam(role))) {
            replace(level, roles, santa, role -> RoleTeam.CIVILIAN.matches(role) && role != reindeer);
        }
    }

    private static void keepUnique(Map<Player, SRERole> roles, SRERole seasonal, SRERole fallback) {
        if (seasonal == null) return;
        boolean seen = false;
        for (var entry : roles.entrySet()) {
            if (entry.getValue() != seasonal) continue;
            if (seen) entry.setValue(fallback);
            seen = true;
        }
    }

    private static boolean replace(ServerLevel level, Map<Player, SRERole> roles, SRERole replacement,
                                   Predicate<SRERole> candidate) {
        if (replacement == null) return false;
        if (roles.containsValue(replacement)) return true;
        List<Player> candidates = roles.entrySet().stream()
                .filter(e -> e.getValue() != null && candidate.test(e.getValue()))
                .map(Map.Entry::getKey).toList();
        if (candidates.isEmpty()) return false;
        roles.put(candidates.get(level.getRandom().nextInt(candidates.size())), replacement);
        return true;
    }

    private static void start(ServerLevel level) {
        Set<UUID> participants = STARTING.remove(level);
        clear(level);
        if (!isMapEnabled(level)) return;
        if (participants == null) participants = Set.copyOf(SREGameWorldComponent.KEY.get(level).getRoles().keySet());
        if (participants.isEmpty()) return;
        ChristmasConfig config = ChristmasConfig.reload(level.getServer());
        Session session = new Session(level, participants, config);
        SESSIONS.put(level, session);
        ChristmasOnlineSync.begin(level, session.tier, participants);
        session.trees.initialize();
    }

    private static void taskReward(ServerPlayer player) {
        if (eligible(player) && player.getRandom().nextDouble() < 0.45)
            ChristmasItems.give(player, new ItemStack(ChristmasItems.FESTIVE_ORNAMENT));
    }

    private static void tick(ServerLevel level) {
        Session session = session(level);
        if (session == null) return;
        if (!isMapEnabled(level) || SREGameWorldComponent.KEY.get(level).getGameStatus() == SREGameWorldComponent.GameStatus.INACTIVE) {
            clear(level);
            return;
        }
        if (!isEnabled(level)) return;
        if (!SREGameTimeComponent.KEY.get(level).isTimeFrozen()) {
            session.gifts.tick();
            session.trees.tick();
            SantaHandler.tick(level);
            GoblinHandler.tick(level);
            ReindeerHandler.tick(level);
            session.bombs.tick();
            ChristmasFx.tick(level);
        }
        if (level.getGameTime() % 20 == 0) ChristmasNetwork.sync(level);
    }

    public static void clear(ServerLevel level) {
        STARTING.remove(level);
        ChristmasFx.clear(level);
        Session session = SESSIONS.remove(level);
        if (session == null) return;
        session.gifts.clear();
        session.trees.clear();
        session.bombs.clear();
        ChristmasOnlineSync.clear(level);
        ChristmasNetwork.syncEmpty(level);
    }
}
