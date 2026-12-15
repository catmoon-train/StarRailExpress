package io.wifi.starrailexpress.jiangnan.client;

import com.mojang.blaze3d.platform.GlStateManager;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import static org.lwjgl.opengl.GL33C.*;

/** Rolling 8x8 chunk window. Only read loaded client chunks, never request terrain. */
final class QingxiWaterSurface implements AutoCloseable {
    private static final int SIZE = 128;
    private static final float EMPTY = -10000f;
    private final float[] heights = new float[SIZE * SIZE];
    private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
    private ClientLevel world;
    private int texture, originX, originZ, cursor;
    private long tick;

    void bind(ClientLevel level, Vec3 eye, ShaderInstance shader) {
        int x = (int)Math.floor(eye.x), z = (int)Math.floor(eye.z);
        boolean reset = level != world || Math.abs(x - originX - 64) >= 16 || Math.abs(z - originZ - 64) >= 16;
        if (reset) {
            world = level;
            originX = (x & ~15) - 64;
            originZ = (z & ~15) - 64;
            cursor = 0;
        }
        if (texture == 0) texture = GlStateManager._genTexture();
        if (reset || tick != level.getGameTime()) {
            tick = level.getGameTime();
            // Fill the view on entry; subsequently refresh four chunks per tick.
            for (int i = 0; i < (reset ? 64 : 4); i++) {
                scan(cursor & 7, cursor >> 3);
                cursor = (cursor + 1) & 63;
            }
            GlStateManager._bindTexture(texture);
            if (reset) {
                glTexImage2D(GL_TEXTURE_2D, 0, GL_R32F, SIZE, SIZE, 0, GL_RED, GL_FLOAT, heights);
            } else {
                glTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, SIZE, SIZE, GL_RED, GL_FLOAT, heights);
            }
        }
        shader.safeGetUniform("WaterOrigin").set((float)originX, (float)originZ);
        shader.setSampler("WaterSampler", texture);
    }

    private void scan(int cx, int cz) {
        var chunk = world.getChunkSource().getChunkNow((originX >> 4) + cx, (originZ >> 4) + cz);
        for (int dz = 0; dz < 16; dz++) for (int dx = 0; dx < 16; dx++) {
            int u = cx * 16 + dx, v = cz * 16 + dz, index = v * SIZE + u;
            heights[index] = EMPTY;
            if (chunk == null) continue;
            int top = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, dx, dz);
            // Search beneath bridge decks without treating waterlogged stairs as open water.
            for (int y = top; y >= Math.max(world.getMinBuildHeight(), top - 16); y--) {
                pos.set(originX + u, y, originZ + v);
                var state = chunk.getBlockState(pos);
                if (!state.is(Blocks.WATER)) continue;
                if (state.getFluidState().isSource()) heights[index] = y + state.getFluidState().getOwnHeight();
                break;
            }
        }
    }

    @Override public void close() {
        if (texture != 0) GlStateManager._deleteTexture(texture);
        texture = 0;
        world = null;
    }
}
