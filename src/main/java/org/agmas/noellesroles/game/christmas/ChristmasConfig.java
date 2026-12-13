package org.agmas.noellesroles.game.christmas;
import io.wifi.utils.SreI18n;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.function.Consumer;

/** 世界根目录配置。时间单位为 tick，坐标为当前地图的世界坐标。 */
public final class ChristmasConfig {
    private static final Logger LOGGER = LoggerFactory.getLogger(ChristmasConfig.class);
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    public TierConfig small = new TierConfig(1, 8, 4, 600, 4, 2, 200, 30, 2, 30, 500, 4, 60, 130, 2, 1300, 80, 800, 8, 240, 600, 70, 10, 60);
    public TierConfig medium = new TierConfig(2, 15, 7, 600, 6, 3, 180, 25, 3, 36, 360, 7, 50, 115, 3, 1000, 70, 600, 10, 180, 480, 80, 12, 75);
    public TierConfig large = new TierConfig(3, 22, 10, 600, 8, 4, 160, 20, 3, 40, 240, 10, 45, 100, 4, 800, 64, 440, 12, 140, 400, 90, 15, 90);
    public int giftBellPoints = 2;
    public int treeCooldownTicks = 100;
    public int treeWishCooldownTicks = 900;
    public int santaCheerTarget = 100;
    public int goblinTreeTrapCooldownTicks = 700;
    public int giftLifetimeTicks = 1200;
    public List<Position> treePositions = new ArrayList<>();
    public List<Position> giftPositions = new ArrayList<>();
    public Map<String, MapPositions> maps = new LinkedHashMap<>();

    public static ChristmasConfig load(MinecraftServer server) {
        return load(server.getWorldPath(LevelResource.ROOT).resolve("christmas.json"));
    }

    public static ChristmasConfig load(Path file) {
        try {
            if (!Files.exists(file)) {
                ChristmasConfig defaults = new ChristmasConfig();
                Files.createDirectories(file.toAbsolutePath().getParent());
                Files.writeString(file, GSON.toJson(defaults), StandardCharsets.UTF_8);
                return defaults;
            }
            JsonObject json = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonObject defaults = GSON.toJsonTree(new ChristmasConfig()).getAsJsonObject();
            for (String name : List.of("small", "medium", "large")) {
                if (!json.has(name) || !json.get(name).isJsonObject()) continue;
                JsonObject entry = json.getAsJsonObject(name);
                defaults.getAsJsonObject(name).entrySet().forEach(field -> {
                    if (!entry.has(field.getKey())) entry.add(field.getKey(), field.getValue());
                });
            }
            ChristmasConfig result = GSON.fromJson(json, ChristmasConfig.class);
            if (result == null) throw new IllegalArgumentException(SreI18n.tr("sre.auto.f39244ea07d4"));
            result.validate(msg -> LOGGER.warn("[Christmas] {}: {}", file, msg));
            return result;
        } catch (Exception ex) {
            LOGGER.warn("[Christmas] 无法读取/生成配置 {}，使用默认值；保留原文件", file, ex);
            return new ChristmasConfig();
        }
    }

    public static ChristmasConfig reload(MinecraftServer server) { return load(server); }

    public TierConfig tier(ChristmasTier tier) {
        return switch (tier) { case T12 -> small; case T24 -> medium; case T32 -> large; };
    }
    public TierConfig tier(int players) { return tier(ChristmasTier.forPlayers(players)); }
    public TierConfig forTier(ChristmasTier tier) { return tier(tier); }

    public List<Position> trees(String map) {
        MapPositions local = maps.get(map);
        return local == null ? treePositions : local.treePositions;
    }
    public List<Position> gifts(String map) {
        MapPositions local = maps.get(map);
        return local == null ? giftPositions : local.giftPositions;
    }

    public void validate(Consumer<String> warn) {
        ChristmasConfig defaults = new ChristmasConfig();
        small = validateTier(small, defaults.small, "small", warn);
        medium = validateTier(medium, defaults.medium, "medium", warn);
        large = validateTier(large, defaults.large, "large", warn);
        giftBellPoints = bounded(giftBellPoints, 0, 1000, defaults.giftBellPoints, "giftBellPoints", warn);
        treeCooldownTicks = bounded(treeCooldownTicks, 1, 72000, defaults.treeCooldownTicks, "treeCooldownTicks", warn);
        treeWishCooldownTicks = bounded(treeWishCooldownTicks, 20, 72000, defaults.treeWishCooldownTicks, "treeWishCooldownTicks", warn);
        santaCheerTarget = bounded(santaCheerTarget, 20, 1000, defaults.santaCheerTarget, "santaCheerTarget", warn);
        goblinTreeTrapCooldownTicks = bounded(goblinTreeTrapCooldownTicks, 20, 72000, defaults.goblinTreeTrapCooldownTicks, "goblinTreeTrapCooldownTicks", warn);
        giftLifetimeTicks = bounded(giftLifetimeTicks, 20, 72000, defaults.giftLifetimeTicks, "giftLifetimeTicks", warn);
        treePositions = clean(treePositions);
        giftPositions = clean(giftPositions);
        Map<String, MapPositions> cleanMaps = new LinkedHashMap<>();
        if (maps != null) maps.forEach((key, value) -> {
            if (key != null && !key.isBlank() && value != null) {
                value.treePositions = clean(value.treePositions);
                value.giftPositions = clean(value.giftPositions);
                cleanMaps.put(key, value);
            }
        });
        maps = cleanMaps;
    }

    private static TierConfig validateTier(TierConfig t, TierConfig d, String name, Consumer<String> warn) {
        if (t == null) { warn.accept(name + SreI18n.tr("sre.auto.560e3f0efd4a")); return d; }
        for (var field : TierConfig.class.getFields()) {
            if (field.getType() != int.class && field.getType() != double.class) continue;
            try {
                double value = ((Number) field.get(t)).doubleValue();
                double max = field.getName().endsWith("Ticks") ? 72000 : field.getName().contains("Price") || field.getName().contains("Cost") ? 100000 : 128;
                if (!Double.isFinite(value) || value < 1 || value > max) {
                    warn.accept(name + "." + field.getName() + SreI18n.tr("sre.auto.f6162f339cc7"));
                    field.set(t, field.get(d));
                }
            } catch (IllegalAccessException ex) { throw new IllegalStateException(ex); }
        }
        return t;
    }

    private static int bounded(int value, int min, int max, int fallback, String name, Consumer<String> warn) {
        if (value >= min && value <= max) return value;
        warn.accept(name + SreI18n.tr("sre.auto.f6162f339cc7"));
        return fallback;
    }

    private static List<Position> clean(List<Position> positions) {
        if (positions == null) return List.of();
        return positions.stream().filter(Objects::nonNull)
                .filter(p -> Math.abs((long)p.x) < 30000000 && Math.abs((long)p.z) < 30000000 && p.y >= -2048 && p.y <= 2048)
                .distinct().limit(1024).toList();
    }

    public record Position(int x, int y, int z) {}
    public static final class MapPositions {
        public List<Position> treePositions = new ArrayList<>();
        public List<Position> giftPositions = new ArrayList<>();
    }
    public static final class TierConfig {
        public int activeTrees, chimeOrnamentThreshold, chimeGiftSpawnCount, publicGiftCooldownTicks;
        public int santaTargetDeliveries, santaVisibleWishlistCount, santaPackCooldownTicks, santaQuickPackCost, santaBagCapacity, santaEscapeInvulnTicks;
        public int goblinSwapCooldownTicks, goblinMaxActivePranks, goblinPrankPrice, goblinCoalBombPrice, goblinCoalBombMaxPerRound, goblinCoalBombCooldownTicks, goblinCoalBombFuseTicks, goblinStealCooldownTicks;
        public double reindeerSenseRadius;
        public int reindeerDisarmCooldownTicks, reindeerDashCooldownTicks, reindeerDashDurationTicks, bellBaseReward, bellRoundCap;
        public TierConfig() { this(1,8,4,600,4,2,200,30,2,30,500,4,60,130,2,1300,80,800,8,240,600,70,10,60); }
        public TierConfig(int trees,int ornaments,int gifts,int giftCooldown,int deliveries,int visible,int pack,int quick,int bag,int escape,int swap,int pranks,int prankPrice,int bombPrice,int bombMax,int bombCooldown,int fuse,int steal,double radius,int disarm,int dash,int duration,int base,int cap) {
            activeTrees=trees; chimeOrnamentThreshold=ornaments; chimeGiftSpawnCount=gifts; publicGiftCooldownTicks=giftCooldown;
            santaTargetDeliveries=deliveries; santaVisibleWishlistCount=visible; santaPackCooldownTicks=pack; santaQuickPackCost=quick; santaBagCapacity=bag; santaEscapeInvulnTicks=escape;
            goblinSwapCooldownTicks=swap; goblinMaxActivePranks=pranks; goblinPrankPrice=prankPrice; goblinCoalBombPrice=bombPrice; goblinCoalBombMaxPerRound=bombMax; goblinCoalBombCooldownTicks=bombCooldown; goblinCoalBombFuseTicks=fuse; goblinStealCooldownTicks=steal;
            reindeerSenseRadius=radius; reindeerDisarmCooldownTicks=disarm; reindeerDashCooldownTicks=dash; reindeerDashDurationTicks=duration; bellBaseReward=base; bellRoundCap=cap;
        }
    }
}
