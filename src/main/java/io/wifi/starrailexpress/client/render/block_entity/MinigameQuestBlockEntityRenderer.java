/*
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package io.wifi.starrailexpress.client.render.block_entity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMinigameTaskComponent;
import io.wifi.starrailexpress.content.block.MinigameQuestPanelBlock;
import io.wifi.starrailexpress.content.block_entity.MinigameQuestBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

public class MinigameQuestBlockEntityRenderer implements BlockEntityRenderer<MinigameQuestBlockEntity> {

    private static final ResourceLocation TEXTURE = SRE.id("textures/block/minigame_terminal.png");

    private static final UvRect UV_CHASSIS = uv(0, 0, 16, 16);
    private static final UvRect UV_VENT = uv(16, 0, 32, 16);
    private static final UvRect UV_KEYBOARD = uv(0, 16, 32, 32);
    private static final UvRect UV_BRASS_FRAME = uv(32, 0, 48, 16);
    private static final UvRect UV_BRASS_TRIM = uv(48, 0, 56, 16);
    private static final UvRect UV_WHITE = uv(56, 8, 64, 16);
    private static final UvRect UV_SCREEN_NORMAL = uv(0, 32, 32, 64);
    private static final UvRect UV_SCREEN_SABOTAGE = uv(32, 32, 64, 64);

    public MinigameQuestBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(MinigameQuestBlockEntity be, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        Level level = be.getLevel();
        Player localPlayer = Minecraft.getInstance().player;
        if (level == null || localPlayer == null) {
            return;
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(level);
        if (gameWorld == null || !gameWorld.isRunning()) {
            return;
        }
        if (!SREPlayerMinigameTaskComponent.shouldShowMinigameBlock(level, be.getBlockPos(), localPlayer, be)) {
            return;
        }

        BlockState state = be.getBlockState();
        boolean isSabotage = be.isSabotageTrigger();
        float time = level.getGameTime() + partialTick;

        if (state.getBlock() instanceof MinigameQuestPanelBlock) {
            Direction facing = state.hasProperty(MinigameQuestPanelBlock.FACING)
                    ? state.getValue(MinigameQuestPanelBlock.FACING)
                    : Direction.NORTH;
            renderWallPanel(poseStack, bufferSource, facing, isSabotage, time, packedLight, packedOverlay);
        } else {
            Direction facing = snapHorizontalToCamera(be);
            renderDesktopTerminal(poseStack, bufferSource, facing, isSabotage, time, packedLight, packedOverlay);
        }
    }

    @Override
    public int getViewDistance() {
        return 64;
    }

    private static Direction snapHorizontalToCamera(MinigameQuestBlockEntity be) {
        Vec3 camPos = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        double dx = camPos.x - (be.getBlockPos().getX() + 0.5);
        double dz = camPos.z - (be.getBlockPos().getZ() + 0.5);
        if (Math.abs(dx) >= Math.abs(dz)) {
            return dx >= 0.0 ? Direction.EAST : Direction.WEST;
        }
        return dz >= 0.0 ? Direction.SOUTH : Direction.NORTH;
    }

    private static void renderDesktopTerminal(PoseStack poseStack, MultiBufferSource bufferSource,
                                              Direction facing, boolean isSabotage, float time,
                                              int packedLight, int packedOverlay) {
        poseStack.pushPose();
        poseStack.translate(0.5F, 0.0F, 0.5F);
        poseStack.mulPose(Axis.YP.rotationDegrees(horizontalYaw(facing)));

        VertexConsumer solid = bufferSource.getBuffer(RenderType.entitySolid(TEXTURE));
        PoseStack.Pose basePose = poseStack.last();

        // 深炭灰底座与黄铜包边
        drawBox(solid, basePose, -0.36F, 0.00F, -0.30F, 0.36F, 0.055F, 0.24F,
                UV_CHASSIS, UV_CHASSIS, UV_CHASSIS, packedLight, packedOverlay);
        drawBox(solid, basePose, -0.37F, 0.015F, -0.31F, 0.37F, 0.035F, 0.25F,
                UV_BRASS_TRIM, UV_BRASS_TRIM, UV_BRASS_TRIM, packedLight, packedOverlay);

        // 显示器支架与黄铜颈环
        drawBox(solid, basePose, -0.10F, 0.055F, -0.17F, 0.10F, 0.27F, -0.06F,
                UV_CHASSIS, UV_VENT, UV_CHASSIS, packedLight, packedOverlay);
        drawBox(solid, basePose, -0.115F, 0.22F, -0.18F, 0.115F, 0.26F, -0.05F,
                UV_BRASS_TRIM, UV_BRASS_TRIM, UV_BRASS_TRIM, packedLight, packedOverlay);

        // 倾斜键盘操作台
        poseStack.pushPose();
        poseStack.translate(0.0F, 0.055F, 0.19F);
        poseStack.mulPose(Axis.XP.rotationDegrees(14.0F));
        PoseStack.Pose kbPose = poseStack.last();
        drawBox(solid, kbPose, -0.29F, 0.00F, -0.13F, 0.29F, 0.042F, 0.13F,
                UV_CHASSIS, UV_CHASSIS, UV_KEYBOARD, UV_CHASSIS, UV_CHASSIS, UV_CHASSIS,
                packedLight, packedOverlay);
        drawQuad(solid, kbPose,
                -0.25F, 0.044F, 0.095F,
                -0.19F, 0.044F, 0.095F,
                -0.19F, 0.044F, 0.072F,
                -0.25F, 0.044F, 0.072F,
                UV_WHITE, isSabotage ? 255 : 90, isSabotage ? 80 : 235, isSabotage ? 85 : 210, 255,
                LightTexture.FULL_BRIGHT, packedOverlay, 0.0F, 1.0F, 0.0F);
        poseStack.popPose();

        // 复古黄铜边框宽屏显示器（轻微仰角）
        poseStack.pushPose();
        poseStack.translate(0.0F, 0.50F, -0.10F);
        poseStack.mulPose(Axis.XP.rotationDegrees(-6.0F));
        PoseStack.Pose monPose = poseStack.last();

        drawBox(solid, monPose, -0.39F, -0.23F, -0.13F, 0.39F, 0.23F, 0.00F,
                UV_CHASSIS, UV_VENT, UV_CHASSIS, packedLight, packedOverlay);

        // 黄铜四框（避开屏幕主体）
        drawBox(solid, monPose, -0.42F, 0.20F, -0.01F, 0.42F, 0.26F, 0.045F,
                UV_BRASS_FRAME, UV_BRASS_FRAME, UV_BRASS_TRIM, packedLight, packedOverlay);
        drawBox(solid, monPose, -0.42F, -0.26F, -0.01F, 0.42F, -0.20F, 0.045F,
                UV_BRASS_FRAME, UV_BRASS_FRAME, UV_BRASS_TRIM, packedLight, packedOverlay);
        drawBox(solid, monPose, -0.42F, -0.20F, -0.01F, -0.36F, 0.20F, 0.045F,
                UV_BRASS_FRAME, UV_BRASS_FRAME, UV_BRASS_TRIM, packedLight, packedOverlay);
        drawBox(solid, monPose, 0.36F, -0.20F, -0.01F, 0.42F, 0.20F, 0.045F,
                UV_BRASS_FRAME, UV_BRASS_FRAME, UV_BRASS_TRIM, packedLight, packedOverlay);

        drawScreenAndLed(poseStack, bufferSource,
                -0.36F, -0.20F, 0.36F, 0.20F, 0.016F,
                0.28F, -0.242F, 0.34F, -0.218F, 0.047F,
                isSabotage, time, packedOverlay);

        poseStack.popPose();
        poseStack.popPose();
    }

    private static void renderWallPanel(PoseStack poseStack, MultiBufferSource bufferSource,
                                        Direction facing, boolean isSabotage, float time,
                                        int packedLight, int packedOverlay) {
        poseStack.pushPose();
        poseStack.translate(0.5F, 0.5F, 0.5F);
        applyPanelOrientation(poseStack, facing);

        VertexConsumer solid = bufferSource.getBuffer(RenderType.entitySolid(TEXTURE));
        PoseStack.Pose pose = poseStack.last();

        // 局部坐标中 z=-0.50 紧贴附着面，+Z 朝方块内侧突出
        drawBox(solid, pose, -0.41F, -0.41F, -0.50F, 0.41F, 0.41F, -0.41F,
                UV_CHASSIS, UV_CHASSIS, UV_CHASSIS, packedLight, packedOverlay);

        // 黄铜装饰边框
        drawBox(solid, pose, -0.39F, 0.31F, -0.415F, 0.39F, 0.39F, -0.38F,
                UV_BRASS_FRAME, UV_BRASS_FRAME, UV_BRASS_TRIM, packedLight, packedOverlay);
        drawBox(solid, pose, -0.39F, -0.20F, -0.415F, 0.39F, -0.14F, -0.38F,
                UV_BRASS_FRAME, UV_BRASS_FRAME, UV_BRASS_TRIM, packedLight, packedOverlay);
        drawBox(solid, pose, -0.39F, -0.14F, -0.415F, -0.31F, 0.31F, -0.38F,
                UV_BRASS_FRAME, UV_BRASS_FRAME, UV_BRASS_TRIM, packedLight, packedOverlay);
        drawBox(solid, pose, 0.31F, -0.14F, -0.415F, 0.39F, 0.31F, -0.38F,
                UV_BRASS_FRAME, UV_BRASS_FRAME, UV_BRASS_TRIM, packedLight, packedOverlay);

        // 底部按键槽包边与按键条
        drawBox(solid, pose, -0.39F, -0.39F, -0.415F, 0.39F, -0.34F, -0.385F,
                UV_BRASS_TRIM, UV_BRASS_TRIM, UV_BRASS_TRIM, packedLight, packedOverlay);
        drawBox(solid, pose, -0.39F, -0.34F, -0.415F, -0.34F, -0.20F, -0.385F,
                UV_BRASS_TRIM, UV_BRASS_TRIM, UV_BRASS_TRIM, packedLight, packedOverlay);
        drawBox(solid, pose, 0.34F, -0.34F, -0.415F, 0.39F, -0.20F, -0.385F,
                UV_BRASS_TRIM, UV_BRASS_TRIM, UV_BRASS_TRIM, packedLight, packedOverlay);
        drawBox(solid, pose, -0.31F, -0.32F, -0.41F, 0.16F, -0.22F, -0.394F,
                UV_KEYBOARD, UV_CHASSIS, UV_CHASSIS, packedLight, packedOverlay);

        drawScreenAndLed(poseStack, bufferSource,
                -0.31F, -0.14F, 0.31F, 0.31F, -0.40F,
                0.21F, -0.30F, 0.30F, -0.24F, -0.390F,
                isSabotage, time, packedOverlay);

        poseStack.popPose();
    }

    private static void drawScreenAndLed(PoseStack poseStack, MultiBufferSource bufferSource,
                                         float sx0, float sy0, float sx1, float sy1, float sz,
                                         float lx0, float ly0, float lx1, float ly1, float lz,
                                         boolean isSabotage, float time, int packedOverlay) {
        VertexConsumer solid = bufferSource.getBuffer(RenderType.entitySolid(TEXTURE));
        PoseStack.Pose pose = poseStack.last();

        UvRect screenUv = isSabotage ? UV_SCREEN_SABOTAGE : UV_SCREEN_NORMAL;
        drawQuad(solid, pose,
                sx0, sy0, sz,
                sx1, sy0, sz,
                sx1, sy1, sz,
                sx0, sy1, sz,
                screenUv, 255, 255, 255, 255,
                LightTexture.FULL_BRIGHT, packedOverlay, 0.0F, 0.0F, 1.0F);

        float pulse = 0.55F + 0.45F * Mth.sin(time * (isSabotage ? 0.32F : 0.14F));
        int ledR = isSabotage ? (int) (180 + 75 * pulse) : (int) (45 + 35 * pulse);
        int ledG = isSabotage ? (int) (30 + 35 * pulse) : (int) (180 + 70 * pulse);
        int ledB = isSabotage ? (int) (40 + 30 * pulse) : (int) (155 + 65 * pulse);
        drawQuad(solid, pose,
                lx0, ly0, lz,
                lx1, ly0, lz,
                lx1, ly1, lz,
                lx0, ly1, lz,
                UV_WHITE, ledR, ledG, ledB, 255,
                LightTexture.FULL_BRIGHT, packedOverlay, 0.0F, 0.0F, 1.0F);

        // 微动扫描线叠层（需在 entitySolid 之后获取 translucent buffer）
        float scanPhase = (time * 0.025F) % 1.0F;
        float bandH = (sy1 - sy0) * 0.14F;
        float bandTop = sy1 - scanPhase * ((sy1 - sy0) - bandH);
        float bandBot = bandTop - bandH;
        VertexConsumer translucent = bufferSource.getBuffer(RenderType.entityTranslucent(TEXTURE));
        int sr = isSabotage ? 255 : 135;
        int sg = isSabotage ? 95 : 248;
        int sb = isSabotage ? 95 : 230;
        drawQuad(translucent, pose,
                sx0, bandBot, sz + 0.002F,
                sx1, bandBot, sz + 0.002F,
                sx1, bandTop, sz + 0.002F,
                sx0, bandTop, sz + 0.002F,
                UV_WHITE, sr, sg, sb, 44,
                LightTexture.FULL_BRIGHT, packedOverlay, 0.0F, 0.0F, 1.0F);
    }

    private static float horizontalYaw(Direction facing) {
        return switch (facing) {
            case EAST -> 90.0F;
            case NORTH -> 180.0F;
            case WEST -> -90.0F;
            default -> 0.0F;
        };
    }

    private static void applyPanelOrientation(PoseStack poseStack, Direction facing) {
        switch (facing) {
            case NORTH -> poseStack.mulPose(Axis.YP.rotationDegrees(180.0F));
            case EAST -> poseStack.mulPose(Axis.YP.rotationDegrees(90.0F));
            case WEST -> poseStack.mulPose(Axis.YP.rotationDegrees(-90.0F));
            case UP -> poseStack.mulPose(Axis.XP.rotationDegrees(-90.0F));
            case DOWN -> poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
            case SOUTH -> {
            }
        }
    }

    private static void drawBox(VertexConsumer vc, PoseStack.Pose pose,
                                float x0, float y0, float z0, float x1, float y1, float z1,
                                UvRect frontUv, UvRect backUv, UvRect sideUv,
                                int light, int overlay) {
        drawBox(vc, pose, x0, y0, z0, x1, y1, z1,
                frontUv, backUv, sideUv, sideUv, sideUv, sideUv, light, overlay);
    }

    private static void drawBox(VertexConsumer vc, PoseStack.Pose pose,
                                float x0, float y0, float z0, float x1, float y1, float z1,
                                UvRect frontUv, UvRect backUv, UvRect topUv, UvRect bottomUv,
                                UvRect leftUv, UvRect rightUv, int light, int overlay) {
        // +Z 前面
        drawQuad(vc, pose, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1,
                frontUv, 255, 255, 255, 255, light, overlay, 0.0F, 0.0F, 1.0F);
        // -Z 背面
        drawQuad(vc, pose, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0,
                backUv, 255, 255, 255, 255, light, overlay, 0.0F, 0.0F, -1.0F);
        // +X 右面
        drawQuad(vc, pose, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1,
                rightUv, 255, 255, 255, 255, light, overlay, 1.0F, 0.0F, 0.0F);
        // -X 左面
        drawQuad(vc, pose, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0,
                leftUv, 255, 255, 255, 255, light, overlay, -1.0F, 0.0F, 0.0F);
        // +Y 顶面
        drawQuad(vc, pose, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0,
                topUv, 255, 255, 255, 255, light, overlay, 0.0F, 1.0F, 0.0F);
        // -Y 底面
        drawQuad(vc, pose, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1,
                bottomUv, 255, 255, 255, 255, light, overlay, 0.0F, -1.0F, 0.0F);
    }

    private static void drawQuad(VertexConsumer vc, PoseStack.Pose pose,
                                 float x0, float y0, float z0,
                                 float x1, float y1, float z1,
                                 float x2, float y2, float z2,
                                 float x3, float y3, float z3,
                                 UvRect uv, int r, int g, int b, int a,
                                 int light, int overlay, float nx, float ny, float nz) {
        Matrix4f mat = pose.pose();
        vc.addVertex(mat, x0, y0, z0).setColor(r, g, b, a).setUv(uv.u0, uv.v1)
                .setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
        vc.addVertex(mat, x1, y1, z1).setColor(r, g, b, a).setUv(uv.u1, uv.v1)
                .setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
        vc.addVertex(mat, x2, y2, z2).setColor(r, g, b, a).setUv(uv.u1, uv.v0)
                .setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
        vc.addVertex(mat, x3, y3, z3).setColor(r, g, b, a).setUv(uv.u0, uv.v0)
                .setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
    }

    private static UvRect uv(int x0, int y0, int x1, int y1) {
        return new UvRect(x0 / 64.0F, y0 / 64.0F, x1 / 64.0F, y1 / 64.0F);
    }

    private record UvRect(float u0, float v0, float u1, float v1) {
    }
}
