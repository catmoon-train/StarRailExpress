package io.wifi.starrailexpress.jiangnan.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.renderer.ShaderInstance;
import org.lwjgl.system.MemoryStack;
import java.nio.ByteBuffer;
import static org.lwjgl.opengl.GL33C.*;

/** Color-only draw target: neither depth texture is ever attached while sampled. */
final class QingxiRedSunComposite implements AutoCloseable {
    private final QingxiWaterSurface water = new QingxiWaterSurface();
    private int fbo, copy, sampler, vao, vbo, width, height;

    private void prepare(int w, int h) {
        if (fbo == 0) {
            fbo = glGenFramebuffers();
            copy = GlStateManager._genTexture();
            sampler = glGenSamplers();
            glSamplerParameteri(sampler, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
            glSamplerParameteri(sampler, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
            glSamplerParameteri(sampler, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
            glSamplerParameteri(sampler, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
            glSamplerParameteri(sampler, GL_TEXTURE_COMPARE_MODE, GL_NONE);
            vao = glGenVertexArrays();
            vbo = glGenBuffers();
            glBindVertexArray(vao);
            glBindBuffer(GL_ARRAY_BUFFER, vbo);
            glBufferData(GL_ARRAY_BUFFER, new float[]{-1,-1,0, 1,-1,0, -1,1,0, 1,1,0}, GL_STATIC_DRAW);
            glVertexAttribPointer(0, 3, GL_FLOAT, false, 12, 0L);
            glEnableVertexAttribArray(0);
        }
        RenderSystem.activeTexture(GL_TEXTURE0);
        GlStateManager._bindTexture(copy);
        if (w != width || h != height) {
            glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, w, h, 0, GL_RGBA, GL_UNSIGNED_BYTE, (ByteBuffer)null);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
            width = w;
            height = h;
        }
    }

    void draw(RenderTarget main, ShaderInstance shader, int worldDepth, int handDepth,
              net.minecraft.client.multiplayer.ClientLevel level, net.minecraft.world.phys.Vec3 eye) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var mask = stack.malloc(4);
            glGetBooleanv(GL_COLOR_WRITEMASK, mask);
            var viewport = stack.mallocInt(4);
            glGetIntegerv(GL_VIEWPORT, viewport);
            int read = glGetInteger(GL_READ_FRAMEBUFFER_BINDING), draw = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
            int program = glGetInteger(GL_CURRENT_PROGRAM), unit = glGetInteger(GL_ACTIVE_TEXTURE);
            int array = glGetInteger(GL_VERTEX_ARRAY_BINDING), buffer = glGetInteger(GL_ARRAY_BUFFER_BINDING);
            boolean blend = glIsEnabled(GL_BLEND), cull = glIsEnabled(GL_CULL_FACE);
            boolean depth = glIsEnabled(GL_DEPTH_TEST), scissor = glIsEnabled(GL_SCISSOR_TEST);
            var textures = stack.mallocInt(4);
            var samplers = stack.mallocInt(4);
            for (int i = 0; i < 4; i++) {
                RenderSystem.activeTexture(GL_TEXTURE0 + i);
                textures.put(i, glGetInteger(GL_TEXTURE_BINDING_2D));
                samplers.put(i, glGetInteger(GL_SAMPLER_BINDING));
            }
            try {
                prepare(main.width, main.height);
                glBindFramebuffer(GL_READ_FRAMEBUFFER, main.frameBufferId);
                glCopyTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, 0, 0, width, height);
                glBindFramebuffer(GL_FRAMEBUFFER, fbo);
                glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, main.getColorTextureId(), 0);
                if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE)
                    throw new IllegalStateException("Color framebuffer incomplete");
                glViewport(0, 0, main.viewWidth, main.viewHeight);
                glDisable(GL_SCISSOR_TEST);
                glDisable(GL_DEPTH_TEST);
                glDisable(GL_BLEND);
                glDisable(GL_CULL_FACE);
                glColorMask(true, true, true, false);
                glBindSampler(0, 0);
                glBindSampler(1, sampler);
                glBindSampler(2, sampler);
                glBindSampler(3, sampler);
                RenderSystem.activeTexture(GL_TEXTURE3);
                water.bind(level, eye, shader);
                shader.setSampler("DiffuseSampler", copy);
                shader.setSampler("DepthSampler", worldDepth);
                shader.setSampler("HandDepthSampler", handDepth);
                try {
                    shader.apply();
                    glBindVertexArray(vao);
                    glDrawArrays(GL_TRIANGLE_STRIP, 0, 4);
                } finally {
                    shader.clear();
                }
            } finally {
                glBindVertexArray(array);
                glBindBuffer(GL_ARRAY_BUFFER, buffer);
                glUseProgram(program);
                for (int i = 0; i < 4; i++) {
                    RenderSystem.activeTexture(GL_TEXTURE0 + i);
                    GlStateManager._bindTexture(textures.get(i));
                    glBindSampler(i, samplers.get(i));
                }
                RenderSystem.activeTexture(unit);
                if (blend) glEnable(GL_BLEND);
                if (cull) glEnable(GL_CULL_FACE);
                if (depth) glEnable(GL_DEPTH_TEST);
                if (scissor) glEnable(GL_SCISSOR_TEST);
                glColorMask(mask.get(0)!=0, mask.get(1)!=0, mask.get(2)!=0, mask.get(3)!=0);
                glViewport(viewport.get(0), viewport.get(1), viewport.get(2), viewport.get(3));
                glBindFramebuffer(GL_READ_FRAMEBUFFER, read);
                glBindFramebuffer(GL_DRAW_FRAMEBUFFER, draw);
            }
        }
    }

    @Override public void close() {
        water.close();
        if (fbo == 0) return;
        glDeleteFramebuffers(fbo);
        GlStateManager._deleteTexture(copy);
        glDeleteSamplers(sampler);
        glDeleteVertexArrays(vao);
        glDeleteBuffers(vbo);
        fbo = copy = sampler = vao = vbo = width = height = 0;
    }
}
