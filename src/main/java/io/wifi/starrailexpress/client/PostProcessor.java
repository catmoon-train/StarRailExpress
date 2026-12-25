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

package io.wifi.starrailexpress.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.client.post.PostProcessController;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PostPass;
import io.wifi.starrailexpress.client.post.ShaderRegistry;
import org.joml.Matrix4f;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;

public class PostProcessor {
    private float m_time;
    private final Matrix4f m_orthoMat = new Matrix4f();
    public final List<PostPassEntry> passEntries = new ArrayList<>();
    private int lastWidth;
    private int lastHeight;

    public PostProcessor() {
    }

    public float getTime() {
        return m_time;
    }

    public PostPassEntry addPassEntry(String in, String out, Function<PostPass, Boolean> inProcessor,
            Function<PostPass, Boolean> outProcessor) {
        PostPassEntry entry = new PostPassEntry(in, out, null, null, inProcessor, outProcessor);
        passEntries.add(entry);
        return entry;
    }

    public PostPassEntry addSinglePassEntry(String in, Function<PostPass, Boolean> inProcessor) {
        return addLazySinglePassEntry(in, null, null, inProcessor);
    }

    public PostPassEntry addLazySinglePassEntry(String in, BooleanSupplier activeCheck,
            Consumer<PostPass> passInitializer, Function<PostPass, Boolean> inProcessor) {
        PostPassEntry entry = new PostPassEntry(in, null, activeCheck, passInitializer, inProcessor, null);
        passEntries.add(entry);
        return entry;
    }

    public void render(float partialTicks) {
        renderAndReport(partialTicks, false, false);
    }

    public void renderAllowCreative(float partialTicks) {
        renderAndReport(partialTicks, true, false);
    }

    public void renderAlways(float partialTicks) {
        renderAndReport(partialTicks, true, true);
    }

    public boolean renderAndReport(float partialTicks) {
        return renderAndReport(partialTicks, false, false);
    }

    public boolean renderAndReportAllowCreative(float partialTicks) {
        return renderAndReport(partialTicks, true, false);
    }

    public boolean renderAndReportAlways(float partialTicks) {
        return renderAndReport(partialTicks, true, true);
    }

    private boolean renderAndReport(float partialTicks, boolean allowCreative, boolean allowSpectator) {

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null
                || (!allowSpectator && mc.player.isSpectator())
                || (!allowCreative && mc.player.isCreative())) {
            return false;
        }

        RenderTarget main = mc.getMainRenderTarget();
        if (main == null || main.width <= 0 || main.height <= 0) {
            return false;
        }
        m_time = mc.player.tickCount + partialTicks;
        boolean ranAny = false;
        for (PostPassEntry entry : passEntries) {
            if (entry.failed) {
                continue;
            }
            try {
                if (entry.activeCheck != null && !entry.activeCheck.getAsBoolean()) continue;
                if (main.width != lastWidth || main.height != lastHeight) resize(main.width, main.height);
                if (!entry.ensureCompiled(mc, main)) continue;
                if (entry.m_inProcessor != null && !entry.m_inProcessor.apply(entry.m_in)) continue;
                if (!entry.useSharedBlit() && entry.m_outProcessor != null && !entry.m_outProcessor.apply(entry.m_out)) continue;
                ShaderRegistry.process(entry.m_in, partialTicks);
                if (entry.useSharedBlit()) {
                    PostProcessController.blitSharedSwapToMain(mc, main, partialTicks);
                } else {
                    ShaderRegistry.process(entry.m_out, partialTicks);
                }
                ranAny = true;
            } catch (Exception e) {
                main.bindWrite(true);
                entry.disable(e);
            }
        }
        return ranAny;
    }

    public void updateOrthoMatrix() {
        Minecraft mc = Minecraft.getInstance();
        RenderTarget main = mc.getMainRenderTarget();
        if (main == null) {
            return;
        }
        m_orthoMat.setOrtho(0.0f, (float) main.width, 0.0f, (float) main.height, .1f, 1000.0f);
        for (PostPassEntry entry : passEntries) {
            if (entry.m_in != null) {
                entry.m_in.setOrthoMatrix(m_orthoMat);
            }
            if (entry.m_out != null) {
                entry.m_out.setOrthoMatrix(m_orthoMat);
            }
        }
    }

    public void resize(int w, int h) {
        if (w <= 0 || h <= 0) {
            return;
        }
        if (lastWidth != w || lastHeight != h) {
            lastWidth = w;
            lastHeight = h;
            // 窗口尺寸变化时释放依赖尺寸的 PostPass，下次激活按新尺寸惰性重建（避免 AuxSize 过期）
            for (PostPassEntry entry : passEntries) {
                if (entry.passInitializer != null) {
                    entry.closePasses();
                }
            }
        }
        updateOrthoMatrix();
    }

    public void close() {
        for (PostPassEntry entry : passEntries) {
            entry.closePasses();
            entry.failed = false;
        }
    }

    public class PostPassEntry {
        private final String inName;
        private final String outName;
        private final BooleanSupplier activeCheck;
        private final Consumer<PostPass> passInitializer;
        private PostPass m_in;
        private PostPass m_out;
        private final Function<PostPass, Boolean> m_inProcessor;
        private final Function<PostPass, Boolean> m_outProcessor;
        private boolean failed;
        private RenderTarget boundMain;

        public PostPassEntry(PostPass in, PostPass out, Function<PostPass, Boolean> inProcessor,
                Function<PostPass, Boolean> outProcessor) {
            this.inName = null;
            this.outName = null;
            this.activeCheck = null;
            this.passInitializer = null;
            this.m_in = in;
            this.m_out = out;
            this.m_inProcessor = inProcessor;
            this.m_outProcessor = outProcessor;
        }

        private PostPassEntry(String inName, String outName, BooleanSupplier activeCheck,
                Consumer<PostPass> passInitializer, Function<PostPass, Boolean> inProcessor,
                Function<PostPass, Boolean> outProcessor) {
            this.inName = inName;
            this.outName = outName;
            this.activeCheck = activeCheck;
            this.passInitializer = passInitializer;
            this.m_inProcessor = inProcessor;
            this.m_outProcessor = outProcessor;
        }

        boolean useSharedBlit() {
            return outName == null || "blit".equals(outName);
        }

        boolean ensureCompiled(Minecraft mc, RenderTarget main) {
            if (failed) {
                return false;
            }
            if (boundMain != null && boundMain != main) closePasses();
            if (m_in != null && (useSharedBlit() || m_out != null)) {
                return true;
            }
            if (inName == null) {
                return false;
            }
            try {
                RenderTarget swap = PostProcessController.ensureSharedSwapTarget(main);
                boundMain = main;
                m_in = ShaderRegistry.createPass(mc, inName, main, swap);
                if (passInitializer != null) {
                    passInitializer.accept(m_in);
                }
                if (!useSharedBlit()) {
                    m_out = ShaderRegistry.createPass(mc, outName, swap, main);
                }
                updateOrtho(main);
                return true;
            } catch (IOException | RuntimeException e) {
                main.bindWrite(true);
                disable(e);
                return false;
            }
        }

        void updateOrtho(RenderTarget main) {
            m_orthoMat.setOrtho(0.0f, (float) main.width, 0.0f, (float) main.height, .1f, 1000.0f);
            if (m_in != null) {
                m_in.setOrthoMatrix(m_orthoMat);
            }
            if (m_out != null) {
                m_out.setOrthoMatrix(m_orthoMat);
            }
        }

        void closePasses() {
            if (m_in != null) {
                boundMain = null;
                m_in.close();
                m_in = null;
            }
            if (m_out != null) {
                m_out.close();
                m_out = null;
            }
        }

        void disable(Exception error) {
            closePasses();
            failed = true;
            SRE.LOGGER.warn("PostPass {} disabled until resource reload", inName, error);
        }

        public PostPass getInPass() {
            return m_in;
        }

        public PostPass getOutPass() {
            return m_out;
        }

        public Function<PostPass, Boolean> getInProcessor() {
            return m_inProcessor;
        }

        public Function<PostPass, Boolean> getOutProcessor() {
            return m_outProcessor;
        }
    }
}
