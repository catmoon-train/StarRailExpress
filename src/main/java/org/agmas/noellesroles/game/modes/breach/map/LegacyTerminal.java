package org.agmas.noellesroles.game.modes.breach.map;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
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
    private static final String ZONES = "aed268436e6a8ac8f4e6feccea94016842d020ed21e55b9908c54e0972d38b7c";
    private static final String BLOCKS = "6b64ca13534f2864714223907fa39644704588ba35f4a50a675866a8c666d9dd";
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

    static boolean matches(List<MapZone> layout) {
        if (layout.size() != 128) return false;
        var buf = ByteBuffer.allocate(128 * 7 * Integer.BYTES);
        for (var zone : layout) for (int n : zone.encode()) buf.putInt(n);
        return ZONES.equals(HexFormat.of().formatHex(sha256().digest(buf.array())));
    }

    LegacyTerminal(List<MapZone> target) throws IOException {
        this.target = target;
        after = blocks();
        before = new BlockState[after.length];
    }

    boolean tick(ServerLevel level, BreachData data) {
        if (data.draft != null || !data.placed.isEmpty() || !level.getEntities(null,
                new AABB(99948, 100, 99944, 100053, 114, 100057)).isEmpty()) {
            if (cursor != 0) throw new IllegalStateException("升级时场地被占用");
            return keep(level, data);
        }
        if (scanned < before.length) {
            int limit = Math.min(scanned + 16384, before.length);
            for (; scanned < limit; scanned++) {
                var pos = position(DEFAULT, scanned);
                var state = level.getBlockState(pos);
                if (state != state.getBlock().defaultBlockState() || level.getBlockEntity(pos) != null)
                    return keep(level, data);
                before[scanned] = state;
                hash.update(ids.computeIfAbsent(state, s -> (BuiltInRegistries.BLOCK.getKey(s.getBlock()) + "\0")
                        .getBytes(StandardCharsets.UTF_8)));
            }
            if (scanned < before.length) return false;
            if (!BLOCKS.equals(HexFormat.of().formatHex(hash.digest()))) return keep(level, data);
        }
        // 完整匹配后才逐批替换差异。写前再次核对，避免覆盖扫描后发生的编辑。
        int budget = 2048;
        for (; cursor < after.length && budget > 0; cursor++) {
            var pos = position(DEFAULT, cursor);
            if (level.getBlockState(pos) != before[cursor] || level.getBlockEntity(pos) != null)
                throw new IllegalStateException("旧场地发生变更：" + pos.toShortString());
            if (before[cursor] == after[cursor]) continue;
            if (!level.setBlock(pos, after[cursor], BreachMap.FLAGS))
                throw new IllegalStateException("无法升级：" + pos.toShortString());
            budget--;
        }
        if (cursor < after.length) return false;
        new BreachMap(level, target);
        data.publish(target);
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
