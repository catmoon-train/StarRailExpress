package io.wifi.starrailexpress.jiangnan.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.SREWorldBlackoutComponent;
import io.wifi.starrailexpress.compat.IrisHelper;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.fabricmc.loader.api.FabricLoader;
import org.agmas.noellesroles.client.dream.TrueDreamClient;
import org.agmas.noellesroles.init.ModEffects;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

final class QingxiRedSun {
    private static final Logger LOG = LoggerFactory.getLogger("QingxiRedSun");
    private static final QingxiRedSunComposite PASS = new QingxiRedSunComposite();
    private static ShaderInstance shader; // Minecraft owns the program and closes it on reload.
    private static final boolean EARLY_WORLD_PASS = FabricLoader.getInstance().isModLoaded("livinghorizons");
    private static boolean failed;
    private static String active;

    private QingxiRedSun() {}

    static void register() {
        // The standalone mod already injects into both passes. Leave it sole ownership.
        if (FabricLoader.getInstance().isModLoaded("qingxi_red_sun")) return;
        // Living Horizons 在 LevelRenderer 返回后处理世界光照，随后主目标的深度可能已被清空。
        // 提前在世界绘制结束时合成一次；Iris 光影仍使用独立的无手部深度。
        if (EARLY_WORLD_PASS) {
            WorldRenderEvents.END.register(context -> render(null, 0));
        }
        CoreShaderRegistrationCallback.EVENT.register(ctx -> ctx.register(
                SRE.id("qingxi_red_sun"), DefaultVertexFormat.POSITION,
                loaded -> {
                    release();
                    shader = loaded;
                    failed = false;
                    LOG.info("[QingxiRedSun] shader loaded");
                }));
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(QingxiRedSun::release));
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> release());
    }

    static boolean requested(Minecraft mc) {
        return QingxiRedSunGate.requested(shader != null && !failed,
                mc.player != null && mc.player.hasEffect(ModEffects.QINGXI_RED_SUN));
    }

    private static boolean enabled(Minecraft mc) {
        if (!requested(mc)) return false;
        var level = mc.level;
        var player = mc.player;
        var camera = mc.gameRenderer.getMainCamera();
        if (level == null || player == null || !camera.isInitialized() || camera.getEntity() == null
                || camera.getEntity().level() != level || player.level() != level) return false;
        return QingxiRedSunGate.permits(
                SREWorldBlackoutComponent.KEY.get(level).isBlackoutActive(),
                JiangnanWorldShaderController.hasCompetingEffect(mc, player)
                        || player.hasEffect(ModEffects.FAIRYLAND_FILTER)
                        || player.hasEffect(ModEffects.MONOKUMA_INK_FILTER)
                        || player.hasEffect(ModEffects.TIME_STOP_FILTER)
                        || TrueDreamClient.getDreamShaderWeight() > 0.01f);
    }

    static boolean renderVanillaPost() {
        return !EARLY_WORLD_PASS && render(null, 0);
    }

    static boolean render(Matrix4fc irisProjection, int noHandDepth) {
        if (shader == null || failed) return false;
        boolean iris = irisProjection != null;
        if (iris != IrisHelper.isIrisShaderPackInUse()) return false;
        var mc = Minecraft.getInstance();
        try {
            if (!enabled(mc)) {
                if (active != null) release();
                return false;
            }
            var main = mc.getMainRenderTarget();
            int handDepth = main.getDepthTextureId();
            if (main.width <= 0 || main.height <= 0 || handDepth <= 0 || (iris && noHandDepth <= 0)) {
                if (active != null) release();
                return false;
            }
            var camera = mc.gameRenderer.getMainCamera();
            var pos = camera.getPosition();
            var projection = iris ? irisProjection : RenderSystem.getProjectionMatrix();
            shader.safeGetUniform("InverseProjection").set(new Matrix4f(projection).invert());
            shader.safeGetUniform("InverseView").set(new Matrix4f().rotation(camera.rotation()));
            shader.safeGetUniform("CameraPosition").set((float)pos.x, (float)pos.y, (float)pos.z);
            shader.safeGetUniform("OutSize").set((float)main.width, (float)main.height);
            float tick = mc.getTimer().getGameTimeDeltaPartialTick(true);
            float daylight = (float)Math.max(0, Math.cos(mc.level.getSunAngle(tick)));
            float sunset = (float)Math.max(0, 1 - Math.abs((mc.level.getDayTime() % 24000L + tick) - 12000) / 1700);
            shader.safeGetUniform("Sunset").set(sunset * sunset * (3 - 2 * sunset));
            shader.safeGetUniform("Daylight").set(daylight);
            // Interpolate game ticks, not wall time: pause freezes the 3600-second cycle.
            shader.safeGetUniform("Time").set((mc.level.getGameTime() % 72_000L + tick) / 20f);
            shader.safeGetUniform("IrisPass").set(iris ? 1f : 0f);
            PASS.draw(main, shader, iris ? noHandDepth : handDepth, handDepth, mc.level, pos);
            String route = iris ? "Iris" : "vanilla";
            if (!route.equals(active)) {
                active = route;
                LOG.info("[QingxiRedSun] ACTIVE {} {}x{} worldDepth={} handDepth={} daylight={}", route,
                        main.width, main.height, iris ? noHandDepth : handDepth, handDepth, daylight);
            }
            return true;
        } catch (RuntimeException ex) {
            failed = true;
            release();
            LOG.error("[QingxiRedSun] disabled until shader reload", ex);
            return false;
        }
    }

    static void release() {
        if (active != null) LOG.info("[QingxiRedSun] OFF {}", active);
        active = null;
        PASS.close();
    }
}
