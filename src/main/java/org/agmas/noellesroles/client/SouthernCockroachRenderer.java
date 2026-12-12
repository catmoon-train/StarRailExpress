package org.agmas.noellesroles.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.api.visual.SouthernCockroachVisualState;

/** 世界与附着目标的镜头共用同一个趴伏模型。 */
public final class SouthernCockroachRenderer {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("noellesroles",
            "textures/entity/southern_cockroach.png");
    private static final SouthernCockroachModel MODEL = new SouthernCockroachModel();

    private SouthernCockroachRenderer() {}

    private static int previousInput;

    public static void registerControls() {
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(client -> {
            var player = client.player;
            if (player == null || !SouthernCockroachVisualState.wearsCostume(player)) {
                previousInput = 0;
                return;
            }
            var data = org.agmas.noellesroles.game.roles.neutral.cockroach.CockroachRole.data(player);
            if (data == null || !data.crawling()) {
                previousInput = 0;
                return;
            }
            var keys = client.options;
            int side = (keys.keyRight.isDown() ? 1 : 0) - (keys.keyLeft.isDown() ? 1 : 0);
            int vertical = (keys.keyUp.isDown() ? 1 : 0) - (keys.keyDown.isDown() ? 1 : 0);
            if (client.screen != null) side = vertical = 0;
            int input = side * 3 + vertical;
            if (input == previousInput) return;
            previousInput = input;
            net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(
                    new org.agmas.noellesroles.game.roles.neutral.cockroach.CockroachInput((byte) side, (byte) vertical));
        });
    }

    public static boolean replace(AbstractClientPlayer player, float yaw, float partial, PoseStack poses,
            MultiBufferSource buffers, int light) {
        if (!SouthernCockroachVisualState.wearsCostume(player) || player.isInvisible() || player.isSpectator()) return false;
        poses.pushPose();
        poses.mulPose(Axis.YP.rotationDegrees(180 - Mth.rotLerp(partial, player.yBodyRotO, player.yBodyRot)));
        poses.scale(-1, -1, 1);
        float size = player.getScale();
        poses.scale(size, size, size);
        draw(player, poses, buffers, partial, light);
        poses.popPose();
        return true;
    }

    public static void drawFirstPerson(AbstractClientPlayer player, PoseStack poses, MultiBufferSource buffers,
            float partial, int light) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getCameraEntity() != player || !mc.options.getCameraType().isFirstPerson()
                || !SouthernCockroachVisualState.seesAttachedCostume(player)) return;
        poses.pushPose();
        poses.translate(0.20, -0.20, -0.90);
        poses.mulPose(Axis.ZP.rotationDegrees(-18));
        poses.mulPose(Axis.XP.rotationDegrees(60));
        poses.scale(-0.45F, -0.45F, 0.45F);
        draw(player, poses, buffers, partial, light);
        poses.popPose();
    }

    private static void draw(AbstractClientPlayer player, PoseStack poses, MultiBufferSource buffers,
            float partial, int light) {
        MODEL.setupAnim(player, 0, 0, player.tickCount + partial, 0, 0);
        MODEL.renderToBuffer(poses, buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE)),
                light, OverlayTexture.NO_OVERLAY, -1);
    }
}
