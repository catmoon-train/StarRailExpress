package io.wifi.starrailexpress.client.post;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.vertex.VertexFormat;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.client.PostProcessor;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceProvider;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL20;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import static com.mojang.blaze3d.vertex.DefaultVertexFormat.*;

/** 客户端着色器目录。核心程序归原版管理，后处理实例由创建它的效果负责释放。 */
public final class ShaderRegistry {
    private ShaderRegistry() {}

    public enum Core {
        SHADER_PACK_FOG(POSITION), SKYBOX(POSITION_COLOR), IRIS_SKYBOX(POSITION),
        QINGXI_RED_SUN(POSITION), IRIS_JIANGNAN_INK(POSITION), JIANGNAN_SHANSHUI_MESH(POSITION_TEX_COLOR),
        STATION_HOLOGRAM(POSITION_TEX_COLOR), STATION_SKY(POSITION_COLOR),
        SETTLEMENT_PORTRAIT(POSITION_TEX_COLOR), FLASHLIGHT_BEAM(POSITION),
        ANNIVERSARY_SKY(POSITION_TEX_COLOR), ANNIVERSARY_WORLD(POSITION_TEX_COLOR),
        ANNIVERSARY_COMPOSITE(POSITION_TEX_COLOR),
        MOTION_INK("noellesroles", POSITION_TEX_COLOR, "Motion"),
        SHINJUKU_DOMAIN("noellesroles", POSITION_TEX_COLOR, "Boundary", "Surface", "Eye");

        public final ResourceLocation id;
        public final VertexFormat format;
        private final String[] required;
        private Consumer<ShaderInstance> receiver;
        private static boolean installed;

        Core(VertexFormat format) { this("starrailexpress", format); }

        Core(String namespace, VertexFormat format, String... required) {
            this.id = ResourceLocation.fromNamespaceAndPath(namespace, name().toLowerCase(Locale.ROOT));
            this.format = format;
            this.required = required;
        }

        /** 初始化阶段订阅；失败时传入 null，避免继续使用上一轮已释放的程序。 */
        public synchronized void bind(Consumer<ShaderInstance> receiver) {
            if (this.receiver != null) return;
            this.receiver = receiver;
            install();
        }

        private static synchronized void install() {
            if (installed) return;
            installed = true;
            CoreShaderRegistrationCallback.EVENT.register(context -> {
                for (Core entry : values()) {
                    if (entry.receiver == null) continue;
                    try {
                        context.register(entry.id, entry.format, entry::accept);
                    } catch (IOException | RuntimeException failure) {
                        entry.receiver.accept(null);
                        SRE.LOGGER.warn("无法加载核心着色器 {}，跳过此效果", entry.id, failure);
                    }
                }
            });
        }

        private void accept(ShaderInstance program) {
            if (GL20.glGetProgrami(program.getId(), GL20.GL_LINK_STATUS) == 0) {
                SRE.LOGGER.warn("着色器 {} 链接失败：{}", id, GL20.glGetProgramInfoLog(program.getId()));
                receiver.accept(null);
                return;
            }
            for (String uniform : required) {
                if (program.getUniform(uniform) == null) {
                    SRE.LOGGER.warn("着色器 {} 缺少参数 {}", id, uniform);
                    receiver.accept(null);
                    return;
                }
            }
            receiver.accept(program);
        }
    }

    /** 原版 EffectInstance 以 minecraft:shaders/program/ 下的文件名加载。 */
    public enum Program {
        AFTERLIFE, BACKROOMS, BLACK, BLINDNESS_VISION, BLUR, CARTOON_WORLD, CHROMATICAL,
        COMMAND_BLOCK_FINALE, CRAZY, DREAMCORE, FAIRYLAND, FLOW_STATE, GUOFENG_LANDSCAPE,
        INK_WASH, INSANITY, JIANGNAN_INK_SHANSHUI, LANTERN_NOIR, MADE_IN_HEAVEN,
        MIRROR_REUNION, MONOKUMA_INK, MYOPIA, NOSTALGIST_GRAY, OTHERWORLD, TIME_REWIND, TIMESTOP;

        public final String path = name().toLowerCase(Locale.ROOT);
    }

    public enum Chain {
        SETTLEMENT("starrailexpress", "settlement_film", "settlement_"),
        POSSESSION("noellesroles", "scatterer_possession", "scatterer_possession.");

        public final ResourceLocation id;
        private final String prefix;

        Chain(String namespace, String path, String prefix) {
            id = ResourceLocation.fromNamespaceAndPath(namespace, "shaders/post/" + path + ".json");
            this.prefix = "shaders/program/" + prefix;
        }

        public PostChain create(Minecraft mc) throws IOException {
            ResourceProvider resources = key -> mc.getResourceManager().getResource(
                    key.getNamespace().equals("minecraft") && key.getPath().startsWith(prefix)
                            ? ResourceLocation.fromNamespaceAndPath(id.getNamespace(), key.getPath()) : key);
            return new PostChain(mc.getTextureManager(), resources, mc.getMainRenderTarget(), id);
        }
    }

    private static final Map<ResourceLocation, PostProcessor> screens = new LinkedHashMap<>();

    /** 在客户端初始化时登记一次。仅在可见时编译，回调只需填写当前帧参数。 */
    public static synchronized void registerScreen(ResourceLocation id, PostProcessStage stage, int priority,
            String program, boolean depth, BooleanSupplier active, BiConsumer<PostPass, Float> uniforms) {
        if (screens.containsKey(id)) throw new IllegalArgumentException("重复的屏幕效果：" + id);
        PostProcessor processor = new PostProcessor();
        processor.addLazySinglePassEntry(program, active,
                depth ? pass -> bindDepth(pass, Minecraft.getInstance().getMainRenderTarget()) : null,
                pass -> {
                    uniforms.accept(pass, processor.getTime() / 20f);
                    return true;
                });
        PostProcessController.registerContextual(stage, priority, id, context ->
                (!depth || context.mainTarget().getDepthTextureId() > 0)
                        && processor.renderAndReportAlways(context.partialTick()));
        screens.put(id, processor);
    }

    static void resizeScreens(int width, int height) {
        for (PostProcessor processor : screens.values()) processor.resize(width, height);
    }

    static void releaseScreens() {
        for (PostProcessor processor : screens.values()) processor.close();
    }

    public static PostPass createPass(Minecraft mc, String program, RenderTarget input, RenderTarget output) throws IOException {
        PostPass pass = new PostPass(mc.getResourceManager(), program, input, output, true);
        int handle = pass.getEffect().getId();
        if (GL20.glGetProgrami(handle, GL20.GL_LINK_STATUS) == 0) {
            String reason = GL20.glGetProgramInfoLog(handle);
            pass.close();
            throw new IOException(program + " 链接失败：" + reason);
        }
        return pass;
    }

    /** 深度纹理由主目标持有，动态获取其句柄，不修改原版或光影包的纹理参数。 */
    public static void bindDepth(PostPass pass, RenderTarget source) {
        pass.addAuxAsset("DepthSampler", source::getDepthTextureId, source.width, source.height);
    }

    /** 风格通道共用约定。允许资源包优化掉未使用的参数。 */
    public static void styleUniforms(PostPass pass, float weight, float seconds, boolean hand, Matrix4f inverse) {
        var effect = pass.getEffect();
        effect.safeGetUniform("Strength").set(Math.clamp(weight, 0f, 1f));
        effect.safeGetUniform("Time").set(seconds);
        effect.safeGetUniform("HandPass").set(hand ? 1f : 0f);
        effect.safeGetUniform("ProjectionInv").set(inverse);
    }

    /** 原版 process 会重写 Time；将效果准备好的时间作为实参传回，而不是每 tick 重复的插值。 */
    public static void process(PostPass pass, float partialTick) {
        var time = pass.getEffect().getUniform("Time");
        pass.process(time == null ? partialTick : time.getFloatBuffer().get(0));
    }
}
