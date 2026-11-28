package org.agmas.noellesroles.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.utils.client.betterrender.FakeGuiGraphics;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.packet.HimFxS2CPacket;
import org.agmas.noellesroles.role.ModRoles;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * 新版 Him（白瞳神明 / 虚空雷霆）客户端双层 3D 几何 + 粒子 + HUD 全屏压迫特效引擎。
 *
 * <p>双层渲染架构：
 * <ul>
 *   <li>底层 {@link RenderType#debugQuads()}（标准 Alpha 混合）：呈现真正漆黑虚空、暗黑人形分身、
 *       深红黑陨石内核与压暗天空的漆黑穹顶天幕，不会被蓝天冲淡成粉色。</li>
 *   <li>表层 {@link RenderType#lightning()}（加色发光混合）：呈现刺眼纯白双瞳、锯齿折线闪电、
 *       旋转神明法阵、炽热猩红火环与通天处决雷柱。</li>
 * </ul>
 */
@Environment(EnvType.CLIENT)
public final class HimClientFx {
    private static final DustParticleOptions WHITE_DUST = new DustParticleOptions(new Vector3f(0.95F, 0.98F, 1.0F), 1.4F);
    private static final DustParticleOptions VOID_DUST = new DustParticleOptions(new Vector3f(0.06F, 0.03F, 0.12F), 1.6F);
    private static final DustParticleOptions CRIMSON_DUST = new DustParticleOptions(new Vector3f(0.95F, 0.08F, 0.10F), 1.8F);
    private static final DustParticleOptions CYAN_DUST = new DustParticleOptions(new Vector3f(0.60F, 0.90F, 1.0F), 1.25F);

    private static final List<BlinkFx> BLINKS = new ArrayList<>();
    private static final List<CloneFx> CLONES = new ArrayList<>();
    private static final List<SpearFx> SPEARS = new ArrayList<>();
    private static final List<MeteorFx> METEORS = new ArrayList<>();
    private static final List<DomainFx> DOMAINS = new ArrayList<>();
    private static final List<BoltFx> BOLTS = new ArrayList<>();
    private static final List<ExecutionFx> EXECUTIONS = new ArrayList<>();
    private static final Map<Integer, MarkFx> MARKS = new HashMap<>();
    private static final Map<UUID, EyeTrail> EYE_TRAILS = new HashMap<>();

    private static ClientLevel trackedLevel;
    private static float localPressure;
    private static float flashAlpha;
    private static int flashColor = 0xFFFFFF;
    private static int heartbeatCooldown;

    private HimClientFx() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(HimFxS2CPacket.ID,
                (packet, context) -> context.client().execute(() -> handlePacket(packet)));
        ClientTickEvents.END_CLIENT_TICK.register(HimClientFx::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clearAll());
        io.wifi.starrailexpress.event.AllowItemShowInHand.EVENT.register((player, stack, mainHand) -> {
            if (player != null && player.isInvisible() && player.level() != null
                    && SREGameWorldComponent.KEY.get(player.level()).isRole(player, ModRoles.HIM)) {
                return net.minecraft.world.item.ItemStack.EMPTY;
            }
            return null;
        });
    }

    public static void clearAll() {
        BLINKS.clear();
        CLONES.clear();
        SPEARS.clear();
        METEORS.clear();
        DOMAINS.clear();
        BOLTS.clear();
        EXECUTIONS.clear();
        MARKS.clear();
        EYE_TRAILS.clear();
        localPressure = 0.0F;
        flashAlpha = 0.0F;
        heartbeatCooldown = 0;
    }

    private static void handlePacket(HimFxS2CPacket p) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }
        Vec3 p1 = new Vec3(p.x1(), p.y1(), p.z1());
        Vec3 p2 = new Vec3(p.x2(), p.y2(), p.z2());

        switch (p.kind()) {
            case HimFxS2CPacket.CLEAR_ALL -> clearAll();
            case HimFxS2CPacket.VOID_BLINK -> {
                BLINKS.add(new BlinkFx(p1, p2, p.param1(), 18, level.random.nextLong()));
                CLONES.add(new CloneFx(p1, p.param1(), Math.max(20, p.durationTicks()), p.entityId(),
                        level.random.nextLong()));
                spawnBlinkParticles(level, p1, p2);
                triggerNearShake(mc, p2, 14.0D, 8, 1, 0.25F, 0xD8F2FF);
            }
            case HimFxS2CPacket.SPEAR_VOLLEY -> {
                int delay = Math.max(1, Math.round(p.param1()));
                boolean clone = p.param2() > 0.5F;
                SPEARS.add(new SpearFx(p1, p2, delay, Math.max(delay + 12, p.durationTicks()), clone,
                        level.random.nextLong()));
                level.addAlwaysVisibleParticle(clone ? VOID_DUST : CYAN_DUST, true, p1.x, p1.y, p1.z, 0, 0.04, 0);
            }
            case HimFxS2CPacket.METEOR_STRIKE -> {
                int fallTicks = Math.max(8, p.durationTicks());
                METEORS.add(new MeteorFx(p2, p1, Math.max(3.0F, p.param1()), fallTicks, fallTicks + 34,
                        level.random.nextLong()));
            }
            case HimFxS2CPacket.VOID_DOMAIN -> {
                DOMAINS.removeIf(d -> d.ownerId == p.entityId());
                DOMAINS.add(new DomainFx(p1, Math.max(4.0F, p.param1()), Math.max(40, p.durationTicks()),
                        p.entityId(), level.random.nextLong()));
                triggerNearShake(mc, p1, 22.0D, 14, 2, 0.35F, 0xC8D8FF);
            }
            case HimFxS2CPacket.JUDGMENT_BOLT -> {
                BOLTS.add(new BoltFx(p1, Math.max(0.5F, p.param1()), Math.max(12, p.durationTicks()),
                        p.param2() > 0.5F, level.random.nextLong()));
                spawnBoltImpactParticles(level, p1, false);
                triggerNearShake(mc, p1, 16.0D, 10, 1, 0.30F, 0xFFFFFF);
            }
            case HimFxS2CPacket.EXECUTION_ASCENSION -> {
                EXECUTIONS.add(new ExecutionFx(p1, Math.max(24, p.durationTicks()), level.random.nextLong()));
                spawnBoltImpactParticles(level, p1, true);
                triggerNearShake(mc, p1, 32.0D, 18, 2, 0.52F, 0xFFFFFF);
            }
            case HimFxS2CPacket.MARK_STATE -> {
                if (p.durationTicks() <= 0) {
                    MARKS.remove(p.entityId());
                    if (mc.player != null && mc.player.getId() == p.entityId()) {
                        localPressure = 0.0F;
                    }
                } else {
                    MARKS.put(p.entityId(), new MarkFx(p.entityId(), Math.max(10, p.durationTicks())));
                    if (mc.player != null && mc.player.getId() == p.entityId()) {
                        localPressure = Math.max(localPressure, Mth.clamp(p.param1(), 0.0F, 1.0F));
                        if (heartbeatCooldown <= 0 && p.param1() >= 0.4F) {
                            heartbeatCooldown = 28;
                            mc.player.playNotifySound(SoundEvents.WARDEN_HEARTBEAT, SoundSource.AMBIENT,
                                    0.75F * p.param1(), 0.75F);
                        }
                    }
                }
            }
            default -> {
            }
        }
    }

    private static void triggerNearShake(Minecraft mc, Vec3 origin, double maxRange, int ticks, int strength,
            float flash, int color) {
        if (mc.player == null) {
            return;
        }
        double dist = mc.player.position().distanceTo(origin);
        if (dist <= maxRange) {
            float factor = 1.0F - (float) (dist / maxRange);
            CommandBlockImpactClient.triggerCustomShake(
                    Math.max(4, Math.round(ticks * (0.4F + 0.6F * factor))), strength);
            if (flash * factor > flashAlpha) {
                flashAlpha = Mth.clamp(flash * factor, 0.0F, 0.65F);
                flashColor = color;
            }
        }
    }

    private static void tick(Minecraft client) {
        if (trackedLevel != client.level) {
            clearAll();
            trackedLevel = client.level;
        }
        ClientLevel level = client.level;
        if (level == null || client.player == null) {
            return;
        }

        if (heartbeatCooldown > 0) {
            heartbeatCooldown--;
        }
        localPressure = Math.max(0.0F, localPressure - 0.025F);
        flashAlpha = Math.max(0.0F, flashAlpha - 0.055F);

        tickEyeTrails(level);

        BLINKS.removeIf(b -> ++b.age >= b.duration);
        CLONES.removeIf(c -> {
            c.age++;
            if (c.age % 3 == 0) {
                level.addAlwaysVisibleParticle(c.age % 6 == 0 ? VOID_DUST : CYAN_DUST, true,
                        c.pos.x + (level.random.nextDouble() - 0.5D) * 0.65D,
                        c.pos.y + 0.15D + level.random.nextDouble() * 1.65D,
                        c.pos.z + (level.random.nextDouble() - 0.5D) * 0.65D,
                        0.0D, 0.035D, 0.0D);
            }
            return c.age >= c.duration;
        });

        SPEARS.removeIf(s -> {
            s.age++;
            if (s.age == s.delayTicks) {
                level.addAlwaysVisibleParticle(ParticleTypes.FLASH, true, s.origin.x, s.origin.y, s.origin.z, 0, 0, 0);
                for (int i = 0; i < 10; i++) {
                    double t = i / 9.0D;
                    Vec3 pt = s.origin.lerp(s.target, t);
                    level.addAlwaysVisibleParticle(i % 2 == 0 ? WHITE_DUST : CYAN_DUST, true, pt.x, pt.y, pt.z, 0, 0, 0);
                }
            }
            return s.age >= s.duration;
        });

        METEORS.removeIf(m -> {
            m.age++;
            if (m.age < m.fallTicks) {
                float t = (float) m.age / m.fallTicks;
                Vec3 pos = m.sky.lerp(m.impact, t * t);
                for (int i = 0; i < 7; i++) {
                    level.addAlwaysVisibleParticle(
                            i % 3 == 0 ? VOID_DUST : (i % 3 == 1 ? CRIMSON_DUST : ParticleTypes.FLAME), true,
                            pos.x + (level.random.nextDouble() - 0.5D) * 1.6D,
                            pos.y + (level.random.nextDouble() - 0.5D) * 1.6D,
                            pos.z + (level.random.nextDouble() - 0.5D) * 1.6D,
                            0.0D, 0.06D, 0.0D);
                }
            } else if (m.age == m.fallTicks) {
                spawnMeteorExplosionParticles(level, m.impact);
                triggerNearShake(client, m.impact, 26.0D, 18, 2, 0.55F, 0xFF3322);
            }
            return m.age >= m.duration;
        });

        DOMAINS.removeIf(d -> {
            d.age++;
            if (client.player != null && client.player.position().distanceToSqr(d.center) <= d.radius * d.radius) {
                SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);
                if (game == null || !game.isRole(client.player, ModRoles.HIM)) {
                    localPressure = Math.max(localPressure, 0.85F);
                }
            }
            if (d.age % 2 == 0) {
                for (int i = 0; i < 8; i++) {
                    double ang = level.random.nextDouble() * Math.PI * 2.0D;
                    double rad = (i < 5) ? d.radius : level.random.nextDouble() * d.radius;
                    double x = d.center.x + Math.cos(ang) * rad;
                    double z = d.center.z + Math.sin(ang) * rad;
                    level.addAlwaysVisibleParticle(i % 2 == 0 ? VOID_DUST : WHITE_DUST, true,
                            x, d.center.y + 0.15D + level.random.nextDouble() * 4.5D, z, 0.0D, 0.09D, 0.0D);
                }
            }
            return d.age >= d.duration;
        });

        BOLTS.removeIf(b -> ++b.age >= b.duration);
        EXECUTIONS.removeIf(e -> {
            e.age++;
            if (e.age % 2 == 0) {
                for (int i = 0; i < 6; i++) {
                    double ang = level.random.nextDouble() * Math.PI * 2.0D;
                    double rad = 0.4D + level.random.nextDouble() * 2.6D;
                    level.addAlwaysVisibleParticle(i % 2 == 0 ? WHITE_DUST : VOID_DUST, true,
                            e.pos.x + Math.cos(ang) * rad,
                            e.pos.y + level.random.nextDouble() * 5.0D,
                            e.pos.z + Math.sin(ang) * rad,
                            0.0D, 0.18D, 0.0D);
                }
            }
            return e.age >= e.duration;
        });

        Iterator<Map.Entry<Integer, MarkFx>> markIt = MARKS.entrySet().iterator();
        while (markIt.hasNext()) {
            MarkFx m = markIt.next().getValue();
            Entity target = level.getEntity(m.entityId);
            if (target == null || !target.isAlive() || (target instanceof Player p && p.isSpectator()) || ++m.age >= m.duration) {
                markIt.remove();
                if (client.player != null && client.player.getId() == m.entityId) {
                    localPressure = 0.0F;
                }
            }
        }
    }

    private static void tickEyeTrails(ClientLevel level) {
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);
        if (game == null) {
            EYE_TRAILS.clear();
            return;
        }
        List<UUID> active = new ArrayList<>();
        for (Player player : level.players()) {
            if (player.isSpectator() || player.isInvisible() || !game.isRole(player, ModRoles.HIM)) {
                continue;
            }
            UUID id = player.getUUID();
            active.add(id);
            EyeTrail trail = EYE_TRAILS.computeIfAbsent(id, k -> new EyeTrail());
            Vec3 eyeCenter = player.getEyePosition();
            Vec3 look = player.getLookAngle().normalize();
            Vec3 right = look.cross(new Vec3(0.0D, 1.0D, 0.0D));
            right = right.lengthSqr() < 1.0E-4D ? new Vec3(1.0D, 0.0D, 0.0D) : right.normalize();
            Vec3 forward = look.scale(0.24D);
            Vec3 leftEye = eyeCenter.add(forward).subtract(right.scale(0.125D));
            Vec3 rightEye = eyeCenter.add(forward).add(right.scale(0.125D));
            trail.push(leftEye, rightEye);
        }
        EYE_TRAILS.keySet().removeIf(id -> !active.contains(id));
    }

    /** 在 WorldRenderEvents.AFTER_TRANSLUCENT 中渲染双层 3D 特效（先暗黑虚空层，再加色发光层）。 */
    public static void renderWorld(WorldRenderContext context) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || context.matrixStack() == null) {
            return;
        }
        if (EYE_TRAILS.isEmpty() && BLINKS.isEmpty() && CLONES.isEmpty() && SPEARS.isEmpty()
                && METEORS.isEmpty() && DOMAINS.isEmpty() && BOLTS.isEmpty() && EXECUTIONS.isEmpty()
                && MARKS.isEmpty()) {
            return;
        }

        Vec3 cam = context.camera().getPosition();
        float partial = context.tickCounter().getGameTimeDeltaPartialTick(false);
        PoseStack poseStack = context.matrixStack();
        MultiBufferSource.BufferSource buffer = mc.renderBuffers().bufferSource();

        poseStack.pushPose();
        poseStack.translate(-cam.x, -cam.y, -cam.z);
        Matrix4f mat = poseStack.last().pose();

        // ==================== PASS 1: 漆黑虚空 / 实体暗影层（标准 Alpha 混合） ====================
        VertexConsumer darkVc = buffer.getBuffer(RenderType.debugQuads());

        for (BlinkFx b : BLINKS) {
            renderBlinkDark(darkVc, mat, cam, b, partial);
        }
        for (CloneFx c : CLONES) {
            float fade = c.age > c.duration - 20 ? Mth.clamp((c.duration - c.age - partial) / 20.0F, 0.0F, 1.0F) : 1.0F;
            renderVoidCloneDark(darkVc, mat, c.pos, c.yaw, fade);
        }
        for (MeteorFx m : METEORS) {
            renderMeteorDark(darkVc, mat, cam, m, partial);
        }
        for (DomainFx d : DOMAINS) {
            renderDomainDark(darkVc, mat, d, partial);
        }
        for (ExecutionFx e : EXECUTIONS) {
            float life = 1.0F - (e.age + partial) / e.duration;
            if (life > 0.0F) {
                drawFilledDisc(darkVc, mat, e.pos.add(0, 0.04, 0), 4.4F * (1.1F - 0.2F * life), 24,
                        10, 4, 16, (int) (185 * life));
            }
        }
        buffer.endBatch(RenderType.debugQuads());

        // ==================== PASS 2: 圣光白瞳 / 雷霆 / 烈焰发光层（加色混合） ====================
        VertexConsumer glowVc = buffer.getBuffer(RenderType.lightning());

        // 1. 双眼纯白光轨拉丝
        for (EyeTrail trail : EYE_TRAILS.values()) {
            renderEyeRibbon(glowVc, mat, trail.left, cam);
            renderEyeRibbon(glowVc, mat, trail.right, cam);
        }

        // 2. 虚空雷闪裂空闪电
        for (BlinkFx b : BLINKS) {
            renderBlinkGlow(glowVc, mat, cam, b, partial);
        }

        // 3. 白瞳虚影分身（白眼 + 缠绕电弧 + 脚下雷环）
        for (CloneFx c : CLONES) {
            float fade = c.age > c.duration - 20 ? Mth.clamp((c.duration - c.age - partial) / 20.0F, 0.0F, 1.0F) : 1.0F;
            renderVoidCloneGlow(glowVc, mat, cam, c, partial, fade);
        }

        // 4. 雷霆万钧·悬浮苍白雷枪
        for (SpearFx s : SPEARS) {
            renderSpear(glowVc, mat, cam, s, partial);
        }

        // 5. 星陨天火（发光裂隙纹路 + 无缝螺旋尾焰 + 3D 陨石火环 + 核爆）
        for (MeteorFx m : METEORS) {
            renderMeteorGlow(glowVc, mat, cam, m, partial);
        }

        // 6. 虚空雷狱（平滑弧线穹顶经纬 + 神明之眼核心 + 巨型法阵 + 动态游走穹顶闪电）
        for (DomainFx d : DOMAINS) {
            renderDomainGlow(glowVc, mat, cam, d, partial);
        }

        // 7. 神罚连环天雷
        for (BoltFx b : BOLTS) {
            float life = 1.0F - (b.age + partial) / b.duration;
            if (life > 0.0F) {
                renderSkyPillarBolt(glowVc, mat, cam, b.pos, b.scale, life, b.seed, b.chain);
            }
        }

        // 8. 击杀专属处决「神罚升天·裂空贯雷」
        for (ExecutionFx e : EXECUTIONS) {
            renderExecution(glowVc, mat, cam, e, partial);
        }

        // 9. 头顶「神罚雷印」
        for (MarkFx m : MARKS.values()) {
            Entity target = mc.level.getEntity(m.entityId);
            if (target != null && target.isAlive() && !target.isSpectator()) {
                Vec3 pos = target.getPosition(partial).add(0.0D, target.getBbHeight() + 0.65D, 0.0D);
                float rot = (m.age + partial) * 0.18F;
                drawDiamondSigil(glowVc, mat, cam, pos, 0.42F, rot, 255, 255, 255, 220);
                drawRing3D(glowVc, mat, pos, 0.55F, 0.05F, 16, 150, 220, 255, 160);
            }
        }

        poseStack.popPose();
        buffer.endBatch(RenderType.lightning());
    }

    /** 在 CommonHudRenderCallback 中渲染全屏神明威压暗角、边缘跳动电弧与爆发闪白。 */
    public static void renderHud(FakeGuiGraphics graphics, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }
        int w = graphics.guiWidth();
        int h = graphics.guiHeight();

        if (localPressure > 0.01F) {
            float time = (mc.level.getGameTime() + deltaTracker.getGameTimeDeltaPartialTick(false)) * 0.25F;
            float pulse = 0.75F + 0.25F * Mth.sin(time * 2.2F);
            int maxAlpha = (int) (135 * localPressure * pulse);
            int border = (int) (Math.min(w, h) * (0.09F + 0.08F * localPressure));

            int darkColor = (maxAlpha << 24) | 0x090414;
            graphics.fillGradient(0, 0, w, border, darkColor, 0x00090414);
            graphics.fillGradient(0, h - border, w, h, 0x00090414, darkColor);
            graphics.fill(0, 0, Math.max(4, border / 3), h, ((maxAlpha / 2) << 24) | 0x090414);
            graphics.fill(w - Math.max(4, border / 3), 0, w, h, ((maxAlpha / 2) << 24) | 0x090414);

            long arcSeed = mc.level.getGameTime() / 2L;
            Random rand = new Random(arcSeed * 7919L);
            int arcAlpha = (int) (175 * localPressure);
            int arcColor = (arcAlpha << 24) | 0xCBEFFF;
            for (int i = 0; i < 4; i++) {
                int xStart = rand.nextInt(Math.max(1, w - 80));
                int len = 35 + rand.nextInt(90);
                int yBase = (i % 2 == 0) ? 4 + rand.nextInt(14) : h - 6 - rand.nextInt(14);
                graphics.fill(xStart, yBase, Math.min(w, xStart + len), yBase + 2, arcColor);
            }
        }

        if (flashAlpha > 0.01F) {
            int a = (int) (Mth.clamp(flashAlpha, 0.0F, 0.7F) * 255.0F);
            graphics.fill(0, 0, w, h, (a << 24) | (flashColor & 0xFFFFFF));
        }
    }

    // ==================== 虚空雷闪 + 完整人形虚影分身 ====================

    private static void renderBlinkDark(VertexConsumer darkVc, Matrix4f mat, Vec3 cam, BlinkFx b, float partial) {
        float life = 1.0F - (b.age + partial) / b.duration;
        if (life <= 0.0F) {
            return;
        }
        // 起止点漆黑虚空漩涡底盘
        drawFilledDisc(darkVc, mat, b.start.add(0, 0.04, 0), 2.5F * life, 20, 8, 4, 18, (int) (170 * life));
        drawFilledDisc(darkVc, mat, b.end.add(0, 0.04, 0), 3.1F * (1.2F - 0.3F * life), 22, 8, 4, 18, (int) (190 * life));

        // 瞬移路径上 3 道连贯渐隐的漆黑人形瞬身残影
        for (int i = 1; i <= 3; i++) {
            double frac = i / 4.0D;
            Vec3 ghostPos = b.start.lerp(b.end, frac);
            float ghostFade = life * (0.35F + 0.2F * i);
            renderVoidCloneDark(darkVc, mat, ghostPos, b.yaw, ghostFade);
        }

        // 黑色电弧暗影底线（让苍白雷电在亮天底下更有对比度）
        drawLightningBolt(darkVc, mat, cam, b.start.add(0, 1.0, 0), b.end.add(0, 1.0, 0), 0.32F * life, 10, 0.55D,
                b.seed, 10, 6, 22, (int) (175 * life));
    }

    private static void renderBlinkGlow(VertexConsumer glowVc, Matrix4f mat, Vec3 cam, BlinkFx b, float partial) {
        float life = 1.0F - (b.age + partial) / b.duration;
        if (life <= 0.0F) {
            return;
        }
        Vec3 s = b.start.add(0, 1.0, 0);
        Vec3 e = b.end.add(0, 1.0, 0);
        // 3 层交错裂空苍白闪电
        drawLightningBolt(glowVc, mat, cam, s, e, 0.14F * life, 11, 0.50D, b.seed, 255, 255, 255, (int) (255 * life));
        drawLightningBolt(glowVc, mat, cam, s, e, 0.28F * life, 9, 0.72D, b.seed + 31L, 140, 215, 255, (int) (145 * life));
        drawLightningBolt(glowVc, mat, cam, s, e, 0.07F * life, 13, 0.95D, b.seed + 97L, 210, 240, 255, (int) (210 * life));

        // 路径残影的白眼拉丝
        for (int i = 1; i <= 3; i++) {
            double frac = i / 4.0D;
            Vec3 ghostPos = b.start.lerp(b.end, frac);
            renderCloneEyes(glowVc, mat, ghostPos, b.yaw, life * (0.45F + 0.18F * i));
        }

        drawMagicCircle(glowVc, mat, b.start.add(0, 0.07, 0), 2.6F * (1.2F - 0.3F * life), (b.age + partial) * 0.14F,
                180, 230, 255, (int) (200 * life));
        drawMagicCircle(glowVc, mat, b.end.add(0, 0.07, 0), 3.3F * (1.3F - 0.4F * life), -(b.age + partial) * 0.18F,
                255, 255, 255, (int) (235 * life));
    }

    /** 完整 3D 玩家人形漆黑剪影（双腿、躯干、双臂、头部严丝合缝连接，朝向 yaw）。 */
    private static void renderVoidCloneDark(VertexConsumer darkVc, Matrix4f mat, Vec3 base, float yaw, float fade) {
        int alpha = (int) (210 * fade);
        if (alpha <= 2) {
            return;
        }
        // 脚下漆黑漩涡底盘
        drawFilledDisc(darkVc, mat, base.add(0, 0.03, 0), 1.15F, 18, 8, 4, 18, (int) (155 * fade));

        double rad = Math.toRadians(yaw);
        Vec3 forward = new Vec3(-Math.sin(rad), 0.0D, Math.cos(rad));
        Vec3 right = new Vec3(Math.cos(rad), 0.0D, Math.sin(rad));

        int r = 10, g = 6, b = 20;
        // 左腿 & 右腿 (y: 0.00 -> 0.75)
        drawOrientedBox(darkVc, mat, base.add(right.scale(-0.11D)).add(0, 0.375D, 0), right, forward,
                0.105D, 0.375D, 0.105D, r, g, b, alpha);
        drawOrientedBox(darkVc, mat, base.add(right.scale(0.11D)).add(0, 0.375D, 0), right, forward,
                0.105D, 0.375D, 0.105D, r, g, b, alpha);
        // 躯干 (y: 0.75 -> 1.45，与双腿无缝贴合)
        drawOrientedBox(darkVc, mat, base.add(0, 1.10D, 0), right, forward,
                0.23D, 0.35D, 0.125D, r, g, b, alpha);
        // 左臂 & 右臂 (y: 0.75 -> 1.45，紧贴躯干两侧)
        drawOrientedBox(darkVc, mat, base.add(right.scale(-0.32D)).add(0, 1.10D, 0), right, forward,
                0.09D, 0.35D, 0.105D, r, g, b, alpha);
        drawOrientedBox(darkVc, mat, base.add(right.scale(0.32D)).add(0, 1.10D, 0), right, forward,
                0.09D, 0.35D, 0.105D, r, g, b, alpha);
        // 完整漆黑头部 (y: 1.45 -> 1.93，与躯干无缝相连！)
        drawOrientedBox(darkVc, mat, base.add(0, 1.69D, 0), right, forward,
                0.24D, 0.24D, 0.24D, 6, 4, 14, Math.min(240, (int) (235 * fade)));
    }

    private static void renderVoidCloneGlow(VertexConsumer glowVc, Matrix4f mat, Vec3 cam, CloneFx c, float partial,
            float fade) {
        float t = c.age + partial;
        // 贴合在漆黑头部脸部表面的纯白发光双瞳 + 横向耀斑
        renderCloneEyes(glowVc, mat, c.pos, c.yaw, fade);
        // 脚下旋转苍白神明小法阵
        drawMagicCircle(glowVc, mat, c.pos.add(0.0D, 0.06D, 0.0D), 1.25F, t * 0.09F, 175, 225, 255, (int) (185 * fade));
        // 周身动态跳跃的苍白细电弧
        long arcTick = c.age / 4;
        Random rand = new Random(c.seed + arcTick * 911L);
        for (int i = 0; i < 2; i++) {
            double a0 = rand.nextDouble() * Math.PI * 2.0D;
            double a1 = a0 + 1.2D;
            Vec3 p0 = c.pos.add(Math.cos(a0) * 0.45D, 0.2D + rand.nextDouble() * 0.6D, Math.sin(a0) * 0.45D);
            Vec3 p1 = c.pos.add(Math.cos(a1) * 0.45D, 1.1D + rand.nextDouble() * 0.7D, Math.sin(a1) * 0.45D);
            drawLightningBolt(glowVc, mat, cam, p0, p1, 0.032F, 5, 0.16D, c.seed + arcTick * 37L + i,
                    215, 242, 255, (int) (200 * fade));
        }
    }

    /** 将纯白双瞳精准贴在人形漆黑头部前表面（z = +0.246 沿 forward），彻底告别悬空！ */
    private static void renderCloneEyes(VertexConsumer glowVc, Matrix4f mat, Vec3 base, float yaw, float fade) {
        int aCore = (int) (255 * fade);
        int aFlare = (int) (135 * fade);
        if (aCore <= 2) {
            return;
        }
        double rad = Math.toRadians(yaw);
        Vec3 forward = new Vec3(-Math.sin(rad), 0.0D, Math.cos(rad));
        Vec3 right = new Vec3(Math.cos(rad), 0.0D, Math.sin(rad));
        Vec3 up = new Vec3(0.0D, 1.0D, 0.0D);

        Vec3 faceCenter = base.add(0.0D, 1.69D, 0.0D).add(forward.scale(0.246D));
        for (int side : new int[] { -1, 1 }) {
            Vec3 eye = faceCenter.add(right.scale(side * 0.115D));
            drawOrientedQuad(glowVc, mat, eye, right, up, 0.055D, 0.028D, 255, 255, 255, aCore);
            drawOrientedQuad(glowVc, mat, eye.add(forward.scale(0.004D)), right, up, 0.145D, 0.012D,
                    195, 238, 255, aFlare);
        }
    }

    // ==================== 星陨天火（无缝连接 + 真 3D 黑红灭世陨石） ====================

    private static void renderMeteorDark(VertexConsumer darkVc, Matrix4f mat, Vec3 cam, MeteorFx m, float partial) {
        float t = m.age + partial;
        if (t < m.fallTicks) {
            float p = t / m.fallTicks;
            float intro = Math.min(1.0F, p * 2.4F);
            Vec3 pos = m.sky.lerp(m.impact, p * p);

            // 高空真正漆黑的虚空空洞圆盘（吞噬蓝天，衬托猩红法阵）
            drawFilledDisc(darkVc, mat, m.sky.add(0, 0.03, 0), 3.9F * intro, 28, 12, 3, 14, 220);
            drawFilledDisc(darkVc, mat, m.sky.add(0, -0.03, 0), 2.7F * intro, 24, 38, 5, 10, 195);

            // 从高空裂隙中心「无缝」连到陨石球体的深红黑尾焰柱
            drawCameraBeam(darkVc, mat, cam, m.sky, pos, 1.05F, 45, 5, 10, 175);

            // 真 3D 黑红熔岩陨石球体内核（完全实心压迫感）
            drawSphere3D(darkVc, mat, pos, 1.38F, 12, 8, 22, 4, 8, 235);
            drawSphere3D(darkVc, mat, pos, 1.56F, 12, 8, 140, 12, 16, 155);

            // 地面漆黑预警底盘
            drawFilledDisc(darkVc, mat, m.impact.add(0, 0.04, 0), m.radius * (0.35F + 0.65F * p), 24,
                    22, 4, 8, 130);
        } else {
            float after = (t - m.fallTicks) / Math.max(1.0F, m.duration - m.fallTicks);
            float life = 1.0F - after;
            if (life <= 0.0F) {
                return;
            }
            // 落地焦黑底盘 + 暗红火柱内核
            drawFilledDisc(darkVc, mat, m.impact.add(0, 0.04, 0), m.radius * 0.9F, 26,
                    18, 4, 6, (int) (185 * life));
            if (after < 0.48F) {
                float pillarLife = 1.0F - after / 0.48F;
                Vec3 top = m.impact.add(0.0D, 24.0D, 0.0D);
                drawCameraBeam(darkVc, mat, cam, m.impact, top, 1.35F * pillarLife, 55, 6, 10, (int) (185 * pillarLife));
            }
        }
    }

    private static void renderMeteorGlow(VertexConsumer glowVc, Matrix4f mat, Vec3 cam, MeteorFx m, float partial) {
        float t = m.age + partial;
        if (t < m.fallTicks) {
            float p = t / m.fallTicks;
            float intro = Math.min(1.0F, p * 2.4F);
            Vec3 pos = m.sky.lerp(m.impact, p * p);

            // 高空双层猩红裂隙法阵
            drawMagicCircle(glowVc, mat, m.sky, 4.3F * intro, t * 0.14F, 255, 35, 35, 240);
            drawMagicCircle(glowVc, mat, m.sky.add(0, -0.12, 0), 3.1F * intro, -t * 0.22F, 255, 160, 70, 210);

            // 地面猩红锁定预警法阵
            drawMagicCircle(glowVc, mat, m.impact.add(0, 0.08, 0), m.radius * (0.35F + 0.65F * p), t * 0.22F,
                    255, 45, 35, 230);

            // 从裂隙中心一路无缝连接到陨石核心的炽热尾焰 + 2 条螺旋烈焰光带
            drawCameraBeam(glowVc, mat, cam, m.sky, pos, 0.55F, 255, 65, 25, 210);
            drawCameraBeam(glowVc, mat, cam, m.sky, pos, 0.24F, 255, 235, 185, 245);

            Vec3 axis = pos.subtract(m.sky);
            if (axis.lengthSqr() > 0.25D) {
                Vec3 dir = axis.normalize();
                Vec3 u = dir.cross(new Vec3(0.0D, 1.0D, 0.0D));
                u = u.lengthSqr() < 1.0E-4D ? new Vec3(1.0D, 0.0D, 0.0D) : u.normalize();
                Vec3 v = dir.cross(u).normalize();
                for (int strand = 0; strand < 2; strand++) {
                    Vec3 prev = null;
                    for (int i = 0; i <= 14; i++) {
                        double frac = i / 14.0D;
                        double ang = strand * Math.PI + frac * Math.PI * 3.5D - t * 0.5D;
                        double rad = (1.8D - 0.6D * frac) * Math.sin(Math.PI * Math.min(1.0D, frac * 1.15D));
                        Vec3 cur = m.sky.lerp(pos, frac)
                                .add(u.scale(Math.cos(ang) * rad))
                                .add(v.scale(Math.sin(ang) * rad));
                        if (prev != null) {
                            drawCameraBeam(glowVc, mat, cam, prev, cur, 0.14F,
                                    255, strand == 0 ? 70 : 180, strand == 0 ? 30 : 60, 220);
                        }
                        prev = cur;
                    }
                }
            }

            // 陨石球体外层 2 个倾斜 3D 交叉高速旋转烈焰环
            drawTiltedRing3D(glowVc, mat, pos, 2.15F, 0.22F, 22, t * 0.28F, 0.65F, 255, 60, 25, 240);
            drawTiltedRing3D(glowVc, mat, pos, 1.75F, 0.16F, 20, -t * 0.36F, -0.75F, 255, 210, 120, 235);
        } else {
            float after = (t - m.fallTicks) / Math.max(1.0F, m.duration - m.fallTicks);
            float life = 1.0F - after;
            if (life <= 0.0F) {
                return;
            }
            Vec3 c = m.impact.add(0, 0.12, 0);
            drawRing3D(glowVc, mat, c, m.radius * 1.28F * after, 0.36F * life, 28, 255, 45, 30, (int) (245 * life));
            drawRing3D(glowVc, mat, c.add(0, 0.4, 0), m.radius * 0.96F * after, 0.24F * life, 24, 255, 175, 65, (int) (220 * life));
            drawRing3D(glowVc, mat, c.add(0, 0.8, 0), m.radius * 0.72F * after, 0.16F * life, 20, 255, 255, 255, (int) (200 * life));
            drawMagicCircle(glowVc, mat, c, m.radius * 0.88F, t * 0.06F, 255, 40, 35, (int) (210 * life));

            if (after < 0.48F) {
                float pillarLife = 1.0F - after / 0.48F;
                Vec3 top = m.impact.add(0.0D, 24.0D, 0.0D);
                drawCameraBeam(glowVc, mat, cam, m.impact, top, 1.15F * pillarLife, 255, 50, 25, (int) (200 * pillarLife));
                drawCameraBeam(glowVc, mat, cam, m.impact, top, 0.48F * pillarLife, 255, 235, 195, (int) (245 * pillarLife));
            }
        }
    }

    // ==================== 虚空雷狱（漆黑穹顶天幕 + 平滑弧线经纬 + 动态游走闪电） ====================

    private static void renderDomainDark(VertexConsumer darkVc, Matrix4f mat, DomainFx d, float partial) {
        float t = d.age + partial;
        float intro = Mth.clamp(t / 14.0F, 0.0F, 1.0F);
        float outro = d.age > d.duration - 20 ? Mth.clamp((d.duration - t) / 20.0F, 0.0F, 1.0F) : 1.0F;
        float alphaScale = intro * outro;
        if (alphaScale <= 0.01F) {
            return;
        }
        float r = d.radius * intro;
        float height = r * 0.72F;

        // 1. 地面漆黑虚空法阵底盘
        drawFilledDisc(darkVc, mat, d.center.add(0, 0.03, 0), r, 36, 8, 4, 18, (int) (135 * alphaScale));

        // 2. 平滑 3D 半球漆黑虚空穹顶天幕（18 经度 × 6 纬度，底部浓黑、顶部渐透）
        int lonSteps = 18;
        int latSteps = 6;
        for (int lat = 0; lat < latSteps; lat++) {
            float phi0 = (float) (Math.PI * 0.5D * lat / latSteps);
            float phi1 = (float) (Math.PI * 0.5D * (lat + 1) / latSteps);
            float r0 = r * Mth.cos(phi0);
            float y0 = (float) d.center.y + height * Mth.sin(phi0);
            float r1 = r * Mth.cos(phi1);
            float y1 = (float) d.center.y + height * Mth.sin(phi1);

            int a0 = (int) ((155 - lat * 16) * alphaScale);
            int a1 = (int) ((155 - (lat + 1) * 16) * alphaScale);
            int cr = 10, cg = 5, cb = 24;

            for (int lon = 0; lon < lonSteps; lon++) {
                double th0 = Math.PI * 2.0D * lon / lonSteps;
                double th1 = Math.PI * 2.0D * (lon + 1) / lonSteps;
                float c0 = (float) Math.cos(th0), s0 = (float) Math.sin(th0);
                float c1 = (float) Math.cos(th1), s1 = (float) Math.sin(th1);

                float x00 = (float) d.center.x + c0 * r0, z00 = (float) d.center.z + s0 * r0;
                float x10 = (float) d.center.x + c1 * r0, z10 = (float) d.center.z + s1 * r0;
                float x11 = (float) d.center.x + c1 * r1, z11 = (float) d.center.z + s1 * r1;
                float x01 = (float) d.center.x + c0 * r1, z01 = (float) d.center.z + s0 * r1;

                // 双面绘制，确保领域内外都能看到深邃漆黑天幕
                darkVc.addVertex(mat, x00, y0, z00).setColor(cr, cg, cb, a0);
                darkVc.addVertex(mat, x10, y0, z10).setColor(cr, cg, cb, a0);
                darkVc.addVertex(mat, x11, y1, z11).setColor(cr, cg, cb, a1);
                darkVc.addVertex(mat, x01, y1, z01).setColor(cr, cg, cb, a1);

                darkVc.addVertex(mat, x01, y1, z01).setColor(cr, cg, cb, a1);
                darkVc.addVertex(mat, x11, y1, z11).setColor(cr, cg, cb, a1);
                darkVc.addVertex(mat, x10, y0, z10).setColor(cr, cg, cb, a0);
                darkVc.addVertex(mat, x00, y0, z00).setColor(cr, cg, cb, a0);
            }
        }

        // 3. 穹顶顶点漆黑神明核心球
        drawSphere3D(darkVc, mat, d.center.add(0, height, 0), 1.15F * intro, 10, 6, 6, 2, 14, (int) (225 * alphaScale));
    }

    private static void renderDomainGlow(VertexConsumer glowVc, Matrix4f mat, Vec3 cam, DomainFx d, float partial) {
        float t = d.age + partial;
        float intro = Mth.clamp(t / 14.0F, 0.0F, 1.0F);
        float outro = d.age > d.duration - 20 ? Mth.clamp((d.duration - t) / 20.0F, 0.0F, 1.0F) : 1.0F;
        float alphaScale = intro * outro;
        if (alphaScale <= 0.01F) {
            return;
        }
        float r = d.radius * intro;
        float height = r * 0.72F;

        // 1. 地面三层复合旋转神明法阵
        drawMagicCircle(glowVc, mat, d.center.add(0, 0.07, 0), r, t * 0.032F, 165, 225, 255, (int) (210 * alphaScale));
        drawMagicCircle(glowVc, mat, d.center.add(0, 0.11, 0), r * 0.74F, -t * 0.052F, 145, 75, 245, (int) (185 * alphaScale));
        drawMagicCircle(glowVc, mat, d.center.add(0, 0.15, 0), r * 0.36F, t * 0.085F, 255, 255, 255, (int) (200 * alphaScale));

        // 2. 平滑弧线经线（12 条，每条 8 段真正贴合穹顶曲面）
        int meridians = 12;
        int arcSegs = 8;
        for (int i = 0; i < meridians; i++) {
            double ang = (Math.PI * 2.0D * i / meridians) + t * 0.012D;
            double cosA = Math.cos(ang);
            double sinA = Math.sin(ang);
            Vec3 prev = null;
            boolean bright = (i % 2 == 0);
            for (int s = 0; s <= arcSegs; s++) {
                double phi = Math.PI * 0.5D * s / arcSegs;
                double rad = r * Math.cos(phi);
                double y = height * Math.sin(phi);
                Vec3 cur = d.center.add(cosA * rad, y, sinA * rad);
                if (prev != null) {
                    drawCameraBeam(glowVc, mat, cam, prev, cur, bright ? 0.075F : 0.05F,
                            bright ? 190 : 125, bright ? 235 : 85, 255, (int) ((bright ? 155 : 115) * alphaScale));
                }
                prev = cur;
            }
        }

        // 3. 穹顶脉动纬线环
        for (int layer = 1; layer <= 4; layer++) {
            float phi = (float) (Math.PI * 0.5D * layer / 5.0D);
            float lr = r * Mth.cos(phi);
            float ly = height * Mth.sin(phi);
            float pulse = 0.75F + 0.25F * Mth.sin(t * 0.18F + layer * 1.1F);
            drawRing3D(glowVc, mat, d.center.add(0, ly, 0), lr, 0.08F, 36,
                    layer % 2 == 0 ? 200 : 135, layer % 2 == 0 ? 238 : 90, 255,
                    (int) (145 * pulse * alphaScale));
        }

        // 4. 穹顶顶点“神明雷核”旋转双环
        Vec3 apex = d.center.add(0, height, 0);
        drawTiltedRing3D(glowVc, mat, apex, 2.2F * intro, 0.14F, 24, t * 0.16F, 0.55F, 255, 255, 255, (int) (230 * alphaScale));
        drawTiltedRing3D(glowVc, mat, apex, 2.8F * intro, 0.10F, 24, -t * 0.12F, -0.65F, 150, 215, 255, (int) (185 * alphaScale));

        // 5. 动态沿穹顶表面疯狂游走的 5 道实时苍白锯齿闪电！
        long boltTick = d.age / 4;
        Random rand = new Random(d.seed + boltTick * 1337L);
        for (int i = 0; i < 5; i++) {
            double ang0 = rand.nextDouble() * Math.PI * 2.0D;
            double ang1 = ang0 + (rand.nextDouble() - 0.5D) * 1.1D;
            double phi0 = 0.08D + rand.nextDouble() * 0.45D;
            double phi1 = Math.min(Math.PI * 0.48D, phi0 + 0.45D + rand.nextDouble() * 0.45D);
            Vec3 p0 = d.center.add(Math.cos(ang0) * r * Math.cos(phi0), height * Math.sin(phi0),
                    Math.sin(ang0) * r * Math.cos(phi0));
            Vec3 p1 = d.center.add(Math.cos(ang1) * r * Math.cos(phi1), height * Math.sin(phi1),
                    Math.sin(ang1) * r * Math.cos(phi1));
            drawLightningBolt(glowVc, mat, cam, p0, p1, 0.11F, 7, 0.55D, d.seed + boltTick * 53L + i * 19L,
                    245, 252, 255, (int) (230 * alphaScale));
        }
    }

    // ==================== 其余法术渲染 ====================

    private static void renderEyeRibbon(VertexConsumer vc, Matrix4f mat, Deque<Vec3> points, Vec3 cam) {
        if (points.size() < 2) {
            return;
        }
        List<Vec3> list = new ArrayList<>(points);
        int n = list.size();
        for (int i = 0; i < n - 1; i++) {
            Vec3 a = list.get(i);
            Vec3 b = list.get(i + 1);
            if (a.distanceToSqr(b) > 9.0D) {
                continue;
            }
            float t = (float) (i + 1) / n;
            float width = 0.035F * t;
            int alpha = (int) (200 * t * t);
            drawCameraBeam(vc, mat, cam, a, b, width, 225, 245, 255, alpha);
        }
    }

    private static void renderSpear(VertexConsumer vc, Matrix4f mat, Vec3 cam, SpearFx s, float partial) {
        float t = s.age + partial;
        Vec3 dir = s.target.subtract(s.origin);
        if (dir.lengthSqr() < 1.0E-4D) {
            return;
        }
        Vec3 unit = dir.normalize();
        int cr = s.clone ? 195 : 255;
        int cg = s.clone ? 180 : 255;
        int cb = 255;

        if (t < s.delayTicks) {
            float charge = t / s.delayTicks;
            Vec3 tail = s.origin.subtract(unit.scale(1.1D));
            Vec3 tip = s.origin.add(unit.scale(1.35D));
            drawCameraBeam(vc, mat, cam, tail, tip, 0.08F + 0.04F * charge, cr, cg, cb, 240);
            drawCameraBeam(vc, mat, cam, tail, tip, 0.19F * charge, 120, 210, 255, 130);
            drawRing3D(vc, mat, s.origin, 0.45F * (1.2F - 0.5F * charge), 0.05F, 14, 180, 235, 255, 190);
        } else {
            float fireLife = 1.0F - (t - s.delayTicks) / Math.max(1.0F, s.duration - s.delayTicks);
            if (fireLife <= 0.0F) {
                return;
            }
            drawCameraBeam(vc, mat, cam, s.origin, s.target, 0.14F * fireLife, cr, cg, cb, (int) (255 * fireLife));
            drawCameraBeam(vc, mat, cam, s.origin, s.target, 0.32F * fireLife, 130, 210, 255, (int) (145 * fireLife));
            drawLightningBolt(vc, mat, cam, s.origin, s.target, 0.08F * fireLife, 9, 0.35D, s.seed,
                    255, 255, 255, (int) (220 * fireLife));
            drawRing3D(vc, mat, s.target, 1.8F * (1.25F - fireLife), 0.09F, 18, 200, 240, 255, (int) (210 * fireLife));
        }
    }

    private static void renderSkyPillarBolt(VertexConsumer vc, Matrix4f mat, Vec3 cam, Vec3 pos, float scale,
            float life, long seed, boolean chain) {
        Vec3 top = pos.add(0.0D, 26.0D, 0.0D);
        drawCameraBeam(vc, mat, cam, pos, top, 0.42F * scale * life, 255, 255, 255, (int) (255 * life));
        drawCameraBeam(vc, mat, cam, pos, top, 0.85F * scale * life, chain ? 170 : 120, chain ? 110 : 195, 255,
                (int) (155 * life));
        Random rand = new Random(seed);
        for (int i = 0; i < 3; i++) {
            Vec3 start = pos.add(0.0D, 4.0D + i * 5.0D, 0.0D);
            Vec3 end = pos.add((rand.nextDouble() - 0.5D) * 6.5D, 0.2D, (rand.nextDouble() - 0.5D) * 6.5D);
            drawLightningBolt(vc, mat, cam, start, end, 0.11F * life, 6, 0.45D, seed + i * 19L,
                    235, 248, 255, (int) (220 * life));
        }
        drawMagicCircle(vc, mat, pos.add(0, 0.08, 0), 2.8F * scale * (1.2F - 0.3F * life), seed * 0.01F,
                255, 255, 255, (int) (210 * life));
    }

    private static void renderExecution(VertexConsumer vc, Matrix4f mat, Vec3 cam, ExecutionFx e, float partial) {
        float t = e.age + partial;
        float life = 1.0F - t / e.duration;
        if (life <= 0.0F) {
            return;
        }
        Vec3 top = e.pos.add(0.0D, 34.0D, 0.0D);

        drawCameraBeam(vc, mat, cam, e.pos, top, 0.72F * life, 255, 255, 255, (int) (255 * life));
        drawCameraBeam(vc, mat, cam, e.pos, top, 1.25F * life, 255, 55, 70, (int) (165 * life));
        drawCameraBeam(vc, mat, cam, e.pos, top, 1.85F * life, 130, 190, 255, (int) (105 * life));

        drawMagicCircle(vc, mat, e.pos.add(0, 0.08, 0), 4.6F * (1.15F - 0.2F * life), t * 0.1F,
                255, 45, 65, (int) (235 * life));
        drawMagicCircle(vc, mat, e.pos.add(0, 0.14, 0), 3.2F, -t * 0.16F,
                255, 255, 255, (int) (240 * life));

        for (int strand = 0; strand < 2; strand++) {
            double baseAng = strand * Math.PI + t * 0.35D;
            Vec3 prev = null;
            for (int step = 0; step <= 18; step++) {
                double h = step * 1.1D;
                double ang = baseAng + step * 0.45D;
                double rad = 1.45D * life + 0.35D;
                Vec3 cur = e.pos.add(Math.cos(ang) * rad, h, Math.sin(ang) * rad);
                if (prev != null) {
                    drawCameraBeam(vc, mat, cam, prev, cur, 0.12F * life,
                            255, strand == 0 ? 255 : 70, strand == 0 ? 255 : 80, (int) (220 * life));
                }
                prev = cur;
            }
        }

        Random rand = new Random(e.seed);
        for (int i = 0; i < 4; i++) {
            double ang = (Math.PI * 0.5D * i) + 0.4D;
            Vec3 start = e.pos.add(0.0D, 6.0D + i * 3.5D, 0.0D);
            Vec3 end = e.pos.add(Math.cos(ang) * 5.2D, 0.15D, Math.sin(ang) * 5.2D);
            drawLightningBolt(vc, mat, cam, start, end, 0.16F * life, 7, 0.55D, e.seed + i * 47L + rand.nextInt(3),
                    255, 255, 255, (int) (235 * life));
        }
    }

    // ==================== 3D 几何绘制基元 ====================

    private static void drawOrientedBox(VertexConsumer vc, Matrix4f mat, Vec3 center, Vec3 right, Vec3 forward,
            double hx, double hy, double hz, int r, int g, int b, int a) {
        Vec3 up = new Vec3(0.0D, 1.0D, 0.0D);
        // 前后面
        drawOrientedQuad(vc, mat, center.add(forward.scale(hz)), right, up, hx, hy, r, g, b, a);
        drawOrientedQuad(vc, mat, center.subtract(forward.scale(hz)), right, up, hx, hy, r, g, b, a);
        // 左右面
        drawOrientedQuad(vc, mat, center.add(right.scale(hx)), forward, up, hz, hy, r, g, b, a);
        drawOrientedQuad(vc, mat, center.subtract(right.scale(hx)), forward, up, hz, hy, r, g, b, a);
        // 顶底面
        drawOrientedQuad(vc, mat, center.add(up.scale(hy)), right, forward, hx, hz, r, g, b, a);
        drawOrientedQuad(vc, mat, center.subtract(up.scale(hy)), right, forward, hx, hz, r, g, b, a);
    }

    private static void drawOrientedQuad(VertexConsumer vc, Matrix4f mat, Vec3 center, Vec3 axisU, Vec3 axisV,
            double hu, double hv, int r, int g, int b, int a) {
        Vec3 u = axisU.scale(hu);
        Vec3 v = axisV.scale(hv);
        Vec3 p0 = center.subtract(u).subtract(v);
        Vec3 p1 = center.add(u).subtract(v);
        Vec3 p2 = center.add(u).add(v);
        Vec3 p3 = center.subtract(u).add(v);

        vc.addVertex(mat, (float) p0.x, (float) p0.y, (float) p0.z).setColor(r, g, b, a);
        vc.addVertex(mat, (float) p1.x, (float) p1.y, (float) p1.z).setColor(r, g, b, a);
        vc.addVertex(mat, (float) p2.x, (float) p2.y, (float) p2.z).setColor(r, g, b, a);
        vc.addVertex(mat, (float) p3.x, (float) p3.y, (float) p3.z).setColor(r, g, b, a);

        vc.addVertex(mat, (float) p3.x, (float) p3.y, (float) p3.z).setColor(r, g, b, a);
        vc.addVertex(mat, (float) p2.x, (float) p2.y, (float) p2.z).setColor(r, g, b, a);
        vc.addVertex(mat, (float) p1.x, (float) p1.y, (float) p1.z).setColor(r, g, b, a);
        vc.addVertex(mat, (float) p0.x, (float) p0.y, (float) p0.z).setColor(r, g, b, a);
    }

    /** 绘制实心 3D 经纬球体（用于黑红陨石核与雷狱神明之核）。 */
    private static void drawSphere3D(VertexConsumer vc, Matrix4f mat, Vec3 center, float radius,
            int lonSteps, int latSteps, int r, int g, int b, int a) {
        if (a <= 1 || radius <= 0.02F) {
            return;
        }
        for (int lat = 0; lat < latSteps; lat++) {
            double phi0 = -Math.PI * 0.5D + Math.PI * lat / latSteps;
            double phi1 = -Math.PI * 0.5D + Math.PI * (lat + 1) / latSteps;
            float r0 = (float) (radius * Math.cos(phi0));
            float y0 = (float) (center.y + radius * Math.sin(phi0));
            float r1 = (float) (radius * Math.cos(phi1));
            float y1 = (float) (center.y + radius * Math.sin(phi1));

            for (int lon = 0; lon < lonSteps; lon++) {
                double th0 = Math.PI * 2.0D * lon / lonSteps;
                double th1 = Math.PI * 2.0D * (lon + 1) / lonSteps;
                float c0 = (float) Math.cos(th0), s0 = (float) Math.sin(th0);
                float c1 = (float) Math.cos(th1), s1 = (float) Math.sin(th1);

                float x00 = (float) center.x + c0 * r0, z00 = (float) center.z + s0 * r0;
                float x10 = (float) center.x + c1 * r0, z10 = (float) center.z + s1 * r0;
                float x11 = (float) center.x + c1 * r1, z11 = (float) center.z + s1 * r1;
                float x01 = (float) center.x + c0 * r1, z01 = (float) center.z + s0 * r1;

                vc.addVertex(mat, x00, y0, z00).setColor(r, g, b, a);
                vc.addVertex(mat, x10, y0, z10).setColor(r, g, b, a);
                vc.addVertex(mat, x11, y1, z11).setColor(r, g, b, a);
                vc.addVertex(mat, x01, y1, z01).setColor(r, g, b, a);

                vc.addVertex(mat, x01, y1, z01).setColor(r, g, b, a);
                vc.addVertex(mat, x11, y1, z11).setColor(r, g, b, a);
                vc.addVertex(mat, x10, y0, z10).setColor(r, g, b, a);
                vc.addVertex(mat, x00, y0, z00).setColor(r, g, b, a);
            }
        }
    }

    /** 绘制水平实心圆盘（中心浓黑、边缘略柔，用于虚空裂隙与法阵暗影底盘）。 */
    private static void drawFilledDisc(VertexConsumer vc, Matrix4f mat, Vec3 center, float radius, int segments,
            int r, int g, int b, int alpha) {
        if (alpha <= 1 || radius <= 0.05F) {
            return;
        }
        float cx = (float) center.x, cy = (float) center.y, cz = (float) center.z;
        int edgeAlpha = Math.max(0, alpha / 4);
        for (int i = 0; i < segments; i++) {
            double a0 = Math.PI * 2.0D * i / segments;
            double a1 = Math.PI * 2.0D * (i + 1) / segments;
            float x0 = cx + (float) Math.cos(a0) * radius;
            float z0 = cz + (float) Math.sin(a0) * radius;
            float x1 = cx + (float) Math.cos(a1) * radius;
            float z1 = cz + (float) Math.sin(a1) * radius;

            vc.addVertex(mat, cx, cy, cz).setColor(r, g, b, alpha);
            vc.addVertex(mat, x0, cy, z0).setColor(r, g, b, edgeAlpha);
            vc.addVertex(mat, x1, cy, z1).setColor(r, g, b, edgeAlpha);
            vc.addVertex(mat, cx, cy, cz).setColor(r, g, b, alpha);

            vc.addVertex(mat, cx, cy, cz).setColor(r, g, b, alpha);
            vc.addVertex(mat, x1, cy, z1).setColor(r, g, b, edgeAlpha);
            vc.addVertex(mat, x0, cy, z0).setColor(r, g, b, edgeAlpha);
            vc.addVertex(mat, cx, cy, cz).setColor(r, g, b, alpha);
        }
    }

    /** 绘制倾斜旋转 3D 光环（用于陨石行星火环与雷狱神明核心）。 */
    private static void drawTiltedRing3D(VertexConsumer vc, Matrix4f mat, Vec3 center, float radius, float width,
            int segments, float yawRot, float tiltRad, int r, int g, int b, int alpha) {
        if (alpha <= 1 || radius <= 0.05F) {
            return;
        }
        float inner = Math.max(0.0F, radius - width * 0.5F);
        float outer = radius + width * 0.5F;
        double cosY = Math.cos(yawRot), sinY = Math.sin(yawRot);
        double cosT = Math.cos(tiltRad), sinT = Math.sin(tiltRad);

        for (int i = 0; i < segments; i++) {
            double a0 = Math.PI * 2.0D * i / segments;
            double a1 = Math.PI * 2.0D * (i + 1) / segments;
            Vec3 in0 = tiltedRingPt(center, a0, inner, cosY, sinY, cosT, sinT);
            Vec3 out0 = tiltedRingPt(center, a0, outer, cosY, sinY, cosT, sinT);
            Vec3 out1 = tiltedRingPt(center, a1, outer, cosY, sinY, cosT, sinT);
            Vec3 in1 = tiltedRingPt(center, a1, inner, cosY, sinY, cosT, sinT);

            vc.addVertex(mat, (float) in0.x, (float) in0.y, (float) in0.z).setColor(r, g, b, alpha);
            vc.addVertex(mat, (float) out0.x, (float) out0.y, (float) out0.z).setColor(r, g, b, alpha);
            vc.addVertex(mat, (float) out1.x, (float) out1.y, (float) out1.z).setColor(r, g, b, alpha);
            vc.addVertex(mat, (float) in1.x, (float) in1.y, (float) in1.z).setColor(r, g, b, alpha);

            vc.addVertex(mat, (float) in1.x, (float) in1.y, (float) in1.z).setColor(r, g, b, alpha);
            vc.addVertex(mat, (float) out1.x, (float) out1.y, (float) out1.z).setColor(r, g, b, alpha);
            vc.addVertex(mat, (float) out0.x, (float) out0.y, (float) out0.z).setColor(r, g, b, alpha);
            vc.addVertex(mat, (float) in0.x, (float) in0.y, (float) in0.z).setColor(r, g, b, alpha);
        }
    }

    private static Vec3 tiltedRingPt(Vec3 center, double ang, float rad, double cosY, double sinY,
            double cosT, double sinT) {
        double lx = Math.cos(ang) * rad;
        double lz = Math.sin(ang) * rad;
        double ty = lz * sinT;
        double tz = lz * cosT;
        double rx = lx * cosY - tz * sinY;
        double rz = lx * sinY + tz * cosY;
        return center.add(rx, ty, rz);
    }

    private static void drawLightningBolt(VertexConsumer vc, Matrix4f mat, Vec3 cam, Vec3 start, Vec3 end,
            float width, int segments, double jitter, long seed, int r, int g, int b, int a) {
        Random rand = new Random(seed);
        Vec3 prev = start;
        for (int i = 1; i <= segments; i++) {
            double t = (double) i / segments;
            Vec3 next = start.lerp(end, t);
            if (i < segments) {
                next = next.add(
                        (rand.nextDouble() - 0.5D) * 2.0D * jitter,
                        (rand.nextDouble() - 0.5D) * 2.0D * jitter,
                        (rand.nextDouble() - 0.5D) * 2.0D * jitter);
            }
            drawCameraBeam(vc, mat, cam, prev, next, width, r, g, b, a);
            prev = next;
        }
    }

    private static void drawCameraBeam(VertexConsumer vc, Matrix4f mat, Vec3 cam, Vec3 a, Vec3 b,
            float halfWidth, int r, int g, int bl, int alpha) {
        if (alpha <= 1) {
            return;
        }
        Vec3 seg = b.subtract(a);
        if (seg.lengthSqr() < 1.0E-6D) {
            return;
        }
        Vec3 mid = a.add(b).scale(0.5D);
        Vec3 toCam = cam.subtract(mid);
        Vec3 side = seg.cross(toCam);
        if (side.lengthSqr() < 1.0E-6D) {
            side = new Vec3(1.0D, 0.0D, 0.0D);
        } else {
            side = side.normalize().scale(halfWidth);
        }
        float ax1 = (float) (a.x - side.x), ay1 = (float) (a.y - side.y), az1 = (float) (a.z - side.z);
        float ax2 = (float) (a.x + side.x), ay2 = (float) (a.y + side.y), az2 = (float) (a.z + side.z);
        float bx1 = (float) (b.x - side.x), by1 = (float) (b.y - side.y), bz1 = (float) (b.z - side.z);
        float bx2 = (float) (b.x + side.x), by2 = (float) (b.y + side.y), bz2 = (float) (b.z + side.z);

        vc.addVertex(mat, ax1, ay1, az1).setColor(r, g, bl, alpha);
        vc.addVertex(mat, ax2, ay2, az2).setColor(r, g, bl, alpha);
        vc.addVertex(mat, bx2, by2, bz2).setColor(r, g, bl, alpha);
        vc.addVertex(mat, bx1, by1, bz1).setColor(r, g, bl, alpha);

        vc.addVertex(mat, bx1, by1, bz1).setColor(r, g, bl, alpha);
        vc.addVertex(mat, bx2, by2, bz2).setColor(r, g, bl, alpha);
        vc.addVertex(mat, ax2, ay2, az2).setColor(r, g, bl, alpha);
        vc.addVertex(mat, ax1, ay1, az1).setColor(r, g, bl, alpha);
    }

    private static void drawMagicCircle(VertexConsumer vc, Matrix4f mat, Vec3 center, float radius, float rot,
            int r, int g, int b, int alpha) {
        if (alpha <= 1 || radius <= 0.05F) {
            return;
        }
        drawRing3D(vc, mat, center, radius, Math.max(0.06F, radius * 0.045F), 28, r, g, b, alpha);
        drawRing3D(vc, mat, center, radius * 0.78F, Math.max(0.04F, radius * 0.025F), 24, r, g, b, (int) (alpha * 0.8F));

        float w = Math.max(0.045F, radius * 0.03F);
        for (int sq = 0; sq < 2; sq++) {
            float offset = rot + sq * (float) (Math.PI / 4.0D);
            for (int i = 0; i < 4; i++) {
                double a1 = offset + i * Math.PI * 0.5D;
                double a2 = offset + (i + 1) * Math.PI * 0.5D;
                Vec3 p1 = center.add(Math.cos(a1) * radius, 0.0D, Math.sin(a1) * radius);
                Vec3 p2 = center.add(Math.cos(a2) * radius, 0.0D, Math.sin(a2) * radius);
                drawFlatRibbon(vc, mat, p1, p2, w, r, g, b, (int) (alpha * 0.85F));
            }
        }
    }

    private static void drawRing3D(VertexConsumer vc, Matrix4f mat, Vec3 center, float radius, float width,
            int segments, int r, int g, int b, int alpha) {
        if (alpha <= 1 || radius <= 0.02F) {
            return;
        }
        float inner = Math.max(0.0F, radius - width * 0.5F);
        float outer = radius + width * 0.5F;
        float y = (float) center.y;
        for (int i = 0; i < segments; i++) {
            double a0 = Math.PI * 2.0D * i / segments;
            double a1 = Math.PI * 2.0D * (i + 1) / segments;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            float ix0 = (float) center.x + c0 * inner, iz0 = (float) center.z + s0 * inner;
            float ox0 = (float) center.x + c0 * outer, oz0 = (float) center.z + s0 * outer;
            float ix1 = (float) center.x + c1 * inner, iz1 = (float) center.z + s1 * inner;
            float ox1 = (float) center.x + c1 * outer, oz1 = (float) center.z + s1 * outer;

            vc.addVertex(mat, ix0, y, iz0).setColor(r, g, b, alpha);
            vc.addVertex(mat, ox0, y, oz0).setColor(r, g, b, alpha);
            vc.addVertex(mat, ox1, y, oz1).setColor(r, g, b, alpha);
            vc.addVertex(mat, ix1, y, iz1).setColor(r, g, b, alpha);

            vc.addVertex(mat, ix1, y, iz1).setColor(r, g, b, alpha);
            vc.addVertex(mat, ox1, y, oz1).setColor(r, g, b, alpha);
            vc.addVertex(mat, ox0, y, oz0).setColor(r, g, b, alpha);
            vc.addVertex(mat, ix0, y, iz0).setColor(r, g, b, alpha);
        }
    }

    private static void drawFlatRibbon(VertexConsumer vc, Matrix4f mat, Vec3 a, Vec3 b, float halfW,
            int r, int g, int bl, int alpha) {
        Vec3 dir = b.subtract(a);
        double len = Math.hypot(dir.x, dir.z);
        if (len < 1.0E-4D) {
            return;
        }
        float nx = (float) (-dir.z / len) * halfW;
        float nz = (float) (dir.x / len) * halfW;
        float y = (float) a.y;
        vc.addVertex(mat, (float) a.x - nx, y, (float) a.z - nz).setColor(r, g, bl, alpha);
        vc.addVertex(mat, (float) a.x + nx, y, (float) a.z + nz).setColor(r, g, bl, alpha);
        vc.addVertex(mat, (float) b.x + nx, y, (float) b.z + nz).setColor(r, g, bl, alpha);
        vc.addVertex(mat, (float) b.x - nx, y, (float) b.z - nz).setColor(r, g, bl, alpha);

        vc.addVertex(mat, (float) b.x - nx, y, (float) b.z - nz).setColor(r, g, bl, alpha);
        vc.addVertex(mat, (float) b.x + nx, y, (float) b.z + nz).setColor(r, g, bl, alpha);
        vc.addVertex(mat, (float) a.x + nx, y, (float) a.z + nz).setColor(r, g, bl, alpha);
        vc.addVertex(mat, (float) a.x - nx, y, (float) a.z - nz).setColor(r, g, bl, alpha);
    }

    private static void drawDiamondSigil(VertexConsumer vc, Matrix4f mat, Vec3 cam, Vec3 center, float size, float rot,
            int r, int g, int b, int alpha) {
        Vec3 top = center.add(0.0D, size, 0.0D);
        Vec3 bottom = center.add(0.0D, -size, 0.0D);
        Vec3 left = center.add(Math.cos(rot) * size * 0.65D, 0.0D, Math.sin(rot) * size * 0.65D);
        Vec3 right = center.add(-Math.cos(rot) * size * 0.65D, 0.0D, -Math.sin(rot) * size * 0.65D);
        drawCameraBeam(vc, mat, cam, top, left, 0.055F, r, g, b, alpha);
        drawCameraBeam(vc, mat, cam, left, bottom, 0.055F, r, g, b, alpha);
        drawCameraBeam(vc, mat, cam, bottom, right, 0.055F, r, g, b, alpha);
        drawCameraBeam(vc, mat, cam, right, top, 0.055F, r, g, b, alpha);
    }

    private static void spawnBlinkParticles(ClientLevel level, Vec3 start, Vec3 end) {
        level.addAlwaysVisibleParticle(ParticleTypes.FLASH, true, start.x, start.y + 1.0, start.z, 0, 0, 0);
        level.addAlwaysVisibleParticle(ParticleTypes.FLASH, true, end.x, end.y + 1.0, end.z, 0, 0, 0);
        for (int i = 0; i < 24; i++) {
            double ang = Math.PI * 2.0D * i / 24.0D;
            level.addAlwaysVisibleParticle(i % 2 == 0 ? WHITE_DUST : VOID_DUST, true,
                    end.x + Math.cos(ang) * 1.4D, end.y + 0.2D, end.z + Math.sin(ang) * 1.4D,
                    Math.cos(ang) * 0.16D, 0.08D, Math.sin(ang) * 0.16D);
        }
    }

    private static void spawnBoltImpactParticles(ClientLevel level, Vec3 pos, boolean execution) {
        level.addAlwaysVisibleParticle(ParticleTypes.FLASH, true, pos.x, pos.y + 1.2, pos.z, 0, 0, 0);
        int count = execution ? 44 : 24;
        for (int i = 0; i < count; i++) {
            double ang = Math.PI * 2.0D * i / count;
            double spd = execution ? 0.28D : 0.16D;
            level.addAlwaysVisibleParticle(i % 3 == 0 ? WHITE_DUST : (execution ? CRIMSON_DUST : CYAN_DUST), true,
                    pos.x, pos.y + 0.3D, pos.z,
                    Math.cos(ang) * spd, 0.12D + level.random.nextDouble() * 0.2D, Math.sin(ang) * spd);
        }
    }

    private static void spawnMeteorExplosionParticles(ClientLevel level, Vec3 pos) {
        level.addAlwaysVisibleParticle(ParticleTypes.FLASH, true, pos.x, pos.y + 1.5, pos.z, 0, 0, 0);
        level.addAlwaysVisibleParticle(ParticleTypes.EXPLOSION_EMITTER, true, pos.x, pos.y + 0.8, pos.z, 0, 0, 0);
        for (int i = 0; i < 52; i++) {
            double ang = Math.PI * 2.0D * i / 52.0D;
            double spd = 0.22D + level.random.nextDouble() * 0.28D;
            level.addAlwaysVisibleParticle(i % 3 == 0 ? VOID_DUST : (i % 3 == 1 ? CRIMSON_DUST : ParticleTypes.FLAME),
                    true, pos.x, pos.y + 0.4D, pos.z,
                    Math.cos(ang) * spd, 0.15D + level.random.nextDouble() * 0.28D, Math.sin(ang) * spd);
        }
    }

    private static final class EyeTrail {
        private static final int MAX = 14;
        private final Deque<Vec3> left = new ArrayDeque<>(MAX);
        private final Deque<Vec3> right = new ArrayDeque<>(MAX);

        private void push(Vec3 l, Vec3 r) {
            if (left.size() >= MAX) left.removeFirst();
            if (right.size() >= MAX) right.removeFirst();
            left.addLast(l);
            right.addLast(r);
        }
    }

    private static final class BlinkFx {
        private final Vec3 start, end;
        private final float yaw;
        private final int duration;
        private final long seed;
        private int age;

        private BlinkFx(Vec3 start, Vec3 end, float yaw, int duration, long seed) {
            this.start = start;
            this.end = end;
            this.yaw = yaw;
            this.duration = duration;
            this.seed = seed;
        }
    }

    private static final class CloneFx {
        private final Vec3 pos;
        private final float yaw;
        private final int duration;
        private final int ownerId;
        private final long seed;
        private int age;

        private CloneFx(Vec3 pos, float yaw, int duration, int ownerId, long seed) {
            this.pos = pos;
            this.yaw = yaw;
            this.duration = duration;
            this.ownerId = ownerId;
            this.seed = seed;
        }
    }

    private static final class SpearFx {
        private final Vec3 origin, target;
        private final int delayTicks, duration;
        private final boolean clone;
        private final long seed;
        private int age;

        private SpearFx(Vec3 origin, Vec3 target, int delayTicks, int duration, boolean clone, long seed) {
            this.origin = origin;
            this.target = target;
            this.delayTicks = delayTicks;
            this.duration = duration;
            this.clone = clone;
            this.seed = seed;
        }
    }

    private static final class MeteorFx {
        private final Vec3 sky, impact;
        private final float radius;
        private final int fallTicks, duration;
        private final long seed;
        private int age;

        private MeteorFx(Vec3 sky, Vec3 impact, float radius, int fallTicks, int duration, long seed) {
            this.sky = sky;
            this.impact = impact;
            this.radius = radius;
            this.fallTicks = fallTicks;
            this.duration = duration;
            this.seed = seed;
        }
    }

    private static final class DomainFx {
        private final Vec3 center;
        private final float radius;
        private final int duration;
        private final int ownerId;
        private final long seed;
        private int age;

        private DomainFx(Vec3 center, float radius, int duration, int ownerId, long seed) {
            this.center = center;
            this.radius = radius;
            this.duration = duration;
            this.ownerId = ownerId;
            this.seed = seed;
        }
    }

    private static final class BoltFx {
        private final Vec3 pos;
        private final float scale;
        private final int duration;
        private final boolean chain;
        private final long seed;
        private int age;

        private BoltFx(Vec3 pos, float scale, int duration, boolean chain, long seed) {
            this.pos = pos;
            this.scale = scale;
            this.duration = duration;
            this.chain = chain;
            this.seed = seed;
        }
    }

    private static final class ExecutionFx {
        private final Vec3 pos;
        private final int duration;
        private final long seed;
        private int age;

        private ExecutionFx(Vec3 pos, int duration, long seed) {
            this.pos = pos;
            this.duration = duration;
            this.seed = seed;
        }
    }

    private static final class MarkFx {
        private final int entityId;
        private final int duration;
        private int age;

        private MarkFx(int entityId, int duration) {
            this.entityId = entityId;
            this.duration = duration;
        }
    }
}
