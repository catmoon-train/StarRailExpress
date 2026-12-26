package io.wifi.starrailexpress.client.media;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Stream;

public final class RemoteImageCache {
    public enum State {
        LOADING,
        READY,
        UNSUPPORTED_FORMAT,
        FAILED
    }

    public record Entry(State state, ResourceLocation textureId, int width, int height, String errorKey) {
        static final Entry LOADING = new Entry(State.LOADING, null, 0, 0, "");
        static Entry unsupported() {
            return new Entry(State.UNSUPPORTED_FORMAT, null, 0, 0, "screen.sre.media.image.unsupported");
        }
        static Entry failed() {
            return new Entry(State.FAILED, null, 0, 0, "screen.sre.media.image.failed");
        }
    }

    private record TextureSlot(ResourceLocation id, DynamicTexture texture) {
    }

    private static final Logger LOGGER = LoggerFactory.getLogger(RemoteImageCache.class);
    private static final int MAX_BYTES = 10 * 1024 * 1024;
    private static final int MAX_DIMENSION = 1024;
    private static final int MAX_GPU_TEXTURES = 64;
    private static final long MAX_DISK_CACHE_BYTES = 64L * 1024L * 1024L;
    private static final String USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";

    private static final ExecutorService EXECUTOR = Executors.newFixedThreadPool(3, task -> {
        Thread thread = new Thread(task, "SRE-RemoteImage");
        thread.setDaemon(true);
        return thread;
    });

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(8))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    private static final Map<String, Entry> ENTRIES = new ConcurrentHashMap<>();
    private static final LinkedHashMap<String, TextureSlot> GPU_LRU = new LinkedHashMap<>(32, 0.75f, true);
    private static volatile boolean shutDown = false;

    private RemoteImageCache() {
    }

    public static Entry getOrFetch(String rawUrl) {
        Optional<URI> safe = MediaUrlSafety.normalizeHttpUrl(rawUrl);
        if (safe.isEmpty()) {
            return Entry.failed();
        }
        String key = safe.get().toString();
        synchronized (GPU_LRU) {
            TextureSlot slot = GPU_LRU.get(key);
            if (slot != null) {
                Entry ready = ENTRIES.get(key);
                if (ready != null && ready.state() == State.READY) {
                    return ready;
                }
            }
        }
        Entry existing = ENTRIES.get(key);
        if (existing != null) {
            return existing;
        }
        if (shutDown) {
            return Entry.failed();
        }
        if (ENTRIES.putIfAbsent(key, Entry.LOADING) == null) {
            EXECUTOR.execute(() -> loadTask(key, safe.get()));
        }
        return Entry.LOADING;
    }

    public static void retry(String rawUrl) {
        Optional<URI> safe = MediaUrlSafety.normalizeHttpUrl(rawUrl);
        if (safe.isEmpty() || shutDown) {
            return;
        }
        String key = safe.get().toString();
        ENTRIES.put(key, Entry.LOADING);
        EXECUTOR.execute(() -> loadTask(key, safe.get()));
    }

    public static void shutdown() {
        shutDown = true;
        EXECUTOR.shutdownNow();
        Minecraft mc = safeMinecraft();
        List<TextureSlot> toRelease;
        synchronized (GPU_LRU) {
            toRelease = new ArrayList<>(GPU_LRU.values());
            GPU_LRU.clear();
        }
        ENTRIES.clear();
        if (mc != null && !toRelease.isEmpty()) {
            mc.execute(() -> {
                for (TextureSlot slot : toRelease) {
                    releaseSlot(mc, slot);
                }
            });
        }
    }

    private static void loadTask(String key, URI uri) {
        try {
            byte[] bytes = readDiskCache(key);
            if (bytes == null) {
                bytes = downloadBytes(uri);
                if (bytes == null || bytes.length == 0) {
                    ENTRIES.put(key, Entry.failed());
                    return;
                }
                if (!isUnsupportedFormat(bytes)) {
                    writeDiskCache(key, bytes);
                }
            }
            if (isUnsupportedFormat(bytes)) {
                ENTRIES.put(key, Entry.unsupported());
                return;
            }
            NativeImage image = decodeToNativeImage(bytes);
            if (image == null) {
                ENTRIES.put(key, Entry.failed());
                return;
            }
            int w = image.getWidth();
            int h = image.getHeight();
            Minecraft mc = safeMinecraft();
            if (mc == null || shutDown) {
                image.close();
                ENTRIES.put(key, Entry.failed());
                return;
            }
            mc.execute(() -> uploadTexture(mc, key, image, w, h));
        } catch (Exception e) {
            LOGGER.debug("远程图片加载失败 {}: {}", key, e.toString());
            ENTRIES.put(key, Entry.failed());
        }
    }

    private static void uploadTexture(Minecraft mc, String key, NativeImage image, int w, int h) {
        if (shutDown) {
            image.close();
            return;
        }
        DynamicTexture dynamic = new DynamicTexture(image);
        ResourceLocation id = mc.getTextureManager().register("sre_remote_img", dynamic);
        TextureSlot evicted = null;
        TextureSlot replaced;
        synchronized (GPU_LRU) {
            replaced = GPU_LRU.put(key, new TextureSlot(id, dynamic));
            if (GPU_LRU.size() > MAX_GPU_TEXTURES) {
                var it = GPU_LRU.entrySet().iterator();
                if (it.hasNext()) {
                    var oldest = it.next();
                    if (!oldest.getKey().equals(key)) {
                        evicted = oldest.getValue();
                        ENTRIES.remove(oldest.getKey());
                        it.remove();
                    }
                }
            }
        }
        if (replaced != null) {
            releaseSlot(mc, replaced);
        }
        if (evicted != null) {
            releaseSlot(mc, evicted);
        }
        ENTRIES.put(key, new Entry(State.READY, id, w, h, ""));
    }

    private static void releaseSlot(Minecraft mc, TextureSlot slot) {
        try {
            mc.getTextureManager().release(slot.id());
        } catch (Throwable ignored) {
            try {
                slot.texture().close();
            } catch (Throwable ignoredClose) {
                // 纹理释放失败不影响后续流程
            }
        }
    }

    private static byte[] downloadBytes(URI initialUri) throws IOException, InterruptedException {
        URI current = initialUri;
        for (int hops = 0; hops < 5; hops++) {
            if (!MediaUrlSafety.resolvesToPublicAddresses(current)) {
                return null;
            }
            HttpRequest.Builder req = HttpRequest.newBuilder(current)
                    .timeout(Duration.ofSeconds(15))
                    .header("User-Agent", USER_AGENT)
                    .header("Accept", "image/png, image/jpeg, image/gif;q=0.9, */*;q=0.5")
                    .GET();
            String host = current.getHost() == null ? "" : current.getHost().toLowerCase(Locale.ROOT);
            if (host.endsWith(".hdslb.com") || host.endsWith(".bilibili.com") || "bilibili.com".equals(host)) {
                req.header("Referer", "https://www.bilibili.com/");
            }
            HttpResponse<InputStream> response = HTTP.send(req.build(), HttpResponse.BodyHandlers.ofInputStream());
            int status = response.statusCode();
            if (status >= 300 && status < 400) {
                try (InputStream ignored = response.body()) {
                    // 显式关闭重定向响应体连接
                }
                String location = response.headers().firstValue("Location").orElse("");
                if (location.isBlank()) {
                    return null;
                }
                Optional<URI> next = MediaUrlSafety.normalizeHttpUrl(current.resolve(location).toString());
                if (next.isEmpty()) {
                    return null;
                }
                current = next.get();
                continue;
            }
            try (InputStream in = response.body()) {
                if (status < 200 || status >= 300) {
                    return null;
                }
                long contentLen = response.headers().firstValueAsLong("Content-Length").orElse(-1L);
                if (contentLen > MAX_BYTES) {
                    return null;
                }
                ByteArrayOutputStream out = new ByteArrayOutputStream(
                        contentLen > 0 ? (int) Math.min(contentLen, 65536) : 16384);
                byte[] buf = new byte[8192];
                int total = 0;
                int n;
                while ((n = in.read(buf)) != -1) {
                    total += n;
                    if (total > MAX_BYTES) {
                        return null;
                    }
                    out.write(buf, 0, n);
                }
                return out.toByteArray();
            }
        }
        return null;
    }

    static boolean isUnsupportedFormat(byte[] bytes) {
        if (bytes == null || bytes.length < 12) {
            return false;
        }
        // WebP: RIFF????WEBP
        if (bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P') {
            return true;
        }
        // AVIF: ????ftypavif / ftypavis
        if (bytes[4] == 'f' && bytes[5] == 't' && bytes[6] == 'y' && bytes[7] == 'p'
                && bytes[8] == 'a' && bytes[9] == 'v' && bytes[10] == 'i'
                && (bytes[11] == 'f' || bytes[11] == 's')) {
            return true;
        }
        int headLen = Math.min(bytes.length, 512);
        String head = new String(bytes, 0, headLen, StandardCharsets.UTF_8).toLowerCase(Locale.ROOT).stripLeading();
        return head.startsWith("<svg") || (head.startsWith("<?xml") && head.contains("<svg"));
    }

    private static boolean isPng(byte[] bytes) {
        return bytes.length >= 8
                && (bytes[0] & 0xFF) == 0x89
                && bytes[1] == 'P'
                && bytes[2] == 'N'
                && bytes[3] == 'G'
                && bytes[4] == 0x0D
                && bytes[5] == 0x0A
                && bytes[6] == 0x1A
                && bytes[7] == 0x0A;
    }

    private static NativeImage decodeToNativeImage(byte[] bytes) throws IOException {
        if (isPng(bytes)) {
            int[] dims = readPngDimensions(bytes);
            if (dims != null && dims[0] > 0 && dims[1] > 0 && Math.max(dims[0], dims[1]) <= MAX_DIMENSION) {
                return NativeImage.read(new ByteArrayInputStream(bytes));
            }
        }
        BufferedImage decoded = ImageIO.read(new ByteArrayInputStream(bytes));
        if (decoded == null) {
            return null;
        }
        BufferedImage scaled = scaleIfNeeded(decoded);
        int w = scaled.getWidth();
        int h = scaled.getHeight();
        NativeImage out = new NativeImage(w, h, false);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int argb = scaled.getRGB(x, y);
                int a = (argb >>> 24) & 0xFF;
                int r = (argb >>> 16) & 0xFF;
                int g = (argb >>> 8) & 0xFF;
                int b = argb & 0xFF;
                // NativeImage.setPixelRGBA 在 MC 1.21.1 中使用 ABGR 像素序
                out.setPixelRGBA(x, y, (a << 24) | (b << 16) | (g << 8) | r);
            }
        }
        return out;
    }

    private static int[] readPngDimensions(byte[] bytes) {
        if (bytes.length < 24) {
            return null;
        }
        int w = ((bytes[16] & 0xFF) << 24) | ((bytes[17] & 0xFF) << 16)
                | ((bytes[18] & 0xFF) << 8) | (bytes[19] & 0xFF);
        int h = ((bytes[20] & 0xFF) << 24) | ((bytes[21] & 0xFF) << 16)
                | ((bytes[22] & 0xFF) << 8) | (bytes[23] & 0xFF);
        return new int[]{w, h};
    }

    private static BufferedImage scaleIfNeeded(BufferedImage src) {
        int w = src.getWidth();
        int h = src.getHeight();
        int max = Math.max(w, h);
        if (max <= MAX_DIMENSION) {
            return src;
        }
        double scale = (double) MAX_DIMENSION / max;
        int tw = Math.max(1, (int) Math.round(w * scale));
        int th = Math.max(1, (int) Math.round(h * scale));
        BufferedImage dst = new BufferedImage(tw, th, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = dst.createGraphics();
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g2.drawImage(src, 0, 0, tw, th, null);
        g2.dispose();
        return dst;
    }

    private static Path cacheDir() {
        Minecraft mc = safeMinecraft();
        if (mc == null || mc.gameDirectory == null) {
            return null;
        }
        return mc.gameDirectory.toPath().resolve("cache").resolve("sre_intro_media");
    }

    private static String sha256Hex(String key) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(key.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            return Integer.toHexString(key.hashCode());
        }
    }

    private static byte[] readDiskCache(String key) {
        Path dir = cacheDir();
        if (dir == null) {
            return null;
        }
        Path file = dir.resolve(sha256Hex(key) + ".img");
        try {
            if (!Files.isRegularFile(file)) {
                return null;
            }
            long size = Files.size(file);
            if (size <= 0 || size > MAX_BYTES) {
                return null;
            }
            return Files.readAllBytes(file);
        } catch (IOException ignored) {
            return null;
        }
    }

    private static void writeDiskCache(String key, byte[] bytes) {
        Path dir = cacheDir();
        if (dir == null) {
            return;
        }
        try {
            Files.createDirectories(dir);
            Path file = dir.resolve(sha256Hex(key) + ".img");
            Files.write(file, bytes);
            pruneDiskCache(dir);
        } catch (IOException ignored) {
            // 缓存写入失败不影响内存加载
        }
    }

    private static void pruneDiskCache(Path dir) {
        try (Stream<Path> stream = Files.list(dir)) {
            List<Path> files = stream.filter(Files::isRegularFile).toList();
            long total = 0L;
            for (Path p : files) {
                total += Files.size(p);
            }
            if (total <= MAX_DISK_CACHE_BYTES) {
                return;
            }
            List<Path> sorted = new ArrayList<>(files);
            sorted.sort(Comparator.comparing(p -> {
                try {
                    return Files.getLastModifiedTime(p);
                } catch (IOException e) {
                    return FileTime.fromMillis(0L);
                }
            }));
            for (Path p : sorted) {
                if (total <= MAX_DISK_CACHE_BYTES) {
                    break;
                }
                long sz = Files.size(p);
                if (Files.deleteIfExists(p)) {
                    total -= sz;
                }
            }
        } catch (IOException ignored) {
            // 清理失败不中断加载
        }
    }

    private static Minecraft safeMinecraft() {
        try {
            return Minecraft.getInstance();
        } catch (Throwable ignored) {
            return null;
        }
    }
}
