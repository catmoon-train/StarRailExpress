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
        BioStrainFx.register();
        CustomParticleHandlers.register(BiohazardIntroService.FX_CLAW_ARC, (level, origin, ticks, params) -> {
            if (params.length != 3) return;
            var color = params[2] > 0 ? new Vector3f(1F, 0.30F, 0.15F) : new Vector3f(0.66F, 0.93F, 0.30F);
            var dust = new DustParticleOptions(color, 0.85F);
            for (int i = -8; i <= 8; i++) {
                Vec3 dir = Vec3.directionFromRotation(params[1] + i, params[0] + i * 6.25F);
                Vec3 point = origin.add(dir.scale(1.45D));
                level.addParticle(dust, point.x, point.y, point.z, 0, -0.02D, 0);
            }
        });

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
            float t = params.length == 0 ? 0F : Mth.clamp(params[0], 0F, 1F);
            var shell = new DustParticleOptions(new Vector3f(0.95F - t * 0.55F, 0.08F + t * 0.85F, 0.28F), 1.25F);
            for (int i = 0; i < 16; i++) {
                double h = (i % 8) / 7.0;
                double a = t * Math.PI * 6 + h * Math.PI + (i / 8) * Math.PI;
                double radius = (0.55 + Math.sin(h * Math.PI) * 0.4) * (1 - 0.5 * t);
                double x = Math.cos(a), z = Math.sin(a);
                level.addParticle(t >= 1 ? ParticleTypes.CRIT : shell, origin.x + x * radius,
                        origin.y + 0.08 + h * 1.9, origin.z + z * radius,
                        t >= 1 ? x * 0.5 : 0, 0.035, t >= 1 ? z * 0.5 : 0);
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
                double dist = level.random.nextDouble() * (params.length > 0 ? Math.min(3.2D, params[0]) : 3.2D);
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

        CustomParticleHandlers.register(BiohazardIntroService.FX_EXECUTION_FINISHER, (level, origin, durationTicks, params) -> {
            boolean permExec = params.length > 0 && params[0] >= 0.5F;
            DustParticleOptions crimson = new DustParticleOptions(new Vector3f(0.98F, 0.14F, 0.26F), 2.1F);
            if (permExec) {
                DustParticleOptions cyan = new DustParticleOptions(new Vector3f(0.22F, 0.94F, 0.82F), 1.8F);
                for (int i = -8; i <= 8; i++) {
                    double t = i * 0.14D;
                    level.addParticle(crimson, origin.x + t, origin.y + t * 0.7D, origin.z - t * 0.45D, 0.0D, 0.02D, 0.0D);
                    level.addParticle(cyan, origin.x - t, origin.y + t * 0.7D, origin.z + t * 0.45D, 0.0D, 0.02D, 0.0D);
                }
                for (int i = 0; i < 24; i++) {
                    double ang = (Math.PI * 2.0D * i) / 24.0D;
                    double spd = 0.18D + level.random.nextDouble() * 0.18D;
                    level.addParticle(ParticleTypes.CRIT, origin.x, origin.y, origin.z,
                            Math.cos(ang) * spd, 0.12D + level.random.nextDouble() * 0.14D, Math.sin(ang) * spd);
                    if (i < 16) {
                        level.addParticle(ParticleTypes.SOUL_FIRE_FLAME, origin.x, origin.y, origin.z,
                                Math.cos(ang) * 0.14D, 0.08D + level.random.nextDouble() * 0.12D, Math.sin(ang) * 0.14D);
                        level.addParticle(ParticleTypes.ELECTRIC_SPARK, origin.x, origin.y + 0.15D, origin.z,
                                Math.cos(ang) * 0.24D, 0.04D, Math.sin(ang) * 0.24D);
                    }
                }
            } else {
                for (int i = 0; i < 20; i++) {
                    double ang = level.random.nextDouble() * Math.PI * 2.0D;
                    double spd = 0.08D + level.random.nextDouble() * 0.14D;
                    level.addParticle(crimson, origin.x, origin.y, origin.z,
                            Math.cos(ang) * spd, 0.06D + level.random.nextDouble() * 0.10D, Math.sin(ang) * spd);
                    if (i < 10) {
                        level.addParticle(ParticleTypes.LARGE_SMOKE, origin.x, origin.y, origin.z,
                                Math.cos(ang) * 0.06D, 0.05D, Math.sin(ang) * 0.06D);
                    }
                }
            }
        });

        WorldRenderEvents.AFTER_TRANSLUCENT.register(BiohazardWorldFxRenderer::renderWorldFx);
    }

    private static void renderWorldFx(WorldRenderContext ctx) {
        if (!BiohazardClientState.isActive()
                && BiohazardClientState.tracers().isEmpty()
                && BiohazardClientState.shells().isEmpty()) {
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

        // 先提交不透明箱体，再获取光效缓冲，避免切换渲染层后复用已结束的缓冲。
        for (var zone : BiohazardClientState.zoneMarkers()) {
            boolean airdrop = zone.kind() == BiohazardPayloads.ZoneEntry.KIND_AIRDROP;
            if (!airdrop && zone.kind() != BiohazardPayloads.ZoneEntry.KIND_SUPPLY_CACHE) continue;
            if (camPos.distanceToSqr(zone.x(), zone.y(), zone.z()) > 48 * 48) continue;
            var pos = net.minecraft.core.BlockPos.containing(zone.x(), zone.y(), zone.z());
            if (!mc.level.hasChunkAt(pos)) continue;
            int light = net.minecraft.client.renderer.LevelRenderer.getLightColor(mc.level, pos);
            ps.pushPose();
            ps.translate(zone.x() - camPos.x, zone.y() - camPos.y, zone.z() - camPos.z);
            if (airdrop) ps.scale(1.25F, 1.45F, 1.25F);
            BioGun3DRenderer.drawSupplyCase(ps, consumers, light, airdrop);
            ps.popPose();
        }

        VertexConsumer glowVc = consumers.getBuffer(RenderType.lightning());
        ps.pushPose();
        ps.translate(-camPos.x, -camPos.y, -camPos.z);
        Matrix4f mat = ps.last().pose();

        // 1) 区域与危机信标（双层旋转环 + 悬空棱晶全息标）
        float spin = (now % 4000L) / 4000.0F * (float) (Math.PI * 2.0D);
        float bob = Mth.sin((now % 2000L) * Mth.TWO_PI / 2000.0F) * 0.085F;
        for (BiohazardPayloads.ZoneEntry z : BiohazardClientState.zoneMarkers()) {
            switch (z.kind()) {
                case BiohazardPayloads.ZoneEntry.KIND_AIRDROP -> {
                    drawBeacon(glowVc, mat, z.x(), z.y() + 0.92F, z.z(), 0.09F, 5.0F, 90, 210, 255, 85);
                    drawArcRing(glowVc, mat, z.x(), z.y() + 0.04F, z.z(), z.radius(), spin, 90, 220, 255, 175);
                    drawDiamondHolo(glowVc, mat, z.x(), z.y() + 1.43F + bob, z.z(), 0.18F, spin, 110, 235, 255, 220);
                }
                case BiohazardPayloads.ZoneEntry.KIND_SPORE -> {
                    drawBeacon(glowVc, mat, z.x(), z.y(), z.z(), 0.34F, 12.0F, 225, 55, 85, 145);
                    drawArcRing(glowVc, mat, z.x(), z.y() + 0.04F, z.z(), z.radius(), -spin, 240, 70, 105, 180);
                    drawDiamondHolo(glowVc, mat, z.x(), z.y() + 1.85F + bob, z.z(), 0.28F, -spin, 245, 85, 120, 220);
                }
                case BiohazardPayloads.ZoneEntry.KIND_TOXIC_WARN ->
                        drawRing(glowVc, mat, z.x(), z.y() + 0.12F, z.z(), z.radius(), 255, 200, 50, 160);
                case BiohazardPayloads.ZoneEntry.KIND_TOXIC_ACTIVE ->
                        drawRing(glowVc, mat, z.x(), z.y() + 0.15F, z.z(), z.radius(), 110, 245, 75, 195);
                case BiohazardPayloads.ZoneEntry.KIND_SUPPLY_CACHE -> {
                    drawArcRing(glowVc, mat, z.x(), z.y() + 0.04F, z.z(), z.radius(), spin, 245, 215, 95, 155);
                    drawDiamondHolo(glowVc, mat, z.x(), z.y() + 1.02F + bob, z.z(), 0.14F, spin, 250, 225, 115, 215);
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

        // 3) 抛出黄铜弹壳粒子（含地面单次弹跳与翻滚姿态）
        for (BiohazardClientState.ShellFx sh : BiohazardClientState.shells()) {
            float sec = (now - sh.spawnMs) / 1000.0F;
            double x = sh.origin.x + sh.vel.x * sec * 8.0D;
            double z = sh.origin.z + sh.vel.z * sec * 8.0D;
            double y = sh.origin.y + sh.vel.y * sec * 8.0D - 4.9D * sec * sec;
            if (y < sh.floorY) {
                double drop = sh.floorY - y;
                y = sh.floorY + Math.min(0.28D, drop * 0.36D);
            }
            float ang = sh.spinPhase + sec * 18.0F;
            double dx = Math.cos(ang) * 0.038D;
            double dy = Math.sin(ang) * 0.032D;
            double dz = Math.sin(ang * 0.7F) * 0.024D;
            Vec3 p = new Vec3(x, y, z);
            int alpha = Math.max(30, Math.round(220.0F * (1.0F - Math.min(1.0F, sec / 0.8F))));
            drawRibbonSegment(glowVc, mat, p, p.add(dx, dy, dz), 0.018F, 240, 195, 80, alpha);
        }
        ps.popPose();

        // 4) 3D 飘字伤害数字与距离路标
        Font font = mc.font;
        for (BiohazardPayloads.ZoneEntry z : BiohazardClientState.zoneMarkers()) {
            String key = switch (z.kind()) {
                case BiohazardPayloads.ZoneEntry.KIND_AIRDROP -> "biohazard.zone.airdrop";
                case BiohazardPayloads.ZoneEntry.KIND_SPORE -> "biohazard.zone.spore";
                case BiohazardPayloads.ZoneEntry.KIND_SUPPLY_CACHE -> "biohazard.zone.supply";
                case BiohazardPayloads.ZoneEntry.KIND_TOXIC_WARN, BiohazardPayloads.ZoneEntry.KIND_TOXIC_ACTIVE -> "biohazard.zone.toxic";
                default -> null;
            };
            if (key == null) continue;
            Vec3 origin = mc.player == null ? camPos : mc.player.position();
            double dist = Math.sqrt(origin.distanceToSqr(z.x(), z.y(), z.z()));
            if (dist > 48.0D || dist < 1.5D) continue;
            int col = switch (z.kind()) {
                case BiohazardPayloads.ZoneEntry.KIND_AIRDROP -> 0xFF66E3FF;
                case BiohazardPayloads.ZoneEntry.KIND_SPORE -> 0xFFFF5E7E;
                case BiohazardPayloads.ZoneEntry.KIND_SUPPLY_CACHE -> 0xFFFFD166;
                default -> 0xFF8CE99A;
            };
            float yOff = switch (z.kind()) {
                case BiohazardPayloads.ZoneEntry.KIND_SUPPLY_CACHE -> 1.45F;
                case BiohazardPayloads.ZoneEntry.KIND_AIRDROP -> 1.95F;
                default -> 2.55F;
            };
            ps.pushPose();
            ps.translate(z.x() - camPos.x, z.y() + yOff - camPos.y, z.z() - camPos.z);
            ps.mulPose(ctx.camera().rotation());
            float s = (float) (-0.020D * Math.max(1.0D, dist * 0.085D));
            ps.scale(s, s, s);
            Component lbl = Component.translatable(key, Math.round(dist));
            font.drawInBatch(lbl, -font.width(lbl) / 2.0F, 0.0F, col, true, ps.last().pose(), consumers,
                    Font.DisplayMode.SEE_THROUGH, 0x55000000, 0x00F000F0);
            ps.popPose();
        }

        for (BiohazardClientState.DamagePopup dp : BiohazardClientState.popups()) {
            float u = (float) (now - dp.spawnMs) / 900.0F;
            if (u < 0.0F || u > 1.0F) continue;
            boolean hs = (dp.flags & BiohazardPayloads.BioHitFeedbackS2CPayload.FLAG_HEADSHOT) != 0;
            boolean sb = (dp.flags & BiohazardPayloads.BioHitFeedbackS2CPayload.FLAG_SHIELD_BREAK) != 0;
            boolean perm = (dp.flags & BiohazardPayloads.BioHitFeedbackS2CPayload.FLAG_PERM_KILL) != 0;
            boolean claw = (dp.flags & BiohazardPayloads.BioHitFeedbackS2CPayload.FLAG_CLAW) != 0;
            boolean melee = (dp.flags & BiohazardPayloads.BioHitFeedbackS2CPayload.FLAG_MELEE) != 0;
            int col = perm ? 0xFFFF4D6D : hs ? 0xFFFFD166 : sb ? 0xFF38E8C6
                    : claw ? 0xFFB7F765 : melee ? 0xFF87CBFF : 0xFFFFFFFF;
            int alpha = Math.max(20, (int) (255 * (1.0F - u * u)));
            int argb = (alpha << 24) | (col & 0xFFFFFF);

            ps.pushPose();
            ps.translate(dp.pos.x + dp.vx * u - camPos.x,
                    dp.pos.y + u * 0.72D - u * u * 0.16D - camPos.y,
                    dp.pos.z + dp.vz * u - camPos.z);
            ps.mulPose(ctx.camera().rotation());
            float scale = perm ? -0.040F : (hs ? -0.036F : -0.026F);
            scale *= 1.0F + 0.24F * Math.max(0F, 1F - u * 6F);
            ps.scale(scale, scale, scale);
            String prefix = perm ? "⚔ -" : (hs ? "CRIT " : "-");
            Component text = Component.literal(prefix + dp.damage);
            float tw = -font.width(text) / 2.0F;
            font.drawInBatch(text, tw, 0.0F, argb, true, ps.last().pose(), consumers,
                    Font.DisplayMode.SEE_THROUGH, 0, 0x00F000F0);
            ps.popPose();
        }
    }

    private static void drawArcRing(VertexConsumer vc, Matrix4f m, float cx, float cy, float cz,
                                    float radius, float phaseOffset, int r, int g, int b, int a) {
        int segs = 24;
        float w = 0.07F;
        for (int i = 0; i < segs; i += 2) {
            double a0 = phaseOffset + Math.PI * 2.0D * i / segs;
            double a1 = phaseOffset + Math.PI * 2.0D * (i + 1) / segs;
            float x0 = cx + (float) Math.cos(a0) * radius;
            float z0 = cz + (float) Math.sin(a0) * radius;
            float x1 = cx + (float) Math.cos(a1) * radius;
            float z1 = cz + (float) Math.sin(a1) * radius;
            drawQuad(vc, m, x0, cy, z0, x1, cy, z1, x1, cy + w, z1, x0, cy + w, z0, r, g, b, a);
        }
    }

    private static void drawDiamondHolo(VertexConsumer vc, Matrix4f m, float cx, float cy, float cz,
                                        float size, float spin, int r, int g, int b, int a) {
        float c = (float) Math.cos(spin) * size;
        float s = (float) Math.sin(spin) * size;
        float top = cy + size * 1.35F;
        float bot = cy - size * 1.35F;
        drawQuad(vc, m, cx + c, cy, cz + s, cx - s, cy, cz + c, cx, top, cz, cx, top, cz, r, g, b, a);
        drawQuad(vc, m, cx - s, cy, cz + c, cx - c, cy, cz - s, cx, top, cz, cx, top, cz, r, g, b, a);
        drawQuad(vc, m, cx - c, cy, cz - s, cx + s, cy, cz - c, cx, bot, cz, cx, bot, cz, r, g, b, a);
        drawQuad(vc, m, cx + s, cy, cz - c, cx + c, cy, cz + s, cx, bot, cz, cx, bot, cz, r, g, b, a);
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
