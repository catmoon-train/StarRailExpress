package org.agmas.noellesroles.game.modes.biohazard.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.wifi.starrailexpress.client.particle.CustomParticleHandlers;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.modes.biohazard.cinematic.BiohazardIntroService;
import org.agmas.noellesroles.game.modes.biohazard.network.BiohazardPayloads;
import org.joml.Matrix4f;
import org.joml.Vector3f;

@Environment(EnvType.CLIENT)
public final class BiohazardWorldFxRenderer {
    private static boolean registered = false;

    private BiohazardWorldFxRenderer() {}

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;

        CustomParticleHandlers.register(BiohazardIntroService.FX_OUTBREAK_PILLAR, (level, origin, durationTicks, params) -> {
            DustParticleOptions red = new DustParticleOptions(new Vector3f(0.95F, 0.14F, 0.22F), 1.8F);
            for (int i = 0; i < 48; i++) {
                double ang = (Math.PI * 2.0D * i) / 24.0D;
                double y = (i / 48.0D) * 5.2D;
                level.addParticle(red, origin.x + Math.cos(ang) * 1.1D, origin.y + y, origin.z + Math.sin(ang) * 1.1D, 0, 0.04D, 0);
            }
        });

        CustomParticleHandlers.register(BiohazardIntroService.FX_HUNTER_WAVE, (level, origin, durationTicks, params) -> {
            double rad = params.length > 0 ? params[0] : 3.0D;
            DustParticleOptions cyan = new DustParticleOptions(new Vector3f(0.22F, 0.92F, 0.78F), 1.6F);
            for (int i = 0; i < 40; i++) {
                double ang = Math.PI * 2.0D * i / 40.0D;
                level.addParticle(cyan, origin.x + Math.cos(ang) * rad, origin.y + 0.3D, origin.z + Math.sin(ang) * rad, 0, 0.08D, 0);
            }
        });

        CustomParticleHandlers.register(BiohazardIntroService.FX_STASIS_RING, (level, origin, durationTicks, params) -> {
            double rad = params.length > 0 ? params[0] : 5.0D;
            DustParticleOptions gold = new DustParticleOptions(new Vector3f(1.0F, 0.78F, 0.18F), 1.5F);
            for (int i = 0; i < 48; i++) {
                double ang = Math.PI * 2.0D * i / 48.0D;
                level.addParticle(gold, origin.x + Math.cos(ang) * rad, origin.y + 0.2D, origin.z + Math.sin(ang) * rad, 0, 0.02D, 0);
            }
        });

        CustomParticleHandlers.register(BiohazardIntroService.FX_COCOON_HELIX, (level, origin, durationTicks, params) -> {
            DustParticleOptions crimson = new DustParticleOptions(new Vector3f(0.85F, 0.08F, 0.25F), 1.4F);
            double phase = (System.currentTimeMillis() % 1000L) * 0.00628D;
            for (int i = 0; i < 8; i++) {
                double ang = phase + i * (Math.PI / 4.0D);
                level.addParticle(crimson, origin.x + Math.cos(ang) * 0.75D, origin.y + 0.2D + i * 0.22D,
                        origin.z + Math.sin(ang) * 0.75D, 0, 0.02D, 0);
            }
        });

        CustomParticleHandlers.register(BiohazardIntroService.FX_SHOCK_WAVE, (level, origin, durationTicks, params) -> {
            double rad = params.length > 0 ? params[0] : 4.5D;
            for (int i = 0; i < 36; i++) {
                double ang = Math.PI * 2.0D * i / 36.0D;
                level.addParticle(ParticleTypes.ELECTRIC_SPARK, origin.x + Math.cos(ang) * rad * 0.6D,
                        origin.y + 0.35D, origin.z + Math.sin(ang) * rad * 0.6D,
                        Math.cos(ang) * 0.25D, 0.05D, Math.sin(ang) * 0.25D);
            }
        });

        CustomParticleHandlers.register(BiohazardIntroService.FX_ACID_SPLASH, (level, origin, durationTicks, params) -> {
            DustParticleOptions acid = new DustParticleOptions(new Vector3f(0.45F, 0.96F, 0.32F), 1.7F);
            for (int i = 0; i < 32; i++) {
                double ang = level.random.nextDouble() * Math.PI * 2.0D;
                double dist = level.random.nextDouble() * 3.2D;
                level.addParticle(acid, origin.x + Math.cos(ang) * dist, origin.y + 0.25D, origin.z + Math.sin(ang) * dist, 0, 0.06D, 0);
            }
        });

        CustomParticleHandlers.register(BiohazardIntroService.FX_PLASMA_ARC, (level, origin, durationTicks, params) -> {
            DustParticleOptions cyan = new DustParticleOptions(new Vector3f(0.20F, 0.88F, 1.0F), 1.5F);
            for (int i = 0; i < 24; i++) {
                double ang = Math.PI * 2.0D * i / 24.0D;
                level.addParticle(cyan, origin.x + Math.cos(ang) * 1.4D, origin.y + 0.5D, origin.z + Math.sin(ang) * 1.4D,
                        Math.cos(ang) * 0.14D, 0.04D, Math.sin(ang) * 0.14D);
            }
        });

        CustomParticleHandlers.register(BiohazardIntroService.FX_FROST_BURST, (level, origin, durationTicks, params) -> {
            for (int i = 0; i < 18; i++) {
                double ang = level.random.nextDouble() * Math.PI * 2.0D;
                level.addParticle(ParticleTypes.SNOWFLAKE, origin.x, origin.y + 0.4D, origin.z,
                        Math.cos(ang) * 0.14D, 0.08D, Math.sin(ang) * 0.14D);
            }
        });

        CustomParticleHandlers.register(BiohazardIntroService.FX_SONIC_SCREECH, (level, origin, durationTicks, params) -> {
            double rad = params.length > 0 ? params[0] : 5.0D;
            DustParticleOptions violet = new DustParticleOptions(new Vector3f(0.85F, 0.25F, 0.95F), 1.8F);
            for (int i = 0; i < 48; i++) {
                double ang = Math.PI * 2.0D * i / 48.0D;
                level.addParticle(violet, origin.x + Math.cos(ang) * rad * 0.7D, origin.y + 0.8D, origin.z + Math.sin(ang) * rad * 0.7D,
                        Math.cos(ang) * 0.16D, 0.02D, Math.sin(ang) * 0.16D);
            }
        });

        WorldRenderEvents.AFTER_TRANSLUCENT.register(BiohazardWorldFxRenderer::renderWorldFx);
    }

    private static void renderWorldFx(WorldRenderContext ctx) {
        if (!BiohazardClientState.isActive()) {
            return;
        }
        BiohazardClientState.tickPrune();
        Minecraft mc = Minecraft.getInstance();
        PoseStack ps = ctx.matrixStack();
        MultiBufferSource consumers = ctx.consumers();
        if (ps == null || consumers == null || mc.level == null) {
            return;
        }
        Vec3 camPos = ctx.camera().getPosition();
        long now = System.currentTimeMillis();

        VertexConsumer glowVc = consumers.getBuffer(RenderType.lightning());
        ps.pushPose();
        ps.translate(-camPos.x, -camPos.y, -camPos.z);
        Matrix4f mat = ps.last().pose();

        // 1) 区域与危机信标（补给箱/孢子巢/毒雾圈）
        for (BiohazardPayloads.ZoneEntry z : BiohazardClientState.zoneMarkers()) {
            switch (z.kind()) {
                case BiohazardPayloads.ZoneEntry.KIND_AIRDROP ->
                        drawBeacon(glowVc, mat, z.x(), z.y(), z.z(), 0.28F, 12.0F, 90, 210, 255, 130);
                case BiohazardPayloads.ZoneEntry.KIND_SPORE ->
                        drawBeacon(glowVc, mat, z.x(), z.y(), z.z(), 0.34F, 12.0F, 225, 55, 85, 145);
                case BiohazardPayloads.ZoneEntry.KIND_TOXIC_WARN ->
                        drawRing(glowVc, mat, z.x(), z.y() + 0.12F, z.z(), z.radius(), 255, 200, 50, 160);
                case BiohazardPayloads.ZoneEntry.KIND_TOXIC_ACTIVE ->
                        drawRing(glowVc, mat, z.x(), z.y() + 0.15F, z.z(), z.radius(), 110, 245, 75, 195);
                case BiohazardPayloads.ZoneEntry.KIND_SUPPLY_CACHE -> {
                    drawRing(glowVc, mat, z.x(), z.y() + 0.14F, z.z(), 1.35F, 78, 225, 185, 195);
                    drawBeacon(glowVc, mat, z.x(), z.y(), z.z(), 0.16F, 3.6F, 245, 215, 95, 145);
                }
                default -> {}
            }
        }

        // 2) 子弹发光弹道条（MAIN_TARGET 安全加色光条）
        for (BiohazardClientState.TracerFx tr : BiohazardClientState.tracers()) {
            float age = (float) (now - tr.spawnMs) / (float) tr.lifeMs;
            float fade = Math.max(0.0F, 1.0F - age);
            boolean plasma = tr.hitKind == BiohazardPayloads.BioGunShotFxS2CPayload.HIT_PLASMA;
            boolean rail = tr.hitKind == BiohazardPayloads.BioGunShotFxS2CPayload.HIT_RAIL;
            int r = (plasma || rail) ? 75 : 255;
            int g = plasma ? 225 : (rail ? 245 : (tr.hitKind == BiohazardPayloads.BioGunShotFxS2CPayload.HIT_HEADSHOT ? 120 : 215));
            int b = (plasma || rail) ? 255 : (tr.hitKind == BiohazardPayloads.BioGunShotFxS2CPayload.HIT_SHIELD ? 240 : 120);
            float thick = rail ? 0.042F : (plasma ? 0.032F : 0.022F);
            drawRibbonSegment(glowVc, mat, tr.start, tr.end, thick * fade, r, g, b, (int) (195 * fade));
        }

        // 3) 抛出黄铜弹壳粒子
        for (BiohazardClientState.ShellFx sh : BiohazardClientState.shells()) {
            float sec = (now - sh.spawnMs) / 1000.0F;
            Vec3 p = sh.origin.add(sh.vel.scale(sec * 8.0D)).add(0.0D, -4.9D * sec * sec, 0.0D);
            drawRibbonSegment(glowVc, mat, p, p.add(0.04D, 0.04D, 0.0D), 0.018F, 235, 190, 75, 210);
        }
        ps.popPose();

        // 4) 3D 飘字伤害数字（爆头金红 / 破盾青色 / 常规白字）
        Font font = mc.font;
        for (BiohazardClientState.DamagePopup dp : BiohazardClientState.popups()) {
            float u = (float) (now - dp.spawnMs) / 900.0F;
            if (u < 0.0F || u > 1.0F) continue;
            boolean hs = (dp.flags & BiohazardPayloads.BioHitFeedbackS2CPayload.FLAG_HEADSHOT) != 0;
            boolean sb = (dp.flags & BiohazardPayloads.BioHitFeedbackS2CPayload.FLAG_SHIELD_BREAK) != 0;
            int col = hs ? 0xFFFFD166 : (sb ? 0xFF38E8C6 : 0xFFFFFFFF);
            int alpha = Math.max(20, (int) (255 * (1.0F - u * u)));
            int argb = (alpha << 24) | (col & 0xFFFFFF);

            ps.pushPose();
            ps.translate(dp.pos.x - camPos.x, dp.pos.y + u * 0.65D - camPos.y, dp.pos.z - camPos.z);
            ps.mulPose(ctx.camera().rotation());
            float scale = hs ? -0.036F : -0.026F;
            ps.scale(scale, scale, scale);
            Component text = Component.literal((hs ? "CRIT " : "-") + dp.damage);
            float tw = -font.width(text) / 2.0F;
            font.drawInBatch(text, tw, 0.0F, argb, true, ps.last().pose(), consumers,
                    Font.DisplayMode.SEE_THROUGH, 0, 0x00F000F0);
            ps.popPose();
        }
    }

    private static void drawBeacon(VertexConsumer vc, Matrix4f m, float x, float y, float z,
                                   float rHalf, float height, int r, int g, int b, int a) {
        drawQuad(vc, m, x - rHalf, y, z - rHalf, x + rHalf, y, z + rHalf, x + rHalf, y + height, z + rHalf, x - rHalf, y + height, z - rHalf, r, g, b, a);
        drawQuad(vc, m, x - rHalf, y, z + rHalf, x + rHalf, y, z - rHalf, x + rHalf, y + height, z - rHalf, x - rHalf, y + height, z + rHalf, r, g, b, a);
    }

    private static void drawRing(VertexConsumer vc, Matrix4f m, float cx, float cy, float cz,
                                 float radius, int r, int g, int b, int a) {
        int segs = 36;
        float w = 0.08F;
        for (int i = 0; i < segs; i++) {
            double a0 = Math.PI * 2.0D * i / segs;
            double a1 = Math.PI * 2.0D * (i + 1) / segs;
            float x0 = cx + (float) Math.cos(a0) * radius;
            float z0 = cz + (float) Math.sin(a0) * radius;
            float x1 = cx + (float) Math.cos(a1) * radius;
            float z1 = cz + (float) Math.sin(a1) * radius;
            drawQuad(vc, m, x0, cy, z0, x1, cy, z1, x1, cy + w, z1, x0, cy + w, z0, r, g, b, a);
        }
    }

    private static void drawRibbonSegment(VertexConsumer vc, Matrix4f m, Vec3 aPos, Vec3 bPos,
                                          float halfW, int r, int g, int b, int a) {
        float x1 = (float) aPos.x;
        float y1 = (float) aPos.y;
        float z1 = (float) aPos.z;
        float x2 = (float) bPos.x;
        float y2 = (float) bPos.y;
        float z2 = (float) bPos.z;
        drawQuad(vc, m, x1, y1 - halfW, z1, x2, y2 - halfW, z2, x2, y2 + halfW, z2, x1, y1 + halfW, z1, r, g, b, a);
        drawQuad(vc, m, x1 - halfW, y1, z1, x2 - halfW, y2, z2, x2 + halfW, y2, z2, x1 + halfW, y1, z1, r, g, b, a);
    }

    private static void drawQuad(VertexConsumer vc, Matrix4f m,
                                 float x1, float y1, float z1,
                                 float x2, float y2, float z2,
                                 float x3, float y3, float z3,
                                 float x4, float y4, float z4,
                                 int r, int g, int b, int a) {
        vc.addVertex(m, x1, y1, z1).setColor(r, g, b, a);
        vc.addVertex(m, x2, y2, z2).setColor(r, g, b, a);
        vc.addVertex(m, x3, y3, z3).setColor(r, g, b, a);
        vc.addVertex(m, x4, y4, z4).setColor(r, g, b, a);
    }
}
