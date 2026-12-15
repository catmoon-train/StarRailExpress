package org.agmas.noellesroles.game.modes.breach.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.agmas.noellesroles.game.modes.breach.BreachNet.Phase;

/** 悬浮棱芯只在客户端绘制，不向地图写入方块。 */
final class CoreRenderer {
    static net.minecraft.nbt.CompoundTag observer;

    private static void renderWave(PoseStack pose, MultiBufferSource out, int time) {
        float r = (float)org.agmas.noellesroles.game.modes.breach.BreachNet.waveRadius(time);
        if (r <= 0) return;
        var vertices = out.getBuffer(net.minecraft.client.renderer.RenderType.debugQuads());
        for (int j = -12; j < 12; j++) {
            int alpha = j == 0 || j == -1 ? 185 : 70;
            for (int i = 0; i < 48; i++) {
                for (int k = 0; k < 4; k++) {
                    double yaw = (i + (k >= 2 ? 1 : 0)) * Math.PI / 24;
                    double pitch = (j + (k == 1 || k == 2 ? 1 : 0)) * Math.PI / 24;
                    float ring = r * (float)Math.cos(pitch);
                    vertices.addVertex(pose.last(),ring*(float)Math.cos(yaw),r*(float)Math.sin(pitch),ring*(float)Math.sin(yaw))
                            .setColor(255, 90 + (j+12)*4, 170, alpha);
                }
            }
        }
    }

    static void render(WorldRenderContext ctx) {
        var tag = BreachClient.state;
        if (tag == null) tag = observer;
        if (tag == null || !tag.contains("x")) return;
        Phase phase = Phase.values()[tag.getInt("phase")];
        if (phase == Phase.END) return;
        var pose = ctx.matrixStack();
        var out = ctx.consumers();
        if (pose == null || out == null) return;
        var eye = ctx.camera().getPosition();
        boolean armed = phase == Phase.ARMED;
        float angle = (System.currentTimeMillis() % 4000) * .09f;
        pose.pushPose();
        pose.translate(tag.getDouble("x") - eye.x, tag.getDouble("y") - eye.y, tag.getDouble("z") - eye.z);
        if (phase == Phase.WAVE) {
            renderWave(pose, out, tag.getInt("time"));
            pose.popPose();
            return;
        }
        pose.mulPose(Axis.YP.rotationDegrees(45));
        cube(pose, out, Blocks.POLISHED_BLACKSTONE, 0, .05, .52f, .1f);
        cube(pose, out, armed ? Blocks.REDSTONE_BLOCK : Blocks.SEA_LANTERN, 0, .12, .4f, .04f);
        for (int i = 0; i < 4; i++) {
            pose.mulPose(Axis.YP.rotationDegrees(90));
            cube(pose, out, Blocks.DEEPSLATE_TILES, .215, .26, .085f, .38f);
            cube(pose, out, Blocks.SEA_LANTERN, .215, .47, .075f, .04f);
        }
        pose.translate(0, .36 + .045 * Math.sin(Math.toRadians(angle * 3)), 0);
        pose.mulPose(Axis.YP.rotationDegrees(angle));
        pose.mulPose(Axis.ZP.rotationDegrees(45));
        cube(pose, out, armed ? Blocks.SHROOMLIGHT : Blocks.DIAMOND_BLOCK, 0, 0, .21f, .21f);
        pose.popPose();
    }
    private static void cube(PoseStack pose, MultiBufferSource out, Block block, double x, double y, float w, float h) {
        pose.pushPose();
        pose.translate(x - w / 2, y - h / 2, -w / 2);
        pose.scale(w, h, w);
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(block.defaultBlockState(), pose, out,
                LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }
}
