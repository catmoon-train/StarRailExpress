package org.agmas.noellesroles.content.effects;

import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.world.level.ChunkPos;

import java.util.Set;
import java.util.function.Consumer;

/**
 * 合并玩家原本的区块追踪视图与梦境漫游视窗区块，供服务端直接向客户端推送远端区块。
 */
public final class TrueDreamChunkTrackingView implements ChunkTrackingView {
    private final ChunkTrackingView delegate;
    private final Set<ChunkPos> extra;

    public TrueDreamChunkTrackingView(ChunkTrackingView delegate, Set<ChunkPos> extra) {
        this.delegate = delegate;
        this.extra = extra;
    }

    public ChunkTrackingView delegate() {
        return this.delegate;
    }

    @Override
    public boolean contains(int x, int z, boolean boundaryOnly) {
        if (this.delegate.contains(x, z, boundaryOnly)) {
            return true;
        }
        return this.extra.contains(new ChunkPos(x, z));
    }

    @Override
    public void forEach(Consumer<ChunkPos> consumer) {
        this.delegate.forEach(consumer);
        for (ChunkPos pos : this.extra) {
            consumer.accept(pos);
        }
    }
}
