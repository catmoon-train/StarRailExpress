package org.agmas.noellesroles.client.motion.fx;

import com.mojang.blaze3d.systems.RenderSystem;
import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.event.client.OnGameFinishedClient;
import io.wifi.starrailexpress.settlement.client.SettlementRenderState;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** 客户端公共特效入口。每个业务持有自己的分组，取消时不清除其他业务的演出。 */
public final class WorldFx {
    @FunctionalInterface public interface Effect {
        /** 原点已减相机，age 单位为刻，progress 为整个效果的归一化进度。只绘制，不推进状态。 */
        void draw(FxMesh mesh, Vec3 origin, double age, double progress);
    }

    private record Cue(WorldFx owner, Integer key, Vec3 origin, Effect effect) {}
    private static final FxTimeline<Cue> LIVE = new FxTimeline<>(96);
    private static ClientLevel world;
    private static long clock;

    public void play(Vec3 origin, int ticks, int priority, Effect effect) {
        play(null, origin, ticks, priority, effect);
    }

    /** 非空键在本分组内互斥，例如同一施法者重新展开场地。 */
    public void play(Integer key, Vec3 origin, int ticks, int priority, Effect effect) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        bind(level);
        if (key != null) LIVE.removeIf(cue -> cue.owner == this && key.equals(cue.key));
        LIVE.add(new Cue(this, key, origin, effect), ticks, priority);
    }

    public void clear() { LIVE.removeIf(cue -> cue.owner == this); }

    public static void register() {
        FxBatch.register();
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            bind(mc.level);
            if (world != null && !mc.isPaused()) { clock++; LIVE.tick(); }
        });
        ClientPlayConnectionEvents.DISCONNECT.register((h,mc) -> bind(null));
        OnGameFinishedClient.EVENT.register(LIVE::clear);
        WorldRenderEvents.AFTER_TRANSLUCENT.register(WorldFx::render);
    }

    private static void bind(ClientLevel level) {
        if (world == level) return;
        LIVE.clear();
        clock = 0;
        world = level;
    }

    public static boolean low() { return Minecraft.getInstance().options.particles().get() != ParticleStatus.ALL; }
    public static int budget() {
        return switch (Minecraft.getInstance().options.particles().get()) {
            case ALL -> 288;
            case DECREASED -> 96;
            case MINIMAL -> 0;
        };
    }
    public static boolean quiet() {
        var o = Minecraft.getInstance().options;
        return o.hideLightningFlash().get() || o.screenEffectScale().get() < .5 || SREClientConfig.screenShakeDisabled();
    }

    private static void render(WorldRenderContext c) {
        if (LIVE.isEmpty() || world != c.world()) return;
        double partial = c.tickCounter().getGameTimeDeltaPartialTick(false);
        Vec3 camera = c.camera().getPosition();
        pass(c, () -> {
            var batch = new FxBatch(clock + partial, low(), quiet(), budget());
            for (var entry : LIVE) {
                Cue cue = entry.value();
                Vec3 at = cue.origin.subtract(camera);
                if (at.lengthSqr() <= 128*128) cue.effect.draw(batch, at, entry.age(partial), entry.progress(partial));
            }
            batch.flush();
        });
    }

    /** 专用场景也能复用同一个世界空间通道。提交必须在回调返回前完成。 */
    public static void pass(WorldRenderContext c, Runnable draw) {
        var projection = new Matrix4f(RenderSystem.getProjectionMatrix());
        var sort = RenderSystem.getVertexSorting();
        try (SettlementRenderState ignored = new SettlementRenderState()) {
            RenderSystem.getModelViewStack().pushMatrix();
            try {
                RenderSystem.getModelViewStack().set(c.positionMatrix());
                RenderSystem.applyModelViewMatrix();
                RenderSystem.setProjectionMatrix(c.projectionMatrix(), sort);
                RenderSystem.enableBlend(); RenderSystem.defaultBlendFunc(); RenderSystem.disableCull();
                RenderSystem.enableDepthTest(); RenderSystem.depthMask(false); RenderSystem.setShaderColor(1,1,1,1);
                draw.run();
            } finally {
                RenderSystem.setProjectionMatrix(projection,sort);
                RenderSystem.getModelViewStack().popMatrix(); RenderSystem.applyModelViewMatrix();
            }
        }
    }
}
