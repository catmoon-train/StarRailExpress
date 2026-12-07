package org.agmas.noellesroles.game.christmas.online;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import io.wifi.starrailexpress.event.OnGameEnd;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import org.agmas.noellesroles.game.christmas.ChristmasConfig;
import org.agmas.noellesroles.game.christmas.ChristmasTier;
import org.agmas.noellesroles.game.halloween.online.Earning;
import org.agmas.noellesroles.game.halloween.online.EarningsSender;
import org.agmas.noellesroles.game.halloween.online.EarningsStore;
import org.agmas.noellesroles.game.halloween.online.JdbcEarningsSink;
import org.agmas.noellesroles.game.halloween.online.OnlineConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayDeque;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** 圣诞铃铛独立结算账本；只复用通用 WAL/JDBC 实现及连接池，不复用南瓜收益实例。 */
public final class ChristmasOnlineSync {
    private static final Logger LOGGER = LoggerFactory.getLogger(ChristmasOnlineSync.class);
    private static final Map<MinecraftServer, State> SERVERS = new IdentityHashMap<>();
    private static boolean registered;
    private ChristmasOnlineSync() {}

    /** 服务器本地 christmas-online.json，默认关闭；表名固定为共享前缀 + christmas_earnings。 */
    public static final class Settings {
        public boolean enabled = false;
        public boolean createTableIfMissing = true;
        public int flushIntervalSeconds = 30;
        public int batchSize = 128;
        public int statementTimeoutSeconds = 10;
        public int smallCap = 20;
        public int mediumCap = 30;
        public int largeCap = 40;
        public int cap(ChristmasTier tier) {
            return switch (tier) { case T12 -> smallCap; case T24 -> mediumCap; case T32 -> largeCap; };
        }
    }

    private static final class State {
        final Map<ServerLevel, BellCap> rounds = new IdentityHashMap<>();
        final ArrayDeque<Earning> notYetDurable = new ArrayDeque<>();
        EarningsSender sender;
        Settings settings;
        long lastWarning;
    }

    public static void register() {
        if (registered) return;
        registered = true;
        ServerLifecycleEvents.SERVER_STARTED.register(ChristmasOnlineSync::start);
        OnGameEnd.EVENT.register((level, game) -> {
            State state = SERVERS.get(level.getServer());
            if (state == null || !state.rounds.containsKey(level)) return;
            var end = io.wifi.starrailexpress.cca.SREGameRoundEndComponent.KEY.get(level);
            if (end.getWinStatus() != io.wifi.starrailexpress.game.GameUtils.WinStatus.NONE) {
                for (ServerPlayer player : level.players()) {
                    var role = game.getRole(player);
                    if (role != null && game.getGameMode().isPlayerWinning(level, player, role, end, game)) reward(player, 15);
                }
            }
            clear(level);
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            State state = SERVERS.get(server);
            if (state != null && server.getTickCount() % 20 == 0) persist(state);
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            State state = SERVERS.get(server);
            if (state == null) return;
            for (ServerLevel level : java.util.List.copyOf(state.rounds.keySet())) clear(level);
            persist(state);
            SERVERS.remove(server);
            if (!state.notYetDurable.isEmpty()) LOGGER.error("[ChristmasOnline] {} rewards not written to disk before shutdown", state.notYetDurable.size());
            if (state.sender != null) try { state.sender.close(); }
            catch (IOException ex) { LOGGER.error("[ChristmasOnline] Outbox close failed; preserve christmas-online directory"); }
        });
    }

    private static void start(MinecraftServer server) {
        State state = new State();
        SERVERS.put(server, state);
        EarningsStore store = null;
        try {
            Gson gson = new GsonBuilder().setPrettyPrinting().create();
            var file = FabricLoader.getInstance().getConfigDir().resolve("christmas-online.json");
            if (!Files.exists(file)) {
                Files.createDirectories(file.getParent());
                Files.writeString(file, gson.toJson(new Settings()));
            }
            Settings settings = gson.fromJson(Files.readString(file), Settings.class);
            if (settings == null || settings.smallCap < 0 || settings.mediumCap < 0 || settings.largeCap < 0)
                throw new IllegalArgumentException("Invalid Christmas online caps");
            String table = net.exmo.sre.sync.MysqlPlayerDataStore.tablePrefix() + "christmas_earnings";
            OnlineConfig config = OnlineConfig.fromSettings(settings.enabled, table, settings.createTableIfMissing,
                    settings.flushIntervalSeconds, settings.batchSize, settings.statementTimeoutSeconds);
            state.settings = settings;
            if (!settings.enabled) return;
            store = new EarningsStore(server.getWorldPath(LevelResource.ROOT).resolve("christmas-online"));
            var sink = new JdbcEarningsSink(() -> {
                var source = net.exmo.sre.sync.MysqlPlayerDataStore.getDataSource();
                if (source == null) throw new java.sql.SQLException("Shared game database unavailable");
                return source.getConnection();
            }, table, config.statementTimeoutSeconds, config.createTableIfMissing);
            state.sender = new EarningsSender(store, sink, config, System::currentTimeMillis,
                    () -> ThreadLocalRandom.current().nextLong(), message -> LOGGER.warn("[ChristmasOnline] {}", message.replace("Halloween", "Christmas")));
            state.sender.requestFlush();
            state.sender.start();
        } catch (IOException | RuntimeException ex) {
            state.sender = null;
            if (store != null) try { store.close(); } catch (IOException ignored) {}
            LOGGER.error("[ChristmasOnline] Could not initialize independent outbox ({})", ex.getClass().getSimpleName());
        }
    }

    public static void begin(ServerLevel level, ChristmasConfig.TierConfig tier, Collection<UUID> participants) {
        clear(level);
        State state = SERVERS.get(level.getServer());
        if (state == null || state.settings == null || !state.settings.enabled) return;
        BellCap cap = new BellCap(participants, tier.bellRoundCap);
        for (UUID id : participants) cap.reward(id, tier.bellBaseReward);
        state.rounds.put(level, cap);
    }

    public static void reward(ServerPlayer player, int amount) {
        State state = SERVERS.get(player.server);
        if (state == null) return;
        BellCap cap = state.rounds.get(player.serverLevel());
        if (cap != null) cap.reward(player.getUUID(), amount);
    }

    /** 对局结束和场景清理均走同一幂等入口；不读取已被清掉的活动状态，也不要求玩家在线。 */
    public static void clear(ServerLevel level) {
        State state = SERVERS.get(level.getServer());
        if (state == null) return;
        BellCap cap = state.rounds.remove(level);
        if (cap != null) {
            long now = System.currentTimeMillis();
            cap.totals().forEach((id, amount) -> state.notYetDurable.add(new Earning(UUID.randomUUID(), id, amount, now)));
        }
        persist(state);
        if (state.sender != null) state.sender.requestFlush();
    }

    private static void persist(State state) {
        while (!state.notYetDurable.isEmpty()) {
            try {
                if (state.sender == null) throw new IOException("Outbox unavailable");
                state.sender.record(state.notYetDurable.element());
                state.notYetDurable.remove();
            } catch (IOException | RuntimeException ex) {
                long now = System.currentTimeMillis();
                if (now - state.lastWarning >= 60000) {
                    state.lastWarning = now;
                    LOGGER.error("[ChristmasOnline] Settlement WAL unavailable ({}); retaining in-memory rewards", ex.getClass().getSimpleName());
                }
                return;
            }
        }
    }
}
