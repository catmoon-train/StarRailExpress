package org.agmas.noellesroles.game.modes.breach.map;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.IdentityHashMap;
import java.util.List;

import static org.agmas.noellesroles.game.modes.breach.map.AuroraTerminal.*;

/** 旧包的两个独立指纹：按存档顺序的大端世界坐标分区、按 YZX 顺序的全部方块 ID（含空气，NUL 分隔）。 */
final class LegacyTerminal {
    // 三版极光转运站都只有下方十四层。上方新增的十层必须全部为空，不能纳入旧指纹。
    static final int OLD_VOLUME = WIDTH * 14 * DEPTH;
    private static final AABB SITE = new AABB(DEFAULT.getX(), DEFAULT.getY(), DEFAULT.getZ(),
            DEFAULT.getX()+WIDTH, DEFAULT.getY()+HEIGHT, DEFAULT.getZ()+DEPTH);

    enum Version {
        ORIGINAL(128, "aed268436e6a8ac8f4e6feccea94016842d020ed21e55b9908c54e0972d38b7c",
                "6b64ca13534f2864714223907fa39644704588ba35f4a50a675866a8c666d9dd"),
        FIVE_LANES(65, "632e54242c119ed7cb97ee5af84d47b363b0fec6719c944bd91c8f08e223e4a4",
                "e2d82bbe6f66ace56e198eafcf9aa9f71556389d3d8b1349794993ec7da7184f"),
        AURORA(61, "f877db67488d89a1b6f84257618f555e59012455801acf1a93c068bf6f6fb24f",
                "126e6c8ef91598b4d03aef1bd49ce854a9271b628c07599376d38e0b6747c381");

        final int count;
        final String zones, blocks;

        Version(int count, String zones, String blocks) {
            this.count = count;
            this.zones = zones;
            this.blocks = blocks;
        }

        // 平移匹配仅用于保留旧版部署和报点，绝不能据此升级命令生成的异地场地。
        boolean matchesLayout(List<MapZone> layout) {
            if (layout.size() != count) return false;
            var offset = DEFAULT.subtract(layout.getFirst().min());
            var buf = ByteBuffer.allocate(count * 7 * Integer.BYTES);
            for (var zone : layout) {
                var shifted = new MapZone(zone.type(), zone.min().offset(offset), zone.max().offset(offset));
                for (int n : shifted.encode()) buf.putInt(n);
            }
            return zones.equals(HexFormat.of().formatHex(sha256().digest(buf.array())));
        }
    }

    private final Version source;
    private final List<MapZone> target;
    private final BlockState[] before, after;
    private final MessageDigest hash = sha256();
    private final IdentityHashMap<BlockState, byte[]> ids = new IdentityHashMap<>();
    private int scanned, cursor;

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
    }

    static Version upgradeFrom(List<MapZone> layout) {
        if (layout.isEmpty() || !DEFAULT.equals(layout.getFirst().min())) return null;
        for (Version version : Version.values()) if (version.matchesLayout(layout)) return version;
        return null;
    }

    /** source 为 null 仅用于首次安装，此时整座包围盒必须为空。 */
    LegacyTerminal(Version source, List<MapZone> target) throws IOException {
        this.source = source;
        this.target = target;
        after = blocks();
        before = new BlockState[after.length];
    }

    boolean tick(ServerLevel level, BreachData data) {
        if (!data.canInstall() || !level.getEntities(null, SITE).isEmpty()) {
            if (source == null || cursor != 0) throw new IllegalStateException("建图时配置变更或场地被占用");
            return keep(level, data);
        }
        if (scanned < before.length) {
            int limit = Math.min(scanned + 16384, before.length);
            for (; scanned < limit; scanned++) {
                var pos = position(DEFAULT, scanned);
                var state = level.getBlockState(pos);
                if (source == null || scanned >= OLD_VOLUME) {
                    if (!state.is(Blocks.AIR) || level.getBlockEntity(pos) != null) {
                        if (source == null) throw new IllegalStateException("场地被占用：" + pos.toShortString());
                        return keep(level, data);
                    }
                } else {
                    if (state != state.getBlock().defaultBlockState() || level.getBlockEntity(pos) != null)
                        return keep(level, data);
                    hash.update(ids.computeIfAbsent(state, s -> (BuiltInRegistries.BLOCK.getKey(s.getBlock()) + "\0")
                            .getBytes(StandardCharsets.UTF_8)));
                }
                before[scanned] = state;
            }
            if (scanned < before.length) return false;
            if (source != null && !source.blocks.equals(HexFormat.of().formatHex(hash.digest()))) return keep(level, data);
        }
        // 完整匹配后才逐批替换差异。写前再次核对，避免覆盖扫描后发生的编辑。
        int budget = 2048;
        int limit = Math.min(cursor + 16384, after.length);
        for (; cursor < limit && budget > 0; cursor++) {
            var pos = position(DEFAULT, cursor);
            if (level.getBlockState(pos) != before[cursor] || level.getBlockEntity(pos) != null)
                throw new IllegalStateException("场地发生变更：" + pos.toShortString());
            if (before[cursor] == after[cursor]) continue;
            if (!level.setBlock(pos, after[cursor], BreachMap.FLAGS))
                throw new IllegalStateException("无法放置：" + pos.toShortString());
            budget--;
        }
        if (cursor < after.length) return false;
        new BreachMap(level, target);
        data.install(target);
        return true;
    }

    private boolean keep(ServerLevel level, BreachData data) {
        new BreachMap(level, data.active);
        return true;
    }

    void rollback(ServerLevel level) {
        for (int i = cursor-1; i >= 0; i--) {
            if (before[i] == after[i]) continue;
            var pos = position(DEFAULT, i);
            if (level.getBlockState(pos) == after[i] && level.getBlockEntity(pos) == null)
                level.setBlock(pos, before[i], BreachMap.FLAGS);
        }
    }
}
