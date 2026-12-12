package io.wifi.starrailexpress.util.drawing;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import net.fabricmc.loader.api.FabricLoader;
import org.jetbrains.annotations.Nullable;

import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * 画板自定义可画物品配置文件（config/starrailexpress/drawing_board_items.json）。
 * 支持免编译追加新物品 ID（自动提取默认贴图）或附加/覆盖 16x16 模版。
 */
public final class DrawingBoardCustomConfig {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Type ENTRY_LIST_TYPE = new TypeToken<ConfigData>() {
    }.getType();

    public static class CustomEntry {
        public String itemId = "";
        public boolean enabled = true;
        public @Nullable String customPatternHex;
        public boolean overrideDefault = false;

        public CustomEntry() {
        }

        public CustomEntry(String itemId, boolean enabled, @Nullable String customPatternHex, boolean overrideDefault) {
            this.itemId = itemId;
            this.enabled = enabled;
            this.customPatternHex = customPatternHex;
            this.overrideDefault = overrideDefault;
        }
    }

    public static class ConfigData {
        public List<CustomEntry> entries = new ArrayList<>();
    }

    private DrawingBoardCustomConfig() {
    }

    public static Path getConfigPath() {
        return FabricLoader.getInstance()
                .getConfigDir()
                .resolve("starrailexpress")
                .resolve("drawing_board_items.json");
    }

    public static List<CustomEntry> load() {
        return loadFrom(getConfigPath());
    }

    public static List<CustomEntry> loadFrom(Path path) {
        try {
            if (!Files.isRegularFile(path)) {
                return new ArrayList<>();
            }
            try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
                ConfigData data = GSON.fromJson(reader, ENTRY_LIST_TYPE);
                if (data == null || data.entries == null) {
                    return new ArrayList<>();
                }
                List<CustomEntry> out = new ArrayList<>();
                for (CustomEntry e : data.entries) {
                    if (e != null && e.itemId != null && !e.itemId.isBlank()) {
                        out.add(e);
                    }
                }
                return out;
            }
        } catch (Exception ignored) {
            return new ArrayList<>();
        }
    }

    public static void save(List<CustomEntry> entries) {
        saveTo(getConfigPath(), entries);
    }

    public static void saveTo(Path path, List<CustomEntry> entries) {
        try {
            if (path.getParent() != null) {
                Files.createDirectories(path.getParent());
            }
            ConfigData data = new ConfigData();
            if (entries != null) {
                data.entries.addAll(entries);
            }
            try (Writer writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
                GSON.toJson(data, writer);
            }
        } catch (Exception ignored) {
        }
    }

    /**
     * 将 16x16 字节数组编码为 256 字符十六进制串（'0'..'F' 表示调色盘，'G' 表示背景白 16）。
     */
    public static String encodePattern(byte[][] pixels) {
        StringBuilder sb = new StringBuilder(256);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                int c = (pixels != null && y < pixels.length && pixels[y] != null && x < pixels[y].length)
                        ? (pixels[y][x] & 0xFF)
                        : DrawingBoardPalette.BACKGROUND_WHITE;
                if (c >= 0 && c < 16) {
                    sb.append(Character.toUpperCase(Character.forDigit(c, 16)));
                } else {
                    sb.append('G');
                }
            }
        }
        return sb.toString();
    }

    public static byte @Nullable [][] decodePattern(@Nullable String hex) {
        if (hex == null || hex.length() < 256) {
            return null;
        }
        byte[][] out = DrawingBoardPalette.createEmptyCanvas();
        for (int i = 0; i < 256; i++) {
            char ch = Character.toUpperCase(hex.charAt(i));
            int val;
            if (ch == 'G' || ch == '.' || ch == ' ') {
                val = DrawingBoardPalette.BACKGROUND_WHITE;
            } else {
                int d = Character.digit(ch, 16);
                val = (d >= 0 && d < 16) ? d : DrawingBoardPalette.BACKGROUND_WHITE;
            }
            out[i / 16][i % 16] = (byte) val;
        }
        return out;
    }
}
