package net.exmo.sre.npc.runtime;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.ProfileLookupCallback;
import com.mojang.authlib.properties.Property;
import io.wifi.starrailexpress.SRE;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.StringUtil;

import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Base64;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/**
 * NPC 异步皮肤解析与磁盘缓存服务，避免主线程卡顿与 Mojang API 限流。
 */
public final class NpcSkinService {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Type CACHE_TYPE = new TypeToken<Map<String, ResolvedSkin>>() {}.getType();
    private static final Path CACHE_PATH = Paths.get("config", "starrailexpress", "npc_skin_cache.json");
    private static final long CACHE_TTL_MS = 12L * 60L * 60L * 1000L;

    public static final class ResolvedSkin {
        public String query = "";
        public String uuid = "";
        public String skinUrl = "";
        public boolean slim = false;
        public long updatedAt = 0L;

        public boolean isExpired() {
            return System.currentTimeMillis() - updatedAt > CACHE_TTL_MS;
        }
    }

    private static final Map<String, ResolvedSkin> cache = new ConcurrentHashMap<>();
    private static final Map<String, CompletableFuture<ResolvedSkin>> inFlight = new ConcurrentHashMap<>();
    private static volatile boolean cacheLoaded = false;

    private NpcSkinService() {
    }

    public static void resolveAsync(MinecraftServer server, String rawSource, Consumer<ResolvedSkin> callback) {
        if (server == null || rawSource == null || rawSource.isBlank()) {
            return;
        }
        ensureCacheLoaded();
        String trimmed = rawSource.trim();
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            ResolvedSkin direct = new ResolvedSkin();
            direct.query = trimmed;
            direct.skinUrl = trimmed;
            direct.updatedAt = System.currentTimeMillis();
            server.execute(() -> callback.accept(direct));
            return;
        }

        String normalizedKey = normalizeQuery(trimmed);
        if (normalizedKey.isEmpty()) {
            return;
        }
        ResolvedSkin cached = cache.get(normalizedKey);
        if (cached != null && !cached.skinUrl.isEmpty() && !cached.isExpired()) {
            server.execute(() -> callback.accept(cached));
            return;
        }

        inFlight.computeIfAbsent(normalizedKey, key -> CompletableFuture.supplyAsync(() -> {
            try {
                ResolvedSkin resolved = fetchFromMojang(server, key);
                if (resolved != null && !resolved.skinUrl.isEmpty()) {
                    cache.put(key, resolved);
                    saveCacheQuietly();
                }
                return resolved;
            } finally {
                inFlight.remove(key);
            }
        })).thenAccept(resolved -> {
            if (resolved != null && server != null) {
                server.execute(() -> callback.accept(resolved));
            }
        });
    }

    private static String normalizeQuery(String raw) {
        String s = raw.trim();
        if (s.regionMatches(true, 0, "custom:", 0, "custom:".length())) {
            s = s.substring("custom:".length()).trim();
        }
        return s.toLowerCase(Locale.ROOT);
    }

    private static ResolvedSkin fetchFromMojang(MinecraftServer server, String query) {
        GameProfile profile = null;
        try {
            UUID parsedUuid = tryParseUuid(query);
            if (parsedUuid != null) {
                if (server.getSessionService() != null) {
                    var res = server.getSessionService().fetchProfile(parsedUuid, true);
                    profile = res != null ? res.profile() : null;
                }
            } else {
                String playerName = query.length() > 16 ? query.substring(0, 16) : query;
                if (!StringUtil.isValidPlayerName(playerName)) {
                    return null;
                }
                var opt = server.getProfileCache() != null
                        ? server.getProfileCache().get(playerName)
                        : java.util.Optional.<GameProfile>empty();
                GameProfile partial = opt.orElse(null);
                if (partial == null && server.getProfileRepository() != null) {
                    AtomicReference<GameProfile> ref = new AtomicReference<>();
                    CountDownLatch latch = new CountDownLatch(1);
                    server.getProfileRepository().findProfilesByNames(new String[]{playerName}, new ProfileLookupCallback() {
                        @Override
                        public void onProfileLookupSucceeded(GameProfile found) {
                            ref.set(found);
                            latch.countDown();
                        }

                        @Override
                        public void onProfileLookupFailed(String name, Exception ex) {
                            latch.countDown();
                        }
                    });
                    latch.await(8, TimeUnit.SECONDS);
                    partial = ref.get();
                }
                if (partial != null && partial.getId() != null && server.getSessionService() != null) {
                    var res = server.getSessionService().fetchProfile(partial.getId(), true);
                    profile = res != null ? res.profile() : partial;
                } else {
                    profile = partial;
                }
            }
        } catch (Exception e) {
            SRE.LOGGER.debug("[SRE-NPC] Skin lookup failed for '{}': {}", query, e.getMessage());
        }

        if (profile == null) {
            return null;
        }
        ResolvedSkin out = new ResolvedSkin();
        out.query = query;
        out.uuid = profile.getId() != null ? profile.getId().toString() : "";
        out.updatedAt = System.currentTimeMillis();
        extractSkinTexture(profile, out);
        return out;
    }

    private static void extractSkinTexture(GameProfile profile, ResolvedSkin out) {
        if (!profile.getProperties().containsKey("textures")) {
            return;
        }
        for (Property prop : profile.getProperties().get("textures")) {
            try {
                String json = new String(Base64.getDecoder().decode(prop.value()), StandardCharsets.UTF_8);
                JsonObject root = JsonParser.parseString(json).getAsJsonObject();
                if (!root.has("textures")) continue;
                JsonObject textures = root.getAsJsonObject("textures");
                if (!textures.has("SKIN")) continue;
                JsonObject skin = textures.getAsJsonObject("SKIN");
                if (skin.has("url")) {
                    out.skinUrl = skin.get("url").getAsString();
                }
                if (skin.has("metadata")) {
                    JsonObject meta = skin.getAsJsonObject("metadata");
                    out.slim = meta.has("model") && "slim".equalsIgnoreCase(meta.get("model").getAsString());
                }
                if (!out.skinUrl.isEmpty()) {
                    return;
                }
            } catch (Exception ignored) {
            }
        }
    }

    private static UUID tryParseUuid(String s) {
        try {
            return UUID.fromString(s);
        } catch (Exception e) {
            return null;
        }
    }

    private static synchronized void ensureCacheLoaded() {
        if (cacheLoaded) return;
        cacheLoaded = true;
        if (!Files.exists(CACHE_PATH)) return;
        try {
            String raw = Files.readString(CACHE_PATH, StandardCharsets.UTF_8);
            Map<String, ResolvedSkin> loaded = GSON.fromJson(raw, CACHE_TYPE);
            if (loaded != null) {
                loaded.forEach((k, v) -> {
                    if (k != null && v != null && v.skinUrl != null) {
                        cache.put(k, v);
                    }
                });
            }
        } catch (Exception e) {
            SRE.LOGGER.warn("[SRE-NPC] Failed to read npc_skin_cache.json: {}", e.getMessage());
        }
    }

    private static synchronized void saveCacheQuietly() {
        try {
            Files.createDirectories(CACHE_PATH.getParent());
            Files.writeString(CACHE_PATH, GSON.toJson(cache), StandardCharsets.UTF_8);
        } catch (Exception e) {
            SRE.LOGGER.debug("[SRE-NPC] Failed to save npc_skin_cache.json: {}", e.getMessage());
        }
    }
}
