package io.wifi.starrailexpress.client.media;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.URLDecoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class BilibiliMedia {
    public enum State {
        LOADING,
        READY,
        FAILED
    }

    public record BilibiliRef(
            String bvid,
            long aid,
            int page,
            int startSeconds,
            String originalUrl,
            boolean shortLink) {
        public BilibiliRef {
            page = Math.max(1, page);
            startSeconds = Math.max(0, startSeconds);
        }

        public String embedUrl() {
            if (bvid != null && !bvid.isEmpty()) {
                return "https://player.bilibili.com/player.html?bvid=" + bvid
                        + "&p=" + page + "&t=" + startSeconds
                        + "&high_quality=1&danmaku=0&as_wide=1&autoplay=1";
            }
            if (aid > 0) {
                return "https://player.bilibili.com/player.html?aid=" + aid
                        + "&p=" + page + "&t=" + startSeconds
                        + "&high_quality=1&danmaku=0&as_wide=1&autoplay=1";
            }
            return originalUrl;
        }

        public String watchUrl() {
            String base;
            if (bvid != null && !bvid.isEmpty()) {
                base = "https://www.bilibili.com/video/" + bvid;
            } else if (aid > 0) {
                base = "https://www.bilibili.com/video/av" + aid;
            } else {
                return originalUrl;
            }
            String url = base + "?p=" + page;
            if (startSeconds > 0) {
                url += "&t=" + startSeconds;
            }
            return url;
        }

        public String displayId() {
            if (bvid != null && !bvid.isEmpty()) {
                return bvid;
            }
            if (aid > 0) {
                return "av" + aid;
            }
            return "b23.tv";
        }
    }

    public record VideoMeta(
            State state,
            BilibiliRef resolvedRef,
            String title,
            String coverUrl,
            String author,
            int durationSeconds) {
        public static VideoMeta loading(BilibiliRef ref) {
            return new VideoMeta(State.LOADING, ref, "", "", "", 0);
        }

        public static VideoMeta failed(BilibiliRef ref) {
            return new VideoMeta(State.FAILED, ref, "", "", "", 0);
        }
    }

    private static final int MAX_CACHE_ENTRIES = 128;
    private static final String USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";

    private static final Pattern BARE_BV = Pattern.compile("^(BV[0-9A-Za-z]{10})(?:\\?([^#\\s]+))?$");
    private static final Pattern BARE_AV = Pattern.compile("^(?i)av([0-9]{1,18})(?:\\?([^#\\s]+))?$");
    private static final Pattern VIDEO_PATH = Pattern.compile("^/video/(BV[0-9A-Za-z]{10}|[aA][vV][0-9]{1,18})(?:/.*)?$");
    private static final Pattern SHORT_PATH = Pattern.compile("^/[0-9A-Za-z_-]+/?$");
    private static final Pattern DURATION_PART = Pattern.compile("(?:(\\d+)h)?(?:(\\d+)m)?(?:(\\d+)s)?", Pattern.CASE_INSENSITIVE);

    private static final ExecutorService EXECUTOR = Executors.newFixedThreadPool(2, task -> {
        Thread thread = new Thread(task, "SRE-BilibiliMeta");
        thread.setDaemon(true);
        return thread;
    });

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(8))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    private static final Map<String, VideoMeta> CACHE = Collections.synchronizedMap(
            new LinkedHashMap<>(32, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, VideoMeta> eldest) {
                    return size() > MAX_CACHE_ENTRIES;
                }
            });

    private BilibiliMedia() {
    }

    public static Optional<BilibiliRef> parse(String raw) {
        if (raw == null) {
            return Optional.empty();
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return Optional.empty();
        }

        Matcher bareBv = BARE_BV.matcher(trimmed);
        if (bareBv.matches()) {
            String bvid = bareBv.group(1);
            Map<String, String> query = parseQuery(bareBv.group(2));
            int p = parsePositiveInt(query.get("p"), 1);
            int t = parseSeconds(query.get("t"));
            BilibiliRef ref = new BilibiliRef(bvid, 0L, p, t, "https://www.bilibili.com/video/" + bvid, false);
            return Optional.of(ref);
        }

        Matcher bareAv = BARE_AV.matcher(trimmed);
        if (bareAv.matches()) {
            long aid = parsePositiveLong(bareAv.group(1), 0L);
            if (aid <= 0) {
                return Optional.empty();
            }
            Map<String, String> query = parseQuery(bareAv.group(2));
            int p = parsePositiveInt(query.get("p"), 1);
            int t = parseSeconds(query.get("t"));
            return Optional.of(new BilibiliRef(null, aid, p, t, "https://www.bilibili.com/video/av" + aid, false));
        }

        Optional<URI> uriOpt = MediaUrlSafety.normalizeHttpUrl(trimmed);
        if (uriOpt.isEmpty()) {
            return Optional.empty();
        }
        URI uri = uriOpt.get();
        String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
        String path = uri.getRawPath() == null ? "" : uri.getRawPath();
        Map<String, String> query = parseQuery(uri.getRawQuery());

        if ("bilibili.com".equals(host) || "www.bilibili.com".equals(host) || "m.bilibili.com".equals(host)) {
            Matcher m = VIDEO_PATH.matcher(path);
            if (!m.matches()) {
                return Optional.empty();
            }
            String id = m.group(1);
            int p = parsePositiveInt(query.get("p"), 1);
            int t = parseSeconds(query.get("t"));
            if (id.startsWith("BV")) {
                return Optional.of(new BilibiliRef(id, 0L, p, t, trimmed, false));
            }
            long aid = parsePositiveLong(id.substring(2), 0L);
            if (aid <= 0) {
                return Optional.empty();
            }
            return Optional.of(new BilibiliRef(null, aid, p, t, trimmed, false));
        }

        if ("player.bilibili.com".equals(host) && "/player.html".equals(path)) {
            String bvid = query.get("bvid");
            long aid = parsePositiveLong(query.get("aid"), 0L);
            if ((bvid == null || !bvid.matches("BV[0-9A-Za-z]{10}")) && aid <= 0) {
                return Optional.empty();
            }
            String validBvid = (bvid != null && bvid.matches("BV[0-9A-Za-z]{10}")) ? bvid : null;
            int p = parsePositiveInt(query.get("p"), 1);
            int t = parseSeconds(query.get("t"));
            return Optional.of(new BilibiliRef(validBvid, aid, p, t, trimmed, false));
        }

        if ("b23.tv".equals(host) && SHORT_PATH.matcher(path).matches()) {
            return Optional.of(new BilibiliRef(null, 0L, 1, 0, trimmed, true));
        }

        return Optional.empty();
    }

    public static VideoMeta getOrFetchMeta(BilibiliRef ref) {
        if (ref == null) {
            return VideoMeta.failed(null);
        }
        String key = cacheKey(ref);
        synchronized (CACHE) {
            VideoMeta existing = CACHE.get(key);
            if (existing != null) {
                return existing;
            }
            VideoMeta loading = VideoMeta.loading(ref);
            CACHE.put(key, loading);
            EXECUTOR.execute(() -> fetchMetaTask(key, ref));
            return loading;
        }
    }

    public static CompletableFuture<Optional<BilibiliRef>> resolveEmbedUrlAsync(BilibiliRef ref) {
        if (ref == null) {
            return CompletableFuture.completedFuture(Optional.empty());
        }
        if (!ref.shortLink()) {
            return CompletableFuture.completedFuture(Optional.of(ref));
        }
        VideoMeta cached = CACHE.get(cacheKey(ref));
        if (cached != null && cached.resolvedRef() != null && !cached.resolvedRef().shortLink()) {
            return CompletableFuture.completedFuture(Optional.of(cached.resolvedRef()));
        }
        return CompletableFuture.supplyAsync(() -> resolveShortLink(ref), EXECUTOR);
    }

    public static String formatDuration(int seconds) {
        if (seconds <= 0) {
            return "";
        }
        int h = seconds / 3600;
        int m = (seconds % 3600) / 60;
        int s = seconds % 60;
        if (h > 0) {
            return String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s);
        }
        return String.format(Locale.ROOT, "%d:%02d", m, s);
    }

    private static String cacheKey(BilibiliRef ref) {
        if (ref.shortLink()) {
            return ref.originalUrl();
        }
        if (ref.bvid() != null && !ref.bvid().isEmpty()) {
            return ref.bvid() + "#p" + ref.page();
        }
        return "av" + ref.aid() + "#p" + ref.page();
    }

    private static void fetchMetaTask(String key, BilibiliRef initialRef) {
        BilibiliRef target = initialRef;
        if (initialRef.shortLink()) {
            Optional<BilibiliRef> resolved = resolveShortLink(initialRef);
            if (resolved.isEmpty()) {
                CACHE.put(key, VideoMeta.failed(initialRef));
                return;
            }
            target = resolved.get();
        }

        String apiUrl = target.bvid() != null && !target.bvid().isEmpty()
                ? "https://api.bilibili.com/x/web-interface/view?bvid=" + target.bvid()
                : "https://api.bilibili.com/x/web-interface/view?aid=" + target.aid();

        try {
            URI apiUri = URI.create(apiUrl);
            if (!MediaUrlSafety.resolvesToPublicAddresses(apiUri)) {
                CACHE.put(key, VideoMeta.failed(target));
                return;
            }
            HttpRequest request = HttpRequest.newBuilder(apiUri)
                    .timeout(Duration.ofSeconds(12))
                    .header("User-Agent", USER_AGENT)
                    .header("Referer", "https://www.bilibili.com/")
                    .header("Accept", "application/json")
                    .GET()
                    .build();
            HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                CACHE.put(key, VideoMeta.failed(target));
                return;
            }
            JsonObject root = JsonParser.parseString(response.body()).getAsJsonObject();
            if (!root.has("code") || root.get("code").getAsInt() != 0 || !root.has("data") || !root.get("data").isJsonObject()) {
                CACHE.put(key, VideoMeta.failed(target));
                return;
            }
            JsonObject data = root.getAsJsonObject("data");
            String title = data.has("title") && !data.get("title").isJsonNull() ? data.get("title").getAsString() : "";
            String cover = data.has("pic") && !data.get("pic").isJsonNull() ? data.get("pic").getAsString() : "";
            if (cover.startsWith("http://")) {
                cover = "https://" + cover.substring("http://".length());
            } else if (cover.startsWith("//")) {
                cover = "https:" + cover;
            }
            String author = "";
            if (data.has("owner") && data.get("owner").isJsonObject()) {
                JsonObject owner = data.getAsJsonObject("owner");
                if (owner.has("name") && !owner.get("name").isJsonNull()) {
                    author = owner.get("name").getAsString();
                }
            }
            int duration = data.has("duration") && !data.get("duration").isJsonNull() ? data.get("duration").getAsInt() : 0;
            String bvid = data.has("bvid") && !data.get("bvid").isJsonNull() ? data.get("bvid").getAsString() : target.bvid();
            long aid = data.has("aid") && !data.get("aid").isJsonNull() ? data.get("aid").getAsLong() : target.aid();
            BilibiliRef finalRef = new BilibiliRef(bvid, aid, target.page(), target.startSeconds(), target.originalUrl(), false);
            if (!cover.isBlank()) {
                RemoteImageCache.getOrFetch(cover);
            }
            CACHE.put(key, new VideoMeta(State.READY, finalRef, title, cover, author, duration));
        } catch (Exception ignored) {
            CACHE.put(key, VideoMeta.failed(target));
        }
    }

    private static Optional<BilibiliRef> resolveShortLink(BilibiliRef shortRef) {
        Optional<URI> currentOpt = MediaUrlSafety.normalizeHttpUrl(shortRef.originalUrl());
        if (currentOpt.isEmpty()) {
            return Optional.empty();
        }
        URI current = currentOpt.get();
        for (int hops = 0; hops < 5; hops++) {
            Optional<BilibiliRef> parsed = parse(current.toString());
            if (parsed.isPresent() && !parsed.get().shortLink()) {
                return parsed;
            }
            if (!MediaUrlSafety.resolvesToPublicAddresses(current)) {
                return Optional.empty();
            }
            try {
                HttpRequest req = HttpRequest.newBuilder(current)
                        .timeout(Duration.ofSeconds(10))
                        .header("User-Agent", USER_AGENT)
                        .GET()
                        .build();
                HttpResponse<Void> resp = HTTP.send(req, HttpResponse.BodyHandlers.discarding());
                int status = resp.statusCode();
                if (status >= 300 && status < 400) {
                    String location = resp.headers().firstValue("Location").orElse("");
                    if (location.isBlank()) {
                        return Optional.empty();
                    }
                    URI next = current.resolve(location);
                    Optional<URI> safeNext = MediaUrlSafety.normalizeHttpUrl(next.toString());
                    if (safeNext.isEmpty()) {
                        return Optional.empty();
                    }
                    current = safeNext.get();
                    continue;
                }
                return Optional.empty();
            } catch (Exception ignored) {
                return Optional.empty();
            }
        }
        return Optional.empty();
    }

    private static Map<String, String> parseQuery(String rawQuery) {
        Map<String, String> result = new HashMap<>();
        if (rawQuery == null || rawQuery.isBlank()) {
            return result;
        }
        for (String pair : rawQuery.split("&")) {
            if (pair.isEmpty()) {
                continue;
            }
            int eq = pair.indexOf('=');
            String k = eq >= 0 ? pair.substring(0, eq) : pair;
            String v = eq >= 0 ? pair.substring(eq + 1) : "";
            try {
                k = URLDecoder.decode(k, StandardCharsets.UTF_8).toLowerCase(Locale.ROOT);
                v = URLDecoder.decode(v, StandardCharsets.UTF_8);
            } catch (IllegalArgumentException ignored) {
                k = k.toLowerCase(Locale.ROOT);
            }
            result.putIfAbsent(k, v);
        }
        return result;
    }

    private static int parsePositiveInt(String raw, int fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            int val = Integer.parseInt(raw.trim());
            return val > 0 ? val : fallback;
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private static long parsePositiveLong(String raw, long fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            long val = Long.parseLong(raw.trim());
            return val > 0 ? val : fallback;
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    private static int parseSeconds(String raw) {
        if (raw == null || raw.isBlank()) {
            return 0;
        }
        String trimmed = raw.trim();
        try {
            double d = Double.parseDouble(trimmed);
            return d > 0 ? (int) Math.floor(d) : 0;
        } catch (NumberFormatException ignored) {
            Matcher m = DURATION_PART.matcher(trimmed);
            if (!m.matches()) {
                return 0;
            }
            int h = parsePositiveInt(m.group(1), 0);
            int min = parsePositiveInt(m.group(2), 0);
            int s = parsePositiveInt(m.group(3), 0);
            return h * 3600 + min * 60 + s;
        }
    }
}
