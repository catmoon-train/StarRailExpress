package org.agmas.noellesroles.game.modes.breach.map;

import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.ServerTaskInfoClasses;
import io.wifi.starrailexpress.mapsystem.MapPackageCodec;
import io.wifi.starrailexpress.network.MapDepartCancelPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.agmas.noellesroles.Noellesroles;

import java.io.IOException;
import java.util.*;

/** 独立场地不注册进公共地图仓库。只填空格，不清除已有建筑。 */
public final class TerminalStartTask extends ServerTaskInfoClasses.ServerTaskInfo {
    private static final TicketType<UUID> TICKET = TicketType.create("sre_breach_build", Comparator.<UUID>naturalOrder());
    private final UUID id = UUID.randomUUID();
    private final ServerLevel level;
    private final Runnable start;
    private final List<ChunkPos> chunks = new ArrayList<>();
    private final List<BlockPos> missing = new ArrayList<>();
    private List<MapZone> zones;
    private BlockState[] blocks;
    private BlockPos origin;
    private int ticks, cursor, written;
    private boolean builtin;

    public TerminalStartTask(ServerLevel level, Runnable start) {
        this.level = level;
        this.start = start;
    }

    static MapPackageCodec.MapPackage read() throws IOException {
        try (var input = TerminalStartTask.class.getResourceAsStream("/breach/aurora_terminal.sremap")) {
            if (input == null) throw new IOException("缺少极光转运站地图包");
            return MapPackageCodec.decode(input.readAllBytes());
        }
    }

    private void prepare(BreachData data) throws IOException {
        var pkg = read();
        var m = pkg.manifest();
        var payload = pkg.blocks();
        origin = new BlockPos(m.defaultOrigin.x, m.defaultOrigin.y, m.defaultOrigin.z);
        if (payload == null || payload.sizeX != 105 || payload.sizeY != 14 || payload.sizeZ != 113
                || !origin.offset(52, 0, 56).equals(new BlockPos(100000, 100, 100000)))
            throw new IOException("地图包尺寸或坐标错误");
        var defaults = m.breachZones.stream().map(a -> new MapZone(a[0], origin.offset(a[1],a[2],a[3]),
                origin.offset(a[4],a[5],a[6]))).toList();
        zones = data.active.isEmpty() ? defaults : data.active;
        MapZone.validate(level, zones);
        builtin = zones.getFirst().equals(defaults.getFirst());
        var bounds = zones.getFirst();
        if (builtin) {
            if (data.draft != null && data.active.isEmpty()) throw new IOException("请先保存或丢弃爆破地图草稿");
            blocks = new BlockState[(int)payload.volume()];
            Arrays.fill(blocks, Blocks.AIR.defaultBlockState());
            var palette = payload.resolvePalette();
            for (var section : payload.sections) {
                for (int i=0; i<4096; i++) {
                    int x=section.sx*16+(i&15), y=section.sy*16+(i>>8), z=section.sz*16+((i>>4)&15);
                    if (x >= 105 || y >= 14 || z >= 113) continue;
                    blocks[(y*113+z)*105+x] = palette[section.paletteIndexAt(x&15,y&15,z&15)];
                }
            }
        }
        ChunkPos.rangeClosed(new ChunkPos(bounds.min()), new ChunkPos(bounds.max())).forEach(c -> {
            level.getChunkSource().addRegionTicket(TICKET, c, 1, id);
            chunks.add(c);
        });
    }

    private BlockState expected(BlockPos p) {
        return blocks[((p.getY()-origin.getY())*113+p.getZ()-origin.getZ())*105+p.getX()-origin.getX()];
    }

    private boolean build(BreachData data) {
        int limit = Math.min(cursor + 16384, blocks.length);
        for (; cursor < limit; cursor++) {
            BlockPos p = origin.offset(cursor%105, cursor/(105*113), cursor/105%113);
            var state = level.getBlockState(p);
            if (state == blocks[cursor] || state.isAir() && blocks[cursor].isAir()) continue;
            if (state.is(Blocks.LIGHT_BLUE_STAINED_GLASS) && data.placed.contains(p)) continue;
            if (!BreachMap.empty(level,p)) throw new IllegalStateException("场地被占用：" + p.toShortString());
            missing.add(p);
        }
        if (cursor < blocks.length) return false;
        if (written == 0 && !missing.isEmpty() && !level.getEntities(null,
                new AABB(origin.getX(), origin.getY(), origin.getZ(), origin.getX()+105,
                        origin.getY()+14, origin.getZ()+113)).isEmpty()) throw new IllegalStateException("建图区内有实体");
        int end = Math.min(written + 2048, missing.size());
        for (; written < end; written++) {
            BlockPos p = missing.get(written);
            if (!BreachMap.empty(level,p) || !level.setBlock(p,expected(p),BreachMap.FLAGS))
                throw new IllegalStateException("无法放置：" + p.toShortString());
        }
        return written == missing.size();
    }

    @Override public boolean onTick(MinecraftServer server) {
        try {
            if (!GameUtils.isStartingGame || level.getServer() != server) throw new IllegalStateException("启动已取消");
            var data = BreachData.get(level);
            if (++ticks == 1) prepare(data);
            if (ticks > 2400) throw new IllegalStateException("区块加载超时");
            for (var c : chunks) if (level.getChunkSource().getChunkNow(c.x,c.z) == null) return false;
            if (!data.active.isEmpty() && !data.active.equals(zones)) throw new IllegalStateException("场地配置已变更");
            if (builtin && !build(data)) return false;
            new BreachMap(level,zones);
            if (data.active.isEmpty()) data.publish(zones);
            return true;
        } catch (Exception e) {
            cancelled = true;
            release();
            GameUtils.isStartingGame = false;
            GameUtils.clearForcedReadyPlayers();
            Noellesroles.LOGGER.error("爆破地图准备失败",e);
            for (var player : level.players()) {
                player.sendSystemMessage(Component.literal("爆破地图准备失败：" + e.getMessage()));
                ServerPlayNetworking.send(player,new MapDepartCancelPayload());
            }
            return true;
        }
    }
    private void release() {
        for (var c : chunks) level.getChunkSource().removeRegionTicket(TICKET,c,1,id);
    }
    @Override public void onFinished() {
        try { start.run(); } finally { release(); }
    }
}
