package org.agmas.noellesroles.client.fx;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.particle.CustomParticleHandlers;
import io.wifi.starrailexpress.client.util.ClientSkinCache;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.BatModel;
import net.minecraft.client.model.PigModel;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.client.CommandBlockImpactClient;
import org.agmas.noellesroles.game.roles.killer.scatterer.ScattererMotion;
import org.agmas.noellesroles.game.roles.killer.scatterer.ScattererVisuals;
import org.agmas.noellesroles.role_data.killer.ScattererRoleData;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/** 散相客立体体素演出引擎：双层皮肤体素、自适应表面姿态、零GC体素火花池与立体法阵。 */
public final class ScattererVoxelClientFx {
    public enum LandingPreview { NONE, VALID, TARGET_LOCKED }

    private static final int SCATTER = 1, PILE = 5, SHADOW = 6, ANCHOR = 13, CAST = 14;
    private static final int ECHO_TIMEOUT = 10;
    private static final int SPARK_POOL_SIZE = 768;

    private static final int CYAN_CORE = 0xFFE6FFFC;
    private static final int CYAN_BRIGHT = 0xFF3CF2DE;
    private static final int CYAN_DEEP = 0xFF158A85;
    private static final int CRIMSON_BRIGHT = 0xFFFF3355;
    private static final int CRIMSON_DEEP = 0xFF8C112B;
    private static final int ABYSS_BLACK = 0xFF16131D;

    private static final ResourceLocation BAT_TEXTURE = ResourceLocation.withDefaultNamespace("textures/entity/bat.png");
    private static final ResourceLocation PIG_TEXTURE = ResourceLocation.withDefaultNamespace("textures/entity/pig/pig.png");
    private static final ResourceLocation WHITE = ResourceLocation.withDefaultNamespace("textures/misc/white.png");
    private static final UV[] PLAIN = uv(0, 0, 4, 4, 4, 0, 0, 0, 4, 4, 4);

    private static final Map<Integer, Form> FORMS = new HashMap<>();
    private static final Map<Integer, Vec3> SURFACE_NORMALS = new HashMap<>();
    private static final Map<Integer, Vec3> PREV_NORMALS = new HashMap<>();
    private static final Map<Integer, Scene> ANCHORS = new HashMap<>();
    private static final Map<Integer, Echo> ECHOES = new HashMap<>();
    private static final ArrayList<Scene> SCENES = new ArrayList<>();
    private static final Spark[] SPARKS = new Spark[SPARK_POOL_SIZE];
    private static final Random RNG = new Random(0x5CA77E2L);

    private static final Body[] WIDE = body(4), SLIM = body(3);
    private static ClientLevel world;
    private static CameraType forcedCameraBeforeShadow;
    private static int clock, possessionStart, possessionEnd, sparkCursor;
    private static int cameraStart = -1;
    private static float cameraReleaseFrom;
    private static int cameraRelease = -1;
    private static Bat bat;
    private static BatModel batModel;
    private static PigModel<AbstractClientPlayer> pigModel;
    private static LandingPreview localLandingPreview = LandingPreview.NONE;

    static {
        for (int i = 0; i < SPARK_POOL_SIZE; i++) SPARKS[i] = new Spark();
    }

    private ScattererVoxelClientFx() { }

    public static void register() {
        CustomParticleHandlers.register(ScattererVisuals.FX, ScattererVoxelClientFx::play);
        CustomParticleHandlers.register(ScattererVisuals.ECHO, ScattererVoxelClientFx::receiveEcho);
        ClientTickEvents.END_CLIENT_TICK.register(ScattererVoxelClientFx::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> reset(null));
        WorldRenderEvents.AFTER_ENTITIES.register(ScattererVoxelClientFx::renderScenes);
        ScattererPossessionPost.register();
    }

    private static void reset(ClientLevel level) {
        if (world == level) return;
        restoreShadowCamera();
        world = level;
        FORMS.clear();
        SURFACE_NORMALS.clear();
        PREV_NORMALS.clear();
        ANCHORS.clear();
        ECHOES.clear();
        SCENES.clear();
        for (Spark s : SPARKS) s.active = false;
        clock = possessionStart = possessionEnd = 0;
        cameraStart = cameraRelease = -1;
        localLandingPreview = LandingPreview.NONE;
        bat = null;
    }

    private static void tick(Minecraft mc) {
        reset(mc.level);
        if (mc.level == null || mc.isPaused()) return;
        clock++;

        for (Spark s : SPARKS) {
            if (s.active) s.tick();
        }

        boolean wasDetached = cameraStart >= 0;
        if (!FORMS.isEmpty()) {
            Iterator<Map.Entry<Integer, Form>> it = FORMS.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<Integer, Form> entry = it.next();
                Form form = entry.getValue();
                Entity ent = world.getEntity(entry.getKey());
                boolean dead = ent instanceof AbstractClientPlayer player
                        && player.getUUID().equals(form.uuid) && (player.isSpectator() || !player.isAlive());
                if (clock >= form.end || dead) {
                    it.remove();
                    SURFACE_NORMALS.remove(entry.getKey());
                    PREV_NORMALS.remove(entry.getKey());
                    continue;
                }
                if (ent instanceof AbstractClientPlayer player && (form.mode == SCATTER || form.mode == CAST)) {
                    updatePlayerSurfaceNormal(mc, player);
                    emitMovementTrail(player, form);
                } else if (ent instanceof AbstractClientPlayer player && form.mode == SHADOW) {
                    emitShadowTrail(player);
                } else if (ent instanceof AbstractClientPlayer player && form.mode == PILE) {
                    emitPileHeartbeat(player, form);
                }
            }
        }

        for (Scene anchor : ANCHORS.values()) {
            if (clock % 4 == 0) {
                spawnSpark(anchor.point.x + rand(-0.22, 0.22), anchor.point.y + 0.35 + rand(0, 0.2), anchor.point.z + rand(-0.22, 0.22),
                        rand(-0.015, 0.015), 0.03 + rand(0, 0.025), rand(-0.015, 0.015),
                        -0.0005F, 0.96F, 14 + RNG.nextInt(10), 0.035F,
                        RNG.nextBoolean() ? CRIMSON_BRIGHT : CYAN_BRIGHT, true);
            }
        }
        ANCHORS.values().removeIf(scene -> clock >= scene.end);

        Iterator<Scene> sceneIt = SCENES.iterator();
        while (sceneIt.hasNext()) {
            Scene scene = sceneIt.next();
            if (scene.mode == 15) {
                emitPossessionSparks(scene);
            }
            if (clock >= scene.end) {
                if (scene.mode == 3) {
                    emitDecoyDissipate(scene.point);
                }
                sceneIt.remove();
            }
        }

        Iterator<Map.Entry<Integer, Echo>> echoIt = ECHOES.entrySet().iterator();
        while (echoIt.hasNext()) {
            Echo echo = echoIt.next().getValue();
            if (clock - echo.received >= ECHO_TIMEOUT) {
                emitEchoDissolve(echo.to.point);
                echoIt.remove();
            }
        }

        if (mc.player == null || mc.player.isRemoved() || mc.player.isSpectator() || !mc.player.isAlive()) {
            possessionEnd = 0;
            localLandingPreview = LandingPreview.NONE;
            if (mc.player != null) {
                FORMS.remove(mc.player.getId());
                ANCHORS.remove(mc.player.getId());
            }
        }
        if (wasDetached && (mc.player == null || form(mc.player) == null)) endCamera();
        if (mc.player == null || !isShadow(mc.player)) restoreShadowCamera();
        else if (!mc.options.getCameraType().isFirstPerson()) mc.options.setCameraType(CameraType.FIRST_PERSON);
    }

    private static void updatePlayerSurfaceNormal(Minecraft mc, AbstractClientPlayer player) {
        int id = player.getId();
        Vec3 targetNormal = new Vec3(0, 1, 0);
        if (mc.player != null && player == mc.player) {
            Direction surf = ScattererControls.predictedSurface();
            if (surf != null) {
                Direction out = surf.getOpposite();
                targetNormal = new Vec3(out.getStepX(), out.getStepY(), out.getStepZ());
            }
        } else {
            AABB box = player.getBoundingBox();
            Direction best = Direction.DOWN;
            for (Direction d : Direction.values()) {
                Vec3 probe = new Vec3(d.getStepX() * 0.22, d.getStepY() * 0.22, d.getStepZ() * 0.22);
                if (!world.noCollision(player, box.move(probe))) {
                    best = d;
                    if (d != Direction.DOWN) break;
                }
            }
            Direction out = best.getOpposite();
            targetNormal = new Vec3(out.getStepX(), out.getStepY(), out.getStepZ());
        }
        Vec3 cur = SURFACE_NORMALS.getOrDefault(id, new Vec3(0, 1, 0));
        PREV_NORMALS.put(id, cur);
        Vec3 next = cur.lerp(targetNormal, 0.28);
        if (next.lengthSqr() > 1e-6) next = next.normalize();
        SURFACE_NORMALS.put(id, next);
    }

    private static void emitMovementTrail(AbstractClientPlayer player, Form form) {
        Vec3 motion = player.position().subtract(player.xo, player.yo, player.zo);
        double speed = motion.length();
        Vec3 norm = SURFACE_NORMALS.getOrDefault(player.getId(), new Vec3(0, 1, 0));
        Vec3 center = player.position().add(norm.scale(0.26));
        if (form.mode == CAST) {
            for (int i = 0; i < 3; i++) {
                double ang = RNG.nextDouble() * Mth.TWO_PI;
                spawnSpark(player.getX() + Math.cos(ang) * 0.42, player.getY() + rand(0.1, 1.5), player.getZ() + Math.sin(ang) * 0.42,
                        Math.cos(ang) * 0.03, 0.04 + rand(0, 0.04), Math.sin(ang) * 0.03,
                        0.001F, 0.92F, 12 + RNG.nextInt(8), 0.042F,
                        i == 0 ? CYAN_CORE : CYAN_BRIGHT, true);
            }
            return;
        }
        if (speed > 0.04 || clock % 3 == 0) {
            int count = speed > 0.14 ? 2 : 1;
            for (int i = 0; i < count; i++) {
                spawnSpark(center.x + rand(-0.18, 0.18), center.y + rand(-0.12, 0.18), center.z + rand(-0.18, 0.18),
                        -motion.x * 0.18 + rand(-0.015, 0.015), -motion.y * 0.18 + 0.015, -motion.z * 0.18 + rand(-0.015, 0.015),
                        0.0008F, 0.92F, 12 + RNG.nextInt(10), 0.036F + (float) Math.min(0.02, speed * 0.08),
                        RNG.nextInt(3) == 0 ? CYAN_CORE : CYAN_BRIGHT, RNG.nextInt(3) != 0);
            }
        }
    }

    private static void emitShadowTrail(AbstractClientPlayer player) {
        if (clock % 2 != 0) return;
        Vec3 pos = player.position().add(0, 0.9, 0);
        spawnSpark(pos.x + rand(-0.32, 0.32), pos.y + rand(-0.45, 0.45), pos.z + rand(-0.32, 0.32),
                rand(-0.02, 0.02), rand(0.005, 0.03), rand(-0.02, 0.02),
                0F, 0.93F, 14 + RNG.nextInt(10), 0.045F,
                RNG.nextInt(3) == 0 ? CRIMSON_BRIGHT : ABYSS_BLACK, RNG.nextInt(3) == 0);
    }

    private static void emitPileHeartbeat(AbstractClientPlayer player, Form form) {
        if (clock % 14 == 0) {
            for (int i = 0; i < 4; i++) {
                double ang = RNG.nextDouble() * Mth.TWO_PI;
                spawnSpark(player.getX() + Math.cos(ang) * 0.25, player.getY() + 0.12, player.getZ() + Math.sin(ang) * 0.25,
                        Math.cos(ang) * 0.04, 0.06 + rand(0, 0.04), Math.sin(ang) * 0.04,
                        -0.004F, 0.93F, 12 + RNG.nextInt(8), 0.038F,
                        i % 2 == 0 ? CRIMSON_BRIGHT : CYAN_BRIGHT, true);
            }
        }
    }

    private static void emitPossessionSparks(Scene scene) {
        float age = clock - scene.start;
        float progress = clamp(age / Math.max(1F, scene.end - scene.start));
        double radius = Mth.lerp(progress, 1.35, 0.28);
        for (int arm = 0; arm < 2; arm++) {
            double ang = age * 0.36 + arm * Math.PI;
            double sx = scene.point.x + Math.cos(ang) * radius;
            double sz = scene.point.z + Math.sin(ang) * radius;
            double sy = scene.point.y + 0.35 + progress * 0.9 + Math.sin(age * 0.25 + arm) * 0.2;
            spawnSpark(sx, sy, sz,
                    (scene.point.x - sx) * 0.08, 0.025, (scene.point.z - sz) * 0.08,
                    0F, 0.92F, 11 + RNG.nextInt(6), 0.045F,
                    arm == 0 ? CRIMSON_BRIGHT : ABYSS_BLACK, arm == 0);
        }
    }

    private static void emitDecoyDissipate(Vec3 point) {
        for (int i = 0; i < 32; i++) {
            double ang = RNG.nextDouble() * Mth.TWO_PI;
            double spd = 0.03 + RNG.nextDouble() * 0.07;
            spawnSpark(point.x + rand(-0.25, 0.25), point.y + rand(0.1, 0.9), point.z + rand(-0.25, 0.25),
                    Math.cos(ang) * spd, 0.04 + RNG.nextDouble() * 0.07, Math.sin(ang) * spd,
                    0.001F, 0.93F, 14 + RNG.nextInt(10), 0.044F,
                    i % 3 == 0 ? CYAN_CORE : CYAN_DEEP, i % 3 == 0);
        }
    }

    private static void emitEchoDissolve(Vec3 point) {
        for (int i = 0; i < 48; i++) {
            double ang = RNG.nextDouble() * Mth.TWO_PI;
            double r = RNG.nextDouble() * 0.35;
            spawnSpark(point.x + Math.cos(ang) * r, point.y + rand(0.1, 1.75), point.z + Math.sin(ang) * r,
                    Math.cos(ang) * 0.03, 0.04 + RNG.nextDouble() * 0.06, Math.sin(ang) * 0.03,
                    0.0015F, 0.94F, 16 + RNG.nextInt(12), 0.042F,
                    i % 3 == 0 ? CYAN_BRIGHT : (i % 2 == 0 ? CYAN_CORE : 0xFFC5CFD6), i % 3 == 0);
        }
    }

    private static void emitReformBurst(Vec3 point, int extra) {
        int count = extra == 2 ? 80 : extra == 1 ? 72 : 45;
        for (int i = 0; i < count; i++) {
            double ang = RNG.nextDouble() * Mth.TWO_PI;
            double horiz = (extra == 0 ? 0.08 : 0.12) + RNG.nextDouble() * (extra == 0 ? 0.14 : 0.24);
            double vy = (extra == 2 ? rand(-0.08, 0.28) : 0.06 + RNG.nextDouble() * (extra == 1 ? 0.26 : 0.14));
            int color = switch (extra) {
                case 2 -> i % 3 == 0 ? CRIMSON_BRIGHT : (i % 3 == 1 ? CRIMSON_DEEP : ABYSS_BLACK);
                case 1 -> i % 3 == 0 ? CRIMSON_BRIGHT : (i % 3 == 1 ? CYAN_BRIGHT : CYAN_CORE);
                default -> i % 3 == 0 ? CYAN_CORE : (i % 3 == 1 ? CYAN_BRIGHT : CYAN_DEEP);
            };
            boolean glow = (color != ABYSS_BLACK && i % 2 == 0);
            spawnSpark(point.x + rand(-0.2, 0.2), point.y + 0.18 + rand(0, 0.4), point.z + rand(-0.2, 0.2),
                    Math.cos(ang) * horiz, vy, Math.sin(ang) * horiz,
                    extra == 2 ? -0.003F : -0.009F, 0.93F, 16 + RNG.nextInt(14),
                    0.045F + RNG.nextFloat() * 0.035F, color, glow);
        }
    }

    private static void emitMorphBurst(Vec3 point) {
        for (int i = 0; i < 22; i++) {
            double ang = RNG.nextDouble() * Mth.TWO_PI;
            double spd = 0.05 + RNG.nextDouble() * 0.09;
            spawnSpark(point.x, point.y + 0.35 + rand(-0.15, 0.3), point.z,
                    Math.cos(ang) * spd, rand(-0.02, 0.08), Math.sin(ang) * spd,
                    -0.002F, 0.91F, 10 + RNG.nextInt(8), 0.038F,
                    i % 2 == 0 ? CYAN_CORE : CYAN_BRIGHT, true);
        }
    }

    private static void emitPileBurst(Vec3 point) {
        for (int i = 0; i < 56; i++) {
            double ang = RNG.nextDouble() * Mth.TWO_PI;
            double spd = 0.06 + RNG.nextDouble() * 0.14;
            spawnSpark(point.x + rand(-0.2, 0.2), point.y + 0.25 + rand(0, 0.8), point.z + rand(-0.2, 0.2),
                    Math.cos(ang) * spd, 0.05 + RNG.nextDouble() * 0.14, Math.sin(ang) * spd,
                    -0.012F, 0.92F, 16 + RNG.nextInt(14), 0.042F + RNG.nextFloat() * 0.025F,
                    i % 4 == 0 ? CRIMSON_BRIGHT : (i % 2 == 0 ? CYAN_BRIGHT : 0xFFB0C4D4), i % 4 == 0);
        }
    }

    private static void play(ClientLevel level, Vec3 point, int ticks, float[] packet) {
        if (packet.length != 8) return;
        reset(level);
        int owner = (int) packet[0], packed = (int) packet[1], mode = packed & 15;
        int extra = ScattererVisuals.extra(packed);
        UUID uuid = ScattererVisuals.skinId(packet);
        float yaw = ScattererVisuals.yaw(packed);
        var mc = Minecraft.getInstance();
        boolean local = mc.player != null && mc.player.getId() == owner && mc.player.getUUID().equals(uuid);
        switch (mode) {
            case 0 -> {
                FORMS.remove(owner);
                SURFACE_NORMALS.remove(owner);
                PREV_NORMALS.remove(owner);
                ANCHORS.remove(owner);
                SCENES.removeIf(scene -> scene.uuid.equals(uuid) && scene.mode != 3 && scene.mode != 4);
                if (local) {
                    endCamera();
                    restoreShadowCamera();
                }
            }
            case SCATTER, PILE, SHADOW, 9, 10, 11, CAST, 15 -> {
                Form previous = FORMS.get(owner);
                boolean continuation = previous != null && previous.uuid.equals(uuid)
                        && (mode == previous.mode || mode == SCATTER && previous.mode == CAST);
                int start = continuation ? previous.start : clock;
                int morphStart = -100;
                if (previous != null && previous.uuid.equals(uuid) && previous.mode != mode
                        && previous.mode != CAST && mode != PILE && mode != SHADOW && mode != 15) {
                    morphStart = clock;
                    emitMorphBurst(point);
                } else if (mode == PILE && !continuation) {
                    emitPileBurst(point);
                } else if (mode == CAST && !continuation) {
                    for (int i = 0; i < 36; i++) {
                        double ang = i * Mth.TWO_PI / 18;
                        spawnSpark(point.x + Math.cos(ang) * 0.35, point.y + (i / 36.0) * 1.4, point.z + Math.sin(ang) * 0.35,
                                Math.cos(ang) * 0.05, 0.05 + rand(0, 0.04), Math.sin(ang) * 0.05,
                                0.001F, 0.91F, 12 + RNG.nextInt(8), 0.04F,
                                i % 3 == 0 ? CYAN_CORE : CYAN_BRIGHT, true);
                    }
                }
                int end = mode == SCATTER ? Integer.MAX_VALUE : ticks > 0 ? clock + ticks
                        : mode == CAST ? clock + 12 : mode == SHADOW ? clock + 400 : mode == PILE ? clock + 30 : Integer.MAX_VALUE;
                int expand = continuation ? previous.expand
                        : mode == SCATTER && ticks > 0 ? Math.min(ticks, 12) : 12;
                FORMS.put(owner, new Form(mode, uuid, start, end, expand, morphStart));

                if (mode == 15) {
                    int sEnd = clock + (ticks > 0 ? ticks : 60);
                    SCENES.removeIf(s -> s.mode == 15 && s.uuid.equals(uuid));
                    SCENES.add(new Scene(15, 0, point, uuid, null, yaw, clock, sEnd));
                }
                if (local && (mode == SCATTER || mode == CAST || mode == SHADOW)) {
                    if (mode == SHADOW) {
                        cameraStart = -1;
                        forceShadowCamera();
                    }
                    if (cameraStart < 0 && mode != SHADOW) cameraStart = start;
                    cameraRelease = -1;
                }
            }
            case 12 -> {
                Form previous = FORMS.get(owner);
                int morphStart = previous != null && previous.uuid.equals(uuid) && previous.mode != 12 ? clock : -100;
                if (morphStart == clock) emitMorphBurst(point);
                FORMS.put(owner, new Form(12, uuid, clock,
                        ticks > 0 ? clock + ticks : Integer.MAX_VALUE, 12, morphStart));
            }
            case 7 -> {
                if (!local) return;
                possessionStart = clock;
                possessionEnd = clock + (ticks > 0 ? ticks : 60);
            }
            case 8 -> { if (local) possessionEnd = 0; }
            case 2, 3, 4, ANCHOR -> {
                PlayerSkin skin = null;
                if (mode == ANCHOR && level.getEntity(owner) instanceof AbstractClientPlayer player
                        && player.getUUID().equals(uuid)) skin = player.getSkin();
                int end = clock + (ticks > 0 ? ticks : mode == ANCHOR ? 400 : mode == 4 ? 22 : 20);
                Scene scene = new Scene(mode, extra, point, uuid, skin, yaw, clock, end);
                if (mode == ANCHOR) ANCHORS.put(owner, scene);
                else {
                    SCENES.add(scene);
                    if (mode == 4) {
                        emitReformBurst(point, extra);
                        if (extra >= 1 && mc.player != null && mc.player.position().distanceToSqr(point) <= 144) {
                            CommandBlockImpactClient.triggerCustomShake(extra == 2 ? 9 : 7, 1);
                        }
                    }
                }
            }
            default -> { }
        }
    }

    private static PlayerSkin profileSkin(UUID uuid) {
        var connection = Minecraft.getInstance().getConnection();
        var info = connection == null ? null : connection.getPlayerInfo(uuid);
        if (info == null) info = ClientSkinCache.getCachedPlayerInfo(uuid);
        return info == null ? DefaultPlayerSkin.get(uuid) : info.getSkin();
    }

    private static void receiveEcho(ClientLevel level, Vec3 point, int ignored, float[] packet) {
        if (packet.length != 8) return;
        reset(level);
        int id = (int) packet[0], packed = (int) packet[1], flags = packed & 7;
        UUID model = ScattererVisuals.skinId(packet);
        float yaw = ScattererVisuals.yaw(packed), pitch = ScattererVisuals.pitch(packed);
        Echo echo = ECHOES.get(id);
        if (echo == null || !echo.model.equals(model) || clock - echo.received > 6 || echo.to.point.distanceToSqr(point) > 64) {
            ECHOES.put(id, new Echo(model, new Sample(point, yaw, pitch, 0, 0), flags));
            return;
        }
        Sample from = echo.sample(clock);
        double step = echo.to.point.distanceTo(point);
        echo.from = from;
        echo.to = new Sample(point, yaw, pitch, echo.to.stride + (float) Math.min(step, 1) * 7,
                (flags & 4) != 0 ? (float) Math.min(step * 7, 1.4) : (float) Math.min(step * 5, 1));
        if ((flags & 2) != 0 && ((echo.flags & 2) == 0 || clock - echo.swing >= 8)) echo.swing = clock;
        echo.flags = flags;
        echo.received = clock;
    }

    private static Form form(AbstractClientPlayer player) {
        if (world == null || player.level() != world || player.isSpectator()) return null;
        Form result = FORMS.get(player.getId());
        return result != null && result.uuid.equals(player.getUUID()) && clock < result.end ? result : null;
    }

    private static void endCamera() {
        if (cameraStart < 0) return;
        cameraReleaseFrom = smooth((clock - cameraStart) / 12F);
        cameraRelease = clock;
        cameraStart = -1;
    }

    public static float cameraDistance(Entity entity, float partial) {
        var mc = Minecraft.getInstance();
        if (world != mc.level || entity == null || entity != mc.player || mc.player.isSpectator() || !mc.player.isAlive()) return 0;
        float now = clock + partial;
        if (cameraStart >= 0) return 3.25F * smooth((now - cameraStart) / 12);
        return cameraRelease < 0 ? 0 : 3.25F * cameraReleaseFrom * (1 - smooth((now - cameraRelease) / 8));
    }

    public static Vec3 cameraNormalOffset(float partial) {
        var mc = Minecraft.getInstance();
        if (mc.player == null) return Vec3.ZERO;
        float frac = clamp(cameraDistance(mc.player, partial) / 3.25F);
        if (frac <= 0.01F) return Vec3.ZERO;
        int id = mc.player.getId();
        Vec3 prev = PREV_NORMALS.getOrDefault(id, new Vec3(0, 1, 0));
        Vec3 cur = SURFACE_NORMALS.getOrDefault(id, new Vec3(0, 1, 0));
        Vec3 n = prev.lerp(cur, partial);
        double ox = n.x * 0.18 * frac;
        double oy = (n.y > 0.3 ? 0.20 : n.y < -0.3 ? -0.16 : 0.08) * frac;
        double oz = n.z * 0.18 * frac;
        return new Vec3(ox, oy, oz);
    }

    public static LandingPreview localLandingPreview() { return localLandingPreview; }

    public static boolean isShadow(AbstractClientPlayer player) {
        Form current = form(player);
        return current != null && (current.mode == SHADOW || current.mode == 15);
    }

    public static boolean usesRealSkin(AbstractClientPlayer player) {
        return player instanceof EchoActor || isShadow(player);
    }

    public static boolean hideHands(AbstractClientPlayer player, float partial) {
        Form current = form(player);
        if (isShadow(player)) return false;
        return current != null && current.mode != 12 || cameraDistance(player, partial) > .12F;
    }

    static int screenStage() {
        var player = Minecraft.getInstance().player;
        Form form = player == null ? null : form(player);
        return form == null ? cameraRelease >= 0 ? 1 : 0 : isShadow(player) ? 2 : 1;
    }

    static float screenIntensity(float partial) {
        var player = Minecraft.getInstance().player;
        Form form = player == null ? null : form(player);
        if (form == null) return cameraDistance(player, partial) / 3.25F;
        float age = clock + partial - form.start;
        return smooth(age / Math.min(form.expand, 12)) * smooth((form.end - clock - partial) / 7);
    }

    public static float possessionProgress(float partial) {
        var mc = Minecraft.getInstance();
        if (world == null || mc.level != world || mc.player == null || mc.player.isSpectator() || !mc.player.isAlive()
                || clock >= possessionEnd || possessionEnd <= possessionStart) return -1;
        return Mth.clamp((clock + partial - possessionStart) / (possessionEnd - possessionStart), 0, 1);
    }

    /** 仅替换有散相状态包且 UUID 匹配的玩家，原版影子/装备/名字不会泄漏。 */
    public static boolean replace(Entity entity, double x, double y, double z, float partial, PoseStack poses,
                                  MultiBufferSource buffers, int light) {
        if (world == null || FORMS.isEmpty() || !(entity instanceof AbstractClientPlayer player)) return false;
        Form form = form(player);
        if (form == null) return false;
        var mc = Minecraft.getInstance();
        if (form.mode == SHADOW) {
            if (mc.player != null && !player.isInvisibleTo(mc.player)
                    && !(player == mc.player && mc.options.getCameraType().isFirstPerson())) {
                poses.pushPose();
                poses.translate(x, y, z);
                drawShadowOrbitVoxels(poses, buffers, clock + partial - form.start);
                poses.popPose();
            }
            return false;
        }
        float morphAge = clock + partial - form.morphStart;
        if (form.mode == 12 && morphAge >= 8F) return false;
        if (form.mode == 15) return true;
        if (mc.player == null || player.isInvisibleTo(mc.player)) return true;

        float age = clock + partial - form.start, yaw = Mth.rotLerp(partial, player.yBodyRotO, player.yBodyRot);
        int selfAlpha = 255;
        if (player == mc.player) {
            float camDist = cameraDistance(player, partial);
            if (camDist < 0.55F) selfAlpha = Math.round(Mth.lerp(camDist / 0.55F, 95F, 255F));
        }

        Vec3 vShift = player == mc.player ? ScattererControls.interpolatedVisualOffset(partial) : Vec3.ZERO;
        poses.pushPose();
        try {
            poses.translate(x + vShift.x, y + vShift.y, z + vShift.z);
            if (form.mode == 12) {
                float p = clamp(morphAge / 8F);
                poses.mulPose(Axis.YP.rotationDegrees(-yaw + (1 - p) * 160F));
                drawVoxels(poses, buffers, player.getSkin(), light, age, 1 - smooth(p), false, 0, 0, 0, selfAlpha);
                drawCoreCluster(poses, buffers, age, 1 - p);
                return true;
            }
            switch (form.mode) {
                case CAST -> {
                    float progress = clamp(age / 12F);
                    poses.mulPose(Axis.YP.rotationDegrees(-yaw));
                    drawVoxels(poses, buffers, player.getSkin(), light, age, smooth(progress), true, 0, 0, 0, selfAlpha);
                    drawScanPlane(poses, buffers, progress);
                }
                case SCATTER -> {
                    Vec3 norm = PREV_NORMALS.getOrDefault(player.getId(), new Vec3(0, 1, 0))
                            .lerp(SURFACE_NORMALS.getOrDefault(player.getId(), new Vec3(0, 1, 0)), partial);
                    if (norm.lengthSqr() > 1e-6) norm = norm.normalize();
                    if (norm.y < 0.995) {
                        poses.translate(0, 0.24, 0);
                        Quaternionf rot = new Quaternionf().rotationTo(new Vector3f(0, 1, 0),
                                new Vector3f((float) norm.x, (float) norm.y, (float) norm.z));
                        poses.mulPose(rot);
                        poses.translate(0, -0.24, 0);
                    }
                    poses.mulPose(Axis.YP.rotationDegrees(-yaw));
                    Vec3 motion = player.position().subtract(player.xo, player.yo, player.zo);
                    if (motion.lengthSqr() > 1) motion = Vec3.ZERO;
                    motion = motion.yRot(yaw * Mth.DEG_TO_RAD);
                    float morphPulse = morphAge >= 0 && morphAge < 8F ? (1F - smooth(morphAge / 8F)) * 0.45F : 0F;
                    drawVoxels(poses, buffers, player.getSkin(), light, age, clamp(smooth(age / form.expand) + morphPulse),
                            true, (float) motion.x, (float) motion.y, (float) motion.z, selfAlpha);
                    drawCoreCluster(poses, buffers, age, 1F);
                }
                case PILE -> {
                    poses.mulPose(Axis.YP.rotationDegrees(-yaw));
                    float remaining = form.end - (clock + partial);
                    float assemble = remaining < 40F ? smooth(remaining / 40F) : 1F;
                    float beat = clock % 14 < 4 ? 0.08F * Mth.sin((clock % 14 + partial) * Mth.PI / 4F) : 0F;
                    drawVoxels(poses, buffers, player.getSkin(), light, age, clamp(smooth(age / 12) * assemble + beat),
                            true, 0, -beat * 0.6F, 0, selfAlpha);
                    drawDimCore(poses, buffers, age, beat);
                }
                case 9 -> drawCorpse(poses, buffers, player.getSkin(), yaw, light, 1F, 1F);
                case 10, 11 -> renderAnimal(player, form.mode, poses, buffers, light, age, yaw, partial, morphAge);
                default -> { }
            }
        } finally {
            poses.popPose();
        }
        return true;
    }

    private static void drawScanPlane(PoseStack poses, MultiBufferSource buffers, float progress) {
        float y = Mth.lerp(progress, 0.05F, 1.82F);
        VertexConsumer out = buffers.getBuffer(RenderType.lightning());
        PoseStack.Pose pose = poses.last();
        int col = CYAN_BRIGHT;
        for (int i = 0; i < 4; i++) {
            float sx = i < 2 ? 0.48F : 0.03F;
            float sz = i < 2 ? 0.03F : 0.48F;
            float ox = i == 2 ? -0.45F : i == 3 ? 0.45F : 0F;
            float oz = i == 0 ? -0.45F : i == 1 ? 0.45F : 0F;
            shadedCube(pose, out, ox, y, oz, sx, 0.025F, sz, col, 0xF000F0, false);
        }
    }

    private static void drawCoreCluster(PoseStack poses, MultiBufferSource buffers, float age, float scale) {
        if (scale <= 0.02F) return;
        VertexConsumer glow = buffers.getBuffer(RenderType.lightning());
        poses.pushPose();
        poses.translate(0, 0.25, 0);
        poses.pushPose();
        poses.mulPose(Axis.YP.rotationDegrees(age * 9F));
        poses.mulPose(Axis.XP.rotationDegrees(age * 6F));
        shadedCube(poses.last(), glow, 0, 0, 0, 0.085F * scale, 0.085F * scale, 0.085F * scale, CYAN_CORE, 0xF000F0, false);
        poses.popPose();

        poses.pushPose();
        poses.mulPose(Axis.YP.rotationDegrees(-age * 7F));
        poses.mulPose(Axis.ZP.rotationDegrees(45F + age * 4F));
        shadedCube(poses.last(), glow, 0, 0, 0, 0.13F * scale, 0.13F * scale, 0.13F * scale,
                color(145, 0.18F, 0.92F, 0.85F), 0xF000F0, false);
        poses.popPose();

        for (int i = 0; i < 6; i++) {
            float a = age * (i % 2 == 0 ? 0.22F : -0.17F) + i * (Mth.TWO_PI / 6F);
            float r = (i % 2 == 0 ? 0.26F : 0.34F) * scale;
            float yy = (i % 2 == 0 ? 0.08F : -0.06F) * Mth.sin(a * 1.5F + i);
            shadedCube(poses.last(), glow, Mth.cos(a) * r, yy, Mth.sin(a) * r,
                    0.026F * scale, 0.026F * scale, 0.026F * scale,
                    i % 3 == 0 ? CYAN_CORE : CYAN_BRIGHT, 0xF000F0, false);
        }
        poses.popPose();
    }

    private static void drawShadowOrbitVoxels(PoseStack poses, MultiBufferSource buffers, float age) {
        VertexConsumer solid = buffers.getBuffer(RenderType.entityTranslucent(WHITE));
        VertexConsumer glow = buffers.getBuffer(RenderType.lightning());
        for (int i = 0; i < 12; i++) {
            boolean inner = i % 2 == 0;
            float ang = age * (inner ? 0.14F : -0.10F) + i * (Mth.TWO_PI / 12F);
            float r = inner ? 0.52F : 0.68F;
            float y = 0.90F + Mth.sin(age * 0.12F + i * 0.9F) * 0.55F;
            poses.pushPose();
            poses.translate(Mth.cos(ang) * r, y, Mth.sin(ang) * r);
            poses.mulPose(Axis.YP.rotationDegrees(age * 5F + i * 30F));
            poses.mulPose(Axis.XP.rotationDegrees(age * 4F));
            shadedCube(poses.last(), inner ? glow : solid, 0, 0, 0,
                    0.046F, 0.046F, 0.046F, inner ? CRIMSON_BRIGHT : ABYSS_BLACK, 0xF000F0, !inner);
            poses.popPose();
        }
    }

    private static void drawDimCore(PoseStack poses, MultiBufferSource buffers, float age, float beat) {
        VertexConsumer glow = buffers.getBuffer(RenderType.lightning());
        poses.pushPose();
        poses.translate(0, 0.15, 0);
        poses.mulPose(Axis.YP.rotationDegrees(age * 3.5F));
        int col = beat > 0.02F ? CRIMSON_BRIGHT : CYAN_DEEP;
        shadedCube(poses.last(), glow, 0, 0, 0, 0.065F + beat * 0.3F, 0.065F + beat * 0.3F, 0.065F + beat * 0.3F,
                col, 0xF000F0, false);
        poses.popPose();
    }

    private static void renderAnimal(AbstractClientPlayer player, int mode, PoseStack poses, MultiBufferSource buffers,
                                     int light, float age, float yaw, float partial, float morphAge) {
        poses.pushPose();
        if (morphAge >= 0 && morphAge < 8F) {
            float s = 0.45F + 0.55F * smooth(morphAge / 8F);
            poses.scale(s, s, s);
        }
        poses.mulPose(Axis.YP.rotationDegrees(180 - yaw));
        if (mode == 10) poses.translate(0, .20 + Mth.sin(age * .23F) * .045, 0);
        poses.scale(-1, -1, 1);
        poses.translate(0, -1.501, 0);
        if (mode == 10) {
            if (bat == null) {
                bat = EntityType.BAT.create(world);
                if (bat == null) { poses.popPose(); return; }
                bat.setResting(false);
                bat.flyAnimationState.start(0);
            }
            if (batModel == null) batModel = new BatModel(BatModel.createBodyLayer().bakeRoot());
            batModel.setupAnim(bat, 0, 0, clock + partial, Mth.wrapDegrees(player.getViewYRot(partial) - yaw), player.getViewXRot(partial));
            batModel.renderToBuffer(poses, buffers.getBuffer(RenderType.entityCutoutNoCull(BAT_TEXTURE)), light, OverlayTexture.NO_OVERLAY);
        } else {
            if (pigModel == null) pigModel = new PigModel<>(PigModel.createBodyLayer(CubeDeformation.NONE).bakeRoot());
            pigModel.young = false;
            pigModel.setupAnim(player, player.walkAnimation.position(partial), player.walkAnimation.speed(partial),
                    age, Mth.wrapDegrees(player.getViewYRot(partial) - yaw), 0);
            pigModel.renderToBuffer(poses, buffers.getBuffer(RenderType.entityCutout(PIG_TEXTURE)), light, OverlayTexture.NO_OVERLAY);
        }
        poses.popPose();
    }

    private static void renderScenes(WorldRenderContext context) {
        if (world == null || world != Minecraft.getInstance().level) return;
        PoseStack poses = context.matrixStack();
        MultiBufferSource buffers = context.consumers();
        if (poses == null || buffers == null) return;
        float now = clock + context.tickCounter().getGameTimeDeltaPartialTick(false);
        Vec3 camera = context.camera().getPosition();

        renderSparks(poses, buffers, camera);

        for (Scene scene : SCENES) renderScene(context, poses, buffers, scene, camera, now);
        for (Scene scene : ANCHORS.values()) renderScene(context, poses, buffers, scene, camera, now);
        for (Echo echo : ECHOES.values()) {
            Sample frame = echo.sample(now);
            if (!visible(context, camera, frame.point, 2)) continue;
            float swing = Mth.sin(Mth.PI * clamp((now - echo.swing) / 7));
            poses.pushPose();
            translate(poses, frame.point, camera);
            echo.render(poses, buffers, frame, swing, now);
            poses.popPose();
        }

        renderLocalLandingPreview(poses, buffers, camera, now);
    }

    private static void renderSparks(PoseStack poses, MultiBufferSource buffers, Vec3 camera) {
        VertexConsumer solid = buffers.getBuffer(RenderType.entityTranslucent(WHITE));
        for (Spark s : SPARKS) {
            if (!s.active || s.additive) continue;
            drawSparkCube(poses, solid, camera, s);
        }
        VertexConsumer glow = buffers.getBuffer(RenderType.lightning());
        for (Spark s : SPARKS) {
            if (!s.active || !s.additive) continue;
            drawSparkCube(poses, glow, camera, s);
        }
    }

    private static void drawSparkCube(PoseStack poses, VertexConsumer out, Vec3 camera, Spark s) {
        float life = 1F - (s.age / (float) s.maxAge);
        float scale = life > 0.25F ? 1F : life / 0.25F;
        int alpha = Math.round(((s.argb >>> 24) & 255) * scale);
        if (alpha <= 4) return;
        int col = (alpha << 24) | (s.argb & 0x00FFFFFF);
        poses.pushPose();
        poses.translate(s.x - camera.x, s.y - camera.y, s.z - camera.z);
        poses.mulPose(Axis.YP.rotationDegrees(s.ry));
        poses.mulPose(Axis.XP.rotationDegrees(s.rx));
        poses.mulPose(Axis.ZP.rotationDegrees(s.rz));
        shadedCube(poses.last(), out, 0, 0, 0, s.hx * scale, s.hy * scale, s.hz * scale, col, 0xF000F0, !s.additive);
        poses.popPose();
    }

    private static void renderLocalLandingPreview(PoseStack poses, MultiBufferSource buffers, Vec3 camera, float now) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !mc.player.isAlive() || mc.player.isSpectator()) {
            localLandingPreview = LandingPreview.NONE;
            return;
        }
        var data = ScattererRoleData.get(mc.player);
        if (data == null || data.phase() != ScattererRoleData.Phase.SCATTER || data.activeForm() == 3) {
            localLandingPreview = LandingPreview.NONE;
            return;
        }
        Vec3 pt = ScattererMotion.findLanding(mc.player, mc.player.getYRot(), mc.player.getXRot(), ScattererRoleData.landingRange(mc.player));
        if (pt == null) {
            localLandingPreview = LandingPreview.NONE;
            return;
        }
        boolean locked = false;
        AABB killBox = new AABB(pt.x - .58, pt.y, pt.z - .58, pt.x + .58, pt.y + 1.7, pt.z + .58);
        var game = SREClient.gameComponent;
        for (Player other : world.players()) {
            if (other != mc.player && other.isAlive() && !other.isSpectator()
                    && (game == null || !game.isKillerTeam(other))
                    && other.getBoundingBox().intersects(killBox)) {
                locked = true;
                break;
            }
        }
        localLandingPreview = locked ? LandingPreview.TARGET_LOCKED : LandingPreview.VALID;

        int col = locked ? CRIMSON_BRIGHT : CYAN_BRIGHT;
        int coreCol = locked ? 0xFFFFB0C0 : CYAN_CORE;
        float pulse = locked ? 0.34F + 0.04F * Mth.sin(now * 0.55F) : 0.40F + 0.025F * Mth.sin(now * 0.25F);
        float hover = 0.04F + 0.015F * Mth.sin(now * 0.22F);

        poses.pushPose();
        translate(poses, pt, camera);
        VertexConsumer glow = buffers.getBuffer(RenderType.lightning());
        PoseStack.Pose p = poses.last();
        // 四角 L 形体素定位角标
        for (int sx : new int[]{-1, 1}) {
            for (int sz : new int[]{-1, 1}) {
                float cx = sx * pulse;
                float cz = sz * pulse;
                shadedCube(p, glow, cx - sx * 0.07F, hover, cz, 0.08F, 0.018F, 0.018F, col, 0xF000F0, false);
                shadedCube(p, glow, cx, hover, cz - sz * 0.07F, 0.018F, 0.018F, 0.08F, col, 0xF000F0, false);
                shadedCube(p, glow, cx, hover + 0.045F, cz, 0.022F, 0.045F, 0.022F, coreCol, 0xF000F0, false);
            }
        }
        poses.pushPose();
        poses.translate(0, hover + 0.16F, 0);
        poses.mulPose(Axis.YP.rotationDegrees(now * (locked ? 11F : 5F)));
        poses.mulPose(Axis.XP.rotationDegrees(35F));
        shadedCube(poses.last(), glow, 0, 0, 0, 0.055F, 0.055F, 0.055F, coreCol, 0xF000F0, false);
        poses.popPose();
        poses.popPose();
    }

    private static boolean visible(WorldRenderContext context, Vec3 camera, Vec3 point, double size) {
        return camera.distanceToSqr(point) < 72 * 72 && (context.frustum() == null
                || context.frustum().isVisible(new AABB(point, point).inflate(size)));
    }

    private static void renderScene(WorldRenderContext ctx, PoseStack poses, MultiBufferSource buffers,
                                    Scene scene, Vec3 camera, float now) {
        if (!visible(ctx, camera, scene.point, scene.mode == 4 ? 5 : 2.5)) return;
        float age = now - scene.start;
        float progress = clamp(age / Math.max(1F, scene.end - scene.start));
        PlayerSkin skin = scene.skin == null ? profileSkin(scene.uuid) : scene.skin;
        int light = LevelRenderer.getLightColor(world, BlockPos.containing(scene.point.add(0, .1, 0)));
        poses.pushPose();
        translate(poses, scene.point, camera);
        switch (scene.mode) {
            case 2, 3 -> {
                poses.mulPose(Axis.YP.rotationDegrees(-scene.yaw));
                warning(poses, buffers, skin, progress, age);
            }
            case 4 -> drawImpactWave(poses, buffers, progress, age, scene.extra);
            case 15 -> drawPossessionStorm(poses, buffers, progress, age);
            // 留形扣仅在包指定的位置绘制；不查询玩家后续位置或姿态。
            case ANCHOR -> {
                drawAnchorRing(poses, buffers, 1F - progress, age);
                drawHollowAnchor(poses, buffers, skin, scene.yaw, light, age);
            }
            default -> { }
        }
        poses.popPose();
    }

    private static void translate(PoseStack poses, Vec3 point, Vec3 camera) {
        poses.translate(point.x - camera.x, point.y - camera.y, point.z - camera.z);
    }

    private static void warning(PoseStack poses, MultiBufferSource buffers, PlayerSkin skin, float progress, float age) {
        VertexConsumer solid = buffers.getBuffer(RenderType.entityTranslucent(WHITE));
        VertexConsumer glow = buffers.getBuffer(RenderType.lightning());
        PoseStack.Pose pose = poses.last();

        // 真假预警使用完全一致的立体体素法阵外观
        for (int i = 0; i < 24; i++) {
            float a = i * Mth.TWO_PI / 24 + age * 0.04F;
            float r = 0.56F;
            float wave = 0.025F + 0.025F * Math.max(0F, Mth.sin(age * 0.45F - i * 0.6F));
            shadedCube(pose, solid, Mth.cos(a) * r, wave, Mth.sin(a) * r,
                    0.045F, wave, 0.045F, CYAN_DEEP, 0xF000F0, true);
        }
        for (int i = 0; i < 12; i++) {
            float a = i * Mth.TWO_PI / 12 - age * 0.07F;
            float r = 0.34F;
            shadedCube(pose, glow, Mth.cos(a) * r, 0.03F, Mth.sin(a) * r,
                    0.032F, 0.02F, 0.032F, CYAN_BRIGHT, 0xF000F0, false);
        }

        // 四角拔地向中心锁定的体素方尖碑
        float pillarDrop = Mth.lerp(smooth(progress), 0.72F, 0.36F);
        for (int i = 0; i < 4; i++) {
            float a = i * Mth.HALF_PI + Mth.PI / 4F + age * 0.03F;
            float h = 0.18F + 0.14F * smooth(progress);
            shadedCube(pose, glow, Mth.cos(a) * pillarDrop, h, Mth.sin(a) * pillarDrop,
                    0.04F, h, 0.04F, i % 2 == 0 ? CYAN_CORE : CYAN_BRIGHT, 0xF000F0, false);
        }

        // 脚印定位
        VertexConsumer out = buffers.getBuffer(RenderType.entityTranslucent(skin.texture()));
        Body[] body = parts(skin);
        for (int i = 4; i < 6; i++) {
            Body foot = body[i];
            shell(pose, out, foot.x / 16F, .065F, .02F, .12F, .065F, .14F, foot.whole, 0xFFFFFFFF, 0xF000F0);
        }

        if (progress > .32F) {
            float assemble = smooth((progress - .32F) / .68F);
            poses.pushPose();
            poses.translate(0, (1 - assemble) * 1.45F, 0);
            poses.mulPose(Axis.YP.rotationDegrees((1 - assemble) * 210F));
            poses.scale(.68F + .32F * assemble, .55F + .45F * assemble, .68F + .32F * assemble);
            drawVoxels(poses, buffers, skin, 0xF000F0, age, (1 - assemble) * 1.05F, false, 0, 0, 0, 255);
            poses.popPose();
        }
    }

    private static void drawImpactWave(PoseStack poses, MultiBufferSource buffers, float progress, float age, int extra) {
        VertexConsumer solid = buffers.getBuffer(RenderType.entityTranslucent(WHITE));
        VertexConsumer glow = buffers.getBuffer(RenderType.lightning());
        PoseStack.Pose pose = poses.last();
        float ease = smooth(progress);
        float fade = 1F - smooth((progress - 0.35F) / 0.65F);
        if (fade <= 0.02F) return;

        int maxCols = extra == 0 ? 16 : 24;
        float maxRadius = extra == 2 ? 2.8F : extra == 1 ? 2.4F : 1.7F;
        for (int ring = 0; ring < 2; ring++) {
            float r = Mth.lerp(clamp(ease * (1F - ring * 0.25F)), 0.25F, maxRadius);
            for (int i = 0; i < maxCols; i++) {
                float a = i * Mth.TWO_PI / maxCols + ring * 0.2F;
                float h = (0.28F - ring * 0.08F) * fade * (0.65F + 0.35F * Mth.sin(i * 1.7F + age * 0.4F));
                int col = switch (extra) {
                    case 2 -> (i + ring) % 2 == 0 ? CRIMSON_BRIGHT : ABYSS_BLACK;
                    case 1 -> (i + ring) % 2 == 0 ? CRIMSON_BRIGHT : CYAN_BRIGHT;
                    default -> (i + ring) % 2 == 0 ? CYAN_CORE : CYAN_BRIGHT;
                };
                int alpha = Math.round(230 * fade);
                shadedCube(pose, col == ABYSS_BLACK ? solid : glow,
                        Mth.cos(a) * r, h, Mth.sin(a) * r,
                        0.08F, Math.max(0.02F, h), 0.08F,
                        (alpha << 24) | (col & 0x00FFFFFF), 0xF000F0, col == ABYSS_BLACK);
            }
        }

        if (extra == 1) {
            // 重组处决十字斩裂光柱
            float slashR = Mth.lerp(ease, 0.3F, 1.55F);
            float h = 1.9F * fade;
            for (int k = 0; k < 2; k++) {
                poses.pushPose();
                poses.mulPose(Axis.YP.rotationDegrees(45F + k * 90F));
                shadedCube(poses.last(), glow, 0, h * 0.5F, 0, slashR, h * 0.5F, 0.045F * fade,
                        (Math.round(210 * fade) << 24) | (k == 0 ? (CRIMSON_BRIGHT & 0xFFFFFF) : (CYAN_BRIGHT & 0xFFFFFF)),
                        0xF000F0, false);
                poses.popPose();
            }
        } else if (extra == 2) {
            // 夺身新星八向黑红尖碑
            for (int i = 0; i < 8; i++) {
                float a = i * Mth.TWO_PI / 8F;
                float r = Mth.lerp(ease, 0.3F, 1.4F);
                float h = 0.85F * fade;
                shadedCube(pose, i % 2 == 0 ? glow : solid, Mth.cos(a) * r, h * 0.5F, Mth.sin(a) * r,
                        0.065F, h * 0.5F, 0.065F,
                        (Math.round(220 * fade) << 24) | ((i % 2 == 0 ? CRIMSON_BRIGHT : ABYSS_BLACK) & 0xFFFFFF),
                        0xF000F0, i % 2 != 0);
            }
        }
    }

    private static void drawPossessionStorm(PoseStack poses, MultiBufferSource buffers, float progress, float age) {
        VertexConsumer solid = buffers.getBuffer(RenderType.entityTranslucent(WHITE));
        VertexConsumer glow = buffers.getBuffer(RenderType.lightning());
        PoseStack.Pose pose = poses.last();
        double baseR = Mth.lerp(smooth(progress), 1.25F, 0.28F);
        for (int i = 0; i < 16; i++) {
            float t = i / 16F;
            float a = age * 0.28F + t * Mth.TWO_PI * 2F;
            double r = baseR * (1.0 - t * 0.35);
            float y = 0.15F + t * 1.65F;
            boolean crimson = i % 2 == 0;
            shadedCube(pose, crimson ? glow : solid,
                    (float) (Math.cos(a) * r), y, (float) (Math.sin(a) * r),
                    0.055F, 0.055F, 0.055F,
                    crimson ? CRIMSON_BRIGHT : ABYSS_BLACK, 0xF000F0, !crimson);
        }
    }

    private static void drawAnchorRing(PoseStack poses, MultiBufferSource buffers, float remainingRatio, float age) {
        VertexConsumer glow = buffers.getBuffer(RenderType.lightning());
        PoseStack.Pose pose = poses.last();
        int total = 20;
        int lit = Mth.clamp(Math.round(remainingRatio * total), 0, total);
        for (int i = 0; i < total; i++) {
            float a = i * Mth.TWO_PI / total + age * 0.015F;
            float r = 0.68F;
            boolean active = i < lit;
            int col = active ? (i % 4 == 0 ? CRIMSON_BRIGHT : CYAN_BRIGHT) : 0x4433444C;
            float h = active ? 0.042F : 0.018F;
            shadedCube(pose, glow, Mth.cos(a) * r, h, Mth.sin(a) * r, 0.032F, h, 0.032F, col, 0xF000F0, false);
        }
    }

    private static void drawHollowAnchor(PoseStack poses, MultiBufferSource buffers, PlayerSkin skin, float yaw, int light, float age) {
        poses.pushPose();
        poses.mulPose(Axis.YP.rotationDegrees(-yaw));
        poses.translate(0, 0.10F + Mth.sin(age * 0.08F) * 0.035F, 0);
        poses.mulPose(Axis.XP.rotationDegrees(16F));
        drawBody(poses, buffers.getBuffer(RenderType.entityTranslucent(skin.texture())), skin, light,
                0xC392AAB8, 26F, 0F, 0F, 0F, true);
        VertexConsumer glow = buffers.getBuffer(RenderType.lightning());
        poses.translate(0, 1.05F, 0);
        poses.pushPose();
        poses.mulPose(Axis.YP.rotationDegrees(age * 6F));
        poses.mulPose(Axis.XP.rotationDegrees(45F));
        shadedCube(poses.last(), glow, 0, 0, 0, 0.095F, 0.095F, 0.095F, CRIMSON_BRIGHT, 0xF000F0, false);
        poses.popPose();
        poses.mulPose(Axis.YP.rotationDegrees(-age * 8F));
        shadedCube(poses.last(), glow, 0, 0, 0, 0.135F, 0.135F, 0.135F,
                color(140, 0.24F, 0.92F, 0.86F), 0xF000F0, false);
        poses.popPose();
    }

    private static void drawCorpse(PoseStack poses, MultiBufferSource buffers, PlayerSkin skin, float yaw, int light,
                                   float alphaScale, float colorShade) {
        poses.mulPose(Axis.YP.rotationDegrees(-yaw));
        poses.translate(0, .28, .85);
        poses.mulPose(Axis.XP.rotationDegrees(-90));
        int c = Math.round(colorShade * 255);
        int tint = (Math.round(alphaScale * 255) << 24) | (c << 16) | (c << 8) | c;
        drawBody(poses, buffers.getBuffer(RenderType.entityTranslucent(skin.texture())), skin, light,
                tint, 0, 0, 0, 0, false);
    }

    /** 供主手与第三人称手持层共用；不写入任何玩家的物品栏。 */
    public static net.minecraft.world.item.ItemStack shadowBat() {
        return io.wifi.starrailexpress.index.TMMItems.BAT.getDefaultInstance();
    }

    private static void forceShadowCamera() {
        Minecraft mc = Minecraft.getInstance();
        if (forcedCameraBeforeShadow == null) {
            forcedCameraBeforeShadow = mc.options.getCameraType();
            mc.options.setCameraType(CameraType.FIRST_PERSON);
        }
    }

    private static void restoreShadowCamera() {
        Minecraft mc = Minecraft.getInstance();
        if (forcedCameraBeforeShadow != null) {
            mc.options.setCameraType(forcedCameraBeforeShadow);
            forcedCameraBeforeShadow = null;
        }
    }

    private static void drawBody(PoseStack poses, VertexConsumer out, PlayerSkin skin, int light, int tint,
                                  float pitch, float stride, float motion, float swing, boolean sneak) {
        float step = Mth.sin(stride) * 33 * motion;
        for (Body part : parts(skin)) {
            poses.pushPose();
            poses.translate(part.x / 16F, (part.y + (sneak && part.limb < 4 ? -2.25F : 0)) / 16F, 0);
            float turn = switch (part.limb) {
                case 0 -> pitch;
                case 1 -> sneak ? 17 : 0;
                case 2 -> -step + 82 * swing;
                case 3 -> step;
                case 4 -> step;
                default -> -step;
            };
            float pivot = part.limb == 0 ? -part.h / 32F : part.limb >= 2 ? part.h / 32F - .12F : 0;
            poses.translate(0, pivot, 0);
            poses.mulPose(Axis.XP.rotationDegrees(turn));
            poses.translate(0, -pivot, 0);
            shell(poses.last(), out, 0, 0, 0, part.w / 32F, part.h / 32F, part.d / 32F, part.whole, tint, light);
            shell(poses.last(), out, 0, 0, 0, part.w / 32F + .012F, part.h / 32F + .012F,
                    part.d / 32F + .012F, part.outer, tint, light);
            poses.popPose();
        }
    }

    private static void drawVoxels(PoseStack poses, MultiBufferSource buffers, PlayerSkin skin, int light,
                                   float age, float spread, boolean pile, float motionX, float motionY, float motionZ, int alpha) {
        VertexConsumer out = buffers.getBuffer(RenderType.entityTranslucent(skin.texture()));
        int tint = (alpha << 24) | 0x00FFFFFF;
        for (Body part : parts(skin)) {
            renderVoxelList(poses, out, part.voxels, light, age, spread, pile, motionX, motionY, motionZ, tint, 1F);
            renderVoxelList(poses, out, part.outerVoxels, light, age, spread, pile, motionX, motionY, motionZ, tint, 1.08F);
        }
    }

    private static void renderVoxelList(PoseStack poses, VertexConsumer out, ArrayList<Voxel> list, int light,
                                        float age, float spread, boolean pile, float motionX, float motionY, float motionZ,
                                        int tint, float layerExpand) {
        for (Voxel v : list) {
            float split = smooth((spread * 1.24F - .24F * (v.y / 2F)));
            float angle = v.seed * .431F + age * (.032F + (v.seed % 7) * .0055F);
            float lag = .38F + (v.seed % 11) * .13F;
            float radius = split * (.09F + (v.seed % 11) * .032F);
            float drop = pile ? split : 0;
            float x = Mth.lerp(drop, v.x, v.x * .66F) + Mth.cos(angle) * radius - motionX * split * lag;
            float z = Mth.lerp(drop, v.z, v.z * .65F) + Mth.sin(angle) * radius - motionZ * split * lag;
            float y = Math.max(v.hy * .75F, Mth.lerp(drop, v.y, .08F + v.y * .22F)
                    + Mth.sin(angle * 2 + v.seed) * split * .085F - motionY * split * lag);
            float squeeze = (1 - .22F * split) * layerExpand;
            poses.pushPose();
            poses.translate(x, y, z);
            poses.mulPose(Axis.YP.rotationDegrees(spread * (v.seed % 65 - 32) + spread * Mth.sin(angle) * 38));
            poses.mulPose(Axis.XP.rotationDegrees(spread * Mth.cos(angle) * 40));
            shell(poses.last(), out, 0, 0, 0, v.hx * squeeze, v.hy * squeeze, v.hz * squeeze, v.uv, tint, light);
            poses.popPose();
        }
    }

    private static Body[] parts(PlayerSkin skin) { return skin.model() == PlayerSkin.Model.SLIM ? SLIM : WIDE; }

    private static Body[] body(int arm) {
        float side = 4 + arm / 2F;
        return new Body[] {new Body(0, 28, 8, 8, 8, 0, 0, 32, 0, 0),
                new Body(0, 18, 8, 12, 4, 16, 16, 0, 16, 1),
                new Body(-side, 18, arm, 12, 4, 40, 16, 0, 16, 2),
                new Body(side, 18, arm, 12, 4, 32, 48, 16, 0, 3),
                new Body(-2, 6, 4, 12, 4, 0, 16, 0, 16, 4),
                new Body(2, 6, 4, 12, 4, 16, 48, -16, 0, 5)};
    }

    // 带六面法线方向光阶梯明暗的实心立体体素方块。
    private static void shadedCube(PoseStack.Pose pose, VertexConsumer out, float x, float y, float z,
                                   float hx, float hy, float hz, int argb, int light, boolean shadeFaces) {
        float l = x - hx, r = x + hx, b = y - hy, t = y + hy, f = z + hz, k = z - hz;
        int cTop = argb;
        int cFront = shadeFaces ? scaleColor(argb, 0.88F) : argb;
        int cSide = shadeFaces ? scaleColor(argb, 0.74F) : argb;
        int cBot = shadeFaces ? scaleColor(argb, 0.56F) : argb;
        quad(pose, out, PLAIN[0], cFront, light, 0, 0, 1, l,b,f, r,b,f, r,t,f, l,t,f);
        quad(pose, out, PLAIN[1], cSide,  light, 1, 0, 0, r,b,f, r,b,k, r,t,k, r,t,f);
        quad(pose, out, PLAIN[2], cFront, light, 0, 0,-1, r,b,k, l,b,k, l,t,k, r,t,k);
        quad(pose, out, PLAIN[3], cSide,  light,-1, 0, 0, l,b,k, l,b,f, l,t,f, l,t,k);
        quad(pose, out, PLAIN[4], cTop,   light, 0, 1, 0, l,t,f, r,t,f, r,t,k, l,t,k);
        quad(pose, out, PLAIN[5], cBot,   light, 0,-1, 0, l,b,k, r,b,k, r,b,f, l,b,f);
    }

    private static int scaleColor(int argb, float factor) {
        int a = (argb >>> 24) & 255;
        int r = Math.round(((argb >>> 16) & 255) * factor);
        int g = Math.round(((argb >>> 8) & 255) * factor);
        int b = Math.round((argb & 255) * factor);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    // 六面四边形具有法线、深度和独立 UV；不是摄像机朝向的粒子平面。
    private static void shell(PoseStack.Pose pose, VertexConsumer out, float x, float y, float z,
                              float hx, float hy, float hz, UV[] uv, int tint, int light) {
        float l = x - hx, r = x + hx, b = y - hy, t = y + hy, f = z + hz, k = z - hz;
        quad(pose, out, uv[0], tint, light, 0, 0, 1, l,b,f, r,b,f, r,t,f, l,t,f);
        quad(pose, out, uv[1], tint, light, 1, 0, 0, r,b,f, r,b,k, r,t,k, r,t,f);
        quad(pose, out, uv[2], tint, light, 0, 0,-1, r,b,k, l,b,k, l,t,k, r,t,k);
        quad(pose, out, uv[3], tint, light,-1, 0, 0, l,b,k, l,b,f, l,t,f, l,t,k);
        quad(pose, out, uv[4], tint, light, 0, 1, 0, l,t,f, r,t,f, r,t,k, l,t,k);
        quad(pose, out, uv[5], tint, light, 0,-1, 0, l,b,k, r,b,k, r,b,f, l,b,f);
    }

    private static void quad(PoseStack.Pose pose, VertexConsumer out, UV uv, int tint, int light,
                             int nx, int ny, int nz, float ax, float ay, float az, float bx, float by, float bz,
                             float cx, float cy, float cz, float dx, float dy, float dz) {
        vertex(pose, out, ax, ay, az, uv.u0, uv.v1, tint, light, nx, ny, nz);
        vertex(pose, out, bx, by, bz, uv.u1, uv.v1, tint, light, nx, ny, nz);
        vertex(pose, out, cx, cy, cz, uv.u1, uv.v0, tint, light, nx, ny, nz);
        vertex(pose, out, dx, dy, dz, uv.u0, uv.v0, tint, light, nx, ny, nz);
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer out, float x, float y, float z, float u, float v,
                               int tint, int light, int nx, int ny, int nz) {
        out.addVertex(pose, x, y, z).setColor(tint).setUv(u / 64F, v / 64F).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light).setNormal(pose, nx, ny, nz);
    }

    private static UV[] uv(int u, int v, int w, int h, int d, int x, int y, int z, int sx, int sy, int sz) {
        int top = h - y - sy;
        UV front = new UV(u + d + x, v + d + top, u + d + x + sx, v + d + top + sy);
        return new UV[]{front,
                x + sx < w ? front : new UV(u + d + w + d - z - sz, v + d + top, u + d + w + d - z, v + d + top + sy),
                z > 0 ? front : new UV(u + 2 * d + 2 * w - x - sx, v + d + top, u + 2 * d + 2 * w - x, v + d + top + sy),
                x > 0 ? front : new UV(u + z, v + d + top, u + z + sz, v + d + top + sy),
                y + sy < h ? front : new UV(u + d + x, v + z, u + d + x + sx, v + z + sz),
                y > 0 ? front : new UV(u + d + w + x, v + d - z, u + d + w + x + sx, v + d - z - sz)};
    }

    private static void spawnSpark(double x, double y, double z, double vx, double vy, double vz,
                                   float gravity, float drag, int maxAge, float size, int argb, boolean additive) {
        Spark s = SPARKS[sparkCursor];
        sparkCursor = (sparkCursor + 1) % SPARK_POOL_SIZE;
        s.active = true;
        s.additive = additive;
        s.age = 0;
        s.maxAge = Math.max(2, maxAge);
        s.x = x; s.y = y; s.z = z;
        s.vx = vx; s.vy = vy; s.vz = vz;
        s.gravity = gravity;
        s.drag = drag;
        s.rx = RNG.nextFloat() * 360F;
        s.ry = RNG.nextFloat() * 360F;
        s.rz = RNG.nextFloat() * 360F;
        s.vrx = (RNG.nextFloat() - 0.5F) * 18F;
        s.vry = (RNG.nextFloat() - 0.5F) * 18F;
        s.vrz = (RNG.nextFloat() - 0.5F) * 18F;
        s.hx = size; s.hy = size; s.hz = size;
        s.argb = argb;
    }

    private static double rand(double min, double max) { return min + RNG.nextDouble() * (max - min); }
    private static int color(int alpha, float r, float g, float b) {
        return alpha << 24 | Math.round(r * 255) << 16 | Math.round(g * 255) << 8 | Math.round(b * 255);
    }

    public static float clamp(float x) { return Mth.clamp(x, 0, 1); }
    public static float smooth(float x) { x = clamp(x); return x * x * (3 - 2 * x); }

    private static final class Spark {
        boolean active, additive;
        int age, maxAge, argb;
        double x, y, z, vx, vy, vz;
        float gravity, drag, rx, ry, rz, vrx, vry, vrz, hx, hy, hz;

        void tick() {
            x += vx; y += vy; z += vz;
            vy += gravity;
            vx *= drag; vy *= drag; vz *= drag;
            rx += vrx; ry += vry; rz += vrz;
            if (++age >= maxAge) active = false;
        }
    }

    private record Form(int mode, UUID uuid, int start, int end, int expand, int morphStart) { }
    private record Scene(int mode, int extra, Vec3 point, UUID uuid, PlayerSkin skin, float yaw, int start, int end) { }
    private record Sample(Vec3 point, float yaw, float pitch, float stride, float motion) { }
    private static final class EchoActor extends RemotePlayer {
        EchoActor(GameProfile profile) { super(world, profile); }

        @Override public PlayerSkin getSkin() { return profileSkin(getUUID()); }

        @Override public boolean isModelPartShown(net.minecraft.world.entity.player.PlayerModelPart part) {
            var source = level().getPlayerByUUID(getUUID());
            return source == null || source.isModelPartShown(part);
        }
    }

    private static final class Echo {
        final UUID model;
        private final RemotePlayer actor;
        private float renderedStride;
        Sample from, to;
        int received = clock, swing = -100, flags;
        Echo(UUID model, Sample initial, int flags) {
            this.model = model;
            var client = Minecraft.getInstance();
            var info = client.getConnection() == null ? null : client.getConnection().getPlayerInfo(model);
            if (info == null) info = ClientSkinCache.getCachedPlayerInfo(model);
            actor = new EchoActor(info == null ? new GameProfile(model, "") : info.getProfile());
            this.from = this.to = initial;
            this.flags = flags;
            if ((flags & 2) != 0) swing = clock;
        }
        void render(PoseStack poses, MultiBufferSource buffers, Sample frame, float swingProgress, float now) {
            actor.setPos(frame.point);
            actor.setYRot(frame.yaw);
            actor.setYHeadRot(frame.yaw);
            actor.setYBodyRot(frame.yaw);
            actor.setXRot(frame.pitch);
            actor.yBodyRotO = actor.yHeadRotO = frame.yaw;
            actor.setOldPosAndRot();
            actor.setPose((flags & 1) != 0 ? net.minecraft.world.entity.Pose.CROUCHING : net.minecraft.world.entity.Pose.STANDING);
            actor.setSprinting((flags & 4) != 0);
            actor.oAttackAnim = actor.attackAnim = swingProgress;
            actor.tickCount = (int) now;
            actor.walkAnimation.update(Math.max(0, frame.stride - renderedStride), 1F);
            actor.walkAnimation.setSpeed(frame.motion);
            renderedStride = frame.stride;
            int light = LevelRenderer.getLightColor(world, BlockPos.containing(frame.point.add(0, .35, 0)));
            Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(actor)
                    .render(actor, frame.yaw, 0F, poses, buffers, light);
        }

        Sample sample(float now) {
            float t = clamp((now - received) / 2);
            return new Sample(from.point.lerp(to.point, t), Mth.rotLerp(t, from.yaw, to.yaw),
                    Mth.lerp(t, from.pitch, to.pitch), Mth.lerp(t, from.stride, to.stride), Mth.lerp(t, from.motion, to.motion));
        }
    }

    private record UV(float u0, float v0, float u1, float v1) { }
    private record Voxel(float x, float y, float z, float hx, float hy, float hz, UV[] uv, int seed) { }
    private static final class Body {
        final float x, y;
        final int w, h, d, limb;
        final UV[] whole, outer;
        final ArrayList<Voxel> voxels = new ArrayList<>();
        final ArrayList<Voxel> outerVoxels = new ArrayList<>();
        Body(float x, float y, int w, int h, int d, int u, int v, int ou, int ov, int limb) {
            this.x = x; this.y = y; this.w = w; this.h = h; this.d = d; this.limb = limb;
            whole = uv(u, v, w, h, d, 0, 0, 0, w, h, d);
            outer = uv(u + ou, v + ov, w, h, d, 0, 0, 0, w, h, d);
            int step = 2;
            for (int ix = 0; ix < w; ix += step) for (int iy = 0; iy < h; iy += step) for (int iz = 0; iz < d; iz += step) {
                int sx = Math.min(step, w - ix), sy = Math.min(step, h - iy), sz = Math.min(step, d - iz);
                int seed = (limb * 317 + ix * 17 + iy * 61 + iz * 41) % 181;
                float cx = (x - w / 2F + ix + sx / 2F) / 16F;
                float cy = (y - h / 2F + iy + sy / 2F) / 16F;
                float cz = (-d / 2F + iz + sz / 2F) / 16F;
                voxels.add(new Voxel(cx, cy, cz, sx / 32F, sy / 32F, sz / 32F,
                        uv(u, v, w, h, d, ix, iy, iz, sx, sy, sz), seed));
                outerVoxels.add(new Voxel(cx, cy, cz, sx / 32F, sy / 32F, sz / 32F,
                        uv(u + ou, v + ov, w, h, d, ix, iy, iz, sx, sy, sz), seed + 29));
            }
        }
    }
}
