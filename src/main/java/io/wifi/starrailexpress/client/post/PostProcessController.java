package io.wifi.starrailexpress.client.post;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.client.SansRenderer;
import io.wifi.starrailexpress.jiangnan.client.JiangnanWorldShaderController;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.client.BlindnessVisionShader;
import org.agmas.noellesroles.client.FlowStateShader;
import org.agmas.noellesroles.client.ImmersiveFilterShader;
import org.agmas.noellesroles.client.MyopiaShader;
import org.agmas.noellesroles.client.OtherworldShader;
import org.agmas.noellesroles.client.TimeStopShader;
import org.agmas.noellesroles.client.fx.ScattererPossessionPost;
import org.joml.Matrix4f;

import java.io.IOException;

/**
 * 统一后处理控制器：事件驱动注册、按需惰性创建共享交换 FBO 与单效果异常熔断。
 */
@Environment(EnvType.CLIENT)
public final class PostProcessController {
    private static final PostProcessPipeline PIPELINE = new PostProcessPipeline();
    private static final Matrix4f SHARED_ORTHO = new Matrix4f();

    private static boolean initialized;
    private static RenderTarget sharedSwapTarget;
    private static PostPass sharedBlitPass;
    private static RenderTarget blitBoundMain;
    private static int sharedWidth;
    private static int sharedHeight;
    private static boolean dispatching;
    private static PostProcessContext activeContext;

    private PostProcessController() {
    }

    public static void initialize() {
        if (initialized) {
            return;
        }
        initialized = true;
        registerBuiltInShaders();

        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(
                new SimpleSynchronousResourceReloadListener() {
                    @Override
                    public ResourceLocation getFabricId() {
                        return SRE.id("unified_post_process");
                    }

                    @Override
                    public void onResourceManagerReload(ResourceManager manager) {
                        Runnable task = PostProcessController::handleReload;
                        if (RenderSystem.isOnRenderThread()) {
                            task.run();
                        } else {
                            RenderSystem.recordRenderCall(task::run);
                        }
                    }
                });

        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> releaseSharedTargets());
    }

    private static void registerBuiltInShaders() {
        // 阶段一：WORLD_DEPTH（手部清深度之前，DepthSampler 保留完整世界与实体深度）
        registerContextual(PostProcessStage.WORLD_DEPTH, 90, SRE.id("jiangnan_world_ink"),
                ctx -> JiangnanWorldShaderController.INSTANCE.renderWorldPass(ctx.partialTick()));
        registerContextual(PostProcessStage.WORLD_DEPTH, 100, SRE.id("art_style_world"),
                ctx -> ImmersiveFilterShader.instance.renderArtStyleWorld(ctx.partialTick()));
        registerContextual(PostProcessStage.WORLD_DEPTH, 200, Noellesroles.id("blindness_vision_world"),
                ctx -> BlindnessVisionShader.INSTANCE.renderPostProcess(ctx.partialTick(), false));
        registerContextual(PostProcessStage.WORLD_DEPTH, 300, Noellesroles.id("myopia"),
                ctx -> MyopiaShader.INSTANCE.renderPostProcess(ctx.partialTick()));

        // 阶段二：AFTER_LEVEL（世界与手持渲染完成后，进入 GUI 绘制之前）
        registerContextual(PostProcessStage.AFTER_LEVEL, 90, SRE.id("jiangnan_hand_ink"),
                ctx -> JiangnanWorldShaderController.INSTANCE.renderHandPass(ctx.partialTick()));
        registerContextual(PostProcessStage.AFTER_LEVEL, 100, SRE.id("art_style_hand"),
                ctx -> ImmersiveFilterShader.instance.renderArtStyleHand(ctx.partialTick()));
        registerContextual(PostProcessStage.AFTER_LEVEL, 200, Noellesroles.id("immersive_filters"),
                ctx -> ImmersiveFilterShader.instance.renderPostProcess(ctx.partialTick()));
        registerContextual(PostProcessStage.AFTER_LEVEL, 300, Noellesroles.id("blindness_vision_hand"),
                ctx -> BlindnessVisionShader.INSTANCE.renderPostProcess(ctx.partialTick(), true));
        registerContextual(PostProcessStage.AFTER_LEVEL, 400, Noellesroles.id("flow_state"),
                ctx -> FlowStateShader.INSTANCE.renderPostProcess(ctx.partialTick()));
        registerContextual(PostProcessStage.AFTER_LEVEL, 500, SRE.id("insanity"),
                ctx -> SansRenderer.instance.renderPostProcess(ctx.partialTick()));
        registerContextual(PostProcessStage.AFTER_LEVEL, 600, Noellesroles.id("time_stop_suite"),
                ctx -> TimeStopShader.instance.renderPostProcess(ctx.partialTick()));
        registerContextual(PostProcessStage.AFTER_LEVEL, 700, Noellesroles.id("otherworld"),
                ctx -> OtherworldShader.instance.renderPostProcess(ctx.partialTick()));
        registerContextual(PostProcessStage.AFTER_LEVEL, 800, Noellesroles.id("scatterer_possession"),
                ctx -> {
                    ScattererPossessionPost.render(ctx.partialTick());
                    return true;
                });
    }

    public static void registerContextual(PostProcessStage stage, int priority, ResourceLocation id,
            ClientPostProcessEvents.RenderCallback callback) {
        PIPELINE.register(stage, priority, id, () -> activeContext != null && callback.onPostProcess(activeContext));
    }

    public static void renderStage(PostProcessStage stage, Minecraft mc, float partialTick) {
        if (mc == null || mc.level == null) {
            return;
        }
        RenderTarget main = mc.getMainRenderTarget();
        if (main == null) {
            return;
        }
        if (!initialized) {
            initialize();
        }
        if (dispatching) {
            return;
        }

        PostProcessContext prevCtx = activeContext;
        activeContext = new PostProcessContext(mc, main, partialTick, stage);
        dispatching = true;
        boolean ranAny = false;
        try {
            ranAny = PIPELINE.dispatch(stage, PostProcessPipeline.EffectRunner::run,
                    (id, err) -> SRE.LOGGER.warn("Post-process effect {} disabled until resource reload", id, err));
            if (stage == PostProcessStage.WORLD_DEPTH) {
                ranAny |= ClientPostProcessEvents.WORLD_DEPTH.invoker().onPostProcess(activeContext);
            } else {
                ranAny |= ClientPostProcessEvents.AFTER_LEVEL.invoker().onPostProcess(activeContext);
            }
        } finally {
            dispatching = false;
            activeContext = prevCtx;
            if (ranAny) {
                // 仅当本阶段确实跑过至少一个后处理通道时才统一恢复 GL 状态
                main.bindWrite(false);
                RenderSystem.enableDepthTest();
                RenderSystem.depthMask(true);
                RenderSystem.defaultBlendFunc();
                RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            }
        }
    }

    public static void resize(int width, int height) {
        if (width <= 0 || height <= 0) {
            return;
        }
        if (sharedSwapTarget != null && (sharedSwapTarget.width != width || sharedSwapTarget.height != height)) {
            sharedSwapTarget.resize(width, height, Minecraft.ON_OSX);
        }
        if (sharedWidth != width || sharedHeight != height) {
            sharedWidth = width;
            sharedHeight = height;
            SHARED_ORTHO.setOrtho(0.0F, (float) width, 0.0F, (float) height, 0.1F, 1000.0F);
            if (sharedBlitPass != null) {
                sharedBlitPass.setOrthoMatrix(SHARED_ORTHO);
            }
        }
        ImmersiveFilterShader.instance.resize(width, height);
        JiangnanWorldShaderController.INSTANCE.resize(width, height);
        BlindnessVisionShader.INSTANCE.resize(width, height);
        MyopiaShader.INSTANCE.resize(width, height);
        FlowStateShader.INSTANCE.resize(width, height);
        SansRenderer.instance.resize(width, height);
        TimeStopShader.instance.resize(width, height);
        OtherworldShader.instance.resize(width, height);
        ClientPostProcessEvents.RESIZE.invoker().onResize(width, height);
    }

    private static void handleReload() {
        releaseSharedTargets();
        ImmersiveFilterShader.instance.clearPostProcessor();
        JiangnanWorldShaderController.INSTANCE.clearPostProcessor();
        BlindnessVisionShader.INSTANCE.clearPostProcessor();
        MyopiaShader.INSTANCE.clearPostProcessor();
        FlowStateShader.INSTANCE.clearPostProcessor();
        SansRenderer.instance.clearPostProcessor();
        TimeStopShader.instance.clearPostProcessor();
        OtherworldShader.instance.reload();
        PIPELINE.resetFailures();
        ClientPostProcessEvents.RELOAD.invoker().onReload();
    }

    public static RenderTarget ensureSharedSwapTarget(RenderTarget main) {
        int w = Math.max(1, main.width);
        int h = Math.max(1, main.height);
        if (sharedSwapTarget == null) {
            sharedSwapTarget = new TextureTarget(w, h, false, Minecraft.ON_OSX);
            sharedSwapTarget.setClearColor(0.0F, 0.0F, 0.0F, 1.0F);
            sharedWidth = w;
            sharedHeight = h;
            SHARED_ORTHO.setOrtho(0.0F, (float) w, 0.0F, (float) h, 0.1F, 1000.0F);
        } else if (sharedSwapTarget.width != w || sharedSwapTarget.height != h) {
            sharedSwapTarget.resize(w, h, Minecraft.ON_OSX);
            sharedWidth = w;
            sharedHeight = h;
            SHARED_ORTHO.setOrtho(0.0F, (float) w, 0.0F, (float) h, 0.1F, 1000.0F);
            if (sharedBlitPass != null) {
                sharedBlitPass.setOrthoMatrix(SHARED_ORTHO);
            }
        }
        return sharedSwapTarget;
    }

    public static void blitSharedSwapToMain(Minecraft mc, RenderTarget main, float partialTicks) throws IOException {
        RenderTarget swap = ensureSharedSwapTarget(main);
        if (sharedBlitPass == null || blitBoundMain != main) {
            if (sharedBlitPass != null) {
                sharedBlitPass.close();
                sharedBlitPass = null;
            }
            sharedBlitPass = new PostPass(mc.getResourceManager(), "blit", swap, main, true);
            blitBoundMain = main;
        }
        SHARED_ORTHO.setOrtho(0.0F, (float) main.width, 0.0F, (float) main.height, 0.1F, 1000.0F);
        sharedBlitPass.setOrthoMatrix(SHARED_ORTHO);
        sharedBlitPass.process(partialTicks);
    }

    public static Matrix4f sharedOrthoMatrix(RenderTarget main) {
        SHARED_ORTHO.setOrtho(0.0F, (float) Math.max(1, main.width), 0.0F, (float) Math.max(1, main.height), 0.1F, 1000.0F);
        return SHARED_ORTHO;
    }

    public static void releaseSharedTargets() {
        if (sharedBlitPass != null) {
            sharedBlitPass.close();
            sharedBlitPass = null;
        }
        blitBoundMain = null;
        if (sharedSwapTarget != null) {
            sharedSwapTarget.destroyBuffers();
            sharedSwapTarget = null;
        }
        sharedWidth = 0;
        sharedHeight = 0;
        JiangnanWorldShaderController.INSTANCE.releaseIrisTargets();
    }
}
