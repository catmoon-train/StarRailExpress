package org.agmas.noellesroles.game.roles.shinjuku.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.game.roles.shinjuku.ShinjukuNet.Actor;

/** 只替换当前世界、当前决斗的两个实体；不修改玩家皮肤、原版骨骼或相机。 */
public final class ShinjukuActors {
    private static RenderType gojo, sukuna;
    private static final Clock BLUE = new Clock(), RED = new Clock();

    /** 非动作事件每两刻同步一次。填平包间空刻，避免 partial 每刻归零导致回摆。 */
    private static final class Clock {
        int id, kind = -1, age, tick;
        float sample;

        float interpolate(Actor actor, int now, float partial) {
            if (id != actor.id() || kind != actor.pose() || age > actor.age() || now < tick || now - tick > 4) {
                id = actor.id();
                kind = actor.pose();
                sample = age = actor.age();
                tick = now;
            } else if (age != actor.age()) {
                age = actor.age();
                tick = now;
            }
            return sample = Math.max(sample, age + Math.min(2, now - tick + partial));
        }
    }

    private static ShinjukuActorPose sample(Actor actor, AbstractClientPlayer player, float partial) {
        float age = (actor.sukuna() ? RED : BLUE).interpolate(actor, player.tickCount, partial);
        return new ShinjukuActorPose(actor, age, player.tickCount + partial, player.walkAnimation.speed(partial),
                player.walkAnimation.position(partial), player.isCrouching());
    }

    private ShinjukuActors() {}

    public static void register() {
        gojo = layer("gojo");
        sukuna = layer("sukuna");
    }

    private static RenderType layer(String name) {
        return RenderType.entityCutout(ResourceLocation.fromNamespaceAndPath("noellesroles",
                "textures/shinjuku/actor/" + name + ".png"));
    }

    private static Actor active(AbstractClientPlayer player) {
        if (gojo == null) return null;
        Actor actor = ShinjukuClient.actor(player.getId());
        if (actor == null || actor.id() != player.getId() || player.isSpectator()) return null;
        var level = Minecraft.getInstance().level;
        return level != null && level == player.level() && level.getEntity(actor.id()) == player ? actor : null;
    }

    public static boolean body(AbstractClientPlayer player, float partial, PoseStack poses,
                               MultiBufferSource buffers, int light) {
        Actor actor = active(player);
        if (actor == null) return false;
        ShinjukuActorPose pose = sample(actor, player, partial);
        float body = Mth.rotLerp(partial, player.yBodyRotO, player.yBodyRot);
        float head = Mth.rotLerp(partial, player.yHeadRotO, player.yHeadRot);
        float turn = Mth.clamp(Mth.wrapDegrees(head - body), -62, 62);
        // 出招时肩线朝准星转动；平时保留走路时的头身角差。
        float aim = actor.pose() == 0 || actor.pose() == 21 ? 0 : .82f;
        boolean staged = ShinjukuClient.state().opening() || ShinjukuClient.state().finishing();
        if (staged) {
            body = actor.sukuna() ? -90 : 90;
            turn = 0;
        }
        // 放大只作用于世界模型。第一人称手臂沿用独立的近裁面构图，碰撞箱不变。
        float scale = player.getScale() * 1.2f / 16;
        poses.pushPose();
        poses.mulPose(Axis.YP.rotationDegrees(180 - body - turn * aim));
        poses.scale(scale, scale, scale);
        if (player.isCrouching() && !staged) poses.translate(0, 2, 0);
        new ShinjukuActorModel(poses, buffers.getBuffer(actor.sukuna() ? sukuna : gojo), light, pose)
                .body(turn * (1 - aim), staged ? 0 : player.getViewXRot(partial));
        poses.popPose();
        return true;
    }

    public static boolean hands(AbstractClientPlayer player, float partial, PoseStack poses,
                                MultiBufferSource buffers, int light) {
        Actor actor = active(player);
        if (actor == null || player != Minecraft.getInstance().getCameraEntity()) return false;
        ShinjukuActorPose pose = sample(actor, player, partial);
        poses.pushPose();
        poses.scale(1 / 16f, 1 / 16f, 1 / 16f);
        new ShinjukuActorModel(poses, buffers.getBuffer(actor.sukuna() ? sukuna : gojo), light, pose).hands();
        poses.popPose();
        return true;
    }
}
