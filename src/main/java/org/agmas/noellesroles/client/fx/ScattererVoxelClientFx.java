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
import net.minecraft.client.model.PigModel;
import net.minecraft.client.model.RabbitModel;
import net.minecraft.client.model.SilverfishModel;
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
import net.minecraft.world.entity.animal.Rabbit;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.client.CommandBlockImpactClient;
import org.agmas.noellesroles.game.roles.killer.scatterer.ScattererMotion;
import org.agmas.noellesroles.game.roles.killer.scatterer.ScattererPhysics;
import org.agmas.noellesroles.game.roles.killer.scatterer.ScattererVisuals;
import org.agmas.noellesroles.role_data.killer.ScattererRoleData;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.*;

/** 散相客物理体素演出引擎：弹簧阻尼惯性骨架、全形态物理过渡、碰撞弹跳体素碎屑与 20Hz/全帧率丝滑残响。 */
public final class ScattererVoxelClientFx {
    public enum LandingPreview { NONE, VALID, TARGET_LOCKED }

    private static final int SCATTER = 1, PILE = 5, SHADOW = 6, CORPSE = 9, SILVERFISH = 10, PIG = 11, MORPH_TRANS = 12, ANCHOR = 13, CAST = 14, RABBIT = 16;
    private static final int ECHO_TIMEOUT = 12;
    private static final int SPARK_POOL_SIZE = 768;

    private static final int CYAN_CORE = 0xFFE6FFFC;
    private static final int CYAN_BRIGHT = 0xFF3CF2DE;
    private static final int CYAN_DEEP = 0xFF158A85;
    private static final int CRIMSON_BRIGHT = 0xFFFF3355;
    private static final int CRIMSON_DEEP = 0xFF8C112B;
    private static final int ABYSS_BLACK = 0xFF16131D;

    private static final ResourceLocation SILVERFISH_TEXTURE = ResourceLocation.withDefaultNamespace("textures/entity/silverfish.png");
    private static final ResourceLocation PIG_TEXTURE = ResourceLocation.withDefaultNamespace("textures/entity/pig/pig.png");
    private static final ResourceLocation RABBIT_TEXTURE = ResourceLocation.withDefaultNamespace("textures/entity/rabbit/brown.png");
    private static final ResourceLocation WHITE = ResourceLocation.withDefaultNamespace("textures/misc/white.png");
    private static final UV[] PLAIN = uv(0, 0, 4, 4, 4, 0, 0, 0, 4, 4, 4);

    private static final Map<Integer, Form> FORMS = new HashMap<>();
    private static final Map<Integer, VoxelRig> RIGS = new HashMap<>();
    private static final Map<Integer, Scene> ANCHORS = new HashMap<>();
    private static final Map<Integer, Echo> ECHOES = new HashMap<>();
    private static final ArrayList<Scene> SCENES = new ArrayList<>();
    private static final Spark[] SPARKS = new Spark[SPARK_POOL_SIZE];
    private static final Random RNG = new Random(0x5CA77E2L);

    /** 渲染类型按纹理缓存：原版 entityTranslucent/cutout 工厂每次调用都会新建 CompositeRenderType，
     *  导致每帧重建材质状态，且同一个 RenderType 实例才能被 BufferSource 合并成同一次批次。 */
    private static final Map<ResourceLocation, RenderType> TRANSLUCENT_RENDER_TYPES = new HashMap<>();
    private static final Map<ResourceLocation, RenderType> CUTOUT_NO_CULL_RENDER_TYPES = new HashMap<>();
    private static final Map<ResourceLocation, RenderType> CUTOUT_RENDER_TYPES = new HashMap<>();
    private static final int MAX_SCENES = 256;
    private static final int MAX_ECHOES = 64;
    private static final int ORPHAN_FORM_TICKS = 60;
    private static int previewClock = Integer.MIN_VALUE;
    private static Vec3 previewPoint;
    private static boolean previewLocked;
    private static final Body[] WIDE = body(4), SLIM = body(3);
    private static ClientLevel world;
    private static CameraType forcedCameraBeforeShadow;
    private static int clock, possessionStart, possessionEnd, sparkCursor;
    private static float camDist, prevCamDist;
    private static HoppingRabbit rabbit;
    private static SilverfishModel<AbstractClientPlayer> silverfishModel;
    private static PigModel<AbstractClientPlayer> pigModel;
    private static RabbitModel<Rabbit> rabbitModel;
    private static LandingPreview localLandingPreview = LandingPreview.NONE;

    static {
        for (int i = 0; i < SPARK_POOL_SIZE; i++) SPARKS[i] = new Spark();
    }

    private ScattererVoxelClientFx() { }

    private static RenderType translucentType(ResourceLocation texture) {
        return TRANSLUCENT_RENDER_TYPES.computeIfAbsent(texture, RenderType::entityTranslucent);
    }

    private static RenderType cutoutNoCullType(ResourceLocation texture) {
        return CUTOUT_NO_CULL_RENDER_TYPES.computeIfAbsent(texture, RenderType::entityCutoutNoCull);
    }

    private static RenderType cutoutType(ResourceLocation texture) {
        return CUTOUT_RENDER_TYPES.computeIfAbsent(texture, RenderType::entityCutout);
    }

    public static void register() {
        ScattererVisuals.setClientHitboxResolver(ScattererVoxelClientFx::resolveClientHitbox);
        CustomParticleHandlers.register(ScattererVisuals.FX, ScattererVoxelClientFx::play);
        CustomParticleHandlers.register(ScattererVisuals.ECHO, ScattererVoxelClientFx::receiveEcho);
        ClientTickEvents.END_CLIENT_TICK.register(ScattererVoxelClientFx::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> reset(null));
        WorldRenderEvents.AFTER_ENTITIES.register(ScattererVoxelClientFx::renderScenes);
        ScattererPossessionPost.register();
        io.wifi.starrailexpress.event.AllowOtherCameraType.EVENT.register((original, player) ->
                possessionCamera(player) ? io.wifi.starrailexpress.event.AllowOtherCameraType.ReturnCameraType.THIRD_PERSON_BACK
                        : io.wifi.starrailexpress.event.AllowOtherCameraType.ReturnCameraType.NO_CHANGE);
    }

    private static int resolveClientHitbox(Player player) {
        if (world == null || player == null || player.level() != world) return -1;
        Form f = FORMS.get(player.getId());
        if (f == null || !f.uuid.equals(player.getUUID()) || clock >= f.end) return -1;
        return switch (f.mode) {
            case SCATTER, CAST, PILE -> 0;
            case SILVERFISH -> ScattererRoleData.FORM_SILVERFISH;
            case PIG -> ScattererRoleData.FORM_PIG;
            case RABBIT -> ScattererRoleData.FORM_RABBIT;
            case CORPSE -> ScattererRoleData.FORM_CORPSE;
            default -> -1;
        };
    }

    private static void reset(ClientLevel level) {
        if (world == level) return;
        restoreShadowCamera();
        world = level;
        FORMS.clear();
        RIGS.clear();
        ANCHORS.clear();
        ECHOES.clear();
        SCENES.clear();
        TRANSLUCENT_RENDER_TYPES.clear();
        CUTOUT_NO_CULL_RENDER_TYPES.clear();
        CUTOUT_RENDER_TYPES.clear();
        for (Spark s : SPARKS) s.active = false;
        clock = possessionStart = possessionEnd = 0;
        camDist = prevCamDist = 0F;
        localLandingPreview = LandingPreview.NONE;
        previewClock = Integer.MIN_VALUE;
        previewPoint = null;
        previewLocked = false;
        rabbit = null;
    }

    /** 玩家是否仍在服务器玩家列表里；用于判断本地残留的形态是否还有生命期。 */
    private static boolean stillOnline(UUID uuid) {
        var connection = Minecraft.getInstance().getConnection();
        return connection != null && connection.getPlayerInfo(uuid) != null;
    }

    private static void tick(Minecraft mc) {
        reset(mc.level);
        if (mc.level == null || mc.isPaused()) return;
        clock++;

        for (Spark s : SPARKS) {
            if (s.active) s.tick(world);
        }

        if (!FORMS.isEmpty()) {
            Iterator<Map.Entry<Integer, Form>> it = FORMS.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<Integer, Form> entry = it.next();
                int id = entry.getKey();
                Form form = entry.getValue();
                Entity ent = world.getEntity(id);
                boolean dead = ent instanceof AbstractClientPlayer player
                        && player.getUUID().equals(form.uuid) && (player.isSpectator() || !player.isAlive());
                // 常驻形态与散相态的 end 是 Integer.MAX_VALUE，不会自然过期。实体丢了（清场包丢失、玩家离线）
                // 或实体 id 被别的玩家复用时必须硬兜底移除，否则 Form/VoxelRig 会常驻在静态表里。
                boolean orphan = ent == null && !stillOnline(form.uuid) && clock - form.start > ORPHAN_FORM_TICKS;
                boolean reused = ent instanceof AbstractClientPlayer other && !other.getUUID().equals(form.uuid);
                if (clock >= form.end || dead || orphan || reused) {
                    it.remove();
                    RIGS.remove(id);
                    if (ent != null) ent.refreshDimensions();
                    continue;
                }
                if (ent instanceof AbstractClientPlayer player) {
                    VoxelRig rig = RIGS.computeIfAbsent(id, k -> new VoxelRig(player));
                    rig.tick(mc, player, form);
                    if (form.mode == SCATTER || form.mode == CAST) {
                        emitMovementTrail(player, form, rig);
                    } else if (form.mode == SHADOW) {
                        emitShadowTrail(player);
                    } else if (form.mode == PILE) {
                        emitPileHeartbeat(player);
                    }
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
                if (scene.mode == 3) emitDecoyDissipate(scene.point);
                sceneIt.remove();
            }
        }

        Iterator<Map.Entry<Integer, Echo>> echoIt = ECHOES.entrySet().iterator();
        while (echoIt.hasNext()) {
            Echo echo = echoIt.next().getValue();
            echo.tick();
            if (clock - echo.received >= ECHO_TIMEOUT) {
                emitEchoDissolve(echo.actor.position());
                echoIt.remove();
            }
        }

        if (SCENES.size() > MAX_SCENES) SCENES.clear();
        if (ECHOES.size() > MAX_ECHOES) ECHOES.clear();

        if (mc.player == null || mc.player.isRemoved() || mc.player.isSpectator() || !mc.player.isAlive()) {
            possessionEnd = 0;
            localLandingPreview = LandingPreview.NONE;
            if (mc.player != null) {
                FORMS.remove(mc.player.getId());
                RIGS.remove(mc.player.getId());
                ANCHORS.remove(mc.player.getId());
            }
        }

        float targetCam = 0F;
        if (mc.player != null && mc.player.isAlive() && !mc.player.isSpectator()) {
            Form localForm = form(mc.player);
            if (localForm != null) {
                if (localForm.mode == SCATTER || localForm.mode == CAST || localForm.mode == PILE) {
                    targetCam = 3.25F;
                } else if (localForm.mode == SILVERFISH || localForm.mode == PIG || localForm.mode == RABBIT || localForm.mode == CORPSE) {
                    targetCam = 2.25F;
                }
            }
        }
        prevCamDist = camDist;
        camDist = Mth.lerp(0.28F, camDist, targetCam);
        if (Math.abs(camDist - targetCam) < 0.005F) camDist = targetCam;

        if (mc.player != null && possessionCamera(mc.player)) return;
        if (mc.player == null || !isShadow(mc.player)) {
            restoreShadowCamera();
        } else if (!mc.options.getCameraType().isFirstPerson()) {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
        }
    }

    private static void emitMovementTrail(AbstractClientPlayer player, Form form, VoxelRig rig) {
        Vec3 motion = new Vec3(rig.vx, rig.vy, rig.vz);
        double speed = motion.length();
        Vec3 center = player.position().add(rig.normal.scale(0.26));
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
                boolean solidChip = RNG.nextInt(4) == 0;
                spawnSpark(center.x + rand(-0.18, 0.18), center.y + rand(-0.12, 0.18), center.z + rand(-0.18, 0.18),
                        -motion.x * 0.18 + rand(-0.018, 0.018), -motion.y * 0.18 + 0.018, -motion.z * 0.18 + rand(-0.018, 0.018),
                        solidChip ? -0.014F : 0.0008F, 0.92F, 13 + RNG.nextInt(10), 0.034F + (float) Math.min(0.02, speed * 0.08),
                        solidChip ? CYAN_DEEP : (RNG.nextInt(3) == 0 ? CYAN_CORE : CYAN_BRIGHT), !solidChip);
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

    private static void emitPileHeartbeat(AbstractClientPlayer player) {
        if (clock % 14 == 0) {
            for (int i = 0; i < 4; i++) {
                double ang = RNG.nextDouble() * Mth.TWO_PI;
                spawnSpark(player.getX() + Math.cos(ang) * 0.25, player.getY() + 0.12, player.getZ() + Math.sin(ang) * 0.25,
                        Math.cos(ang) * 0.04, 0.06 + rand(0, 0.04), Math.sin(ang) * 0.04,
                        -0.012F, 0.93F, 14 + RNG.nextInt(8), 0.038F,
                        i % 2 == 0 ? CRIMSON_BRIGHT : CYAN_BRIGHT, i % 2 == 0);
            }
        }
    }

    private static void emitSurfaceImpactChips(Vec3 point, Vec3 normal) {
        for (int i = 0; i < 7; i++) {
            double ang = RNG.nextDouble() * Mth.TWO_PI;
            double spd = 0.04 + RNG.nextDouble() * 0.07;
            spawnSpark(point.x + normal.x * 0.16, point.y + normal.y * 0.16 + 0.08, point.z + normal.z * 0.16,
                    Math.cos(ang) * spd + normal.x * 0.04,
                    Math.abs(normal.y) * 0.06 + 0.03 + RNG.nextDouble() * 0.04,
                    Math.sin(ang) * spd + normal.z * 0.04,
                    -0.015F, 0.92F, 14 + RNG.nextInt(8), 0.032F,
                    i % 2 == 0 ? CYAN_BRIGHT : CYAN_DEEP, false);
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
                    -0.010F, 0.93F, 14 + RNG.nextInt(10), 0.044F,
                    i % 3 == 0 ? CYAN_CORE : CYAN_DEEP, i % 3 == 0);
        }
    }

    private static void emitEchoDissolve(Vec3 point) {
        for (int i = 0; i < 42; i++) {
            double ang = RNG.nextDouble() * Mth.TWO_PI;
            double r = RNG.nextDouble() * 0.35;
            spawnSpark(point.x + Math.cos(ang) * r, point.y + rand(0.1, 1.75), point.z + Math.sin(ang) * r,
                    Math.cos(ang) * 0.03, 0.04 + RNG.nextDouble() * 0.06, Math.sin(ang) * 0.03,
                    -0.008F, 0.94F, 16 + RNG.nextInt(12), 0.040F,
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
                    extra == 2 ? -0.008F : -0.014F, 0.93F, 18 + RNG.nextInt(14),
                    0.045F + RNG.nextFloat() * 0.035F, color, glow);
        }
    }

    private static void emitMorphBurst(Vec3 point) {
        for (int i = 0; i < 24; i++) {
            double ang = RNG.nextDouble() * Mth.TWO_PI;
            double spd = 0.05 + RNG.nextDouble() * 0.09;
            spawnSpark(point.x, point.y + 0.35 + rand(-0.15, 0.3), point.z,
                    Math.cos(ang) * spd, rand(0.01, 0.09), Math.sin(ang) * spd,
                    -0.012F, 0.91F, 12 + RNG.nextInt(8), 0.038F,
                    i % 2 == 0 ? CYAN_CORE : CYAN_BRIGHT, i % 2 == 0);
        }
    }

    private static void emitPileBurst(Vec3 point) {
        for (int i = 0; i < 56; i++) {
            double ang = RNG.nextDouble() * Mth.TWO_PI;
            double spd = 0.06 + RNG.nextDouble() * 0.14;
            spawnSpark(point.x + rand(-0.2, 0.2), point.y + 0.25 + rand(0, 0.8), point.z + rand(-0.2, 0.2),
                    Math.cos(ang) * spd, 0.05 + RNG.nextDouble() * 0.14, Math.sin(ang) * spd,
                    -0.015F, 0.92F, 18 + RNG.nextInt(14), 0.042F + RNG.nextFloat() * 0.025F,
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
        Entity ent = level.getEntity(owner);

        switch (mode) {
            case 0 -> {
                FORMS.remove(owner);
                RIGS.remove(owner);
                ANCHORS.remove(owner);
                SCENES.removeIf(scene -> scene.uuid.equals(uuid) && scene.mode != 3 && scene.mode != 4);
                if (ent != null) ent.refreshDimensions();
                if (local) restoreShadowCamera();
            }
            case SCATTER, PILE, SHADOW, CORPSE, SILVERFISH, PIG, CAST, 15 -> {
                int formMode = (mode == PIG && extra == 1) ? RABBIT : mode;
                Form previous = FORMS.get(owner);
                boolean continuation = previous != null && previous.uuid.equals(uuid)
                        && (formMode == previous.mode || (formMode == SCATTER && previous.mode == CAST));
                int start = continuation ? previous.start : clock;
                int morphStart = -100;
                if (!continuation && (formMode == SILVERFISH || formMode == PIG || formMode == RABBIT || formMode == CORPSE
                        || (previous != null && previous.uuid.equals(uuid) && previous.mode != formMode
                        && previous.mode != CAST && formMode != PILE && formMode != SHADOW && formMode != 15))) {
                    morphStart = clock;
                    emitMorphBurst(point);
                } else if (formMode == PILE && !continuation) {
                    emitPileBurst(point);
                } else if (formMode == CAST && !continuation) {
                    for (int i = 0; i < 36; i++) {
                        double ang = i * Mth.TWO_PI / 18;
                        spawnSpark(point.x + Math.cos(ang) * 0.35, point.y + (i / 36.0) * 1.4, point.z + Math.sin(ang) * 0.35,
                                Math.cos(ang) * 0.05, 0.05 + rand(0, 0.04), Math.sin(ang) * 0.05,
                                0.001F, 0.91F, 12 + RNG.nextInt(8), 0.04F,
                                i % 3 == 0 ? CYAN_CORE : CYAN_BRIGHT, true);
                    }
                }
                int end = (formMode == SILVERFISH || formMode == PIG || formMode == RABBIT || formMode == CORPSE) ? Integer.MAX_VALUE
                        : formMode == SCATTER ? Integer.MAX_VALUE
                        : ticks > 0 ? clock + ticks
                        : formMode == CAST ? clock + 12
                        : formMode == SHADOW ? clock + 400
                        : formMode == PILE ? clock + 30
                        : Integer.MAX_VALUE;
                int expand = continuation ? previous.expand
                        : formMode == SCATTER && ticks > 0 ? Math.min(ticks, 12) : 12;
                FORMS.put(owner, new Form(formMode, uuid, start, end, expand, morphStart, extra));
                if (ent instanceof AbstractClientPlayer player) {
                    VoxelRig rig = RIGS.computeIfAbsent(owner, k -> new VoxelRig(player));
                    if (!continuation && formMode == CORPSE) rig.resetCorpseFall();
                    if (!continuation) rig.squash.vel -= 0.14F;
                }
                if (ent != null) ent.refreshDimensions();

                if (formMode == 15) {
                    int sEnd = clock + (ticks > 0 ? ticks : 60);
                    SCENES.removeIf(s -> s.mode == 15 && s.uuid.equals(uuid));
                    SCENES.add(new Scene(15, 0, point, uuid, null, yaw, clock, sEnd));
                }
                if (local && formMode == SHADOW) {
                    forceShadowCamera();
                }
            }
            case MORPH_TRANS -> {
                emitMorphBurst(point);
                int dur = ticks > 0 ? ticks : 14;
                FORMS.put(owner, new Form(MORPH_TRANS, uuid, clock, clock + dur, dur, clock, extra));
                if (ent instanceof AbstractClientPlayer player) {
                    VoxelRig rig = RIGS.computeIfAbsent(owner, k -> new VoxelRig(player));
                    rig.squash.vel -= 0.16F;
                }
                if (ent != null) ent.refreshDimensions();
            }
            case 7 -> {
                if (!local) return;
                possessionStart = clock;
                possessionEnd = clock + (ticks > 0 ? ticks : 69);
            }
            case 8 -> {
                if (local) {
                    possessionEnd = 0;
                }
            }
            case 2, 3, 4, ANCHOR -> {
                PlayerSkin skin = null;
                if (mode == ANCHOR && ent instanceof AbstractClientPlayer player && player.getUUID().equals(uuid)) {
                    skin = player.getSkin();
                }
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
        if (echo == null || !echo.model.equals(model) || clock - echo.received > ECHO_TIMEOUT) {
            Echo created = new Echo(model, point, yaw, pitch, flags);
            ECHOES.put(id, created);
            emitMorphBurst(point);
            return;
        }
        echo.pushFrame(point, yaw, pitch, flags);
    }

    private static Form form(AbstractClientPlayer player) {
        if (world == null || player.level() != world || player.isSpectator()) return null;
        Form result = FORMS.get(player.getId());
        return result != null && result.uuid.equals(player.getUUID()) && clock < result.end ? result : null;
    }

    public static float cameraDistance(Entity entity, float partial) {
        var mc = Minecraft.getInstance();
        if (world != mc.level || entity == null || entity != mc.player || mc.player.isSpectator() || !mc.player.isAlive()) return 0;
        return Mth.lerp(partial, prevCamDist, camDist);
    }

    public static Vec3 cameraNormalOffset(float partial) {
        var mc = Minecraft.getInstance();
        if (mc.player == null) return Vec3.ZERO;
        float frac = clamp(cameraDistance(mc.player, partial) / 3.25F);
        if (frac <= 0.01F) return Vec3.ZERO;
        VoxelRig rig = RIGS.get(mc.player.getId());
        if (rig == null) return Vec3.ZERO;
        Vec3 n = rig.prevNormal.lerp(rig.normal, partial);
        return new Vec3(n.x * 0.18 * frac,
                (n.y > 0.3 ? 0.20 : n.y < -0.3 ? -0.16 : 0.08) * frac,
                n.z * 0.18 * frac);
    }

    public static LandingPreview localLandingPreview() { return localLandingPreview; }

    private static boolean possessionCamera(AbstractClientPlayer player) {
        Form current = form(player);
        // 模式 15 是施术者，独立的附身计时只发给被附身者。
        return possessionEnd > clock || (current != null && current.mode == 15);
    }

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
        if (current != null && (current.mode == SCATTER || current.mode == CAST || current.mode == PILE
                || current.mode == SILVERFISH || current.mode == PIG || current.mode == RABBIT || current.mode == CORPSE)) {
            return true;
        }
        return cameraDistance(player, partial) > 0.12F;
    }

    public static Vec3 smoothRenderOffset(Entity entity, float partial) {
        if (world == null || FORMS.isEmpty() || !(entity instanceof AbstractClientPlayer player)) return Vec3.ZERO;
        Form current = form(player);
        if (current == null || current.mode == 15) return Vec3.ZERO;
        var mc = Minecraft.getInstance();
        if (player == mc.player) {
            return ScattererControls.sampleRenderShift(partial);
        }
        VoxelRig rig = RIGS.computeIfAbsent(player.getId(), k -> new VoxelRig(player));
        Vec3 rawWorldPos = new Vec3(
                Mth.lerp(partial, player.xOld, player.getX()),
                Mth.lerp(partial, player.yOld, player.getY()),
                Mth.lerp(partial, player.zOld, player.getZ()));
        return rig.sampleRemoteShift(rawWorldPos, current.mode);
    }

    static int screenStage() {
        var player = Minecraft.getInstance().player;
        Form form = player == null ? null : form(player);
        if (form != null && isShadow(player)) return 2;
        if (form != null && (form.mode == SCATTER || form.mode == CAST || form.mode == PILE)) return 1;
        return 0;
    }

    static float screenIntensity(float partial) {
        var player = Minecraft.getInstance().player;
        Form form = player == null ? null : form(player);
        if (form == null || (form.mode != SCATTER && form.mode != CAST && form.mode != PILE && form.mode != SHADOW)) {
            return 0F;
        }
        float age = clock + partial - form.start;
        return smooth(age / Math.min(form.expand, 12)) * smooth((form.end - clock - partial) / 7);
    }

    public static float possessionProgress(float partial) {
        var mc = Minecraft.getInstance();
        if (world == null || mc.level != world || mc.player == null || mc.player.isSpectator() || !mc.player.isAlive()
                || clock >= possessionEnd || possessionEnd <= possessionStart) return -1;
        return Mth.clamp((clock + partial - possessionStart) / (possessionEnd - possessionStart), 0, 1);
    }

    /** 仅替换有散相/常驻动物尸体/过渡状态包且 UUID 匹配的玩家；常驻人形借相走原版渲染。 */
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
        if (form.mode == 15) return true;
        if (mc.player == null || player.isInvisibleTo(mc.player)) return true;

        float now = clock + partial;
        float age = now - form.start;
        float morphAge = form.morphStart >= 0 ? now - form.morphStart : 100F;
        VoxelRig rig = RIGS.get(player.getId());
        float rawBodyYaw = Mth.rotLerp(partial, player.yBodyRotO, player.yBodyRot);
        float yaw = rig != null ? Mth.rotLerp(partial, rig.prevSmoothYaw, rig.smoothYaw) : rawBodyYaw;
        int selfAlpha = 255;
        if (player == mc.player) {
            float camDistNow = cameraDistance(player, partial);
            if (camDistNow < 0.55F) selfAlpha = Math.round(Mth.lerp(camDistNow / 0.55F, 95F, 255F));
        }

        Vec3 comLag = rig != null ? rig.interpolatedComLag(partial) : Vec3.ZERO;
        float stretch = rig != null ? rig.squash.lerp(partial) : 0F;
        float tanScale = ScattererPhysics.volumeConservingTangentialScale(stretch);
        float normScale = 1.0F + stretch;

        poses.pushPose();
        try {
            poses.translate(x, y, z);
            if (form.mode == MORPH_TRANS) {
                float dur = Math.max(1F, form.end - form.start);
                float p = clamp(age / dur);
                float spread = form.extra == 1 ? (p < 0.45F ? smooth(p / 0.45F) * 0.9F : (1F - smooth((p - 0.45F) / 0.55F)) * 0.9F)
                        : (1F - smooth(p)) * 1.15F;
                float scaleBump = p > 0.72F ? 1F + 0.055F * Mth.sin(((p - 0.72F) / 0.28F) * Mth.PI) : 1F;
                poses.translate(comLag.x, comLag.y, comLag.z);
                poses.scale(scaleBump * tanScale, scaleBump * normScale, scaleBump * tanScale);
                poses.mulPose(Axis.YP.rotationDegrees(-rawBodyYaw + (1F - p) * (form.extra == 1 ? 120F : 165F)));
                drawVoxels(poses, buffers, player.getSkin(), light, age, spread, false,
                        0F, 0F, 0F, 0F, selfAlpha);
                drawCoreCluster(poses, buffers, age, 1F - smooth(p));
                return true;
            }
            switch (form.mode) {
                case CAST -> {
                    float progress = clamp(age / 12F);
                    poses.scale(tanScale, normScale, tanScale);
                    poses.mulPose(Axis.YP.rotationDegrees(-rawBodyYaw));
                    drawVoxels(poses, buffers, player.getSkin(), light, age, smooth(progress), true,
                            0F, 0F, 0F, 0F, selfAlpha);
                    drawScanPlane(poses, buffers, progress);
                }
                case SCATTER -> {
                    poses.translate(comLag.x, comLag.y, comLag.z);
                    Vec3 norm = rig != null ? rig.prevNormal.lerp(rig.normal, partial) : new Vec3(0, 1, 0);
                    if (norm.lengthSqr() > 1e-6) norm = norm.normalize();
                    if (norm.y < 0.995) {
                        poses.translate(0, 0.24, 0);
                        Quaternionf rot = new Quaternionf().rotationTo(new Vector3f(0, 1, 0),
                                new Vector3f((float) norm.x, (float) norm.y, (float) norm.z));
                        poses.mulPose(rot);
                        poses.translate(0, -0.24, 0);
                    }
                    poses.scale(tanScale, normScale, tanScale);
                    poses.mulPose(Axis.YP.rotationDegrees(-yaw));
                    Vec3 localMotion = rig != null ? rig.interpolatedMotion(partial).yRot(yaw * Mth.DEG_TO_RAD) : Vec3.ZERO;
                    float swirl = rig != null ? Mth.lerp(partial, rig.prevYawSpin, rig.yawSpin) : 0F;
                    float roll = rig != null ? Mth.lerp(partial, rig.prevRollTravel, rig.rollTravel) : 0F;
                    float morphPulse = morphAge >= 0 && morphAge < 8F ? (1F - smooth(morphAge / 8F)) * 0.45F : 0F;
                    drawVoxels(poses, buffers, player.getSkin(), light, age + roll * 1.4F,
                            clamp(smooth(age / form.expand) + morphPulse),
                            true, (float) localMotion.x, (float) localMotion.y, (float) localMotion.z, swirl, selfAlpha);
                    drawCoreCluster(poses, buffers, age, 1F);
                }
                case PILE -> {
                    poses.translate(comLag.x * 0.4, comLag.y * 0.4, comLag.z * 0.4);
                    poses.scale(tanScale, normScale, tanScale);
                    poses.mulPose(Axis.YP.rotationDegrees(-yaw));
                    float remaining = form.end - now;
                    float assemble = remaining < 40F ? smooth(remaining / 40F) : 1F;
                    float beat = clock % 14 < 4 ? 0.08F * Mth.sin((clock % 14 + partial) * Mth.PI / 4F) : 0F;
                    drawVoxels(poses, buffers, player.getSkin(), light, age, clamp(smooth(age / 12) * assemble + beat),
                            true, 0F, -beat * 0.6F, 0F, 0F, selfAlpha);
                    drawDimCore(poses, buffers, age, beat);
                }
                case CORPSE -> {
                    float fall = rig != null ? Mth.lerp(partial, rig.prevCorpseFall, rig.corpseFall) : 1F;
                    drawCorpse(poses, buffers, player.getSkin(), rawBodyYaw, light, fall, selfAlpha);
                    if (morphAge >= 0 && morphAge < 12F) {
                        float fade = 1F - smooth(morphAge / 12F);
                        poses.mulPose(Axis.YP.rotationDegrees(-rawBodyYaw));
                        drawVoxels(poses, buffers, player.getSkin(), light, age, fade * 0.9F, true,
                                0F, 0F, 0F, 0F, Math.round(fade * 170F));
                    }
                }
                case SILVERFISH, PIG, RABBIT -> {
                    poses.scale(tanScale, normScale, tanScale);
                    renderAnimal(player, form.mode, poses, buffers, light, age, yaw, partial, morphAge, rig);
                    if (morphAge >= 0 && morphAge < 12F) {
                        float fade = 1F - smooth(morphAge / 12F);
                        poses.mulPose(Axis.YP.rotationDegrees(-yaw));
                        drawVoxels(poses, buffers, player.getSkin(), light, age, fade * 0.95F, false,
                                0F, 0F, 0F, 0F, Math.round(fade * 150F));
                    }
                }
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
        VertexConsumer solid = buffers.getBuffer(translucentType(WHITE));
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
                                     int light, float age, float yaw, float partial, float morphAge, VoxelRig rig) {
        poses.pushPose();
        if (morphAge >= 0 && morphAge < 12F) {
            float p = smooth(morphAge / 12F);
            float overshoot = 1F + 0.08F * Mth.sin(p * Mth.PI);
            float s = Mth.lerp(p, 0.35F, 1.0F) * overshoot;
            poses.scale(s, s, s);
        }
        float speed = rig != null ? rig.horizSpeed(partial) : 0F;
        poses.mulPose(Axis.YP.rotationDegrees(180 - yaw));
        if (mode == SILVERFISH) {
            float pitchTilt = rig != null ? Mth.clamp((float) rig.interpolatedMotion(partial).y * 20F, -12F, 12F) : 0F;
            poses.mulPose(Axis.XP.rotationDegrees(pitchTilt));
        } else if (mode == RABBIT) {
            float walkPos = player.walkAnimation.position(partial);
            float walkSpeed = player.walkAnimation.speed(partial);
            float airBoost = player.onGround() ? 0F : 0.7F;
            float hop = Math.max(airBoost, Math.abs(Mth.sin(walkPos * 0.65F)) * Mth.clamp(walkSpeed * 1.4F, 0F, 1F));
            poses.translate(0, hop * 0.08F, 0);
        } else {
            float pitchTilt = rig != null ? Mth.clamp((float) rig.interpolatedMotion(partial).y * 28F, -14F, 14F) : 0F;
            poses.mulPose(Axis.XP.rotationDegrees(pitchTilt));
        }
        poses.scale(-1, -1, 1);
        poses.translate(0, -1.501, 0);
        if (mode == SILVERFISH) {
            if (silverfishModel == null) silverfishModel = new SilverfishModel<>(SilverfishModel.createBodyLayer().bakeRoot());
            silverfishModel.setupAnim(player, player.walkAnimation.position(partial), player.walkAnimation.speed(partial),
                    age * (1F + speed * 4.5F),
                    Mth.wrapDegrees(player.getViewYRot(partial) - yaw),
                    Mth.clamp(player.getViewXRot(partial), -35F, 45F));
            silverfishModel.renderToBuffer(poses, buffers.getBuffer(cutoutNoCullType(SILVERFISH_TEXTURE)), light, OverlayTexture.NO_OVERLAY);
        } else if (mode == RABBIT) {
            if (rabbit == null) rabbit = new HoppingRabbit(world);
            if (rabbitModel == null) rabbitModel = new RabbitModel<>(RabbitModel.createBodyLayer().bakeRoot());
            float walkPos = player.walkAnimation.position(partial);
            float walkSpeed = player.walkAnimation.speed(partial);
            float airBoost = player.onGround() ? 0F : 0.7F;
            rabbit.hopCompletion = Math.max(airBoost, Math.abs(Mth.sin(walkPos * 0.65F)) * Mth.clamp(walkSpeed * 1.4F, 0F, 1F));
            rabbitModel.young = false;
            rabbitModel.prepareMobModel(rabbit, walkPos, walkSpeed, partial);
            rabbitModel.setupAnim(rabbit, walkPos, walkSpeed, age,
                    Mth.wrapDegrees(player.getViewYRot(partial) - yaw),
                    Mth.clamp(player.getViewXRot(partial), -35F, 45F));
            rabbitModel.renderToBuffer(poses, buffers.getBuffer(cutoutNoCullType(RABBIT_TEXTURE)), light, OverlayTexture.NO_OVERLAY);
        } else {
            if (pigModel == null) pigModel = new PigModel<>(PigModel.createBodyLayer(CubeDeformation.NONE).bakeRoot());
            pigModel.young = false;
            pigModel.setupAnim(player, player.walkAnimation.position(partial), player.walkAnimation.speed(partial),
                    age, Mth.wrapDegrees(player.getViewYRot(partial) - yaw),
                    Mth.clamp(player.getViewXRot(partial), -35F, 45F));
            pigModel.renderToBuffer(poses, buffers.getBuffer(cutoutType(PIG_TEXTURE)), light, OverlayTexture.NO_OVERLAY);
        }
        poses.popPose();
    }

    private static void renderScenes(WorldRenderContext context) {
        if (world == null || world != Minecraft.getInstance().level) return;
        PoseStack poses = context.matrixStack();
        MultiBufferSource buffers = context.consumers();
        if (poses == null || buffers == null) return;
        float partial = context.tickCounter().getGameTimeDeltaPartialTick(false);
        float now = clock + partial;
        Vec3 camera = context.camera().getPosition();

        renderSparks(poses, buffers, camera, partial);

        for (Scene scene : SCENES) renderScene(context, poses, buffers, scene, camera, now);
        for (Scene scene : ANCHORS.values()) renderScene(context, poses, buffers, scene, camera, now);
        for (Echo echo : ECHOES.values()) {
            Vec3 pos = echo.interpolatedPos(partial);
            if (!visible(context, camera, pos, 2)) continue;
            poses.pushPose();
            translate(poses, pos, camera);
            echo.render(poses, buffers, partial);
            poses.popPose();
        }

        renderLocalLandingPreview(poses, buffers, camera, now);
    }

    private static void renderSparks(PoseStack poses, MultiBufferSource buffers, Vec3 camera, float partial) {
        VertexConsumer solid = buffers.getBuffer(translucentType(WHITE));
        for (Spark s : SPARKS) {
            if (!s.active || s.additive) continue;
            drawSparkCube(poses, solid, camera, s, partial);
        }
        VertexConsumer glow = buffers.getBuffer(RenderType.lightning());
        for (Spark s : SPARKS) {
            if (!s.active || !s.additive) continue;
            drawSparkCube(poses, glow, camera, s, partial);
        }
    }

    private static void drawSparkCube(PoseStack poses, VertexConsumer out, Vec3 camera, Spark s, float partial) {
        float life = 1F - ((s.age + partial) / (float) s.maxAge);
        float scale = life > 0.25F ? 1F : Math.max(0F, life / 0.25F);
        int alpha = Math.round(((s.argb >>> 24) & 255) * scale);
        if (alpha <= 4) return;
        int col = (alpha << 24) | (s.argb & 0x00FFFFFF);
        double ix = Mth.lerp(partial, s.xo, s.x);
        double iy = Mth.lerp(partial, s.yo, s.y);
        double iz = Mth.lerp(partial, s.zo, s.z);
        float irx = Mth.lerp(partial, s.rxo, s.rx);
        float iry = Mth.lerp(partial, s.ryo, s.ry);
        float irz = Mth.lerp(partial, s.rzo, s.rz);
        poses.pushPose();
        poses.translate(ix - camera.x, iy - camera.y, iz - camera.z);
        poses.mulPose(Axis.YP.rotationDegrees(iry));
        poses.mulPose(Axis.XP.rotationDegrees(irx));
        poses.mulPose(Axis.ZP.rotationDegrees(irz));
        shadedCube(poses.last(), out, 0, 0, 0, s.hx * scale, s.hy * scale, s.hz * scale, col, 0xF000F0, !s.additive);
        poses.popPose();
    }

    private static void renderLocalLandingPreview(PoseStack poses, MultiBufferSource buffers, Vec3 camera, float now) {
        Minecraft mc = Minecraft.getInstance();
        // 落点射线与锁定判定按客户端 tick 缓存：原先每 render 帧都重算一次 raycast 与碰撞扫描。
        if (previewClock != clock) {
            previewClock = clock;
            previewPoint = null;
            previewLocked = false;
            var self = mc.player;
            if (self != null && self.isAlive() && !self.isSpectator()) {
                var data = ScattererRoleData.get(self);
                if (data != null && data.phase() == ScattererRoleData.Phase.SCATTER && !data.escapeOnly()) {
                    Vec3 candidate = ScattererMotion.findLanding(self, self.getYRot(), self.getXRot(),
                            ScattererRoleData.landingRange(self));
                    if (candidate != null) {
                        previewPoint = candidate;
                        AABB killBox = ScattererMotion.reformBox(candidate);
                        var game = SREClient.gameComponent;
                        for (Player other : world.players()) {
                            if (other != self && other.isAlive() && !other.isSpectator()
                                    && (game == null || !game.isKillerTeam(other))
                                    && other.getBoundingBox().intersects(killBox)) {
                                previewLocked = true;
                                break;
                            }
                        }
                    }
                }
            }
        }
        Vec3 pt = previewPoint;
        if (pt == null) {
            localLandingPreview = LandingPreview.NONE;
            return;
        }
        boolean locked = previewLocked;
        localLandingPreview = locked ? LandingPreview.TARGET_LOCKED : LandingPreview.VALID;

        int col = locked ? CRIMSON_BRIGHT : CYAN_BRIGHT;
        int coreCol = locked ? 0xFFFFB0C0 : CYAN_CORE;
        float pulse = locked ? 0.34F + 0.04F * Mth.sin(now * 0.55F) : 0.40F + 0.025F * Mth.sin(now * 0.25F);
        float hover = 0.04F + 0.015F * Mth.sin(now * 0.22F);

        poses.pushPose();
        translate(poses, pt, camera);
        VertexConsumer glow = buffers.getBuffer(RenderType.lightning());
        PoseStack.Pose p = poses.last();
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
        VertexConsumer solid = buffers.getBuffer(translucentType(WHITE));
        VertexConsumer glow = buffers.getBuffer(RenderType.lightning());
        PoseStack.Pose pose = poses.last();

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

        float pillarDrop = Mth.lerp(smooth(progress), 0.72F, 0.36F);
        for (int i = 0; i < 4; i++) {
            float a = i * Mth.HALF_PI + Mth.PI / 4F + age * 0.03F;
            float h = 0.18F + 0.14F * smooth(progress);
            shadedCube(pose, glow, Mth.cos(a) * pillarDrop, h, Mth.sin(a) * pillarDrop,
                    0.04F, h, 0.04F, i % 2 == 0 ? CYAN_CORE : CYAN_BRIGHT, 0xF000F0, false);
        }

        VertexConsumer out = buffers.getBuffer(translucentType(skin.texture()));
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
            drawVoxels(poses, buffers, skin, 0xF000F0, age, (1 - assemble) * 1.05F, false, 0F, 0F, 0F, 0F, 255);
            poses.popPose();
        }
    }

    private static void drawImpactWave(PoseStack poses, MultiBufferSource buffers, float progress, float age, int extra) {
        VertexConsumer solid = buffers.getBuffer(translucentType(WHITE));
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
        VertexConsumer solid = buffers.getBuffer(translucentType(WHITE));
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
        drawBody(poses, buffers.getBuffer(translucentType(skin.texture())), skin, light,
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

    /** 贴合地面的重力前扑倒地假尸体，带触地微弹与松弛姿态。 */
    private static void drawCorpse(PoseStack poses, MultiBufferSource buffers, PlayerSkin skin, float yaw, int light,
                                   float fallProgress, int alpha) {
        float eased = smooth(fallProgress);
        float bounce = fallProgress > 0.72F && fallProgress < 1F
                ? Mth.sin(((fallProgress - 0.72F) / 0.28F) * Mth.PI) * 0.035F : 0F;
        poses.pushPose();
        poses.mulPose(Axis.YP.rotationDegrees(-yaw));
        poses.translate(0, Mth.lerp(eased, 0.0F, 0.135F) + bounce, Mth.lerp(eased, 0.0F, 0.80F));
        poses.mulPose(Axis.XP.rotationDegrees(Mth.lerp(eased, 0F, -89F)));
        int tint = (alpha << 24) | 0x00FFFFFF;
        drawCorpseBody(poses, buffers.getBuffer(translucentType(skin.texture())), skin, light, tint, eased);
        poses.popPose();
    }

    private static void drawCorpseBody(PoseStack poses, VertexConsumer out, PlayerSkin skin, int light, int tint, float fall) {
        for (Body part : parts(skin)) {
            poses.pushPose();
            poses.translate(part.x / 16F, part.y / 16F, 0);
            float turnX = switch (part.limb) {
                case 0 -> 14F * fall;
                case 2 -> -10F * fall;
                case 3 -> 12F * fall;
                case 4 -> 5F * fall;
                case 5 -> -6F * fall;
                default -> 0F;
            };
            float turnZ = switch (part.limb) {
                case 0 -> 8F * fall;
                case 2 -> -12F * fall;
                case 3 -> 14F * fall;
                case 4 -> -4F * fall;
                case 5 -> 5F * fall;
                default -> 0F;
            };
            float pivot = part.limb == 0 ? -part.h / 32F : part.limb >= 2 ? part.h / 32F - .12F : 0;
            poses.translate(0, pivot, 0);
            poses.mulPose(Axis.XP.rotationDegrees(turnX));
            poses.mulPose(Axis.ZP.rotationDegrees(turnZ));
            poses.translate(0, -pivot, 0);
            shell(poses.last(), out, 0, 0, 0, part.w / 32F, part.h / 32F, part.d / 32F, part.whole, tint, light);
            shell(poses.last(), out, 0, 0, 0, part.w / 32F + .012F, part.h / 32F + .012F,
                    part.d / 32F + .012F, part.outer, tint, light);
            poses.popPose();
        }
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
                                   float age, float spread, boolean pile, float motionX, float motionY, float motionZ,
                                   float swirl, int alpha) {
        if (alpha <= 4) return;
        VertexConsumer out = buffers.getBuffer(translucentType(skin.texture()));
        int tint = (alpha << 24) | 0x00FFFFFF;
        for (Body part : parts(skin)) {
            renderVoxelList(poses, out, part.voxels, light, age, spread, pile, motionX, motionY, motionZ, swirl, tint, 1F, 0.58F);
            renderVoxelList(poses, out, part.outerVoxels, light, age, spread, pile, motionX, motionY, motionZ, swirl, tint, 1.08F, 1.18F);
        }
    }

    private static void renderVoxelList(PoseStack poses, VertexConsumer out, ArrayList<Voxel> list, int light,
                                        float age, float spread, boolean pile, float motionX, float motionY, float motionZ,
                                        float swirl, int tint, float layerExpand, float layerMassResponse) {
        for (Voxel v : list) {
            float split = smooth((spread * 1.24F - .24F * (v.y / 2F)));
            float angle = v.seed * .431F + age * (.034F + (v.seed % 7) * .0055F);
            float lag = (.34F + (v.seed % 11) * .12F) * layerMassResponse;
            float radius = split * (.09F + (v.seed % 11) * .032F) * layerMassResponse;
            float drop = pile ? split : 0;
            float swirlRad = swirl * 0.008F * split * layerMassResponse;
            float x = Mth.lerp(drop, v.x, v.x * .66F) + Mth.cos(angle) * radius - motionX * split * lag + v.z * swirlRad;
            float z = Mth.lerp(drop, v.z, v.z * .65F) + Mth.sin(angle) * radius - motionZ * split * lag - v.x * swirlRad;
            float y = Math.max(v.hy * .75F, Mth.lerp(drop, v.y, .08F + v.y * .22F)
                    + Mth.sin(angle * 2 + v.seed) * split * .085F - motionY * split * lag);
            float squeeze = (1 - .22F * split) * layerExpand;
            poses.pushPose();
            poses.translate(x, y, z);
            poses.mulPose(Axis.YP.rotationDegrees(spread * (v.seed % 65 - 32) + spread * Mth.sin(angle) * 38 + swirl * 0.5F));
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
        s.x = s.xo = x; s.y = s.yo = y; s.z = s.zo = z;
        s.vx = vx; s.vy = vy; s.vz = vz;
        s.gravity = gravity;
        s.drag = drag;
        s.rx = s.rxo = RNG.nextFloat() * 360F;
        s.ry = s.ryo = RNG.nextFloat() * 360F;
        s.rz = s.rzo = RNG.nextFloat() * 360F;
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

    private static final class VoxelRig {
        final ScattererPhysics.SpringState comLag = new ScattererPhysics.SpringState();
        final ScattererPhysics.ScalarSpring squash = new ScattererPhysics.ScalarSpring();
        Vec3 normal = new Vec3(0, 1, 0);
        Vec3 prevNormal = new Vec3(0, 1, 0);
        double vx, vy, vz, pvx, pvy, pvz;
        float smoothYaw, prevSmoothYaw, yawSpin, prevYawSpin, rollTravel, prevRollTravel;
        float corpseFall = 1F, prevCorpseFall = 1F;
        private Direction lastSupport = Direction.DOWN;
        private int corpseAge;
        private Vec3 smoothWorldPos;
        private Vec3 cachedRenderShift = Vec3.ZERO;
        private long lastRenderNanos;

        VoxelRig(AbstractClientPlayer player) {
            smoothYaw = prevSmoothYaw = player.yBodyRot;
            squash.reset(0F);
        }

        void resetCorpseFall() {
            corpseAge = 0;
            corpseFall = prevCorpseFall = 0F;
        }

        void tick(Minecraft mc, AbstractClientPlayer player, Form form) {
            pvx = vx; pvy = vy; pvz = vz;
            vx = Mth.clamp(player.getX() - player.xo, -1.2, 1.2);
            vy = Mth.clamp(player.getY() - player.yo, -1.2, 1.2);
            vz = Mth.clamp(player.getZ() - player.zo, -1.2, 1.2);

            float ax = (float) (vx - pvx);
            float ay = (float) (vy - pvy);
            float az = (float) (vz - pvz);
            comLag.step(0F, 0F, 0F, -ax * 0.45F, -ay * 0.45F, -az * 0.45F, 0.34F, 0.72F, 0.45F);

            prevNormal = normal;
            Direction support = detectPlayerSurface(mc, player);
            Direction out = support.getOpposite();
            Vec3 targetNormal = new Vec3(out.getStepX(), out.getStepY(), out.getStepZ());
            if (support != lastSupport) {
                if (form.mode == SCATTER && normal.distanceToSqr(targetNormal) > 0.5) {
                    squash.vel -= 0.18F;
                    emitSurfaceImpactChips(player.position(), targetNormal);
                }
                lastSupport = support;
            }
            if (pvy > 0.05 && vy < pvy - 0.04) squash.vel += 0.12F;
            if (pvy < -0.08 && Math.abs(vy) < 0.02) squash.vel -= 0.20F;
            squash.step(0F, 0F, 0.38F, 0.68F, -0.35F, 0.42F);

            Vec3 nextNormal = normal.lerp(targetNormal, 0.30);
            if (nextNormal.lengthSqr() > 1e-6) nextNormal = nextNormal.normalize();
            normal = nextNormal;

            prevSmoothYaw = smoothYaw;
            float diffYaw = Mth.wrapDegrees(player.yBodyRot - smoothYaw);
            prevYawSpin = yawSpin;
            yawSpin = Mth.lerp(0.45F, yawSpin, diffYaw);
            smoothYaw = Mth.wrapDegrees(smoothYaw + diffYaw * 0.42F);

            prevRollTravel = rollTravel;
            rollTravel += (float) Math.hypot(vx, vz) * 2.4F;

            prevCorpseFall = corpseFall;
            if (form.mode == CORPSE) {
                corpseAge++;
                corpseFall = clamp(corpseAge / 10F);
            } else {
                corpseFall = 1F;
            }
        }

        private Direction detectPlayerSurface(Minecraft mc, AbstractClientPlayer player) {
            if (mc.player != null && player == mc.player) {
                Direction surf = ScattererControls.predictedSurface();
                if (surf != null) return surf;
            }
            AABB box = player.getBoundingBox();
            for (Direction d : Direction.values()) {
                if (d == Direction.DOWN) continue;
                Vec3 probe = new Vec3(d.getStepX() * 0.22, d.getStepY() * 0.22, d.getStepZ() * 0.22);
                if (!world.noCollision(player, box.move(probe))) return d;
            }
            return Direction.DOWN;
        }

        Vec3 interpolatedComLag(float partial) {
            return new Vec3(comLag.lerpX(partial), comLag.lerpY(partial), comLag.lerpZ(partial));
        }

        Vec3 interpolatedMotion(float partial) {
            return new Vec3(Mth.lerp(partial, pvx, vx), Mth.lerp(partial, pvy, vy), Mth.lerp(partial, pvz, vz));
        }

        float horizSpeed(float partial) {
            double mx = Mth.lerp(partial, pvx, vx);
            double mz = Mth.lerp(partial, pvz, vz);
            return (float) Math.hypot(mx, mz);
        }

        Vec3 sampleRemoteShift(Vec3 rawWorldPos, int mode) {
            long now = System.nanoTime();
            if (lastRenderNanos != 0L && now - lastRenderNanos < 500_000L) {
                return cachedRenderShift;
            }
            double dt = lastRenderNanos == 0L ? 0.0 : Mth.clamp((now - lastRenderNanos) / 1.0e9, 0.0, 0.05);
            lastRenderNanos = now;
            double responsiveness = (mode == SHADOW || mode == SCATTER || mode == CAST) ? 22.0 : 28.0;
            smoothWorldPos = ScattererPhysics.smoothFollow(smoothWorldPos, rawWorldPos, dt, responsiveness, 12.25);
            cachedRenderShift = smoothWorldPos.subtract(rawWorldPos);
            return cachedRenderShift;
        }
    }

    private static final class HoppingRabbit extends Rabbit {
        float hopCompletion;

        HoppingRabbit(ClientLevel level) {
            super(EntityType.RABBIT, level);
        }

        @Override
        public float getJumpCompletion(float partialTick) {
            return hopCompletion;
        }
    }

    private static final class Spark {
        boolean active, additive;
        int age, maxAge, argb;
        double x, y, z, xo, yo, zo, vx, vy, vz;
        float gravity, drag, rx, ry, rz, rxo, ryo, rzo, vrx, vry, vrz, hx, hy, hz;

        void tick(ClientLevel level) {
            xo = x; yo = y; zo = z;
            rxo = rx; ryo = ry; rzo = rz;
            double nx = x + vx;
            double ny = y + vy;
            double nz = z + vz;
            if (!additive && level != null) {
                BlockPos bpos = BlockPos.containing(nx, ny, nz);
                if (!level.getBlockState(bpos).getCollisionShape(level, bpos).isEmpty()) {
                    if (level.getBlockState(BlockPos.containing(x, ny, z)).getCollisionShape(level, BlockPos.containing(x, ny, z)).isEmpty()) {
                        vx *= -0.45D;
                        vz *= -0.45D;
                        nx = x;
                        nz = z;
                    } else {
                        vy = -vy * 0.42D;
                        vx *= 0.65D;
                        vz *= 0.65D;
                        vrx *= 0.55F;
                        vry *= 0.55F;
                        vrz *= 0.55F;
                        ny = y;
                    }
                }
            }
            x = nx; y = ny; z = nz;
            vy += gravity;
            vx *= drag; vy *= drag; vz *= drag;
            rx += vrx; ry += vry; rz += vrz;
            if (++age >= maxAge) active = false;
        }
    }

    private record Form(int mode, UUID uuid, int start, int end, int expand, int morphStart, int extra) { }
    private record Scene(int mode, int extra, Vec3 point, UUID uuid, PlayerSkin skin, float yaw, int start, int end) { }

    private static final class EchoActor extends RemotePlayer {
        EchoActor(GameProfile profile) {
            super(world, profile);
            this.noPhysics = true;
            this.setNoGravity(true);
            this.setSilent(true);
        }

        @Override public PlayerSkin getSkin() { return profileSkin(getUUID()); }

        // 残响常借用已死亡玩家的 UUID，不能继承其观战者/隐身状态，否则 PlayerRenderer 只会渲染头部。
        @Override public boolean isSpectator() { return false; }
        @Override public boolean isCreative() { return false; }
        @Override public boolean isInvisible() { return false; }
        @Override public boolean isInvisibleTo(Player player) { return false; }
        @Override public boolean shouldShowName() { return false; }

        @Override public boolean isModelPartShown(net.minecraft.world.entity.player.PlayerModelPart part) {
            var source = level().getPlayerByUUID(getUUID());
            return source == null || source.isModelPartShown(part);
        }
    }

    private static final class Echo {
        final UUID model;
        private final EchoActor actor;
        private final ScattererPhysics.EchoTimeline timeline = new ScattererPhysics.EchoTimeline();
        int received = clock;
        private int swingTicks;
        private int prevFlags;

        Echo(UUID model, Vec3 initialPos, float yaw, float pitch, int flags) {
            this.model = model;
            var client = Minecraft.getInstance();
            var info = client.getConnection() == null ? null : client.getConnection().getPlayerInfo(model);
            if (info == null) info = ClientSkinCache.getCachedPlayerInfo(model);
            actor = new EchoActor(info == null ? new GameProfile(model, "") : info.getProfile());
            actor.setPos(initialPos);
            actor.setYRot(yaw);
            actor.setYHeadRot(yaw);
            actor.setYBodyRot(yaw);
            actor.setXRot(pitch);
            actor.setOldPosAndRot();
            prevFlags = flags;
            if ((flags & 2) != 0) swingTicks = 6;
            timeline.push(clock, initialPos, yaw, pitch, flags);
        }

        void pushFrame(Vec3 pos, float yaw, float pitch, int flags) {
            timeline.push(clock, pos, yaw, pitch, flags);
            received = clock;
        }

        void tick() {
            ScattererPhysics.EchoSample sample = timeline.advanceTick(clock);
            if (sample == null) return;

            actor.xo = actor.getX();
            actor.yo = actor.getY();
            actor.zo = actor.getZ();
            actor.xOld = actor.xo;
            actor.yOld = actor.yo;
            actor.zOld = actor.zo;
            actor.yRotO = actor.getYRot();
            actor.xRotO = actor.getXRot();
            actor.yHeadRotO = actor.yHeadRot;
            actor.yBodyRotO = actor.yBodyRot;
            actor.oAttackAnim = actor.attackAnim;

            actor.setPos(sample.pos());
            actor.setYRot(sample.yaw());
            actor.setYHeadRot(sample.yaw());
            actor.setXRot(sample.pitch());

            // 模拟原版玩家躯干跟随：移动时转向行进方向，静止时自然回正。
            double dx = sample.pos().x - actor.xo;
            double dz = sample.pos().z - actor.zo;
            double distSq = dx * dx + dz * dz;
            float targetBodyYaw = sample.yaw();
            if (distSq > 0.0025D) {
                float moveYaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0F;
                float diff = Mth.wrapDegrees(sample.yaw() - moveYaw);
                if (Math.abs(diff) > 95F) moveYaw = Mth.wrapDegrees(moveYaw + 180F);
                targetBodyYaw = moveYaw;
            }
            float bodyDiff = Mth.wrapDegrees(targetBodyYaw - actor.yBodyRot);
            actor.yBodyRot = Mth.wrapDegrees(actor.yBodyRot + bodyDiff * 0.35F);

            int flags = sample.flags();
            actor.setPose((flags & 1) != 0 ? net.minecraft.world.entity.Pose.CROUCHING : net.minecraft.world.entity.Pose.STANDING);
            actor.setSprinting((flags & 4) != 0);

            if ((flags & 2) != 0 && ((prevFlags & 2) == 0 || swingTicks <= 0)) {
                swingTicks = 6;
            }
            prevFlags = flags;
            if (swingTicks > 0) {
                actor.attackAnim = (7 - swingTicks) / 6.0F;
                swingTicks--;
            } else {
                actor.attackAnim = 0F;
            }

            actor.tickCount++;
            actor.calculateEntityAnimation(false);
        }

        Vec3 interpolatedPos(float partial) {
            return new Vec3(Mth.lerp(partial, actor.xo, actor.getX()),
                    Mth.lerp(partial, actor.yo, actor.getY()),
                    Mth.lerp(partial, actor.zo, actor.getZ()));
        }

        void render(PoseStack poses, MultiBufferSource buffers, float partial) {
            Vec3 pos = interpolatedPos(partial);
            int light = LevelRenderer.getLightColor(world, BlockPos.containing(pos.add(0, .35, 0)));
            float renderYaw = Mth.rotLerp(partial, actor.yRotO, actor.getYRot());
            Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(actor)
                    .render(actor, renderYaw, partial, poses, buffers, light);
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
