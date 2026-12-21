package org.agmas.noellesroles.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.api.visual.SouthernCockroachVisualState;

/** 世界与突脸镜头共用施术玩家的皮肤和职业套装，不调用玩家的额外装扮层。 */
public final class SouthernCockroachRenderer {
    private static final SouthernCockroachModel WIDE = new SouthernCockroachModel(false);
    private static final SouthernCockroachModel SLIM = new SouthernCockroachModel(true);

    private SouthernCockroachRenderer() {}

    /** 相机、方块射线和准星距离校验必须使用同一高度。 */
    public static Vec3 firstPersonEye(Entity entity, Vec3 eye) {
        Minecraft mc = Minecraft.getInstance();
        if (entity == mc.player && mc.player != null && mc.options.getCameraType().isFirstPerson()
                && SouthernCockroachVisualState.wearsCostume(mc.player)) {
            return eye.add(0.0D, 0.35D, 0.0D);
        }
        return eye;
    }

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
        Minecraft mc = Minecraft.getInstance();
        // 宿主第一人称仅使用镜头内的模型，避免真实乘客穿过相机或绕过关闭突脸选项。
        if (player.isPassenger() && player.getVehicle() == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson()
                && player.getVehicle() instanceof AbstractClientPlayer host
                && SouthernCockroachVisualState.seesAttachedCostume(host)) return true;
        poses.pushPose();
        poses.mulPose(Axis.YP.rotationDegrees(180 - Mth.rotLerp(partial, player.yBodyRotO, player.yBodyRot)));
        poses.scale(-1, -1, 1);
        float size = player.getScale();
        poses.scale(size, size, size);
        float flight = player.isFallFlying() ? Mth.clamp((player.getFallFlyingTicks() + partial) / 3F, 0F, 1F) : 0F;
        poses.translate(0, -1, 0);
        if (flight > 0) poses.mulPose(Axis.XP.rotationDegrees(flight * (80 + player.getViewXRot(partial))));
        poses.translate(0, -0.5, 0);
        draw(player, poses, buffers, partial, light, flight, false);
        poses.popPose();
        return true;
    }

    public static void drawFirstPerson(AbstractClientPlayer player, PoseStack poses, MultiBufferSource buffers,
            float partial, int light) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getCameraEntity() != player || !mc.options.getCameraType().isFirstPerson()
                || !SouthernCockroachVisualState.seesAttachedCostume(player)) return;
        // 客户端配置「关闭蟑螂突脸」：开启后被突脸时不再绘制蟑螂模型。
        if (io.wifi.starrailexpress.SREClientConfig.instance().disableCockroachPounceFace) return;
        for (Entity passenger : player.getPassengers()) {
            if (!(passenger instanceof AbstractClientPlayer attacker) || attacker.isSpectator()
                    || attacker.isInvisible() || !SouthernCockroachVisualState.wearsCostume(attacker)) continue;
            poses.pushPose();
            poses.translate(0.09, 0.07 + 0.015 * Mth.sin((attacker.tickCount + partial) * 0.22F), -0.94);
            poses.mulPose(Axis.ZP.rotationDegrees(-12));
            poses.mulPose(Axis.YP.rotationDegrees(180));
            poses.scale(-0.40F, -0.40F, 0.40F);
            draw(attacker, poses, buffers, partial, light, 0, true);
            poses.popPose();
            break;
        }
    }

    private static void draw(AbstractClientPlayer player, PoseStack poses, MultiBufferSource buffers,
            float partial, int light, float flight, boolean closeUp) {
        PlayerSkin skin = player.getSkin();
        SouthernCockroachModel model = skin.model() == PlayerSkin.Model.SLIM ? SLIM : WIDE;
        model.draw(player, skin, poses, buffers, partial, light, flight, closeUp);
    }
}
