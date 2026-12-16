package org.agmas.noellesroles.game.modes.breach.map;

import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.ServerTaskInfoClasses;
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

/** 独立场地不注册进公共地图仓库。新建只补空格；已发布的旧版需完整验证后才能升级。 */
public final class TerminalStartTask extends ServerTaskInfoClasses.ServerTaskInfo {
    private static final TicketType<UUID> TICKET = TicketType.create("sre_breach_build", Comparator.<UUID>naturalOrder());
    private final UUID id = UUID.randomUUID();
    private final ServerLevel level;
    private final Runnable start;
    private final List<ChunkPos> chunks = new ArrayList<>();
    private final List<BlockPos> missing = new ArrayList<>();
    private List<MapZone> zones, initial;
    private LegacyTerminal upgrade;
    private BlockState[] blocks;
    private BlockPos origin;
    private int ticks, cursor, written;
    private boolean builtin;

    public TerminalStartTask(ServerLevel level, Runnable start) {
        this.level = level;
        this.start = start;
    }

    private void prepare(BreachData data) throws IOException {
        origin = AuroraTerminal.DEFAULT;
        initial = data.active;
        var defaults = AuroraTerminal.zones(origin);
        zones = initial.isEmpty() ? defaults : initial;
        MapZone.validate(level, zones);
        var bounds = zones.getFirst();
        if (initial.isEmpty() && data.draft != null) throw new IOException("请先保存或丢弃爆破地图草稿");
        builtin = zones.equals(defaults);
        if (builtin) blocks = AuroraTerminal.blocks();
        else if (data.draft == null && data.placed.isEmpty()) {
            var source = LegacyTerminal.upgradeFrom(initial);
            if (source != null) {
                MapZone.validate(level, defaults);
                upgrade = new LegacyTerminal(source, defaults);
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
            if (!data.active.equals(initial)) throw new IllegalStateException("场地配置已变更");
            if (upgrade != null) return upgrade.tick(level, data);
            if (initial.isEmpty() && data.draft != null) throw new IllegalStateException("场地配置已变更");
            if (builtin && !build(data)) return false;
            new BreachMap(level,zones);
            if (data.active.isEmpty()) data.publish(zones);
            return true;
        } catch (Exception e) {
            cancelled = true;
            if (upgrade != null) upgrade.rollback(level);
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
