package org.agmas.noellesroles.game.modes.breach.client;

import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.AABB;
import org.agmas.noellesroles.game.modes.breach.BreachDevices;
import org.agmas.noellesroles.game.modes.breach.SkillStock.Skill;
import org.agmas.noellesroles.game.modes.breach.SkillTarget;

/** 用场景深度裁剪落点，不显示掩体后的玩家。 */
final class SkillPreview {
    static boolean invalid;
    static void render(WorldRenderContext ctx) {
        invalid = false;
        if (!BreachClient.active() || !BreachClient.state.contains("prepareToken")) return;
        var mc = Minecraft.getInstance();
        var pose = ctx.matrixStack();
        if (mc.player == null || mc.screen != null || mc.options.hideGui || pose == null || ctx.consumers() == null) return;
        Skill skill = BreachClient.prepared(mc.player.getUUID());
        if (skill == null || skill.prepareTicks() == 0) return;
        SkillTarget target = SkillTarget.trace(mc.player, skill);
        invalid = target == null;
        if (target == null) return;
        var lines = ctx.consumers().getBuffer(RenderType.lines());
        var pos = target.a().subtract(ctx.camera().getPosition());
        pose.pushPose();
        pose.translate(pos.x, pos.y, pos.z);
        if (skill == Skill.FORTIFY) {
            for (var cell : target.cells()) {
                LevelRenderer.renderLineBox(pose, lines, new AABB(cell).move(target.a().scale(-1)).deflate(.015), .3f, 1f, .8f, .8f);
            }
        } else if (skill == Skill.THREAD || skill == Skill.TRAP) {
            var d = target.b().subtract(target.a());
            pose.mulPose(Axis.YP.rotation((float)-Math.atan2(d.z, d.x)));
            double height = skill == Skill.THREAD ? BreachDevices.BARRIER_HEIGHT : .045;
            LevelRenderer.renderLineBox(pose, lines, new AABB(0,-.03,-.035,d.length(),height,.035), 1f,.54f,.8f,1f);
        } else {
            LevelRenderer.renderLineBox(pose, lines, new AABB(-.16,-.04,-.16,.16,.25,.16), .4f,1f,.82f,1f);
            double r = skill.radius(), length = r * .065;
            var dash = new AABB(-length,0,r-.012,length,.035,r+.012);
            for (int i = 0; i < 36; i++) {
                LevelRenderer.renderLineBox(pose, lines, dash, .43f,.88f,1,.85f);
                pose.mulPose(Axis.YP.rotationDegrees(10));
            }
        }
        pose.popPose();
    }
}
