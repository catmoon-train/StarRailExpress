package org.agmas.noellesroles.client.fx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.wifi.starrailexpress.client.particle.CustomParticleHandlers;
import io.wifi.starrailexpress.client.util.ClientSkinCache;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.BatModel;
import net.minecraft.client.model.PigModel;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.roles.killer.scatterer.ScattererVisuals;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** 散相演出只画自己的几何与专用模型；不切换其他玩家共用的渲染状态。 */
public final class ScattererVoxelClientFx {
    private static final int SCATTER = 1, PILE = 5, SHADOW = 6, ANCHOR = 13, CAST = 14;
    private static final int ECHO_TIMEOUT = 10;
    private static final ResourceLocation BAT_TEXTURE = ResourceLocation.withDefaultNamespace("textures/entity/bat.png");
    private static final ResourceLocation PIG_TEXTURE = ResourceLocation.withDefaultNamespace("textures/entity/pig/pig.png");
    private static final ResourceLocation WHITE = ResourceLocation.withDefaultNamespace("textures/misc/white.png");
    private static final UV[] PLAIN = uv(0, 0, 4, 4, 4, 0, 0, 0, 4, 4, 4);
    private static final Map<Integer, Form> FORMS = new HashMap<>();
    private static final Map<Integer, Scene> ANCHORS = new HashMap<>();
    private static final Map<Integer, Echo> ECHOES = new HashMap<>();
    private static final ArrayList<Scene> SCENES = new ArrayList<>();
    private static final Body[] WIDE = body(4), SLIM = body(3);
    private static ClientLevel world;
    private static int clock, possessionStart, possessionEnd;
    private static int cameraStart = -1;
    private static float cameraReleaseFrom;
    private static int cameraRelease = -1;
    private static Bat bat;
    private static BatModel batModel;
    private static PigModel<AbstractClientPlayer> pigModel;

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
        world = level;
        FORMS.clear();
        ANCHORS.clear();
        ECHOES.clear();
        SCENES.clear();
        clock = possessionStart = possessionEnd = 0;
        cameraStart = cameraRelease = -1;
        bat = null;
    }

    private static void tick(Minecraft mc) {
        reset(mc.level);
        if (mc.level == null || mc.isPaused()) return;
        clock++;
        boolean wasDetached = cameraStart >= 0;
        if (!FORMS.isEmpty()) FORMS.entrySet().removeIf(entry -> {
            Form form = entry.getValue();
            return clock >= form.end || world.getEntity(entry.getKey()) instanceof AbstractClientPlayer player
                    && player.getUUID().equals(form.uuid) && (player.isSpectator() || !player.isAlive());
        });
        ANCHORS.values().removeIf(scene -> clock >= scene.end);
        SCENES.removeIf(scene -> clock >= scene.end);
        ECHOES.values().removeIf(echo -> clock - echo.received >= ECHO_TIMEOUT);
        if (mc.player == null || mc.player.isRemoved() || mc.player.isSpectator() || !mc.player.isAlive()) {
            possessionEnd = 0;
            if (mc.player != null) {
                FORMS.remove(mc.player.getId());
                ANCHORS.remove(mc.player.getId());
            }
        }
        if (wasDetached && (mc.player == null || form(mc.player) == null)) endCamera();
    }

    private static void play(ClientLevel level, Vec3 point, int ticks, float[] packet) {
        if (packet.length != 8) return;
        reset(level);
        int owner = (int) packet[0], packed = (int) packet[1], mode = packed & 15;
        UUID uuid = ScattererVisuals.skinId(packet);
        float yaw = ScattererVisuals.yaw(packed);
        var mc = Minecraft.getInstance();
        boolean local = mc.player != null && mc.player.getId() == owner && mc.player.getUUID().equals(uuid);
        switch (mode) {
            case 0 -> {
                FORMS.remove(owner);
                ANCHORS.remove(owner);
                SCENES.removeIf(scene -> scene.uuid.equals(uuid) && scene.mode != 3);
                if (local) endCamera();
            }
            case SCATTER, PILE, SHADOW, 9, 10, 11, CAST -> {
                Form previous = FORMS.get(owner);
                boolean continuation = previous != null && previous.uuid.equals(uuid) && (mode == previous.mode
                        || mode == SCATTER && previous.mode == CAST);
                int start = continuation ? previous.start : clock;
                int end = mode == SCATTER ? Integer.MAX_VALUE : ticks > 0 ? clock + ticks
                        : mode == CAST ? clock + 12 : mode == SHADOW ? clock + 400 : mode == PILE ? clock + 30 : Integer.MAX_VALUE;
                int expand = continuation ? previous.expand : mode == SCATTER && ticks > 0 ? Math.min(ticks, 12) : 12;
                FORMS.put(owner, new Form(mode, uuid, start, end, expand));
                if (local && (mode == SCATTER || mode == CAST || mode == SHADOW)) {
                    // 借形或坍塌仍在同一次散相里，不回到第一人称；mode 0 才归还镜头。
                    if (cameraStart < 0) cameraStart = start;
                    cameraRelease = -1;
                }
            }
            case 12 -> {
                // 玩家伪装完全由既有 Morph 渲染器接手；不复用/改写它的缓存。
                // mode 12 保留散相期间的镜头，但不拦玩家渲染；空表项由 mode 0 撤销。
                FORMS.put(owner, new Form(12, uuid, clock, ticks > 0 ? clock + ticks : Integer.MAX_VALUE, 12));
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
                int end = clock + (ticks > 0 ? ticks : mode == ANCHOR ? 400 : 20);
                Scene scene = new Scene(mode, point, uuid, skin, yaw, clock, end);
                if (mode == ANCHOR) ANCHORS.put(owner, scene);
                else SCENES.add(scene);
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

    public static boolean hideHands(AbstractClientPlayer player, float partial) {
        Form form = form(player);
        return form != null && form.mode != 12 || cameraDistance(player, partial) > 0.12F;
    }

    static int screenStage() {
        var player = Minecraft.getInstance().player;
        Form form = player == null ? null : form(player);
        return form == null ? cameraRelease >= 0 ? 1 : 0 : form.mode == SHADOW ? 2 : 1;
    }

    static float screenIntensity(float partial) {
        var player = Minecraft.getInstance().player;
        Form form = player == null ? null : form(player);
        if (form == null) return cameraDistance(player, partial) / 3.25F;
        float age = clock + partial - form.start;
        return smooth(age / Math.min(form.expand, 12)) * smooth((form.end - clock - partial) / 7);
    }

    static float possessionProgress(float partial) {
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
        if (form == null || form.mode == 12) return false;
        var mc = Minecraft.getInstance();
        if (mc.player == null || player.isInvisibleTo(mc.player) || mc.getCameraEntity() == player
                && !mc.gameRenderer.getMainCamera().isDetached()) return true;
        float age = clock + partial - form.start, yaw = Mth.rotLerp(partial, player.yBodyRotO, player.yBodyRot);
        poses.pushPose();
        try {
            poses.translate(x, y, z);
            switch (form.mode) {
                case SCATTER, CAST -> {
                    poses.mulPose(Axis.YP.rotationDegrees(-yaw));
                    drawVoxels(poses, buffers, player.getSkin(), light, age, smooth(age / form.expand), false);
                }
                case PILE -> {
                    poses.mulPose(Axis.YP.rotationDegrees(-yaw));
                    drawVoxels(poses, buffers, player.getSkin(), light, age, smooth(age / 12), true);
                }
                case SHADOW -> drawShadow(poses, buffers, player.getSkin(), yaw, player.getViewXRot(partial),
                        player.walkAnimation.position(partial) * .67F, player.walkAnimation.speed(partial),
                        player.getAttackAnim(partial), player.isCrouching(),
                        smooth(age / 6) * smooth((form.end - clock - partial) / 8), clock + partial);
                case 9 -> drawCorpse(poses, buffers, player.getSkin(), yaw, light);
                case 10, 11 -> renderAnimal(player, form.mode, poses, buffers, light, age, yaw, partial);
                default -> { }
            }
        } finally {
            poses.popPose();
        }
        return true;
    }

    private static void renderAnimal(AbstractClientPlayer player, int mode, PoseStack poses, MultiBufferSource buffers,
                                     int light, float age, float yaw, float partial) {
        poses.mulPose(Axis.YP.rotationDegrees(180 - yaw));
        if (mode == 10) poses.translate(0, .20 + Mth.sin(age * .23F) * .045, 0);
        poses.scale(-1, -1, 1);
        poses.translate(0, -1.501, 0);
        if (mode == 10) {
            if (bat == null) {
                bat = EntityType.BAT.create(world);
                if (bat == null) return;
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
    }

    private static void renderScenes(WorldRenderContext context) {
        if (world == null || world != Minecraft.getInstance().level || SCENES.isEmpty() && ANCHORS.isEmpty() && ECHOES.isEmpty()) return;
        PoseStack poses = context.matrixStack();
        MultiBufferSource buffers = context.consumers();
        if (poses == null || buffers == null) return;
        float now = clock + context.tickCounter().getGameTimeDeltaPartialTick(false);
        Vec3 camera = context.camera().getPosition();
        for (Scene scene : SCENES) renderScene(context, poses, buffers, scene, camera, now);
        for (Scene scene : ANCHORS.values()) renderScene(context, poses, buffers, scene, camera, now);
        for (Echo echo : ECHOES.values()) {
            Sample frame = echo.sample(now);
            if (!visible(context, camera, frame.point, 2)) continue;
            float fade = 1 - smooth((now - echo.received - 5) / (ECHO_TIMEOUT - 5));
            float swing = Mth.sin(Mth.PI * clamp((now - echo.swing) / 7));
            poses.pushPose();
            translate(poses, frame.point, camera);
            drawShadow(poses, buffers, profileSkin(echo.model), frame.yaw, frame.pitch,
                    frame.stride, frame.motion, swing, (echo.flags & 1) != 0, fade, now);
            poses.popPose();
        }
    }

    private static boolean visible(WorldRenderContext context, Vec3 camera, Vec3 point, double size) {
        return camera.distanceToSqr(point) < 72 * 72 && (context.frustum() == null
                || context.frustum().isVisible(new AABB(point, point).inflate(size)));
    }

    private static void renderScene(WorldRenderContext ctx, PoseStack poses, MultiBufferSource buffers,
                                    Scene scene, Vec3 camera, float now) {
        if (!visible(ctx, camera, scene.point, scene.mode == 4 ? 4 : 2)) return;
        float age = now - scene.start;
        float progress = clamp(age / (scene.end - scene.start));
        PlayerSkin skin = scene.skin == null ? profileSkin(scene.uuid) : scene.skin;
        int light = LevelRenderer.getLightColor(world, BlockPos.containing(scene.point.add(0, .1, 0)));
        poses.pushPose();
        translate(poses, scene.point, camera);
        switch (scene.mode) {
            case 2, 3, 4 -> {
                poses.mulPose(Axis.YP.rotationDegrees(-scene.yaw));
                warning(poses, buffers, skin, progress, age, scene.mode == 4);
            }
            // 留形扣仅在包指定的位置绘制；不查询玩家后续位置或姿态。
            case ANCHOR -> drawCorpse(poses, buffers, skin, scene.yaw, light);
            default -> { }
        }
        poses.popPose();
    }

    private static void translate(PoseStack poses, Vec3 point, Vec3 camera) {
        poses.translate(point.x - camera.x, point.y - camera.y, point.z - camera.z);
    }

    private static void warning(PoseStack poses, MultiBufferSource buffers, PlayerSkin skin, float progress, float age, boolean burst) {
        VertexConsumer marker = buffers.getBuffer(RenderType.entityCutout(WHITE));
        PoseStack.Pose pose = poses.last();
        // 真假预警使用同一外观；只有群攻保留明显的范围边界。
        for (int i = 0; i < (burst ? 48 : 16); i++) {
            float a = i * Mth.TWO_PI / (burst ? 48 : 16);
            float radius = burst ? 3 : .43F;
            float pulse = .9F + Mth.sin(age * .45F - a * 2) * .1F;
            shell(pose, marker, Mth.cos(a) * radius, .033F, Mth.sin(a) * radius, .033F, .026F, .033F,
                    PLAIN, color(255, .22F * pulse, .93F * pulse, .85F * pulse), 0xF000F0);
        }
        VertexConsumer out = buffers.getBuffer(RenderType.entityCutout(skin.texture()));
        Body[] body = parts(skin);
        for (int i = 4; i < 6; i++) {
            Body foot = body[i];
            shell(pose, out, foot.x / 16F, .065F, .02F, .12F, .065F, .14F, foot.whole,
                    0xFFFFFFFF, 0xF000F0);
        }
        if (progress > .42F) {
            float assemble = smooth((progress - .42F) / .58F);
            poses.translate(0, (1 - assemble) * -.23F, 0);
            poses.scale(.72F + .28F * assemble, .28F + .72F * assemble, .72F + .28F * assemble);
            drawVoxels(poses, buffers, skin, 0xF000F0, age, 1 - assemble, false);
        }
    }

    private static void drawCorpse(PoseStack poses, MultiBufferSource buffers, PlayerSkin skin, float yaw, int light) {
        poses.mulPose(Axis.YP.rotationDegrees(-yaw));
        poses.translate(0, .28, .85);
        poses.mulPose(Axis.XP.rotationDegrees(-90));
        drawBody(poses, buffers.getBuffer(RenderType.entityCutout(skin.texture())), skin, light,
                0xFFFFFFFF, 0, 0, 0, 0, false);
    }

    private static void drawShadow(PoseStack poses, MultiBufferSource buffers, PlayerSkin skin, float yaw, float pitch,
                                   float stride, float motion, float swing, boolean sneak, float fade, float now) {
        if (fade <= .01F) return;
        poses.mulPose(Axis.YP.rotationDegrees(-yaw));
        poses.translate(Mth.sin(now * .11F) * .016F, 0, 0);
        int ink = color(Math.round(fade * 235), .12F, .105F, .17F);
        drawBody(poses, buffers.getBuffer(RenderType.entityTranslucentCull(skin.texture())), skin, 0xF000F0, ink,
                pitch, stride, motion, swing, sneak);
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
                                    float age, float spread, boolean pile) {
        VertexConsumer out = buffers.getBuffer(RenderType.entityCutout(skin.texture()));
        for (Body part : parts(skin)) {
            for (Voxel v : part.voxels) {
                float angle = v.seed * .431F + age * (.025F + (v.seed % 7) * .005F);
                float radius = spread * (.15F + (v.seed % 11) * .041F);
                float x = v.x + Mth.cos(angle) * radius, z = v.z + Mth.sin(angle) * radius;
                float drop = pile ? smooth(age / 10) : 0;
                float y = Mth.lerp(drop, v.y, .04F + (v.seed % 5) * .047F) +
                        Mth.sin(angle * 2 + v.seed) * spread * (pile ? .03F : .15F);
                float squeeze = 1 - .39F * spread;
                poses.pushPose();
                poses.translate(x, y, z);
                poses.mulPose(Axis.YP.rotationDegrees(spread * (v.seed % 65 - 32) + spread * Mth.sin(angle) * 35));
                poses.mulPose(Axis.XP.rotationDegrees(spread * Mth.cos(angle) * 37));
                shell(poses.last(), out, 0, 0, 0, v.hx * squeeze, v.hy * squeeze, v.hz * squeeze, v.uv,
                        0xFFFFFFFF, light);
                poses.popPose();
            }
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

    private static int color(int alpha, float r, float g, float b) {
        return alpha << 24 | Math.round(r * 255) << 16 | Math.round(g * 255) << 8 | Math.round(b * 255);
    }

    static float clamp(float x) { return Mth.clamp(x, 0, 1); }
    static float smooth(float x) { x = clamp(x); return x * x * (3 - 2 * x); }

    private record Form(int mode, UUID uuid, int start, int end, int expand) { }
    private record Scene(int mode, Vec3 point, UUID uuid, PlayerSkin skin, float yaw, int start, int end) { }
    private record Sample(Vec3 point, float yaw, float pitch, float stride, float motion) { }
    private static final class Echo {
        final UUID model;
        Sample from, to;
        int received = clock, swing = -100, flags;
        Echo(UUID model, Sample initial, int flags) {
            this.model = model;
            this.from = this.to = initial;
            this.flags = flags;
            if ((flags & 2) != 0) swing = clock;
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
        Body(float x, float y, int w, int h, int d, int u, int v, int ou, int ov, int limb) {
            this.x = x; this.y = y; this.w = w; this.h = h; this.d = d; this.limb = limb;
            whole = uv(u, v, w, h, d, 0, 0, 0, w, h, d);
            outer = uv(u + ou, v + ov, w, h, d, 0, 0, 0, w, h, d);
            int step = limb == 0 ? 2 : 3;
            for (int ix = 0; ix < w; ix += step) for (int iy = 0; iy < h; iy += step) for (int iz = 0; iz < d; iz += step) {
                int sx = Math.min(step, w - ix), sy = Math.min(step, h - iy), sz = Math.min(step, d - iz);
                int seed = (limb * 317 + ix * 17 + iy * 61 + iz * 41) % 181;
                voxels.add(new Voxel((x - w / 2F + ix + sx / 2F) / 16F, (y - h / 2F + iy + sy / 2F) / 16F,
                        (-d / 2F + iz + sz / 2F) / 16F, sx / 32F, sy / 32F, sz / 32F,
                        uv(u, v, w, h, d, ix, iy, iz, sx, sy, sz), seed));
            }
        }
    }
}
