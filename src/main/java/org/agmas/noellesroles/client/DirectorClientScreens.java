package org.agmas.noellesroles.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.github.mortuusars.exposure.world.entity.CameraStandEntity;
import io.wifi.starrailexpress.client.SREClient;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.roles.neutral.director.DirectorScreenGeometry;
import org.agmas.noellesroles.game.roles.neutral.director.DirectorScreenManager;
import org.agmas.noellesroles.game.roles.neutral.director.SreDirectorCameraStand;
import org.agmas.noellesroles.packet.DirectorScreensSyncS2CPacket;
import org.agmas.noellesroles.role.ModRoles;

import java.util.Collections;
import java.util.List;

/**
 * 导演银幕客户端状态：相机架可见性控制、3D 银幕边框渲染与 5 秒胶片边框特效计时。
 */
public final class DirectorClientScreens {

    public static final int FILM_BORDER_TRIGGER_TICKS = 5 * 20;
    private static final int FADE_IN_TICKS = 15;
    private static final int FADE_OUT_TICKS = 20;

    private static List<DirectorScreensSyncS2CPacket.Entry> screens = List.of();
    private static int insideTicks = 0;
    private static int fadeTicks = 0;

    private DirectorClientScreens() {
    }

    public static void update(DirectorScreensSyncS2CPacket packet) {
        List<DirectorScreensSyncS2CPacket.Entry> list = packet == null || packet.screens() == null
                ? List.of()
                : List.copyOf(packet.screens());
        screens = list;
        DirectorScreenManager.applyClientSyncCache(list);
    }

    public static void clear() {
        screens = List.of();
        insideTicks = 0;
        fadeTicks = 0;
        DirectorScreenGeometry.clearClientStandStates();
    }

    public static List<DirectorScreensSyncS2CPacket.Entry> getScreens() {
        return Collections.unmodifiableList(screens);
    }

    public static boolean shouldRenderCameraStand(CameraStandEntity stand) {
        if (stand == null) {
            return true;
        }
        int id = stand.getId();
        boolean isDirectorStand = ((SreDirectorCameraStand) stand).sre$isDirectorCameraStand()
                || DirectorScreenGeometry.isClientDirectorStand(id);
        if (!isDirectorStand) {
            var name = stand.getCustomName();
            if (name != null && DirectorScreenManager.STAND_TAG.equals(name.getString())) {
                isDirectorStand = true;
            }
        }
        if (!isDirectorStand) {
            return true;
        }
        if (DirectorScreenGeometry.isClientStandRevealed(id)) {
            return true;
        }
        return isLocalPlayerDirector();
    }

    private static boolean isLocalPlayerDirector() {
        return SREClient.gameComponent != null
                && Minecraft.getInstance().player != null
                && SREClient.isRole(ModRoles.DIRECTOR);
    }

    public static void clientTick(Minecraft client) {
        if (client == null || client.level == null || client.player == null
                || SREClient.gameComponent == null || !SREClient.gameComponent.isRunning()
                || !SREClient.isPlayerAliveAndInSurvival()) {
            insideTicks = 0;
            if (fadeTicks > 0) {
                fadeTicks = Math.max(0, fadeTicks - 2);
            }
            return;
        }

        if (screens.isEmpty()) {
            insideTicks = 0;
            if (fadeTicks > 0) {
                fadeTicks--;
            }
            return;
        }

        Vec3 pos = client.player.position();
        boolean insideAny = false;
        for (DirectorScreensSyncS2CPacket.Entry entry : screens) {
            if (DirectorScreenGeometry.contains(entry.ox(), entry.oy(), entry.oz(), entry.yaw(),
                    pos.x, pos.y, pos.z)) {
                insideAny = true;
                break;
            }
        }

        if (insideAny) {
            insideTicks = Math.min(FILM_BORDER_TRIGGER_TICKS + FADE_IN_TICKS, insideTicks + 1);
            if (insideTicks >= FILM_BORDER_TRIGGER_TICKS) {
                fadeTicks = Math.min(FADE_IN_TICKS, fadeTicks + 1);
            }
        } else {
            insideTicks = 0;
            if (fadeTicks > 0) {
                fadeTicks--;
            }
        }
    }

    public static float getFilmBorderAlpha(float partialTick) {
        if (fadeTicks <= 0) {
            return 0.0F;
        }
        float smooth = insideTicks >= FILM_BORDER_TRIGGER_TICKS
                ? Math.min(FADE_IN_TICKS, fadeTicks + partialTick) / (float) FADE_IN_TICKS
                : Math.max(0.0F, fadeTicks - partialTick) / (float) FADE_OUT_TICKS;
        return Mth.clamp(smooth, 0.0F, 1.0F) * 0.92F;
    }

    /** 仅对导演渲染所有银幕的 20×3×8 生效区域边框。 */
    public static void renderWorld(WorldRenderContext context) {
        if (screens.isEmpty() || !isLocalPlayerDirector() || !SREClient.isPlayerAliveAndInSurvival()) {
            return;
        }
        if (context.consumers() == null) {
            return;
        }
        PoseStack poseStack = context.matrixStack();
        if (poseStack == null) {
            return;
        }
        Vec3 cam = context.camera().getPosition();
        VertexConsumer consumer = context.consumers().getBuffer(RenderType.lines());
        AABB localBox = new AABB(
                -DirectorScreenGeometry.HALF_WIDTH, 0.0D, 0.0D,
                DirectorScreenGeometry.HALF_WIDTH, DirectorScreenGeometry.HEIGHT, DirectorScreenGeometry.LENGTH);

        for (DirectorScreensSyncS2CPacket.Entry entry : screens) {
            poseStack.pushPose();
            poseStack.translate(entry.ox() - cam.x, entry.oy() - cam.y, entry.oz() - cam.z);
            poseStack.mulPose(Axis.YP.rotationDegrees(-entry.yaw()));
            if (entry.revealed()) {
                LevelRenderer.renderLineBox(poseStack, consumer, localBox, 1.0F, 0.35F, 0.35F, 0.85F);
            } else {
                LevelRenderer.renderLineBox(poseStack, consumer, localBox, 0.96F, 0.78F, 0.28F, 0.85F);
            }
            poseStack.popPose();
        }
    }
}
