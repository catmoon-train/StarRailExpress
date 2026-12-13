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

package org.agmas.noellesroles.game.train;
import io.wifi.utils.SreI18n;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.block.state.BlockState;
import org.agmas.noellesroles.Noellesroles;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

/**
 * 列车模型文件存储：放在世界目录下的 {@code train_models/}，文件名即模型 ID。
 *
 * <p>最多保存 {@link #MAX_BLOCKS} 个方块，避免一次框选把服务器卡住或生成超大网络包。
 * 已经读过的模型在内存里缓存，最多 {@link #MAX_CACHED} 份，按最近使用淘汰。
 */
public final class TrainModelStore {
    /** 单个模型允许的最大方块数（约 16×16×64 的体积）。 */
    public static final int MAX_BLOCKS = 16_384;
    private static final int MAX_CACHED = 4;
    private static final int MAX_NBT_BYTES = 32 * 1024 * 1024;
    /**
     * 已经报告过的「模型 + 问题签名」。
     *
     * <p>模型是每次发车都要取一次的，不记下来的话同一份缺失方块会在每列车、每次发车、
     * 每次重连时重复刷同一行，反而把真正有用的日志淹掉。
     */
    private static final Set<String> REPORTED_ISSUES = ConcurrentHashMap.newKeySet();
    /** 上限，超过就整体重置（问题组合通常远小于这个量级）。 */
    private static final int MAX_REPORTED_ISSUES = 256;

    /** 模型 ID 只允许安全字符，防止路径穿越。 */
    public static final String ID_PATTERN = "[A-Za-z0-9_-]+";

    private static final Map<String, TrainModel> CACHE = new LinkedHashMap<>(MAX_CACHED, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, TrainModel> eldest) {
            return size() > MAX_CACHED;
        }
    };

    private TrainModelStore() {
    }

    /** 模型文件所在目录（世界目录下）。 */
    public static Path directory(ServerLevel level) {
        return level.getServer().getWorldPath(LevelResource.ROOT).resolve("train_models");
    }

    public static Path file(ServerLevel level, String id) {
        return directory(level).resolve(id + ".nbt");
    }

    /** 列出所有已保存的模型 ID，按名称排序。 */
    public static List<String> list(ServerLevel level) {
        Path dir = directory(level);
        if (!Files.isDirectory(dir)) {
            return List.of();
        }
        List<String> ids = new ArrayList<>();
        try (Stream<Path> paths = Files.list(dir)) {
            paths.filter(Files::isRegularFile)
                    .map(p -> p.getFileName().toString())
                    .filter(name -> name.endsWith(".nbt"))
                    .map(name -> name.substring(0, name.length() - 4))
                    .filter(id -> id.matches(ID_PATTERN))
                    .sorted(Comparator.naturalOrder())
                    .forEach(ids::add);
        } catch (IOException e) {
            Noellesroles.LOGGER.warn("[train] 无法读取列车模型目录 {}", dir, e);
        }
        return ids;
    }

    /**
     * 把框选范围内的方块保存成一个模型文件。
     *
     * @return 生成的模型 ID；范围过大或写入失败时返回 {@code null}。
     */
    public static String save(ServerLevel level, BlockPos cornerA, BlockPos cornerB) {
        BlockPos min = new BlockPos(
                Math.min(cornerA.getX(), cornerB.getX()),
                Math.min(cornerA.getY(), cornerB.getY()),
                Math.min(cornerA.getZ(), cornerB.getZ()));
        BlockPos max = new BlockPos(
                Math.max(cornerA.getX(), cornerB.getX()),
                Math.max(cornerA.getY(), cornerB.getY()),
                Math.max(cornerA.getZ(), cornerB.getZ()));
        int w = max.getX() - min.getX() + 1;
        int h = max.getY() - min.getY() + 1;
        int d = max.getZ() - min.getZ() + 1;
        if ((long) w * h * d > MAX_BLOCKS) {
            return null;
        }
        // 统计非空方块数，控制文件体积与发包大小。
        List<TrainModel.BlockEntry> entries = new ArrayList<>();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int y = 0; y < h; y++) {
            for (int z = 0; z < d; z++) {
                for (int x = 0; x < w; x++) {
                    cursor.set(min.getX() + x, min.getY() + y, min.getZ() + z);
                    BlockState state = level.getBlockState(cursor);
                    if (state.isAir()) {
                        continue;
                    }
                    entries.add(new TrainModel.BlockEntry(x, y, z, state));
                }
            }
        }
        if (entries.isEmpty() || entries.size() > MAX_BLOCKS) {
            return null;
        }
        TrainModel model = new TrainModel(w, h, d, List.copyOf(entries));
        String id = "train_" + String.format(Locale.ROOT, "%08x", System.currentTimeMillis() & 0xFFFFFFFFL)
                + "_" + Integer.toHexString((int) (level.getGameTime() & 0xFFFF));
        Path dir = directory(level);
        Path temporary = null;
        try {
            Files.createDirectories(dir);
            temporary = Files.createTempFile(dir, ".train-", ".tmp");
            NbtIo.writeCompressed(model.toTag(level.registryAccess()), temporary);
            Files.move(temporary, file(level, id), StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
            synchronized (CACHE) {
                CACHE.put(id, model);
            }
            return id;
        } catch (IOException e) {
            Noellesroles.LOGGER.error("[train] 保存列车模型失败", e);
            return null;
        } finally {
            if (temporary != null) {
                try {
                    Files.deleteIfExists(temporary);
                } catch (IOException ignored) {
                }
            }
        }
    }

    /** 读取模型；优先使用内存缓存，找不到文件时返回 {@code null}。 */
    public static TrainModel load(ServerLevel level, String id) {
        if (id == null || !id.matches(ID_PATTERN)) {
            return null;
        }
        synchronized (CACHE) {
            TrainModel cached = CACHE.get(id);
            if (cached != null) {
                return cached;
            }
        }
        Path path = file(level, id);
        if (!Files.isRegularFile(path)) {
            return null;
        }
        try {
            CompoundTag tag = NbtIo.readCompressed(path, NbtAccounter.create(MAX_NBT_BYTES));
            TrainModel.DecodeReport report = TrainModel.DecodeReport.empty();
            TrainModel model = TrainModel.fromTag(tag, level.registryAccess(), report);
            // 跨服务器最容易踩的就是这里：目标服务器少装/换了模组，方块被跳过或属性被回退。
            // 以前是静默的，现在把缺的方块名、缺的属性、缺的命名空间点出来，但只报一次。
            reportOnce(id, report);
            if (model != null) {
                synchronized (CACHE) {
                    CACHE.put(id, model);
                }
            }
            return model;
        } catch (IOException | RuntimeException e) {
            Noellesroles.LOGGER.warn("[train] 读取列车模型 {} 失败", id, e);
            return null;
        }
    }

    /** 把模型序列化成可以直接发给客户端的 gzip NBT 字节。 */
    public static byte[] encode(ServerLevel level, TrainModel model) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            NbtIo.writeCompressed(model.toTag(level.registryAccess()), out);
            return out.toByteArray();
        } catch (IOException e) {
            Noellesroles.LOGGER.error("[train] 编码列车模型失败", e);
            return new byte[0];
        }
    }

    /** 客户端解码服务端发来的模型字节。 */
    public static TrainModel decode(byte[] bytes, net.minecraft.core.HolderLookup.Provider registries) {
        if (bytes == null || bytes.length == 0) {
            return null;
        }
        try (ByteArrayInputStream in = new ByteArrayInputStream(bytes)) {
            CompoundTag tag = NbtIo.readCompressed(in, NbtAccounter.create(MAX_NBT_BYTES));
            TrainModel.DecodeReport report = TrainModel.DecodeReport.empty();
            TrainModel model = TrainModel.fromTag(tag, registries, report);
            // 客户端没装服务端用的模组时，这里会点名缺失的方块，而不是让列车静默缺一块；同样只报一次。
            reportOnce(SreI18n.tr("sre.auto.49115f2e1103"), report);
            return model;
        } catch (IOException | RuntimeException e) {
            Noellesroles.LOGGER.warn("[train] 解码列车模型失败", e);
            return null;
        }
    }

    /**
     * 同一「模型 + 问题集合」只报一次。
     *
     * <p>发车时会反复取模型、客户端重连还会重新请求一次，不加去重就是每列车每趟刷一遍。
     * 换了服务器/补了模组之后问题签名会变，所以仍然能重新报出来。
     */
    private static void reportOnce(String scope, TrainModel.DecodeReport report) {
        if (report == null || report.isClean()) {
            return;
        }
        String detail = report.describe();
        String signature = scope + "|" + detail;
        if (REPORTED_ISSUES.size() >= MAX_REPORTED_ISSUES) {
            REPORTED_ISSUES.clear();
        }
        if (!REPORTED_ISSUES.add(signature)) {
            return;
        }
        if (scope.isEmpty()) {
            Noellesroles.LOGGER.warn("[train] 列车模型还原不完整：{}", detail);
        } else {
            Noellesroles.LOGGER.warn("[train] 列车模型 {} 还原不完整：{}", scope, detail);
        }
    }

    /** 卸载世界时清理缓存。 */
    public static void clearCache() {
        synchronized (CACHE) {
            CACHE.clear();
        }
        REPORTED_ISSUES.clear();
    }

    /** 供 UI 显示模型体积等信息。 */
    public static String describe(TrainModel model) {
        return String.format(Locale.ROOT, "%dx%dx%d / %d", model.width(), model.height(), model.depth(),
                model.blocks().size());
    }
}
