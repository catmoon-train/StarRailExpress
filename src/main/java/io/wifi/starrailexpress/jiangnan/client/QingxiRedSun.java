package io.wifi.starrailexpress.jiangnan.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.MapVotingComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREWorldBlackoutComponent;
import io.wifi.starrailexpress.compat.IrisHelper;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.server.IntegratedServer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;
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
    private static IntegratedServer owner;
    private static long checkedAt;
    private static boolean marked, failed;
    private static String active;

    private QingxiRedSun() {}

    static void register() {
        // The standalone mod already injects into both passes. Leave it sole ownership.
        if (FabricLoader.getInstance().isModLoaded("qingxi_red_sun")) return;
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

    private static boolean enabled(Minecraft mc) {
        var level = mc.level;
        var player = mc.player;
        var server = mc.getSingleplayerServer();
        var camera = mc.gameRenderer.getMainCamera();
        if (level == null || player == null || server == null || !mc.isLocalServer() || server.isPublished()
                || level.dimension() != Level.OVERWORLD || !camera.isInitialized() || camera.getEntity() == null
                || camera.getEntity().level() != level || player.level() != level) return false;
        long now = System.nanoTime();
        if (owner != server || now - checkedAt >= 500_000_000L) {
            owner = server;
            checkedAt = now;
            marked = QingxiRedSunGate.marked(server.getWorldPath(LevelResource.ROOT));
        }
        if (!marked) return false;
        var pos = camera.getPosition();
        return new QingxiRedSunGate(mc.isLocalServer(), server.isPublished(), level.dimension() == Level.OVERWORLD, marked,
                AreasWorldComponent.KEY.get(level).mapName, MapVotingComponent.KEY.get(level).isVotingActive(),
                SREGameWorldComponent.KEY.get(level).isRunning(), SREWorldBlackoutComponent.KEY.get(level).isBlackoutActive(),
                JiangnanWorldShaderController.hasCompetingEffect(mc, player)
                        || player.hasEffect(ModEffects.FAIRYLAND_FILTER)
                        || player.hasEffect(ModEffects.MONOKUMA_INK_FILTER)
                        || player.hasEffect(ModEffects.TIME_STOP_FILTER)
                        || TrueDreamClient.getDreamShaderWeight() > 0.01f)
                .permits(pos.x, pos.y, pos.z);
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
            shader.safeGetUniform("Daylight").set(daylight);
            // Interpolate game ticks, not wall time: pause freezes the 3600-second cycle.
            shader.safeGetUniform("Time").set((mc.level.getGameTime() % 72_000L + tick) / 20f);
            shader.safeGetUniform("IrisPass").set(iris ? 1f : 0f);
            PASS.draw(main, shader, iris ? noHandDepth : handDepth, handDepth);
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
        owner = null;
        marked = false;
        PASS.close();
    }
}
