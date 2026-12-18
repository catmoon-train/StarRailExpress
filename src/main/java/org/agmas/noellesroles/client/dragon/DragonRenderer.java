package org.agmas.noellesroles.client.dragon;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.game.dragon.DragonData;

/** 只读取同步状态和实体位移，不改变玩家、乘客或相机的实际坐标。 */
public final class DragonRenderer {
    private static final RenderType SKIN = RenderType.entityCutout(ResourceLocation.fromNamespaceAndPath(
            "noellesroles", "textures/entity/dragon/cinder.png"));
    private static final Map<AbstractClientPlayer, Flight> FLIGHTS = new WeakHashMap<>();

    private DragonRenderer() {}

    public static boolean replace(AbstractClientPlayer player, double x, double y, double z, float partial,
                                  PoseStack poses, MultiBufferSource buffers, int light) {
        if (DragonData.isSmoke(player)) {
            FLIGHTS.remove(player);
            return true;
        }
        Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        Entity eye = camera.getEntity();
        // 龙本人的眼睛和乘客腿部重叠，仅在本人的第一人称略去这名真实乘客。
        if (!camera.isDetached() && eye instanceof Player mount && player.getVehicle() == mount
                && DragonData.isDragon(mount) && DragonData.isFlying(mount)) return true;
        if (!DragonData.isDragon(player) || !DragonData.isFlying(player)) {
            if (!FLIGHTS.isEmpty()) FLIGHTS.remove(player);
            return false;
        }
        if ((!camera.isDetached() && eye == player) || player.isInvisible()) return true;
        boolean rider = !camera.isDetached() && eye != null && eye.getVehicle() == player;
        Flight flight = FLIGHTS.computeIfAbsent(player, key -> new Flight());
        flight.update(player, partial);
        poses.pushPose();
        poses.translate(x, y + 1.4, z);
        poses.mulPose(Axis.YP.rotationDegrees(180 - flight.yaw));
        // 以鞍面中心为支点，侧倾和俯仰不会把背上的乘客甩离鞍座。
        poses.mulPose(Axis.ZP.rotationDegrees(-flight.turn * (rider ? 8 : 29)));
        poses.mulPose(Axis.XP.rotationDegrees(flight.pitch * (rider ? 0.22f : 1)));
        poses.scale(1 / 16f, 1 / 16f, 1 / 16f);
        new DragonModel(poses, buffers.getBuffer(SKIN), light, flight, rider).draw();
        poses.popPose();
        return true;
    }

    /** 按游戏时间积分翼相位；同一帧的多次渲染不重复推进，换速不跳相。 */
    static final class Flight {
        private float last = -1;
        float yaw, turn, pitch, look, speed, thrust, jaw, phase, spread;

        void update(AbstractClientPlayer player, float partial) {
            float now = player.tickCount + partial;
            float dt = now - last;
            float heading = Mth.rotLerp(partial, player.yRotO, player.getYRot());
            float opening = Mth.clamp(DragonData.jaw(player), 0, 1);
            if (last < 0 || dt < 0 || dt > 8) {
                yaw = heading;
                jaw = opening;
                phase = -1.3f;
                spread = last < 0 ? 0 : 1;
                turn = pitch = speed = thrust = 0;
                dt = 0;
            }
            last = now;
            // 远端玩家的速度包并非逐帧更新，使用客户端实际走过的距离。
            double dx = player.getX() - player.xo, dz = player.getZ() - player.zo;
            double dy = player.getY() - player.yo;
            float horizontal = (float) Math.sqrt(dx * dx + dz * dz);
            float target = Mth.clamp((float) Math.sqrt(horizontal * horizontal + dy * dy) / 0.95f, 0, 1);
            float ease = 1 - (float) Math.exp(-dt * 0.35);
            float error = Mth.wrapDegrees(heading - yaw);
            yaw += error * ease;
            turn = Mth.lerp(ease, turn, Mth.clamp(error / 32, -1, 1));
            thrust = Mth.lerp(ease, thrust, Mth.clamp((target - speed) * 3, 0, 1));
            speed = Mth.lerp(ease, speed, target);
            float climb = (float) Math.atan2(dy, horizontal + 0.2) * 30;
            pitch = Mth.lerp(ease, pitch, Mth.clamp(climb, -24, 24) - thrust * 6);
            look = Mth.clamp(-Mth.lerp(partial, player.xRotO, player.getXRot()) - pitch, -36, 36);
            jaw = Mth.lerp(1 - (float) Math.exp(-dt * 1.6), jaw, opening);
            spread = Math.min(1, spread + dt / 10);
            phase += dt * (0.32f - 0.12f * speed + 0.33f * thrust);
        }
    }
}
