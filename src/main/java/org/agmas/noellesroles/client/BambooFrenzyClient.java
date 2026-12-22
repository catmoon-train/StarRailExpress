package org.agmas.noellesroles.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.wifi.starrailexpress.client.particle.CustomParticleHandlers;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.client.renderer.BambooPoleGeometry;
import org.agmas.noellesroles.game.roles.killer.nature_spirit.BambooFrenzy;
import org.agmas.noellesroles.game.roles.killer.nature_spirit.BambooStrike;

import java.util.ArrayList;
import java.util.List;

/** 分身只画皮肤，不复制实体、碰撞箱、武器或本体的方块伪装。 */
final class BambooFrenzyClient {
    private record Shot(BambooStrike line, long born, int owner, int face) {}
    private static final List<Shot> SHOTS = new ArrayList<>();
    private static ClientLevel world;
    private static EntityModelSet models;
    private static PlayerModel<AbstractClientPlayer> wide, slim;

    static void register() {
        CustomParticleHandlers.register(BambooFrenzy.FX, (level, start, duration, params) -> {
            if (params.length != 5) return;
            if (world != level) SHOTS.clear();
            world = level;
            Vec3 end = start.add(params[0], params[1], params[2]);
            int face = (int) params[4];
            SHOTS.add(new Shot(new BambooStrike(start, end), level.getGameTime(), (int) params[3], face));
            level.addParticle(ParticleTypes.HAPPY_VILLAGER, start.x, start.y, start.z, 0, 0, 0);
            if (face >= 0) {
                level.playLocalSound(start.x, start.y, start.z, SoundEvents.ALLAY_AMBIENT_WITHOUT_ITEM,
                        SoundSource.PLAYERS, 0.25f, 0.65f + level.random.nextFloat() * 0.35f, false);
                level.playLocalSound(start.x, start.y, start.z, SoundEvents.AZALEA_LEAVES_BREAK,
                        SoundSource.PLAYERS, 0.38f, 0.85f, false);
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (world == null) return;
            if (client.level != world) SHOTS.clear();
            SHOTS.removeIf(shot -> {
                long age = world.getGameTime() - shot.born();
                if (age == BambooStrike.WARNING && shot.face() >= 0) {
                    Vec3 p = shot.line().start();
                    world.playLocalSound(p.x, p.y, p.z, SoundEvents.BAMBOO_WOOD_BREAK,
                            SoundSource.PLAYERS, 0.55f, 1.1f + world.random.nextFloat() * 0.4f, false);
                }
                return age < 0 || age >= BambooStrike.LIFETIME;
            });
            if (SHOTS.isEmpty()) world = null;
        });
        WorldRenderEvents.AFTER_ENTITIES.register(BambooFrenzyClient::render);
    }

    private static void render(WorldRenderContext context) {
        if (world == null || world != context.world()) return;
        PoseStack pose = context.matrixStack();
        MultiBufferSource buffers = context.consumers();
        if (pose == null || buffers == null) return;
        Vec3 camera = context.camera().getPosition();
        float partial = context.tickCounter().getGameTimeDeltaPartialTick(false);
        for (Shot shot : SHOTS) {
            Vec3 start = shot.line().start();
            if (camera.distanceToSqr(start) > 48 * 48) continue;
            float age = world.getGameTime() - shot.born() + partial;
            pose.pushPose();
            pose.translate(start.x - camera.x, start.y - camera.y, start.z - camera.z);
            if (shot.face() >= 0 && age < 18 && world.getEntity(shot.owner()) instanceof AbstractClientPlayer owner) {
                renderEcho(pose, buffers, owner, Direction.from3DDataValue(shot.face()), age);
            }
            Vec3 travel = shot.line().tip(age).subtract(start);
            if (travel.lengthSqr() > 0.001) {
                BambooPoleGeometry.orient(pose, travel);
                BambooPoleGeometry.render(pose, buffers, LightTexture.FULL_BRIGHT, 0, (float) travel.length(), 0.09f, 0.38f);
            }
            pose.popPose();
        }
    }

    private static void renderEcho(PoseStack pose, MultiBufferSource buffers, AbstractClientPlayer owner,
            Direction normal, float age) {
        var set = Minecraft.getInstance().getEntityModels();
        if (models != set) {
            models = set;
            wide = new PlayerModel<>(set.bakeLayer(ModelLayers.PLAYER), false);
            slim = new PlayerModel<>(set.bakeLayer(ModelLayers.PLAYER_SLIM), true);
        }
        PlayerSkin skin = owner.getSkin();
        var model = skin.model() == PlayerSkin.Model.SLIM ? slim : wide;
        float fade = Mth.clamp(Math.min(age / 4, (18 - age) / 8), 0, 1);
        pose.pushPose();
        // 局部 +Z 指向房间内，分身从表面浮出，竹枪刺出后隐去。
        if (normal.getAxis().isVertical()) pose.mulPose(Axis.XP.rotationDegrees(-90 * normal.getStepY()));
        else pose.mulPose(Axis.YP.rotationDegrees(-normal.toYRot()));
        pose.translate(0, 0.28, 0.09 + fade * 0.08);
        pose.scale(0.72f, -0.72f, -0.3f);
        model.setupAnim(owner, 0, 0, age, 0, 0);
        model.rightArm.xRot = model.leftArm.xRot = -1.1f - fade * 0.5f;
        model.rightSleeve.copyFrom(model.rightArm);
        model.leftSleeve.copyFrom(model.leftArm);
        model.renderToBuffer(pose, buffers.getBuffer(RenderType.entityTranslucent(skin.texture())),
                LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, ((int) (185 * fade) << 24) | 0x86ffac);
        pose.popPose();
    }
}
