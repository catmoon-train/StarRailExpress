package io.wifi.starrailexpress.skybox;

import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;

import io.wifi.starrailexpress.api.AreasSettings;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.station.client.StationShaders;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;

/**
 * 地图天空盒渲染器。
 *
 * <p>把一张 2:1 等距柱状投影全景贴图贴到以摄像机为中心的球面内侧，取代原版天空
 * （原版的太阳、月亮、星星都会因为画在球面之前而被遮住）。
 *
 * <p>是否启用、启用哪一种，都由地图配置 {@link AreasSettings#skyboxEnabled} 与
 * {@link AreasSettings#skyboxType} 决定；这里每帧现读，不缓存设置对象。
 */
public final class SkyboxRenderer {

    /** 球面细分数：经向（水平）与纬向（垂直）。 */
    private static final int LON_SEGMENTS = 48;
    private static final int LAT_SEGMENTS = 24;

    private SkyboxRenderer() {
    }

    /**
     * 当前是否应当绘制天空盒。
     *
     * <p>三个条件都要满足：
     * <ol>
     * <li>游戏已经开始（{@code gameStatus == ACTIVE}）：准备区、大厅、选图、结算阶段都保持原版天空；</li>
     * <li>地图配置里启用了天空盒；</li>
     * <li>对应 Shader 已经就绪：Iris 光影包开启时自定义 Shader 不可用，
     * 此时按「没有天空盒」处理，避免出现半黑的天空。</li>
     * </ol>
     */
    public static boolean isActive() {
        if (!isGameStarted()) {
            return false;
        }
        SkyboxType type = currentType();
        return type != null && shaderFor(type) != null;
    }

    /**
     * 游戏是否已经开始。
     *
     * <p>用 CCA 里同步到客户端的 {@code gameStatus} 判定（与服务端
     * {@code GameUtils.isGameStarted} 的时机基本一致），这样多人服务器上也能用。
     */
    private static boolean isGameStarted() {
        var game = SREClient.gameComponent;
        return game != null && game.getGameStatus() == SREGameWorldComponent.GameStatus.ACTIVE;
    }

    /** 按类型取对应 Shader；程序化型复用主城的星空 Shader。 */
    @Nullable
    private static ShaderInstance shaderFor(SkyboxType type) {
        return type.isProcedural() ? StationShaders.getSkyShader() : SkyboxShaders.getSkyboxShader();
    }

    /**
     * 渲染当前地图的天空盒。
     *
     * @param modelView   当前视图矩阵（LevelRenderer 传入）
     * @param projection  当前投影矩阵
     * @param camera      当前摄像机
     * @param partialTick 客户端插值 tick
     * @return true 表示天空盒已接管天空，调用方应当取消原版天空渲染
     */
    public static boolean render(Matrix4f modelView, Matrix4f projection, Camera camera, float partialTick) {
        SkyboxType type = currentType();
        if (type == null) {
            return false;
        }
        boolean procedural = type.isProcedural();
        ShaderInstance shader = shaderFor(type);
        ResourceLocation texture = type.getTextureLocation();
        if (shader == null || (!procedural && texture == null)) {
            return false;
        }

        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        // 球面必须整个落在远裁剪面之内，否则会被裁掉；留 10% 余量。
        float far = mc.gameRenderer.getDepthFar();
        float radius = Math.max(1.0F, far * 0.9F);

        RenderSystem.getModelViewStack().pushMatrix();
        // 只取视图矩阵的旋转部分（去掉平移），顶点改用「相对摄像机」的坐标：
        // 顶点数值只有几十，float 精度绰绰有余，不会因世界坐标过大而抖动。
        Matrix4f rotOnly = new Matrix4f(modelView);
        rotOnly.m03(0.0F);
        rotOnly.m13(0.0F);
        rotOnly.m23(0.0F);
        RenderSystem.getModelViewStack().identity().mul(rotOnly);
        RenderSystem.applyModelViewMatrix();
        // 与原版一致：透视投影 + 按到原点距离排序
        RenderSystem.setProjectionMatrix(projection, VertexSorting.DISTANCE_TO_ORIGIN);
        // 与原版天空一致：只写颜色不写深度，深度测试保持开启。
        // 这样无论天空在地形之前还是之后绘制，被地形遮挡的部分都会正确显示地形。
        RenderSystem.depthMask(false);
        RenderSystem.enableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.disableBlend();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        SkyboxType.Style style = type.getStyle();
        if (!procedural) {
            RenderSystem.setShaderTexture(0, texture);
            if (style.nearest()) {
                // 像素画内容用最近邻放大：保留硬边，比线性插值清晰。
                // 只改放大过滤，缩小仍走线性，避免远处出现摩尔纹。
                RenderSystem.activeTexture(GL13.GL_TEXTURE0);
                RenderSystem.texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
            }
        }
        RenderSystem.setShader(() -> shader);
        try {
            if (procedural) {
                // 主城的深空银河：全强度常亮，不做「靠近才淡入」的判定
                float time = level == null ? 0.0F : (level.getGameTime() + partialTick) * 0.05F;
                shader.safeGetUniform("Time").set(time);
                shader.safeGetUniform("Intensity").set(1.0F);
                // 顶点就是「以摄像机为中心的球面点」，station_sky 取 normalize(Position) 当作方向，
                // 所以星场天然固定在世界方向上，不会跟着视线一起转。
                BufferBuilder buf = Tesselator.getInstance()
                        .begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
                buildSphere(buf, radius, false);
                BufferUploader.drawWithShader(buf.buildOrThrow());
            } else {
                // 画质增强：锐化 + 程序化星点 + 辉光。
                // 贴图被压到 1024x512 后在屏幕上要放大近 6 倍，光靠插值必然糊；
                // 这三项在 shader 里把丢失的边缘与高频细节补回来，不增加任何体积。
                float time = level == null ? 0.0F : (level.getGameTime() + partialTick) * 0.05F;
                shader.safeGetUniform("Time").set(time);
                shader.safeGetUniform("SreTexel")
                        .set(1.0F / SkyboxType.TEXTURE_WIDTH, 1.0F / SkyboxType.TEXTURE_HEIGHT);
                shader.safeGetUniform("SreSharpen").set(style.sharpen());
                shader.safeGetUniform("SreStars").set(style.stars());
                shader.safeGetUniform("SreGlow").set(style.glow());
                BufferBuilder buf = Tesselator.getInstance()
                        .begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
                buildSphere(buf, radius, true);
                BufferUploader.drawWithShader(buf.buildOrThrow());
            }
        } finally {
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            RenderSystem.getModelViewStack().popMatrix();
            RenderSystem.applyModelViewMatrix();
        }
        return true;
    }

    /**
     * 读取当前地图配置里指定的天空盒类型。
     *
     * @return null 表示未启用天空盒（或类型为空），此时应保留原版天空
     */
    @Nullable
    private static SkyboxType currentType() {
        var comp = SREClient.areaComponent;
        if (comp == null || comp.areasSettings == null) {
            return null;
        }
        AreasSettings settings = comp.areasSettings;
        if (!settings.skyboxEnabled) {
            return null;
        }
        SkyboxType type = settings.skyboxType;
        return type == null || type == SkyboxType.NONE ? null : type;
    }

    /**
     * 生成球面网格。
     *
     * <p>UV 采用 equirect 映射：u 沿经向、v 从天顶（贴图顶部）到天底（贴图底部）。
     * u 允许超出 [0,1]，靠纹理的 REPEAT 绕回，因此经度接缝处不会出现横向拉伸。
     *
     * <p>方向约定：北（-Z）对应 u=0.5，向东（+X）递增，
     * 于是屏幕从左到右与 u 同向，贴图不会左右镜像。
     *
     * <p>顶点是「以摄像机为中心」的球面点（不含摄像机世界坐标）：
     * 视图矩阵已经去掉了平移，只保留旋转，所以顶点数值很小、float 精度足够。
     *
     * @param withUv true 输出 {@code POSITION_TEX} 与 equirect UV；false 输出
     *               {@code POSITION_COLOR}，供主城星空 Shader 按方向程序化生成
     */
    private static void buildSphere(BufferBuilder buf, float radius, boolean withUv) {
        for (int i = 0; i < LAT_SEGMENTS; i++) {
            double theta0 = Math.PI * (0.5 - (i + 0.5) / LAT_SEGMENTS);
            double theta1 = Math.PI * (0.5 - (i + 1.5) / LAT_SEGMENTS);
            float v0 = (i + 0.5F) / LAT_SEGMENTS;
            float v1 = (i + 1.5F) / LAT_SEGMENTS;
            float sinT0 = (float) Math.sin(theta0);
            float cosT0 = (float) Math.cos(theta0);
            float sinT1 = (float) Math.sin(theta1);
            float cosT1 = (float) Math.cos(theta1);

            for (int j = 0; j < LON_SEGMENTS; j++) {
                double phi0 = 2.0 * Math.PI * j / LON_SEGMENTS;
                double phi1 = 2.0 * Math.PI * (j + 1) / LON_SEGMENTS;
                float u0 = 0.5F + (float) j / LON_SEGMENTS;
                float u1 = 0.5F + (float) (j + 1) / LON_SEGMENTS;

                float x00 = (float) Math.sin(phi0) * cosT0;
                float z00 = (float) -Math.cos(phi0) * cosT0;
                float x10 = (float) Math.sin(phi1) * cosT0;
                float z10 = (float) -Math.cos(phi1) * cosT0;
                float x11 = (float) Math.sin(phi1) * cosT1;
                float z11 = (float) -Math.cos(phi1) * cosT1;
                float x01 = (float) Math.sin(phi0) * cosT1;
                float z01 = (float) -Math.cos(phi0) * cosT1;

                if (withUv) {
                    buf.addVertex(x00 * radius, sinT0 * radius, z00 * radius).setUv(u0, v0);
                    buf.addVertex(x10 * radius, sinT0 * radius, z10 * radius).setUv(u1, v0);
                    buf.addVertex(x11 * radius, sinT1 * radius, z11 * radius).setUv(u1, v1);
                    buf.addVertex(x01 * radius, sinT1 * radius, z01 * radius).setUv(u0, v1);
                } else {
                    buf.addVertex(x00 * radius, sinT0 * radius, z00 * radius).setColor(1.0F, 1.0F, 1.0F, 1.0F);
                    buf.addVertex(x10 * radius, sinT0 * radius, z10 * radius).setColor(1.0F, 1.0F, 1.0F, 1.0F);
                    buf.addVertex(x11 * radius, sinT1 * radius, z11 * radius).setColor(1.0F, 1.0F, 1.0F, 1.0F);
                    buf.addVertex(x01 * radius, sinT1 * radius, z01 * radius).setColor(1.0F, 1.0F, 1.0F, 1.0F);
                }
            }
        }
    }
}
