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

package io.wifi.utils.client.betterrender;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.wifi.starrailexpress.compat.WorldTextBatchingSource;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;

import java.util.ArrayList;
import java.util.List;

/**
 * A {@link MultiBufferSource} that routes every glyph into one {@link BufferBuilder}
 * per render type, then uploads each render type through the vanilla
 * {@code RenderType.draw} state setup when {@link #flush()} is called.
 *
 * <p>Reuses a small bounded pool of {@link ByteBufferBuilder} instances across frames
 * (via {@link ByteBufferBuilder#clear()}) to avoid per-frame native {@code memAlloc}/{@code memFree}
 * churn and fragmentation, and guarantees buffer release in {@code finally} blocks.</p>
 */
public class TextBatchingBuffer implements MultiBufferSource {
    private static final int INITIAL_BUFFER_BYTES = 8192;
    private static final int MAX_POOLED_BUFFERS = 4;

    /** 不具备世界合批能力时使用的告示牌文字缓冲，仍在每面告示牌结束时刷新。 */
    public static final TextBatchingBuffer SIGN_TEXT = new TextBatchingBuffer();

    /**
     * Buffer shared by chat text rendering: chat glyphs are batched here during
     * the GUI render and flushed at the very end of the frame (after the open
     * screen renders), keeping the text on top of the chat backdrop and screen.
     */
    public static final TextBatchingBuffer CHAT = new TextBatchingBuffer();

    private final List<Capture> captures = new ArrayList<>(2);
    private final List<ByteBufferBuilder> pool = new ArrayList<>(MAX_POOLED_BUFFERS);
    private RenderType lastType;
    private BufferBuilder lastBuilder;

    /** 优先使用渲染器提供的完整世界合批源；原版等其它来源保留原有回退。 */
    public static MultiBufferSource signTextSource(MultiBufferSource worldSource) {
        return worldSource instanceof WorldTextBatchingSource ? worldSource : SIGN_TEXT;
    }

    @Override
    public VertexConsumer getBuffer(RenderType renderType) {
        if (renderType == lastType) {
            return lastBuilder;
        }
        for (int i = 0; i < captures.size(); i++) {
            Capture capture = captures.get(i);
            if (capture.renderType == renderType) {
                lastType = renderType;
                lastBuilder = capture.builder;
                return lastBuilder;
            }
        }
        ByteBufferBuilder bytes = acquireBuffer();
        Capture capture = new Capture(renderType, bytes);
        captures.add(capture);
        lastType = renderType;
        lastBuilder = capture.builder;
        return lastBuilder;
    }

    /** Draws every captured render type and returns/releases every temporary native buffer. */
    public void flush() {
        if (captures.isEmpty()) {
            lastType = null;
            lastBuilder = null;
            return;
        }
        try {
            for (int i = 0; i < captures.size(); i++) {
                Capture capture = captures.get(i);
                MeshData mesh = null;
                try {
                    mesh = capture.builder.build();
                    if (mesh != null) {
                        capture.renderType.draw(mesh);
                    }
                } finally {
                    if (mesh != null) {
                        mesh.close();
                    }
                    releaseBuffer(capture.bytes);
                }
            }
        } finally {
            captures.clear();
            lastType = null;
            lastBuilder = null;
        }
    }

    private ByteBufferBuilder acquireBuffer() {
        int size = pool.size();
        if (size > 0) {
            return pool.remove(size - 1);
        }
        return new ByteBufferBuilder(INITIAL_BUFFER_BYTES);
    }

    private void releaseBuffer(ByteBufferBuilder bytes) {
        if (pool.size() < MAX_POOLED_BUFFERS) {
            bytes.clear();
            pool.add(bytes);
        } else {
            bytes.close();
        }
    }

    private static final class Capture {
        final RenderType renderType;
        final ByteBufferBuilder bytes;
        final BufferBuilder builder;

        Capture(RenderType renderType, ByteBufferBuilder bytes) {
            this.renderType = renderType;
            this.bytes = bytes;
            this.builder = new BufferBuilder(bytes, renderType.mode(), renderType.format());
        }
    }
}
