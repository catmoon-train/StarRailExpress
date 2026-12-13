/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package net.exmo.sre.sync;
import io.wifi.utils.SreI18n;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.network.TrafficRecorder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.Pattern;

public final class MysqlPlayerDataStore {
    private static final Logger logger = LoggerFactory.getLogger(MysqlPlayerDataStore.class);
    private static final Pattern TABLE_PREFIX_PATTERN = Pattern.compile("[A-Za-z0-9_]*");
    private static final long FAST_FAIL_BACKOFF_MS = 15_000L;
    /** force 保存时使用：无条件覆盖远端记录（关服/断线兜底）。 */
    private static final long UNKNOWN_REVISION = -1L;
    /**
     * 非 force 保存但本地从未成功拉取过该数据键（远端基线版本未知）时使用：
     * 仅当远端不存在该行时才插入，绝不覆盖已有数据，防止服务端异常把上游玩家数据清空/归零。
     */
    private static final long PRESERVE_REVISION = -2L;
    private static final String GAME_SERVER_WRITER = "game_server";
    private static final ExecutorService EXECUTOR = Executors.newFixedThreadPool(2, new ThreadFactory() {
        private int index = 1;

        @Override
        public synchronized Thread newThread(Runnable runnable) {
            Thread thread = new Thread(runnable, "sre-mysql-sync-" + index++);
            thread.setDaemon(true);
            return thread;
        }
    });

    private static volatile HikariDataSource dataSource;
    private static volatile String tableName = "sre_player_sync_data";
    private static volatile long fastFailUntil = 0L;
    private static final Set<CompletableFuture<Boolean>> PENDING_WRITES = ConcurrentHashMap.newKeySet();
    private static final Map<UUID, CompletableFuture<Boolean>> BATCH_UPLOADS = new ConcurrentHashMap<>();
    private static final Map<RecordKey, Long> KNOWN_REVISIONS = new ConcurrentHashMap<>();
    private static final Map<UUID, CompletableFuture<Boolean>> EQUIPPED_UPLOADS = new ConcurrentHashMap<>();
    private static final Map<UUID, CompletableFuture<Boolean>> ECONOMY_DELTA_UPLOADS = new ConcurrentHashMap<>();

    private MysqlPlayerDataStore() {
    }

    public record SyncRecord(String payload, long updatedAt, long recordVersion, String updatedBy) {
        public SyncRecord(String payload, long updatedAt) {
            this(payload, updatedAt, 0L, "legacy");
        }
    }

    private record RecordKey(UUID playerUuid, String dataKey) {
    }

    public static synchronized void initializeFromConfig() {
        shutdownDataSource();
        fastFailUntil = 0L;
        if (!SREConfig.instance().mysqlPlayerSyncEnabled) {
            return;
        }
        logger.info("MySQL 玩家数据同步已启用，数据库初始化中...");

        tableName = sanitizeTablePrefix(SREConfig.instance().mysqlSyncTablePrefix) + "player_sync_data";

        HikariConfig hikariConfig = new HikariConfig();
        hikariConfig.setJdbcUrl(buildJdbcUrl());
        hikariConfig.setUsername(SREConfig.instance().mysqlSyncUsername);
        hikariConfig.setPassword(SREConfig.instance().mysqlSyncPassword);
        hikariConfig.setPoolName("SRE-MySQLSync");
        hikariConfig.setMaximumPoolSize(Math.max(2, SREConfig.instance().mysqlSyncPoolSize));
        hikariConfig.setMinimumIdle(0);
        hikariConfig.setConnectionTimeout(getPoolConnectionTimeoutMs());
        hikariConfig.setValidationTimeout(getValidationTimeoutMs());
        // 保持服务器可启动，连接异常时交给后续的快速失败保护处理。
        hikariConfig.setInitializationFailTimeout(0L);
        hikariConfig.addDataSourceProperty("cachePrepStmts", "true");
        hikariConfig.addDataSourceProperty("prepStmtCacheSize", "250");
        hikariConfig.addDataSourceProperty("prepStmtCacheSqlLimit", "2048");
        hikariConfig.addDataSourceProperty("useServerPrepStmts", "true");
        hikariConfig.addDataSourceProperty("rewriteBatchedStatements", "true");

        HikariDataSource candidate = null;
        try {
            candidate = new HikariDataSource(hikariConfig);
            try (Connection connection = candidate.getConnection()) {
                ensureSchema(connection);
            }
            dataSource = candidate;
            logger.info("MySQL 玩家数据同步已连接到 {}:{}/{}，表 {} 已就绪。",
                    SREConfig.instance().mysqlSyncHost,
                    SREConfig.instance().mysqlSyncPort,
                    SREConfig.instance().mysqlSyncDatabase,
                    tableName);
        } catch (Exception exception) {
            if (candidate != null) {
                candidate.close();
            }
            dataSource = null;
            logger.error("初始化 MySQL 玩家数据同步失败，已禁用数据库同步，服务器会继续启动。", exception);
        }
    }

    public static synchronized void shutdown() {
        // 所有 STOPPING / DISCONNECT 回调先提交快照，再统一等待一次，不按玩家累加超时。
        awaitPendingWrites(5_000L);
        shutdownDataSource();
    }

    /** 等待已提交的写入；不得在持有玩家组件锁或数据库工作线程上调用。 */
    public static boolean awaitPendingWrites(long timeoutMs) {
        try {
            CompletableFuture.allOf(PENDING_WRITES.toArray(CompletableFuture[]::new))
                    .get(Math.max(1L, timeoutMs), TimeUnit.MILLISECONDS);
            return true;
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            logger.warn("等待 MySQL 停服写入被中断，未确认保存的数据可能尚未写入数据库。");
        } catch (TimeoutException exception) {
            logger.warn("MySQL 停服写入等待超时，仍有 {} 项未完成；不再阻塞关服，未确认保存的数据可能尚未写入数据库。",
                    PENDING_WRITES.size());
        } catch (ExecutionException exception) {
            logger.warn("MySQL 停服写入任务异常。", exception.getCause());
        }
        return false;
    }

    private static CompletableFuture<Boolean> trackWrite(CompletableFuture<Boolean> future) {
        PENDING_WRITES.add(future);
        future.whenComplete((success, failure) -> {
            PENDING_WRITES.remove(future);
            if (failure != null || !Boolean.TRUE.equals(success)) {
                logger.warn("MySQL 写入未成功，不能将已提交任务视为已保存。");
            }
        });
        return future;
    }

    public static boolean isAvailable() {
        return dataSource != null;
    }

    /**
     * 暴露共享的 HikariCP 连接池，供同包下的其它远端存储（如全局战绩 {@code MatchRecordStore}）复用，
     * 避免重复创建连接池与重复读取配置。未初始化时返回 {@code null}。
     */
    public static HikariDataSource getDataSource() {
        return dataSource;
    }

    /**
     * 返回经过校验的表前缀（与玩家同步表使用同一前缀），供其它远端表命名复用。
     */
    public static String tablePrefix() {
        return sanitizeTablePrefix(SREConfig.instance().mysqlSyncTablePrefix);
    }

    public static CompletableFuture<Map<String, SyncRecord>> loadBatchAsync(UUID playerUuid,
            Collection<String> dataKeys) {
        List<String> normalizedKeys = normalizeKeys(dataKeys);
        if (playerUuid == null || normalizedKeys.isEmpty()) {
            return CompletableFuture.completedFuture(Map.of());
        }
        if (dataSource == null) {
            // 数据库不可用时显式失败，避免调用方把“没有数据”与“数据库不可用”混为一谈而误清空玩家数据。
            return CompletableFuture.failedFuture(
                    new SQLException("MySQL player data store is not available"));
        }
        return CompletableFuture.supplyAsync(() -> loadBatch(playerUuid, normalizedKeys), EXECUTOR);
    }

    public static CompletableFuture<Boolean> saveBatchAsync(UUID playerUuid, Map<String, String> payloads,
            long updatedAt) {
        return saveBatchAsync(playerUuid, payloads, updatedAt, false);
    }

    public static CompletableFuture<Boolean> saveBatchForceAsync(UUID playerUuid, Map<String, String> payloads,
            long updatedAt) {
        return saveBatchAsync(playerUuid, payloads, updatedAt, true);
    }

    private static CompletableFuture<Boolean> saveBatchAsync(UUID playerUuid, Map<String, String> payloads,
            long updatedAt, boolean force) {
        Map<String, String> normalizedPayloads = normalizePayloads(payloads);
        if (playerUuid == null || normalizedPayloads.isEmpty() || dataSource == null) {
            return CompletableFuture.completedFuture(false);
        }
        // 始终异步执行，包括停服阶段；同一玩家串行，避免最后快照被较早写入反超。
        CompletableFuture<Boolean> next = BATCH_UPLOADS.compute(playerUuid, (uuid, previous) -> {
            CompletableFuture<?> ready = previous == null ? CompletableFuture.completedFuture(null)
                    : previous.handle((result, failure) -> null);
            return ready.thenApplyAsync(ignored -> saveBatch(uuid, normalizedPayloads, updatedAt, force), EXECUTOR);
        });
        next.whenComplete((result, failure) -> BATCH_UPLOADS.remove(playerUuid, next));
        return trackWrite(next);
    }

    /** 仅替换 skins 分区中的 equipped；不使用本地快照覆盖网站的解锁和经济数据。 */
    public static CompletableFuture<Boolean> saveEquippedSkinsAsync(UUID playerUuid, String equippedJson,
            long updatedAt) {
        if (playerUuid == null || equippedJson == null || dataSource == null) {
            return CompletableFuture.completedFuture(false);
        }
        CompletableFuture<Boolean> next = EQUIPPED_UPLOADS.compute(playerUuid, (uuid, previous) -> {
            CompletableFuture<?> ready = previous == null ? CompletableFuture.completedFuture(null)
                    : previous.handle((result, failure) -> null);
            return ready.thenApplyAsync(ignored -> saveEquippedSkins(uuid, equippedJson, updatedAt), EXECUTOR);
        });
        next.whenComplete((result, failure) -> EQUIPPED_UPLOADS.remove(playerUuid, next));
        return trackWrite(next);
    }

    /** 关服前等待已提交的装备上传，即使它已从防抖队列移除。 */
    public static void awaitEquippedSkinsUploads(long timeoutMs) {
        try {
            CompletableFuture.allOf(EQUIPPED_UPLOADS.values().toArray(CompletableFuture[]::new))
                    .get(Math.max(1000L, timeoutMs), TimeUnit.MILLISECONDS);
        } catch (Exception exception) {
            logger.warn("等待装备皮肤上传队列完成失败。", exception);
        }
    }

    public static boolean saveEquippedSkinsBlocking(UUID playerUuid, String equippedJson, long updatedAt,
            long timeoutMs) {
        try {
            return saveEquippedSkinsAsync(playerUuid, equippedJson, updatedAt)
                    .get(Math.max(1000L, timeoutMs), TimeUnit.MILLISECONDS);
        } catch (Exception exception) {
            logger.warn("等待玩家 {} 的装备皮肤上传失败。", playerUuid, exception);
            return false;
        }
    }

    private static boolean saveEquippedSkins(UUID playerUuid, String equippedJson, long updatedAt) {
        HikariDataSource source = dataSource;
        if (source == null || isFastFailActive()) {
            return false;
        }
        // JSON_SET 在数据库持有行锁时只替换 equipped，网站同时发奖也不会被本地旧快照覆盖。
        String sql = "INSERT INTO " + tableName
                + " (player_uuid, data_key, payload_json, updated_at, record_version, created_at, updated_by) "
                + "VALUES (?, 'skins', JSON_OBJECT('equipped', JSON_EXTRACT(?, '$')), ?, 1, ?, ?) "
                + "ON DUPLICATE KEY UPDATE "
                + "payload_json = JSON_SET(payload_json, '$.equipped', JSON_EXTRACT(?, '$')), "
                + "updated_at = GREATEST(updated_at, VALUES(updated_at)), "
                + "updated_by = VALUES(updated_by), record_version = record_version + 1";
        try (Connection connection = source.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setQueryTimeout(getStatementTimeoutSeconds());
            statement.setString(1, playerUuid.toString());
            statement.setString(2, equippedJson);
            statement.setLong(3, updatedAt);
            statement.setLong(4, updatedAt);
            statement.setString(5, GAME_SERVER_WRITER);
            statement.setString(6, equippedJson);
            statement.executeUpdate();
            // 此次没有读取完整数据，不能把新版本当作本地完整快照的基线。
            KNOWN_REVISIONS.remove(new RecordKey(playerUuid, "skins"));
            TrafficRecorder.sql("INSERT", tableName).text(sql).param(playerUuid.toString())
                    .param(equippedJson).param(equippedJson).param(GAME_SERVER_WRITER).numbers(2).record();
            clearFastFail();
            return true;
        } catch (SQLException exception) {
            handleSqlFailure(SreI18n.tr("sre.auto.ee88239fc453"), playerUuid, exception);
            return false;
        }
    }

    /** 以原子 JSON_SET 增量持久化游戏内获得的金币与抽奖次数，避免本地快照覆盖网站解锁或余额。 */
    public static CompletableFuture<Boolean> addSkinEconomyDeltaAsync(UUID playerUuid, int coinDelta, int lootDelta,
            long updatedAt) {
        if (playerUuid == null || (coinDelta <= 0 && lootDelta <= 0) || dataSource == null) {
            return CompletableFuture.completedFuture(false);
        }
        int safeCoinDelta = Math.max(0, coinDelta);
        int safeLootDelta = Math.max(0, lootDelta);
        CompletableFuture<Boolean> next = ECONOMY_DELTA_UPLOADS.compute(playerUuid, (uuid, previous) -> {
            CompletableFuture<?> ready = previous == null ? CompletableFuture.completedFuture(null)
                    : previous.handle((result, failure) -> null);
            return ready.thenApplyAsync(
                    ignored -> addSkinEconomyDelta(uuid, safeCoinDelta, safeLootDelta, updatedAt),
                    EXECUTOR);
        });
        next.whenComplete((result, failure) -> ECONOMY_DELTA_UPLOADS.remove(playerUuid, next));
        return trackWrite(next);
    }

    private static boolean addSkinEconomyDelta(UUID playerUuid, int coinDelta, int lootDelta, long updatedAt) {
        HikariDataSource source = dataSource;
        if (source == null || isFastFailActive()) {
            return false;
        }
        String sql = "INSERT INTO " + tableName
                + " (player_uuid, data_key, payload_json, updated_at, record_version, created_at, updated_by) "
                + "VALUES (?, 'skins', JSON_OBJECT('coinNum', ?, 'lootChance', ?, 'version', ?), ?, 1, ?, ?) "
                + "ON DUPLICATE KEY UPDATE "
                + "payload_json = JSON_SET("
                + "IF(JSON_VALID(payload_json), payload_json, JSON_OBJECT()), "
                + "'$.coinNum', GREATEST(0, COALESCE(CAST(JSON_UNQUOTE(JSON_EXTRACT(payload_json, '$.coinNum')) AS SIGNED), 0) + ?), "
                + "'$.lootChance', GREATEST(0, COALESCE(CAST(JSON_UNQUOTE(JSON_EXTRACT(payload_json, '$.lootChance')) AS SIGNED), 0) + ?), "
                + "'$.version', ?), "
                + "updated_at = GREATEST(updated_at, VALUES(updated_at)), "
                + "updated_by = VALUES(updated_by), record_version = record_version + 1";
        try (Connection connection = source.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setQueryTimeout(getStatementTimeoutSeconds());
            statement.setString(1, playerUuid.toString());
            statement.setInt(2, coinDelta);
            statement.setInt(3, lootDelta);
            statement.setLong(4, updatedAt);
            statement.setLong(5, updatedAt);
            statement.setLong(6, updatedAt);
            statement.setString(7, GAME_SERVER_WRITER);
            statement.setInt(8, coinDelta);
            statement.setInt(9, lootDelta);
            statement.setLong(10, updatedAt);
            statement.executeUpdate();
            KNOWN_REVISIONS.remove(new RecordKey(playerUuid, "skins"));
            TrafficRecorder.sql("INSERT", tableName).text(sql).param(playerUuid.toString())
                    .param(GAME_SERVER_WRITER).numbers(8).record();
            clearFastFail();
            return true;
        } catch (SQLException exception) {
            handleSqlFailure(SreI18n.tr("sre.auto.51ec4619142d"), playerUuid, exception);
            return false;
        }
    }

    public static boolean saveBatchBlocking(UUID playerUuid, Map<String, String> payloads, long updatedAt,
            long timeoutMs) {
        return saveBatchBlocking(playerUuid, payloads, updatedAt, timeoutMs, false);
    }

    public static boolean saveBatchForceBlocking(UUID playerUuid, Map<String, String> payloads, long updatedAt,
            long timeoutMs) {
        return saveBatchBlocking(playerUuid, payloads, updatedAt, timeoutMs, true);
    }

    private static boolean saveBatchBlocking(UUID playerUuid, Map<String, String> payloads, long updatedAt,
            long timeoutMs, boolean force) {
        if (isFastFailActive()) {
            return false;
        }
        try {
            return saveBatchAsync(playerUuid, payloads, updatedAt, force).get(Math.max(1000L, timeoutMs),
                    TimeUnit.MILLISECONDS);
        } catch (Exception exception) {
            logger.warn("等待 MySQL 数据同步完成时失败，玩家 {}。", playerUuid, exception);
            return false;
        }
    }

    private static Map<String, SyncRecord> loadBatch(UUID playerUuid, List<String> dataKeys) {
        HikariDataSource source = dataSource;
        if (source == null) {
            return Map.of();
        }
        throwIfFastFailActive();

        String placeholders = String.join(",", Collections.nCopies(dataKeys.size(), "?"));
        String sql = "SELECT data_key, payload_json, updated_at, record_version, updated_by FROM " + tableName
                + " WHERE player_uuid = ? AND data_key IN (" + placeholders + ")";
        Map<String, SyncRecord> records = new LinkedHashMap<>();
        Set<String> foundKeys = new HashSet<>();
        // SQL 流量统计：语句文本与绑定参数算发出，读出的列值算接收；只在语句成功时记账。
        TrafficRecorder.SqlStatement tracked = TrafficRecorder.sql("SELECT", tableName)
                .text(sql)
                .param(playerUuid.toString());
        for (String dataKey : dataKeys) {
            tracked.param(dataKey);
        }
        try (Connection connection = source.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setQueryTimeout(getStatementTimeoutSeconds());
            statement.setString(1, playerUuid.toString());
            for (int index = 0; index < dataKeys.size(); index++) {
                statement.setString(index + 2, dataKeys.get(index));
            }
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    String dataKey = resultSet.getString("data_key");
                    long recordVersion = resultSet.getLong("record_version");
                    String updatedBy = resultSet.getString("updated_by");
                    String payloadJson = resultSet.getString("payload_json");
                    records.put(dataKey,
                            new SyncRecord(
                                    payloadJson,
                                    resultSet.getLong("updated_at"),
                                    recordVersion,
                                    updatedBy == null ? "" : updatedBy));
                    tracked.result(payloadJson).result(dataKey).result(updatedBy).numbers(2);
                    foundKeys.add(dataKey);
                    KNOWN_REVISIONS.put(new RecordKey(playerUuid, dataKey), recordVersion);
                }
            }
            for (String dataKey : dataKeys) {
                if (!foundKeys.contains(dataKey)) {
                    KNOWN_REVISIONS.put(new RecordKey(playerUuid, dataKey), 0L);
                }
            }
            tracked.record();
            clearFastFail();
        } catch (SQLException exception) {
            handleSqlFailure(SreI18n.tr("sre.auto.0cd5db00ba2a"), playerUuid, exception);
            throw new CompletionException(exception);
        }
        return records;
    }

    private static boolean saveBatch(UUID playerUuid, Map<String, String> payloads, long updatedAt, boolean force) {
        HikariDataSource source = dataSource;
        if (source == null || isFastFailActive()) {
            return false;
        }

        String sql = "INSERT INTO " + tableName
                + " (player_uuid, data_key, payload_json, updated_at, record_version, created_at, updated_by) "
                + "VALUES (?, ?, ?, ?, 1, ?, ?) "
                + "ON DUPLICATE KEY UPDATE "
                + "payload_json = IF(? = -1 OR record_version = ?, VALUES(payload_json), payload_json), "
                + "updated_at = IF(? = -1 OR record_version = ?, GREATEST(updated_at, VALUES(updated_at)), updated_at), "
                + "updated_by = IF(? = -1 OR record_version = ?, VALUES(updated_by), updated_by), "
                + "record_version = IF(? = -1 OR record_version = ?, record_version + 1, record_version)";

        Connection connection = null;
        // 写入类语句没有结果集，所以只计发出（语句 + 每行的绑定参数）与次数。
        TrafficRecorder.SqlStatement tracked = TrafficRecorder.sql("INSERT", tableName).text(sql);
        try {
            connection = source.getConnection();
            connection.setAutoCommit(false);
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setQueryTimeout(getStatementTimeoutSeconds());
                for (var entry : payloads.entrySet()) {
                    long expectedRevision = force
                            ? UNKNOWN_REVISION
                            : KNOWN_REVISIONS.getOrDefault(new RecordKey(playerUuid, entry.getKey()), PRESERVE_REVISION);
                    statement.setString(1, playerUuid.toString());
                    statement.setString(2, entry.getKey());
                    statement.setString(3, entry.getValue());
                    statement.setLong(4, updatedAt);
                    statement.setLong(5, updatedAt);
                    statement.setString(6, GAME_SERVER_WRITER);
                    statement.setLong(7, expectedRevision);
                    statement.setLong(8, expectedRevision);
                    statement.setLong(9, expectedRevision);
                    statement.setLong(10, expectedRevision);
                    statement.setLong(11, expectedRevision);
                    statement.setLong(12, expectedRevision);
                    statement.setLong(13, expectedRevision);
                    statement.setLong(14, expectedRevision);
                    int changedRows = statement.executeUpdate();
                    tracked.param(playerUuid.toString())
                            .param(entry.getKey())
                            .param(entry.getValue())
                            .param(GAME_SERVER_WRITER)
                            .numbers(10);
                    if (changedRows == 0) {
                        rollbackQuietly(connection, playerUuid);
                        if (expectedRevision == PRESERVE_REVISION) {
                            logger.warn(
                                    SreI18n.tr("sre.auto.9d53ebbf7edc"),
                                    playerUuid, entry.getKey());
                        } else {
                            logRevisionConflict(connection, playerUuid, entry.getKey(), expectedRevision);
                        }
                        return false;
                    }
                }
            }
            // Read while our write locks are still held. A post-commit SELECT can
            // observe a website grant and incorrectly bless our stale payload.
            Map<RecordKey, Long> committedRevisions = readWrittenRevisions(connection, playerUuid, payloads.keySet());
            connection.commit();
            KNOWN_REVISIONS.putAll(committedRevisions);
            tracked.record();
            clearFastFail();
            return true;
        } catch (SQLException exception) {
            rollbackQuietly(connection, playerUuid);
            handleSqlFailure(SreI18n.tr("sre.auto.358e76aeaebf"), playerUuid, exception);
            return false;
        } finally {
            closeQuietly(connection);
        }
    }

    private static void logRevisionConflict(Connection connection, UUID playerUuid, String dataKey,
            long expectedRevision) {
        Long currentRevision = readCurrentRevision(connection, playerUuid, dataKey);
        logger.warn("拒绝覆盖玩家 {} 的 MySQL 同步数据 {}：本服基线版本={}，数据库当前版本={}。将等待重新拉取后再合并。",
                playerUuid, dataKey, expectedRevision, currentRevision == null ? "missing" : currentRevision);
    }

    private static Long readCurrentRevision(Connection connection, UUID playerUuid, String dataKey) {
        if (connection == null) {
            return null;
        }
        String sql = "SELECT record_version FROM " + tableName + " WHERE player_uuid = ? AND data_key = ? LIMIT 1";
        TrafficRecorder.SqlStatement tracked = TrafficRecorder.sql("SELECT", tableName)
                .text(sql)
                .param(playerUuid.toString())
                .param(dataKey);
        Long revision = null;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setQueryTimeout(getStatementTimeoutSeconds());
            statement.setString(1, playerUuid.toString());
            statement.setString(2, dataKey);
            try (ResultSet resultSet = statement.executeQuery()) {
                if (resultSet.next()) {
                    revision = resultSet.getLong("record_version");
                    tracked.numbers(1);
                }
            }
            tracked.record();
        } catch (SQLException exception) {
            logger.debug("读取玩家 {} 的 MySQL 同步版本失败，数据键 {}。", playerUuid, dataKey, exception);
        }
        return revision;
    }

    private static Map<RecordKey, Long> readWrittenRevisions(Connection connection, UUID playerUuid, Collection<String> dataKeys)
            throws SQLException {
        Map<RecordKey, Long> revisions = new LinkedHashMap<>();
        List<String> normalizedKeys = normalizeKeys(dataKeys);
        if (normalizedKeys.isEmpty()) {
            return revisions;
        }
        String placeholders = String.join(",", Collections.nCopies(normalizedKeys.size(), "?"));
        String sql = "SELECT data_key, record_version FROM " + tableName
                + " WHERE player_uuid = ? AND data_key IN (" + placeholders + ")";
        TrafficRecorder.SqlStatement tracked = TrafficRecorder.sql("SELECT", tableName)
                .text(sql)
                .param(playerUuid.toString());
        for (String dataKey : normalizedKeys) {
            tracked.param(dataKey);
        }
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setQueryTimeout(getStatementTimeoutSeconds());
            statement.setString(1, playerUuid.toString());
            for (int index = 0; index < normalizedKeys.size(); index++) {
                statement.setString(index + 2, normalizedKeys.get(index));
            }
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    String dataKey = resultSet.getString("data_key");
                    revisions.put(new RecordKey(playerUuid, dataKey), resultSet.getLong("record_version"));
                    tracked.result(dataKey).numbers(1);
                }
                tracked.record();
            }
        }
        if (revisions.size() != normalizedKeys.size()) {
            throw new SQLException("Missing revision for written player data");
        }
        return revisions;
    }

    private static void rollbackQuietly(Connection connection, UUID playerUuid) {
        if (connection == null) {
            return;
        }
        try {
            connection.rollback();
        } catch (SQLException rollbackException) {
            logger.warn("回滚玩家 {} 的 MySQL 同步事务失败。", playerUuid, rollbackException);
        }
    }

    private static void closeQuietly(Connection connection) {
        if (connection == null) {
            return;
        }
        try {
            connection.close();
        } catch (SQLException closeException) {
            logger.debug("关闭 MySQL 连接失败。", closeException);
        }
    }

    private static boolean isFastFailActive() {
        return System.currentTimeMillis() < fastFailUntil;
    }

    private static void throwIfFastFailActive() {
        if (!isFastFailActive()) {
            return;
        }
        throw new CompletionException(new SQLException("MySQL sync is temporarily paused after recent connection failures."));
    }

    private static void clearFastFail() {
        fastFailUntil = 0L;
    }

    private static void handleSqlFailure(String operation, UUID playerUuid, SQLException exception) {
        if (shouldFastFail(exception)) {
            fastFailUntil = System.currentTimeMillis() + FAST_FAIL_BACKOFF_MS;
        }
        logger.warn("{}玩家 {} 的 MySQL 同步数据失败。", operation, playerUuid, exception);
    }

    private static boolean shouldFastFail(SQLException exception) {
        if (exception instanceof SQLTransientConnectionException
                || exception instanceof SQLRecoverableException
                || exception instanceof SQLNonTransientConnectionException) {
            return true;
        }
        String sqlState = exception.getSQLState();
        if (sqlState != null && sqlState.startsWith("08")) {
            return true;
        }
        String message = exception.getMessage();
        if (message == null) {
            return false;
        }
        String lowerMessage = message.toLowerCase(Locale.ROOT);
        return lowerMessage.contains("connection is not available")
                || lowerMessage.contains("communications link failure")
                || lowerMessage.contains("connection timed out")
                || lowerMessage.contains("connect timed out");
    }

    private static int getStatementTimeoutSeconds() {
        return Math.max(1, (int) Math.ceil(getEffectiveConfigTimeoutMs() / 1000.0));
    }

    private static int getSocketTimeoutMs() {
        return (int) Math.max(3000L, getEffectiveConfigTimeoutMs() * 2L);
    }

    private static int getConnectTimeoutMs() {
        return (int) getEffectiveConfigTimeoutMs();
    }

    private static int getValidationTimeoutMs() {
        return Math.min(getConnectTimeoutMs(), 2000);
    }

    private static int getPoolConnectionTimeoutMs() {
        return Math.max(2000, SREConfig.instance().mysqlSyncConnectTimeoutMs);
    }

    private static long getEffectiveConfigTimeoutMs() {
        return Math.max(1000L, SREConfig.instance().mysqlSyncConnectTimeoutMs);
    }

    private static String buildJdbcUrl() {
        return "jdbc:mysql://" + SREConfig.instance().mysqlSyncHost + ":" + SREConfig.instance().mysqlSyncPort
                + "/" + SREConfig.instance().mysqlSyncDatabase
                + "?useUnicode=true&characterEncoding=utf8&serverTimezone=UTC&allowPublicKeyRetrieval=true&useSSL="
                + SREConfig.instance().mysqlSyncUseSsl + "&connectTimeout=" + getConnectTimeoutMs()
                + "&socketTimeout=" + getSocketTimeoutMs();
    }

    private static void ensureSchema(Connection connection) throws SQLException {
        String ddl = "CREATE TABLE IF NOT EXISTS " + tableName + " ("
                + "player_uuid CHAR(36) NOT NULL,"
                + "data_key VARCHAR(64) NOT NULL,"
                + "payload_json LONGTEXT NOT NULL,"
                + "updated_at BIGINT NOT NULL,"
                + "record_version BIGINT NOT NULL DEFAULT 1,"
                + "created_at BIGINT NOT NULL DEFAULT 0,"
                + "updated_by VARCHAR(64) NOT NULL DEFAULT 'game_server',"
                + "PRIMARY KEY (player_uuid, data_key),"
                + "KEY idx_updated_at (updated_at),"
                + "KEY idx_data_key_updated_at (data_key, updated_at),"
                + "KEY idx_player_uuid_updated_at (player_uuid, updated_at)"
                + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci";
        TrafficRecorder.SqlStatement tracked = TrafficRecorder.sql("DDL", tableName).text(ddl);
        try (Statement statement = connection.createStatement()) {
            statement.setQueryTimeout(5);  // 5秒，超过抛出 SQLException
            statement.execute(ddl);
        }
        tracked.record();
        ensureColumn(connection, "record_version", "BIGINT NOT NULL DEFAULT 0");
        ensureColumn(connection, "created_at", "BIGINT NOT NULL DEFAULT 0");
        ensureColumn(connection, "updated_by", "VARCHAR(64) NOT NULL DEFAULT 'legacy'");
        ensureIndex(connection, "idx_data_key_updated_at", "data_key, updated_at");
        ensureIndex(connection, "idx_player_uuid_updated_at", "player_uuid, updated_at");
        try (Statement statement = connection.createStatement()) {
            statement.setQueryTimeout(5);
            statement.executeUpdate("UPDATE " + tableName
                    + " SET record_version = 1 WHERE record_version = 0");
            statement.executeUpdate("UPDATE " + tableName
                    + " SET created_at = updated_at WHERE created_at = 0");
        }
    }

    private static void ensureColumn(Connection connection, String columnName, String definition) throws SQLException {
        if (columnExists(connection, columnName)) {
            return;
        }
        try (Statement statement = connection.createStatement()) {
            statement.setQueryTimeout(5);
            statement.execute("ALTER TABLE " + tableName + " ADD COLUMN " + columnName + " " + definition);
        }
    }

    private static boolean columnExists(Connection connection, String columnName) throws SQLException {
        String sql = "SELECT 1 FROM information_schema.COLUMNS "
                + "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ? AND COLUMN_NAME = ? LIMIT 1";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setQueryTimeout(5);
            statement.setString(1, tableName);
            statement.setString(2, columnName);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next();
            }
        }
    }

    private static void ensureIndex(Connection connection, String indexName, String columns) throws SQLException {
        if (indexExists(connection, indexName)) {
            return;
        }
        try (Statement statement = connection.createStatement()) {
            statement.setQueryTimeout(5);
            statement.execute("ALTER TABLE " + tableName + " ADD INDEX " + indexName + " (" + columns + ")");
        }
    }

    private static boolean indexExists(Connection connection, String indexName) throws SQLException {
        String sql = "SELECT 1 FROM information_schema.STATISTICS "
                + "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ? AND INDEX_NAME = ? LIMIT 1";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setQueryTimeout(5);
            statement.setString(1, tableName);
            statement.setString(2, indexName);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next();
            }
        }
    }

    private static synchronized void shutdownDataSource() {
        HikariDataSource source = dataSource;
        dataSource = null;
        fastFailUntil = 0L;
        KNOWN_REVISIONS.clear();
        if (source != null) {
            // Hikari.close() 会等待内部任务、驱逐连接；驱动阻塞时不能拖住服务端线程。
            CompletableFuture<Void> closed = new CompletableFuture<>();
            Thread closer = new Thread(() -> {
                try {
                    source.close();
                    closed.complete(null);
                } catch (Exception exception) {
                    closed.completeExceptionally(exception);
                }
            }, "sre-mysql-close");
            closer.setDaemon(true);
            closer.start();
            try {
                closed.get(3_000L, TimeUnit.MILLISECONDS);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                logger.warn("MySQL 连接池关闭等待被中断，后台继续关闭。");
            } catch (TimeoutException exception) {
                logger.warn("MySQL 连接池关闭超过 3 秒，后台继续关闭，不再阻塞关服。");
            } catch (ExecutionException exception) {
                logger.warn("MySQL 连接池关闭失败。", exception.getCause());
            }
        }
    }

    private static List<String> normalizeKeys(Collection<String> dataKeys) {
        if (dataKeys == null || dataKeys.isEmpty()) {
            return List.of();
        }
        List<String> normalized = new ArrayList<>();
        for (String dataKey : dataKeys) {
            if (dataKey != null && !dataKey.isBlank() && !normalized.contains(dataKey)) {
                normalized.add(dataKey);
            }
        }
        return normalized;
    }

    private static Map<String, String> normalizePayloads(Map<String, String> payloads) {
        if (payloads == null || payloads.isEmpty()) {
            return Map.of();
        }
        Map<String, String> normalized = new LinkedHashMap<>();
        for (var entry : payloads.entrySet()) {
            if (entry.getKey() != null && !entry.getKey().isBlank() && entry.getValue() != null) {
                normalized.put(entry.getKey(), entry.getValue());
            }
        }
        return normalized;
    }

    private static String sanitizeTablePrefix(String rawPrefix) {
        String prefix = rawPrefix == null ? "" : rawPrefix.trim();
        if (!TABLE_PREFIX_PATTERN.matcher(prefix).matches()) {
            logger.warn("MySQL 表前缀 {} 非法，回退为 sre_。", rawPrefix);
            return "sre_";
        }
        return prefix.isEmpty() ? "sre_" : prefix;
    }
}
