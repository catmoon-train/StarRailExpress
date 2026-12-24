package org.agmas.noellesroles.game.roles.shinjuku.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.compat.IrisHelper;
import io.wifi.starrailexpress.settlement.client.SettlementRenderState;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.roles.shinjuku.DomainClashRules;
import org.agmas.noellesroles.game.roles.shinjuku.ShinjukuNet;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

import java.io.IOException;

import static org.agmas.noellesroles.game.roles.shinjuku.client.DomainMesh.clamp;
import static org.agmas.noellesroles.game.roles.shinjuku.client.DomainMesh.smooth;

/** 结界只存在于参战者的世界渲染中。局部 +X 指向五条，所有距离以领域半径为单位。 */
public final class ShinjukuDomainRenderer {
    private static ShaderInstance shader;
    private static int phase, packetTime, weakSide;
    private static double lastFrame, sampleTick, originTick, lastCut, movement, stress, brokenCut;
    private static boolean crushed;

    private ShinjukuDomainRenderer() {}

    public static void register() {
        CoreShaderRegistrationCallback.EVENT.register(registry -> {
            shader = null;
            try {
                registry.register(ResourceLocation.fromNamespaceAndPath("noellesroles", "shinjuku_domain"),
                        DefaultVertexFormat.POSITION_TEX_COLOR, program -> {
                            if (GL20.glGetProgrami(program.getId(), GL20.GL_LINK_STATUS) != 0
                                    && program.getUniform("Boundary") != null
                                    && program.getUniform("Surface") != null && program.getUniform("Eye") != null) {
                                shader = program;
                            } else {
                                SRE.LOGGER.warn("新宿领域着色器链接失败，使用原版材质通道");
                            }
                        });
            } catch (IOException | RuntimeException ex) {
                SRE.LOGGER.warn("新宿领域着色器加载失败，使用原版材质通道", ex);
            }
        });
        WorldRenderEvents.BEFORE_ENTITIES.register(ShinjukuDomainRenderer::render);
    }

    record Frame(Vec3 eye, double time, double cut, double motion, double opening, double collapse,
                 int weak, double stress, double brokenCut, double shatter, boolean low, boolean quiet) {
        double alpha() { return opening * (1 - smooth(collapse * 1.4)); }
    }

    private static Frame animate(ShinjukuNet.State s, double now, Vec3 eye) {
        if (phase == 0 || s.time() < packetTime || now < lastFrame - 1) {
            originTick = now - s.time();
            sampleTick = Math.floor(now);
            lastFrame = now;
            movement = stress = 0;
            weakSide = phase = 0;
            crushed = false;
        }
        if (s.time() != packetTime || phase != s.phase()) sampleTick = Math.floor(now);
        double dt = Math.max(0, now - lastFrame);
        double partial = Math.min(3, Math.max(0, now - sampleTick));
        double age = (s.phase() == DomainClashRules.CLASH ? DomainClashRules.CLASH_TICKS
                : s.phase() == DomainClashRules.SURE ? DomainClashRules.SURE_TICKS : DomainClashRules.BURN_TICKS)
                - s.remaining() + partial;
        double cut = s.phase() == 3 ? (s.owner() == 1 ? 1 : -1) : DomainClashRules.chord(s.share());
        if (phase != s.phase()) {
            crushed = phase == 2 && s.phase() == 3;
            brokenCut = lastCut;
            movement = 0;
        } else if (s.phase() == 2) {
            movement *= Math.exp(-dt * .19);
            if (cut != lastCut) movement = Math.copySign(Math.min(1, .38 + Math.abs(cut - lastCut) * 9), cut - lastCut);
        }
        // 只回放受压一侧的破片和裂纹，不平滑权威分界，也不延长实际压制时间。
        if (s.phase() == 2 && s.pressure() > 0 && (s.share() <= .2 || s.share() >= .8)) {
            weakSide = s.share() < .5 ? -1 : 1;
            stress = clamp((s.pressure() + partial) / 40);
        } else {
            stress = s.phase() == 2 ? Math.max(0, stress - dt / 9) : 0;
        }
        phase = s.phase();
        lastFrame = now;
        packetTime = s.time();
        lastCut = cut;
        return new Frame(eye, now - originTick, cut, movement, crushed || phase == 4 ? 1 : smooth(age / 5),
                phase == 4 ? clamp(age / 16) : 0, weakSide, stress, brokenCut, crushed ? clamp(age / 13) : 1,
                ShinjukuClient.lowFx(), ShinjukuClient.reduceFlash());
    }

    private static void render(WorldRenderContext context) {
        ShinjukuNet.State state = ShinjukuClient.scene();
        if (state == null || state.phase() < 2 || state.phase() > 4 || (state.phase() == 4 && state.remaining() <= 84)) {
            phase = 0;
            return;
        }
        Vec3 axis = state.axis();
        double radius = state.radius();
        Vec3 offset = state.center().subtract(context.camera().getPosition());
        if (!(radius > 0) || offset.lengthSqr() > (radius + 12) * (radius + 12)) return;
        // 先以双精度做世界坐标相减；地表略抬高，避免和真实路面争深度。
        Vec3 eye = new Vec3(-offset.x * axis.x - offset.z * axis.z, -offset.y - .012,
                offset.x * axis.z - offset.z * axis.x).scale(1 / radius);
        double now = (double) context.world().getGameTime() + context.tickCounter().getGameTimeDeltaPartialTick(false);
        Frame f = animate(state, now, eye);
        if (f.collapse() >= 1 || f.opening() <= 0) return;
        Matrix4f view = new Matrix4f(context.positionMatrix())
                .translate((float) offset.x, (float) (offset.y + .012), (float) offset.z)
                .rotateY((float) -Math.atan2(axis.z, axis.x)).scale((float) radius);
        Matrix4f projection = RenderSystem.getProjectionMatrix();
        var sorting = RenderSystem.getVertexSorting();
        try (SettlementRenderState ignored = new SettlementRenderState()) {
            RenderSystem.getModelViewStack().pushMatrix().set(view);
            try {
                RenderSystem.applyModelViewMatrix();
                RenderSystem.setProjectionMatrix(context.projectionMatrix(), sorting);
                RenderSystem.setShaderColor(1, 1, 1, 1);
                RenderSystem.enableDepthTest();
                RenderSystem.depthFunc(GL11.GL_LEQUAL);
                RenderSystem.enableBlend();
                RenderSystem.defaultBlendFunc();
                // 内向面剔除让第三人称镜头越过外壳时仍能看到场内。仅地面和穹顶写深度。
                RenderSystem.enableCull();
                RenderSystem.depthMask(true);
                DomainSurface.draw(f, f.low() || IrisHelper.isIrisShaderPackInUse() ? null : shader);
                RenderSystem.disableCull();
                RenderSystem.depthMask(false);
                DomainMesh mesh = new DomainMesh();
                DomainInterior.draw(mesh, f);
                DomainFracture.draw(mesh, f);
                mesh.flush();
            } finally {
                RenderSystem.setProjectionMatrix(projection, sorting);
                RenderSystem.getModelViewStack().popMatrix();
                RenderSystem.applyModelViewMatrix();
            }
        }
    }
}
