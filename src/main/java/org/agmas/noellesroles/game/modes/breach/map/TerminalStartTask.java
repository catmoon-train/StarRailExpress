package org.agmas.noellesroles.game.modes.breach.map;

import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.ServerTaskInfoClasses;
import io.wifi.starrailexpress.network.MapDepartCancelPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import org.agmas.noellesroles.Noellesroles;

import java.io.IOException;
import java.util.*;

/** 独立场地不注册进公共地图仓库。仅首次安装和已验证的原版迁移可写方块，不修补已发布的场地。 */
public final class TerminalStartTask extends ServerTaskInfoClasses.ServerTaskInfo {
    private static final TicketType<UUID> TICKET = TicketType.create("sre_breach_build", Comparator.<UUID>naturalOrder());
    private final UUID id = UUID.randomUUID();
    private final ServerLevel level;
    private final Runnable start;
    private final List<ChunkPos> chunks = new ArrayList<>();
    private List<MapZone> initial;
    private LegacyTerminal installation;
    private int ticks;

    public TerminalStartTask(ServerLevel level, Runnable start) {
        this.level = level;
        this.start = start;
    }

    private void prepare(BreachData data) throws IOException {
        initial = data.active;
        if (initial.isEmpty() && !data.canInstall()) throw new IOException("请先检查爆破地图配置、草稿或光幕记录");
        var zones = initial.isEmpty() ? AuroraTerminal.zones(AuroraTerminal.DEFAULT) : initial;
        MapZone.validate(level, zones);
        var bounds = zones.getFirst();
        if (initial.isEmpty()) {
            installation = new LegacyTerminal(null, zones);
        } else if (data.canInstall()) {
            var source = LegacyTerminal.upgradeFrom(initial);
            // 新图只增加高度；维度容不下新钟楼时仍保留旧场地。
            if (source != null && !level.isOutsideBuildHeight(bounds.min().above(AuroraTerminal.HEIGHT-1))) {
                var target = AuroraTerminal.zones(AuroraTerminal.DEFAULT);
                MapZone.validate(level, target);
                installation = new LegacyTerminal(source, target);
            }
        }
        ChunkPos.rangeClosed(new ChunkPos(bounds.min()), new ChunkPos(bounds.max())).forEach(c -> {
            level.getChunkSource().addRegionTicket(TICKET, c, 1, id);
            chunks.add(c);
        });
    }

    @Override public boolean onTick(MinecraftServer server) {
        try {
            if (!GameUtils.isStartingGame || level.getServer() != server) throw new IllegalStateException("启动已取消");
            var data = BreachData.get(level);
            if (++ticks == 1) prepare(data);
            if (ticks > 2400) throw new IllegalStateException("区块加载超时");
            for (var c : chunks) if (level.getChunkSource().getChunkNow(c.x,c.z) == null) return false;
            if (!data.active.equals(initial)) throw new IllegalStateException("场地配置已变更");
            if (installation != null) return installation.tick(level, data);
            new BreachMap(level, initial);
            return true;
        } catch (Exception e) {
            cancelled = true;
            if (installation != null) installation.rollback(level);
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
