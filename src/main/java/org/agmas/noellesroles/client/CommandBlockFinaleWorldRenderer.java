package org.agmas.noellesroles.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.wifi.starrailexpress.SRE;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.IronGolemModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 命令方块结局演出的 3D 世界特效渲染器（对齐 360t 破碎 / 420t 获胜时间轴，注重画面清晰与震撼层次）：
 * <ul>
 *   <li>6 尊 17 格高的巨型传说实体模型（HIM、恐惧魔王狂暴形态、铁傀儡、全黑发光白眼 Null、全红发光白眼 Error404、石头拼装巨型石头人）</li>
 *   <li>6×6 划分后随机上下错乱偏移的 100% 实心真实地图板块渲染 + 干净发光切割边线</li>
 *   <li>克制不糊屏的巨型命令方块射线、卡点苍穹落雷、天基光柱、Voronoi 苍穹裂纹网、能量冲击穹顶与深渊旋涡</li>
 * </ul>
 */
@Environment(EnvType.CLIENT)
public final class CommandBlockFinaleWorldRenderer {
    private static final int FULL_BRIGHT = 0x00F000F0;
    private static final float HALF_SQRT_3 = (float) (Math.sqrt(3.0D) / 2.0D);

    private static final ResourceLocation TEX_HIM = Noellesroles.id("textures/entity/player/him.png");
    private static final ResourceLocation TEX_DREADLORD = Noellesroles.id("textures/entity/player/dreadlord.png");
    private static final ResourceLocation TEX_WHITE = SRE.id("textures/entity/disguise/disguise_skin_white.png");
    private static final ResourceLocation TEX_IRON_GOLEM = ResourceLocation.withDefaultNamespace(
            "textures/entity/iron_golem/iron_golem.png");

    private static EntityModelSet cachedModelSet;
    private static PlayerModel<Player> widePlayerModel;
    private static PlayerModel<Player> slimPlayerModel;
    private static IronGolemModel<IronGolem> ironGolemModel;

    private CommandBlockFinaleWorldRenderer() {
    }

    private static void ensureModels(Minecraft mc) {
        EntityModelSet set = mc.getEntityModels();
        if (widePlayerModel == null || cachedModelSet != set) {
            cachedModelSet = set;
            widePlayerModel = new PlayerModel<>(set.bakeLayer(ModelLayers.PLAYER), false);
            slimPlayerModel = new PlayerModel<>(set.bakeLayer(ModelLayers.PLAYER_SLIM), true);
            ironGolemModel = new IronGolemModel<>(set.bakeLayer(ModelLayers.IRON_GOLEM));
        }
    }

    public static void renderAfterEntities(WorldRenderContext context) {
        if (!CommandBlockFinaleClient.isActive()) {
            return;
        }
        PoseStack pose = context.matrixStack();
        MultiBufferSource consumers = context.consumers();
        if (pose == null || consumers == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        float partial = context.tickCounter().getGameTimeDeltaPartialTick(false);
        float t = CommandBlockFinaleClient.elapsed(partial);
        Vec3 cam = context.camera().getPosition();
        BlockRenderDispatcher blocks = mc.getBlockRenderer();

        renderDisplacedGroundCells(pose, consumers, blocks, cam, partial);
        renderCommandBlockCore(pose, consumers, blocks, cam, t);
        renderCoreShards(pose, consumers, blocks, cam, partial);
        renderWorldShards(pose, consumers, blocks, cam, partial);
        renderGlitchCubes(pose, consumers, cam, partial);

        if (CommandBlockFinaleClient.isVictory() && t >= 76.0F) {
            ensureModels(mc);
            renderVictoryLegendTitans(pose, consumers, blocks, cam, t);
        }
    }

    public static void renderAfterTranslucent(WorldRenderContext context) {
        if (!CommandBlockFinaleClient.isActive()) {
            return;
        }
        PoseStack pose = context.matrixStack();
        MultiBufferSource consumers = context.consumers();
        if (pose == null || consumers == null) {
            return;
        }
        float partial = context.tickCounter().getGameTimeDeltaPartialTick(false);
        float t = CommandBlockFinaleClient.elapsed(partial);
        Vec3 cam = context.camera().getPosition();

        renderSkyVoronoiWeb(pose, consumers, cam, t);
        renderChunkGridScanner(pose, consumers, cam, t);
        renderShockRings(pose, consumers, cam, partial);
        renderSkyLightningBolts(pose, consumers, cam, t);

        if (!CommandBlockFinaleClient.isVictory() && t >= 90.0F && t < 134.0F) {
            renderShatterBlastDome(pose, consumers, cam, t);
        }
        if (CommandBlockFinaleClient.isVictory() && t >= 70.0F && t < 372.0F) {
            renderVictoryOrbitalBeam(pose, consumers, cam, t);
        }
        if (CommandBlockFinaleClient.isVictory() && t >= 292.0F) {
            renderVictoryAbyssVortex(pose, consumers, cam, t);
        }
    }

    // ==================== 0. 6×6 实心随机上下错乱偏移地图板块 ====================

    private static void renderDisplacedGroundCells(PoseStack pose, MultiBufferSource consumers,
            BlockRenderDispatcher blocks, Vec3 cam, float partial) {
        var cells = CommandBlockFinaleClient.INSTANCE.groundCells;
        if (cells.isEmpty()) {
            return;
        }
        boolean victory = CommandBlockFinaleClient.isVictory();
        VertexConsumer beams = consumers.getBuffer(RenderType.lightning());
        int cellSize = CommandBlockFinaleClient.SLAB_CELL_SIZE;
        double groundY = CommandBlockFinaleClient.groundPos().y;

        for (CommandBlockFinaleClient.GroundCell cell : cells) {
            if (!cell.displaced || cell.blocks.isEmpty()) {
                continue;
            }
            float offsetY = Mth.lerp(partial, cell.prevOffsetY, cell.offsetY);
            if (Math.abs(offsetY) > 84.0F) {
                continue;
            }
            double centerX = cell.cellX * cellSize + cellSize * 0.5D;
            double centerZ = cell.cellZ * cellSize + cellSize * 0.5D;

            pose.pushPose();
            pose.translate(centerX - cam.x, groundY + offsetY - cam.y, centerZ - cam.z);
            float tiltScale = Mth.clamp(Math.abs(offsetY) / 8.0F, 0.20F, 1.20F);
            pose.mulPose(Axis.XP.rotationDegrees(cell.tiltX * tiltScale));
            pose.mulPose(Axis.ZP.rotationDegrees(cell.tiltZ * tiltScale));

            for (CommandBlockFinaleClient.CellBlock blk : cell.blocks) {
                pose.pushPose();
                pose.translate(blk.x - centerX, blk.y - groundY, blk.z - centerZ);
                blocks.renderSingleBlock(blk.state, pose, consumers, blk.light, OverlayTexture.NO_OVERLAY);
                pose.popPose();
            }

            // 干净的板块四边发光切割轮廓框
            float half = cellSize * 0.5F;
            int rimCol = victory
                    ? (cell.targetOffsetY > 0 ? 0xB8FF2848 : 0xB830EEFF)
                    : (cell.targetOffsetY > 0 ? 0xB8D848FF : 0xB842E8FF);
            Matrix4f mat = pose.last().pose();
            float rimY = 0.25F;
            drawHorizontalStrip(beams, mat, -half, rimY, -half, half, rimY, -half, 0.14F, rimCol);
            drawHorizontalStrip(beams, mat, -half, rimY, half, half, rimY, half, 0.14F, rimCol);
            drawHorizontalStrip(beams, mat, -half, rimY, -half, -half, rimY, half, 0.14F, rimCol);
            drawHorizontalStrip(beams, mat, half, rimY, -half, half, rimY, half, 0.14F, rimCol);
            pose.popPose();
        }
    }

    // ==================== 1. 6 尊 17 格高巨型传说实体模型 ====================

    private static void renderVictoryLegendTitans(PoseStack pose, MultiBufferSource consumers,
            BlockRenderDispatcher blocks, Vec3 cam, float t) {
        Vec3 ground = CommandBlockFinaleClient.groundPos();
        float ringRadius = CommandBlockFinaleClient.titanRingRadius();
        VertexConsumer beams = consumers.getBuffer(RenderType.lightning());
        float collapseShift = t >= 298.0F ? (t - 298.0F) * (t - 298.0F) * 0.055F : 0.0F;
        int[] dropTicks = CommandBlockFinaleClient.TITAN_DROP_TICKS;
        float fallDur = CommandBlockFinaleClient.TITAN_FALL_TICKS;

        for (int i = 0; i < dropTicks.length; i++) {
            float dropStart = dropTicks[i];
            if (t < dropStart) {
                continue;
            }
            float land = CommandBlockFinaleClient.smooth((t - dropStart) / fallDur);
            double ang = (i / 6.0D) * Math.PI * 2.0D + 0.35D;
            double mx = ground.x + Math.cos(ang) * ringRadius;
            double mz = ground.z + Math.sin(ang) * ringRadius;
            float impactAge = t - (dropStart + fallDur);
            float bounce = (impactAge >= 0.0F && impactAge < 6.0F)
                    ? Mth.sin(impactAge * Mth.PI / 6.0F) * 0.55F : 0.0F;
            double my = ground.y + (1.0F - land) * 62.0D - bounce - collapseShift;
            float faceCenterYaw = (float) (90.0D - Math.toDegrees(ang));

            // 1) 降临瞬间高能天柱（着地后柔和收细，不挡背景与地图）
            if (collapseShift < 40.0F) {
                pose.pushPose();
                pose.translate(mx - cam.x, ground.y - collapseShift - cam.y, mz - cam.z);
                Matrix4f beamMat = pose.last().pose();
                float flashBoost = (impactAge >= 0.0F && impactAge < 12.0F) ? (1.0F - impactAge / 12.0F) : 0.0F;
                float bw = 0.28F + flashBoost * 1.9F;
                int beamCol = titanBeamColor(i, Mth.clamp(0.24F + flashBoost * 0.72F, 0.0F, 1.0F));
                drawAdditiveBox(beams, beamMat, -bw, 0.0F, -bw, bw, 95.0F, bw, beamCol);
                pose.popPose();
            }

            // 2) 渲染放大化传说实体模型（朝向场地中心，约 17 格高）
            pose.pushPose();
            pose.translate(mx - cam.x, my - cam.y, mz - cam.z);
            pose.mulPose(Axis.YP.rotationDegrees(faceCenterYaw));

            switch (i) {
                case 0 -> renderHumanoidTitan(pose, consumers, slimPlayerModel, TEX_HIM, 8.6F,
                        0xFFFFFFFF, true, 0xFFE0F4FF, t, 0);
                case 1 -> renderHumanoidTitan(pose, consumers, slimPlayerModel, TEX_DREADLORD, 8.9F,
                        0xFFFFFFFF, true, 0xFFCC44FF, t, 1);
                case 2 -> renderIronGolemTitan(pose, consumers, 6.3F, t);
                case 3 -> renderHumanoidTitan(pose, consumers, widePlayerModel, TEX_WHITE, 8.6F,
                        0xFF050508, true, 0xFFFFFFFF, t, 3);
                case 4 -> renderError404Titan(pose, consumers, t);
                default -> renderStoneManBlockTitan(pose, consumers, blocks, t);
            }
            pose.popPose();
        }
    }

    private static void renderHumanoidTitan(PoseStack pose, MultiBufferSource consumers,
            PlayerModel<Player> model, ResourceLocation texture, float scale,
            int tintArgb, boolean glowEyes, int eyeHaloRgb, float t, int variant) {
        poseHumanoidBossStance(model, t, variant);
        pose.pushPose();
        pose.scale(-scale, -scale, scale);
        pose.translate(0.0F, -1.501F, 0.0F);

        VertexConsumer vc = consumers.getBuffer(RenderType.entityTranslucent(texture));
        model.renderToBuffer(pose, vc, FULL_BRIGHT, OverlayTexture.NO_OVERLAY, tintArgb);

        if (glowEyes) {
            renderGlowingBossEyes(pose, consumers, model, eyeHaloRgb, t);
        }
        pose.popPose();
    }

    private static void renderError404Titan(PoseStack pose, MultiBufferSource consumers, float t) {
        poseHumanoidBossStance(widePlayerModel, t, 4);
        float glitchJitter = (((int) (t * 4.0F)) % 6 == 0) ? Mth.sin(t * 21.0F) * 0.40F : 0.0F;
        pose.pushPose();
        pose.translate(glitchJitter, 0.0F, 0.0F);
        pose.scale(-8.7F, -8.7F, 8.7F);
        pose.translate(0.0F, -1.501F, 0.0F);

        int pulseRed = 215 + Math.round(40.0F * (0.5F + 0.5F * Mth.sin(t * 0.9F)));
        int bodyColor = FastColor.ARGB32.color(255, pulseRed, 14, 28);
        VertexConsumer vc = consumers.getBuffer(RenderType.entityTranslucent(TEX_WHITE));
        widePlayerModel.renderToBuffer(pose, vc, FULL_BRIGHT, OverlayTexture.NO_OVERLAY, bodyColor);

        pose.pushPose();
        pose.translate(Mth.sin(t * 17.0F) * 0.055F, 0.0F, 0.015F);
        widePlayerModel.renderToBuffer(pose, vc, FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0x55FF0033);
        pose.popPose();

        renderGlowingBossEyes(pose, consumers, widePlayerModel, 0xFFFF8899, t);
        pose.popPose();
    }

    private static void renderIronGolemTitan(PoseStack pose, MultiBufferSource consumers, float scale, float t) {
        pose.pushPose();
        pose.scale(-scale, -scale, scale);
        pose.translate(0.0F, -1.501F, 0.0F);
        VertexConsumer vc = consumers.getBuffer(RenderType.entityCutoutNoCull(TEX_IRON_GOLEM));
        ironGolemModel.renderToBuffer(pose, vc, FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);

        VertexConsumer eyeVc = consumers.getBuffer(RenderType.lightning());
        Matrix4f mat = pose.last().pose();
        float pulse = 0.85F + 0.15F * Mth.sin(t * 0.35F);
        for (int side : new int[]{-1, 1}) {
            float ex = side * 0.14F;
            float ey = -1.03F;
            float ez = -0.485F;
            quad(eyeVc, mat, ex - 0.055F, ey - 0.03F, ez, ex + 0.055F, ey - 0.03F, ez,
                    ex + 0.055F, ey + 0.03F, ez, ex - 0.055F, ey + 0.03F, ez, 0xFFFFFFFF);
            quad(eyeVc, mat, ex - 0.14F * pulse, ey - 0.016F, ez - 0.008F,
                    ex + 0.14F * pulse, ey - 0.016F, ez - 0.008F,
                    ex + 0.14F * pulse, ey + 0.016F, ez - 0.008F,
                    ex - 0.14F * pulse, ey + 0.016F, ez - 0.008F, 0xAAFF3848);
        }
        pose.popPose();
    }

    private static void renderStoneManBlockTitan(PoseStack pose, MultiBufferSource consumers,
            BlockRenderDispatcher blocks, float t) {
        BlockState stone = Blocks.STONE.defaultBlockState();
        BlockState cobble = Blocks.COBBLESTONE.defaultBlockState();
        BlockState bricks = Blocks.STONE_BRICKS.defaultBlockState();
        BlockState cracked = Blocks.CRACKED_STONE_BRICKS.defaultBlockState();
        BlockState deep = Blocks.DEEPSLATE_BRICKS.defaultBlockState();

        float unit = 1.65F;
        pose.pushPose();
        pose.scale(unit, unit, unit);

        for (int y = 0; y < 4; y++) {
            placeStoneCube(blocks, pose, consumers, y == 0 ? deep : (y % 2 == 0 ? cobble : stone), -1.1F, y, 0.0F, 1.05F);
            placeStoneCube(blocks, pose, consumers, y == 0 ? deep : (y % 2 == 1 ? cobble : stone), 1.1F, y, 0.0F, 1.05F);
        }
        for (int y = 4; y < 8; y++) {
            for (int x = -1; x <= 1; x++) {
                BlockState st = (y == 7) ? bricks : ((x + y) % 2 == 0 ? stone : cracked);
                placeStoneCube(blocks, pose, consumers, st, x * 1.05F, y, -0.35F, 1.06F);
                placeStoneCube(blocks, pose, consumers, (x == 0 && y == 5) ? deep : cobble, x * 1.05F, y, 0.45F, 1.02F);
            }
        }
        float armSwing = Mth.sin(t * 0.09F) * 0.12F;
        for (int side : new int[]{-1, 1}) {
            placeStoneCube(blocks, pose, consumers, bricks, side * 2.25F, 7.2F, 0.0F, 1.25F);
            for (int a = 0; a < 4; a++) {
                placeStoneCube(blocks, pose, consumers, a % 2 == 0 ? cobble : stone,
                        side * 2.35F, 6.0F - a * 1.02F, armSwing * side * a, 1.05F);
            }
        }
        for (int hx = 0; hx < 2; hx++) {
            for (int hy = 0; hy < 2; hy++) {
                for (int hz = 0; hz < 2; hz++) {
                    placeStoneCube(blocks, pose, consumers, (hx + hy + hz) % 2 == 0 ? stone : cracked,
                            (hx - 0.5F) * 1.0F, 8.2F + hy * 1.0F, (hz - 0.5F) * 1.0F, 1.02F);
                }
            }
        }
        VertexConsumer eyeVc = consumers.getBuffer(RenderType.lightning());
        Matrix4f mat = pose.last().pose();
        float ez = -1.04F;
        for (int side : new int[]{-1, 1}) {
            float ex = side * 0.42F;
            float ey = 9.25F;
            quad(eyeVc, mat, ex - 0.22F, ey - 0.11F, ez, ex + 0.22F, ey - 0.11F, ez,
                    ex + 0.22F, ey + 0.11F, ez, ex - 0.22F, ey + 0.11F, ez, 0xFFFFFFFF);
            quad(eyeVc, mat, ex - 0.42F, ey - 0.05F, ez - 0.02F, ex + 0.42F, ey - 0.05F, ez - 0.02F,
                    ex + 0.42F, ey + 0.05F, ez - 0.02F, ex - 0.42F, ey + 0.05F, ez - 0.02F, 0xCCFFCC66);
        }
        pose.popPose();
    }

    private static void placeStoneCube(BlockRenderDispatcher blocks, PoseStack pose, MultiBufferSource consumers,
            BlockState state, float cx, float by, float cz, float scale) {
        pose.pushPose();
        pose.translate(cx, by, cz);
        pose.scale(scale, scale, scale);
        pose.translate(-0.5F, 0.0F, -0.5F);
        blocks.renderSingleBlock(state, pose, consumers, FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }

    private static void poseHumanoidBossStance(PlayerModel<Player> model, float t, int variant) {
        float breath = Mth.sin(t * 0.12F + variant) * 0.04F;
        model.head.setPos(0.0F, 0.0F, 0.0F);
        model.head.xRot = 0.14F;
        model.head.yRot = 0.0F;
        model.head.zRot = 0.0F;

        model.body.setPos(0.0F, 0.0F, 0.0F);
        model.body.xRot = 0.0F;
        model.body.yRot = 0.0F;
        model.body.zRot = 0.0F;

        float armSpread = (variant == 0 || variant == 1) ? 0.34F : 0.18F;
        model.leftArm.xRot = -0.10F + breath;
        model.leftArm.yRot = 0.0F;
        model.leftArm.zRot = -armSpread - breath;
        model.rightArm.xRot = -0.10F - breath;
        model.rightArm.yRot = 0.0F;
        model.rightArm.zRot = armSpread + breath;

        model.leftLeg.xRot = -0.05F;
        model.leftLeg.yRot = 0.0F;
        model.leftLeg.zRot = -0.04F;
        model.rightLeg.xRot = 0.05F;
        model.rightLeg.yRot = 0.0F;
        model.rightLeg.zRot = 0.04F;

        model.hat.copyFrom(model.head);
        model.jacket.copyFrom(model.body);
        model.leftSleeve.copyFrom(model.leftArm);
        model.rightSleeve.copyFrom(model.rightArm);
        model.leftPants.copyFrom(model.leftLeg);
        model.rightPants.copyFrom(model.rightLeg);
    }

    private static void renderGlowingBossEyes(PoseStack pose, MultiBufferSource consumers,
            PlayerModel<Player> model, int haloRgb, float t) {
        float pulse = 0.88F + 0.12F * Mth.sin(t * 0.32F);
        int hr = FastColor.ARGB32.red(haloRgb);
        int hg = FastColor.ARGB32.green(haloRgb);
        int hb = FastColor.ARGB32.blue(haloRgb);
        int halo = FastColor.ARGB32.color(160, hr, hg, hb);
        int flare = FastColor.ARGB32.color(125, hr, hg, hb);

        pose.pushPose();
        model.head.translateAndRotate(pose);
        VertexConsumer vc = consumers.getBuffer(RenderType.lightning());
        Matrix4f mat = pose.last().pose();
        float zCore = -0.254F;
        float zGlow = -0.258F;
        float zFlare = -0.262F;

        for (int side : new int[]{-1, 1}) {
            float cx = side * 0.125F;
            float cy = -0.218F;
            quad(vc, mat, cx - 0.060F, cy - 0.030F, zCore, cx + 0.060F, cy - 0.030F, zCore,
                    cx + 0.060F, cy + 0.030F, zCore, cx - 0.060F, cy + 0.030F, zCore, 0xFFFFFFFF);
            quad(vc, mat, cx - 0.095F * pulse, cy - 0.052F * pulse, zGlow,
                    cx + 0.095F * pulse, cy - 0.052F * pulse, zGlow,
                    cx + 0.095F * pulse, cy + 0.052F * pulse, zGlow,
                    cx - 0.095F * pulse, cy + 0.052F * pulse, zGlow, halo);
            quad(vc, mat, cx - 0.21F * pulse, cy - 0.015F, zFlare,
                    cx + 0.21F * pulse, cy - 0.015F, zFlare,
                    cx + 0.21F * pulse, cy + 0.015F, zFlare,
                    cx - 0.21F * pulse, cy + 0.015F, zFlare, flare);
        }
        pose.popPose();
    }

    private static int titanBeamColor(int titanIndex, float alpha) {
        int a = Mth.clamp(Math.round(alpha * 175.0F), 0, 255);
        return switch (titanIndex) {
            case 0 -> FastColor.ARGB32.color(a, 225, 240, 255);
            case 1 -> FastColor.ARGB32.color(a, 170, 32, 255);
            case 2 -> FastColor.ARGB32.color(a, 220, 225, 235);
            case 3 -> FastColor.ARGB32.color(a, 120, 40, 210);
            case 4 -> FastColor.ARGB32.color(a, 255, 20, 42);
            default -> FastColor.ARGB32.color(a, 255, 165, 60);
        };
    }

    // ==================== 2. 巨型命令方块核心 + 克制宏大射线 ====================

    private static void renderCommandBlockCore(PoseStack pose, MultiBufferSource consumers,
            BlockRenderDispatcher blocks, Vec3 cam, float t) {
        Vec3 anchor = CommandBlockFinaleClient.anchorPos();
        boolean victory = CommandBlockFinaleClient.isVictory();

        if (!victory && t >= 90.0F) {
            float glow = Mth.clamp(1.0F - (t - 90.0F) / 36.0F, 0.0F, 1.0F);
            if (glow > 0.01F) {
                pose.pushPose();
                pose.translate(anchor.x - cam.x, anchor.y - cam.y, anchor.z - cam.z);
                pose.mulPose(Axis.YP.rotationDegrees(t * 6.0F));
                renderRadiantRays(pose, consumers, 18, 22.0F * glow + 8.0F, 2.0F * glow,
                        0xCCFFFFFF, 0x00D840FF, glow);
                pose.popPose();
            }
            return;
        }

        float size;
        float spin;
        double jitterX = 0.0D;
        double jitterY = 0.0D;
        double jitterZ = 0.0D;
        BlockState state;

        if (!victory) {
            float p = Mth.clamp(t / 90.0F, 0.0F, 1.0F);
            size = 8.0F + p * 4.2F + Mth.sin(t * 2.0F) * 0.55F * p;
            spin = t * (1.8F + p * 9.5F);
            double amp = 0.06D + p * p * 1.05D;
            jitterX = Math.sin(t * 8.5D) * amp;
            jitterY = Math.cos(t * 9.8D) * amp;
            jitterZ = Math.sin(t * 7.9D + 1.4D) * amp;
            int step = ((int) (t * (0.30F + p * 0.9F))) % 5;
            state = switch (step) {
                case 1 -> Blocks.CHAIN_COMMAND_BLOCK.defaultBlockState();
                case 2 -> Blocks.REPEATING_COMMAND_BLOCK.defaultBlockState();
                case 3 -> Blocks.CRACKED_DEEPSLATE_BRICKS.defaultBlockState();
                case 4 -> Blocks.CRYING_OBSIDIAN.defaultBlockState();
                default -> Blocks.COMMAND_BLOCK.defaultBlockState();
            };
        } else {
            float swell = t < 292.0F ? CommandBlockFinaleClient.smooth(t / 292.0F) : 1.0F;
            float dropBoost = t >= 292.0F ? CommandBlockFinaleClient.smooth((t - 292.0F) / 14.0F) : 0.0F;
            size = 8.0F + swell * 4.0F + dropBoost * 4.2F + Mth.sin(t * 0.35F) * 0.35F;
            spin = t * (1.6F + dropBoost * 3.8F);
            state = ((int) (t * 0.20F) % 3 == 0)
                    ? Blocks.REPEATING_COMMAND_BLOCK.defaultBlockState()
                    : Blocks.COMMAND_BLOCK.defaultBlockState();
        }

        pose.pushPose();
        pose.translate(anchor.x + jitterX - cam.x, anchor.y + jitterY - cam.y, anchor.z + jitterZ - cam.z);

        // 克制射线数量与宽度：宏大有神威，但绝不洗白或遮挡下方地图与 6 尊巨人！
        if (!victory) {
            float p = Mth.clamp(t / 90.0F, 0.0F, 1.0F);
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(spin * 0.45F));
            renderRadiantRays(pose, consumers, 16 + (int) (p * 12), 18.0F + p * 26.0F, 1.6F + p * 1.4F,
                    0xB8FFFFFF, 0x00D038FF, 0.45F + p * 0.35F);
            pose.popPose();
        } else if (t >= 290.0F) {
            float rayAlpha = CommandBlockFinaleClient.smooth((t - 290.0F) / 12.0F);
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(t * 1.0F));
            pose.mulPose(Axis.ZP.rotationDegrees(Mth.sin(t * 0.06F) * 10.0F));
            renderRadiantRays(pose, consumers, 28, 56.0F + rayAlpha * 34.0F, 3.0F + rayAlpha * 1.8F,
                    0xC4FFD8D8, 0x00FF1226, rayAlpha * 0.72F);
            pose.popPose();
        } else {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(spin * 0.35F));
            renderRadiantRays(pose, consumers, 14, 18.0F, 1.5F, 0x99FFE0FF, 0x00B828FF, 0.50F);
            pose.popPose();
        }

        pose.mulPose(Axis.YP.rotationDegrees(spin));
        if (!victory) {
            pose.mulPose(Axis.XP.rotationDegrees(Mth.sin(t * 1.4F) * 12.0F));
            pose.mulPose(Axis.ZP.rotationDegrees(Mth.cos(t * 1.7F) * 12.0F));
        }
        pose.scale(size, size, size);
        pose.translate(-0.5F, -0.5F, -0.5F);
        blocks.renderSingleBlock(state, pose, consumers, FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }

    private static void renderRadiantRays(PoseStack poseStack, MultiBufferSource buffers,
            int count, float maxLength, float maxWidth, int innerArgb, int outerRgb, float alphaScale) {
        renderRayPass(poseStack, buffers.getBuffer(RenderType.dragonRays()),
                count, maxLength, maxWidth, innerArgb, outerRgb, alphaScale);
        renderRayPass(poseStack, buffers.getBuffer(RenderType.dragonRaysDepth()),
                count, maxLength, maxWidth, innerArgb, outerRgb, alphaScale);
    }

    private static void renderRayPass(PoseStack poseStack, VertexConsumer consumer,
            int count, float maxLength, float maxWidth, int innerArgb, int outerRgb, float alphaScale) {
        poseStack.pushPose();
        int a = Mth.clamp(Math.round(FastColor.ARGB32.alpha(innerArgb) * alphaScale), 0, 255);
        int inner = FastColor.ARGB32.color(a,
                FastColor.ARGB32.red(innerArgb),
                FastColor.ARGB32.green(innerArgb),
                FastColor.ARGB32.blue(innerArgb));
        int outer = outerRgb & 0x00FFFFFF;
        RandomSource random = RandomSource.create(9214L);
        Vector3f origin = new Vector3f();
        Vector3f left = new Vector3f();
        Vector3f right = new Vector3f();
        Vector3f tip = new Vector3f();
        Quaternionf rot = new Quaternionf();
        for (int i = 0; i < count; i++) {
            rot.rotationXYZ(random.nextFloat() * Mth.TWO_PI, random.nextFloat() * Mth.TWO_PI,
                    random.nextFloat() * Mth.TWO_PI);
            poseStack.mulPose(rot);
            float len = maxLength * (0.45F + random.nextFloat() * 0.55F);
            float w = maxWidth * (0.45F + random.nextFloat() * 0.55F);
            left.set(-HALF_SQRT_3 * w, len, -0.5F * w);
            right.set(HALF_SQRT_3 * w, len, -0.5F * w);
            tip.set(0.0F, len, w);
            PoseStack.Pose p = poseStack.last();
            consumer.addVertex(p, origin).setColor(inner);
            consumer.addVertex(p, left).setColor(outer);
            consumer.addVertex(p, right).setColor(outer);
            consumer.addVertex(p, origin).setColor(inner);
            consumer.addVertex(p, right).setColor(outer);
            consumer.addVertex(p, tip).setColor(outer);
            consumer.addVertex(p, origin).setColor(inner);
            consumer.addVertex(p, tip).setColor(outer);
            consumer.addVertex(p, left).setColor(outer);
        }
        poseStack.popPose();
    }

    // ==================== 3. 飞散核心碎片 / 世界碎片 / 稀疏故障块 ====================

    private static void renderCoreShards(PoseStack pose, MultiBufferSource consumers,
            BlockRenderDispatcher blocks, Vec3 cam, float partial) {
        var shards = CommandBlockFinaleClient.INSTANCE.coreShards;
        if (shards.isEmpty()) {
            return;
        }
        VertexConsumer quadConsumer = consumers.getBuffer(RenderType.debugQuads());
        for (CommandBlockFinaleClient.CoreShard s : shards) {
            float life = (s.age + partial) / Math.max(1.0F, s.maxAge);
            if (life >= 1.0F) {
                continue;
            }
            float shrink = life < 0.72F ? 1.0F : 1.0F - ((life - 0.72F) / 0.28F);
            float scale = s.scale * shrink;
            if (scale <= 0.04F) {
                continue;
            }
            double x = Mth.lerp(partial, s.prevX, s.x);
            double y = Mth.lerp(partial, s.prevY, s.y);
            double z = Mth.lerp(partial, s.prevZ, s.z);
            float rx = Mth.lerp(partial, s.prevRotX, s.rotX);
            float ry = Mth.lerp(partial, s.prevRotY, s.rotY);
            float rz = Mth.lerp(partial, s.prevRotZ, s.rotZ);
            pose.pushPose();
            pose.translate(x - cam.x, y - cam.y, z - cam.z);
            pose.mulPose(Axis.XP.rotationDegrees(rx));
            pose.mulPose(Axis.YP.rotationDegrees(ry));
            pose.mulPose(Axis.ZP.rotationDegrees(rz));
            pose.scale(scale, scale, scale);
            if (s.missingTexture) {
                drawMissingTextureCube(quadConsumer, pose.last().pose(), 0.5F);
            } else {
                pose.translate(-0.5F, -0.5F, -0.5F);
                blocks.renderSingleBlock(s.state, pose, consumers, FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
            }
            pose.popPose();
        }
    }

    private static void renderWorldShards(PoseStack pose, MultiBufferSource consumers,
            BlockRenderDispatcher blocks, Vec3 cam, float partial) {
        var shards = CommandBlockFinaleClient.INSTANCE.worldShards;
        if (shards.isEmpty()) {
            return;
        }
        VertexConsumer quadConsumer = consumers.getBuffer(RenderType.debugQuads());
        for (CommandBlockFinaleClient.WorldShard s : shards) {
            float life = (s.age + partial) / Math.max(1.0F, s.maxAge);
            if (life >= 1.0F) {
                continue;
            }
            float fade = Mth.clamp((life - 0.48F) / 0.52F, 0.0F, 1.0F);
            float scale = s.scale * (1.0F - fade * fade);
            if (scale <= 0.05F) {
                continue;
            }
            double x = Mth.lerp(partial, s.prevX, s.x);
            double y = Mth.lerp(partial, s.prevY, s.y);
            double z = Mth.lerp(partial, s.prevZ, s.z);
            float rx = Mth.lerp(partial, s.prevRotX, s.rotX);
            float rz = Mth.lerp(partial, s.prevRotZ, s.rotZ);
            pose.pushPose();
            pose.translate(x - cam.x, y - cam.y, z - cam.z);
            pose.translate(0.5D, 0.5D, 0.5D);
            pose.scale(scale, scale, scale);
            pose.mulPose(Axis.XP.rotationDegrees(rx));
            pose.mulPose(Axis.ZP.rotationDegrees(rz));
            if (s.missingTexture) {
                drawMissingTextureCube(quadConsumer, pose.last().pose(), 0.5F);
            } else {
                pose.translate(-0.5D, -0.5D, -0.5D);
                blocks.renderSingleBlock(s.state, pose, consumers, s.light, OverlayTexture.NO_OVERLAY);
            }
            pose.popPose();
        }
    }

    private static void renderGlitchCubes(PoseStack pose, MultiBufferSource consumers, Vec3 cam, float partial) {
        var cubes = CommandBlockFinaleClient.INSTANCE.glitchCubes;
        if (cubes.isEmpty()) {
            return;
        }
        VertexConsumer quadConsumer = consumers.getBuffer(RenderType.debugQuads());
        for (CommandBlockFinaleClient.GlitchCube c : cubes) {
            float life = (c.age + partial) / Math.max(1.0F, c.maxAge);
            if (life >= 1.0F) {
                continue;
            }
            double x = Mth.lerp(partial, c.prevX, c.x);
            double y = Mth.lerp(partial, c.prevY, c.y);
            double z = Mth.lerp(partial, c.prevZ, c.z);
            pose.pushPose();
            pose.translate(x - cam.x, y - cam.y, z - cam.z);
            drawMissingTextureCube(quadConsumer, pose.last().pose(), c.size * 0.5F);
            pose.popPose();
        }
    }

    // ==================== 4. 3D 苍穹 Voronoi 巨型空间裂纹网 ====================

    private static void renderSkyVoronoiWeb(PoseStack pose, MultiBufferSource consumers, Vec3 cam, float t) {
        boolean victory = CommandBlockFinaleClient.isVictory();
        float webProgress;
        if (!victory) {
            if (t < 208.0F) {
                return;
            }
            webProgress = CommandBlockFinaleClient.smooth((t - 208.0F) / 36.0F);
        } else {
            if (t < 288.0F) {
                return;
            }
            webProgress = CommandBlockFinaleClient.smooth((t - 288.0F) / 26.0F);
        }

        Vec3 center = CommandBlockFinaleClient.anchorPos();
        VertexConsumer beams = consumers.getBuffer(RenderType.lightning());
        pose.pushPose();
        pose.translate(center.x - cam.x, center.y - cam.y, center.z - cam.z);
        Matrix4f mat = pose.last().pose();

        float domeRadius = 78.0F + webProgress * 28.0F;
        int outerColor = victory
                ? FastColor.ARGB32.color(Math.round(webProgress * 175.0F), 255, 30, 82)
                : FastColor.ARGB32.color(Math.round(webProgress * 180.0F), 196, 56, 255);
        int innerColor = FastColor.ARGB32.color(Math.round(webProgress * 210.0F), 255, 245, 255);

        int rings = 4;
        int segs = 12;
        Vector3f[][] pts = new Vector3f[rings][segs];
        RandomSource rng = RandomSource.create(victory ? 7711L : 3349L);
        for (int r = 0; r < rings; r++) {
            float elev = -0.05F + r * 0.30F;
            float ringRad = domeRadius * Mth.cos(elev);
            float y = domeRadius * Mth.sin(elev) + 16.0F;
            for (int s = 0; s < segs; s++) {
                float baseAng = (s / (float) segs) * Mth.TWO_PI + (r % 2) * (Mth.PI / segs);
                float ang = baseAng + (rng.nextFloat() - 0.5F) * 0.28F;
                float jy = (rng.nextFloat() - 0.5F) * 10.0F;
                float jr = ringRad * (0.88F + rng.nextFloat() * 0.22F);
                pts[r][s] = new Vector3f(Mth.cos(ang) * jr, y + jy, Mth.sin(ang) * jr);
            }
        }

        float outerWidth = 1.05F + webProgress * 0.70F;
        float innerWidth = 0.36F + webProgress * 0.22F;
        int maxRing = Math.max(1, Math.round(webProgress * rings));
        for (int r = 0; r < maxRing; r++) {
            for (int s = 0; s < segs; s++) {
                Vector3f a = pts[r][s];
                Vector3f b = pts[r][(s + 1) % segs];
                drawThickRibbon(beams, mat, a, b, outerWidth, outerColor);
                drawThickRibbon(beams, mat, a, b, innerWidth, innerColor);
                if (r + 1 < maxRing) {
                    Vector3f upA = pts[r + 1][s];
                    drawThickRibbon(beams, mat, a, upA, outerWidth, outerColor);
                    drawThickRibbon(beams, mat, a, upA, innerWidth, innerColor);
                }
            }
        }
        pose.popPose();
    }

    // ==================== 5. 干净利落的地面 6×6 网格扫描线（无遮挡竖柱） ====================

    private static void renderChunkGridScanner(PoseStack pose, MultiBufferSource consumers, Vec3 cam, float t) {
        boolean victory = CommandBlockFinaleClient.isVictory();
        float alpha;
        float sweep;
        if (victory) {
            if (t < 210.0F || t > 340.0F) {
                return;
            }
            float in = CommandBlockFinaleClient.smooth((t - 210.0F) / 10.0F);
            float out = 1.0F - CommandBlockFinaleClient.smooth((t - 310.0F) / 30.0F);
            alpha = in * out;
            sweep = CommandBlockFinaleClient.smooth((t - 210.0F) / 32.0F);
        } else {
            if (t < 124.0F || t > 268.0F) {
                return;
            }
            float in = CommandBlockFinaleClient.smooth((t - 124.0F) / 10.0F);
            float out = 1.0F - CommandBlockFinaleClient.smooth((t - 236.0F) / 32.0F);
            alpha = in * out * 0.85F;
            sweep = CommandBlockFinaleClient.smooth((t - 124.0F) / 36.0F);
        }
        if (alpha <= 0.01F) {
            return;
        }

        Vec3 ground = CommandBlockFinaleClient.groundPos();
        float span = Math.max(CommandBlockFinaleClient.arenaRadius() * 1.30F, 48.0F) * (0.25F + sweep * 0.75F);
        int cell = CommandBlockFinaleClient.SLAB_CELL_SIZE;
        int minX = Math.floorDiv(Mth.floor(ground.x - span), cell) * cell;
        int maxX = Math.floorDiv(Mth.floor(ground.x + span), cell) * cell;
        int minZ = Math.floorDiv(Mth.floor(ground.z - span), cell) * cell;
        int maxZ = Math.floorDiv(Mth.floor(ground.z + span), cell) * cell;

        VertexConsumer beams = consumers.getBuffer(RenderType.lightning());
        pose.pushPose();
        pose.translate(-cam.x, -cam.y, -cam.z);
        Matrix4f mat = pose.last().pose();

        int cyanCol = FastColor.ARGB32.color(Math.round(alpha * 155.0F), 52, 238, 255);
        int accentCol = FastColor.ARGB32.color(Math.round(alpha * 180.0F),
                victory ? 255 : 210, victory ? 34 : 68, victory ? 88 : 255);

        float baseY = (float) ground.y + 0.30F;
        float lineW = 0.16F;

        for (int x = minX; x <= maxX; x += cell) {
            boolean major = Math.floorMod(x, cell * 2) == 0;
            int col = major ? accentCol : cyanCol;
            drawHorizontalStrip(beams, mat, x, baseY, minZ, x, baseY, maxZ, major ? lineW * 1.45F : lineW, col);
        }
        for (int z = minZ; z <= maxZ; z += cell) {
            boolean major = Math.floorMod(z, cell * 2) == 0;
            int col = major ? accentCol : cyanCol;
            drawHorizontalStrip(beams, mat, minX, baseY, z, maxX, baseY, z, major ? lineW * 1.45F : lineW, col);
        }
        pose.popPose();
    }

    // ==================== 6. 3D 扩张冲击波环 ====================

    private static void renderShockRings(PoseStack pose, MultiBufferSource consumers, Vec3 cam, float partial) {
        var rings = CommandBlockFinaleClient.INSTANCE.shockRings;
        if (rings.isEmpty()) {
            return;
        }
        VertexConsumer beams = consumers.getBuffer(RenderType.lightning());
        for (CommandBlockFinaleClient.ShockRing ring : rings) {
            float age = ring.age + partial;
            float life = Mth.clamp(age / Math.max(1.0F, ring.maxAge), 0.0F, 1.0F);
            if (life >= 1.0F) {
                continue;
            }
            float radius = ring.startRadius + age * ring.expandPerTick;
            float alpha = (1.0F - life) * (1.0F - life);
            int r = FastColor.ARGB32.red(ring.argb);
            int g = FastColor.ARGB32.green(ring.argb);
            int b = FastColor.ARGB32.blue(ring.argb);
            int col = FastColor.ARGB32.color(Math.round(alpha * 195.0F), r, g, b);
            int core = FastColor.ARGB32.color(Math.round(alpha * 230.0F), 255, 255, 255);

            pose.pushPose();
            pose.translate(ring.center.x - cam.x, ring.center.y - cam.y, ring.center.z - cam.z);
            Matrix4f mat = pose.last().pose();
            int segs = 48;
            float band = 1.2F + life * 2.4F;
            for (int i = 0; i < segs; i++) {
                float a0 = (i / (float) segs) * Mth.TWO_PI;
                float a1 = ((i + 1) / (float) segs) * Mth.TWO_PI;
                float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
                float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
                float rIn = Math.max(0.2F, radius - band);
                float rOut = radius + band;
                quad(beams, mat, c0 * rIn, 0, s0 * rIn, c0 * rOut, 0, s0 * rOut,
                        c1 * rOut, 0, s1 * rOut, c1 * rIn, 0, s1 * rIn, col);
                quad(beams, mat, c0 * radius, -band * 0.45F, s0 * radius, c0 * radius, band * 0.45F, s0 * radius,
                        c1 * radius, band * 0.45F, s1 * radius, c1 * radius, -band * 0.45F, s1 * radius, core);
            }
            pose.popPose();
        }
    }

    // ==================== 7. 深渊核心柱与旋转碎片旋涡 ====================

    private static void renderVictoryAbyssVortex(PoseStack pose, MultiBufferSource consumers, Vec3 cam, float t) {
        Vec3 ground = CommandBlockFinaleClient.groundPos();
        float p = CommandBlockFinaleClient.smooth((t - 292.0F) / 24.0F);
        VertexConsumer beams = consumers.getBuffer(RenderType.lightning());
        VertexConsumer quads = consumers.getBuffer(RenderType.debugQuads());

        pose.pushPose();
        pose.translate(ground.x - cam.x, ground.y - cam.y, ground.z - cam.z);
        Matrix4f mat = pose.last().pose();

        int pillarOuter = FastColor.ARGB32.color(Math.round(p * 170.0F), 255, 24, 68);
        int pillarCore = FastColor.ARGB32.color(Math.round(p * 225.0F), 255, 240, 248);
        drawAdditiveBox(beams, mat, -1.2F, -54.0F, -1.2F, 1.2F, 48.0F, 1.2F, pillarOuter);
        drawAdditiveBox(beams, mat, -0.48F, -54.0F, -0.48F, 0.48F, 48.0F, 0.48F, pillarCore);

        int count = 36;
        for (int i = 0; i < count; i++) {
            float seed = i * 1.6180339F;
            float orbitAng = seed * 6.283F + t * (0.036F + (i % 5) * 0.009F);
            float radius = 8.0F + (i % 10) * 3.0F;
            float y = -((t * 0.72F + i * 2.9F) % 52.0F) + 2.0F;
            float sx = Mth.cos(orbitAng) * radius;
            float sz = Mth.sin(orbitAng) * radius;
            pose.pushPose();
            pose.translate(sx, y, sz);
            pose.mulPose(Axis.YP.rotationDegrees(-orbitAng * Mth.RAD_TO_DEG));
            pose.mulPose(Axis.XP.rotationDegrees(t * 4.5F + i * 23.0F));
            if (i % 5 == 0) {
                drawMissingTextureCube(quads, pose.last().pose(), 0.65F);
            } else {
                int col = (i % 2 == 0) ? 0xBBFF2455 : 0xBBB430FF;
                drawAdditiveBox(beams, pose.last().pose(), -0.78F, -0.22F, -0.38F, 0.78F, 0.22F, 0.38F, col);
            }
            pose.popPose();
        }
        pose.popPose();
    }

    // ==================== 8. 卡点巨型落雷 + 纤细天基猩红光柱 + 爆碎能量穹顶 ====================

    private static void renderSkyLightningBolts(PoseStack pose, MultiBufferSource consumers, Vec3 cam, float t) {
        boolean victory = CommandBlockFinaleClient.isVictory();
        // 仅在关键高潮与砸地瞬间降下落雷，避免常驻雷电挡住地图画面！
        boolean activeWindow;
        if (victory) {
            boolean nearTitanLand = false;
            for (int drop : CommandBlockFinaleClient.TITAN_DROP_TICKS) {
                float land = drop + CommandBlockFinaleClient.TITAN_FALL_TICKS;
                if (t >= land && t < land + 4.5F) {
                    nearTitanLand = true;
                    break;
                }
            }
            activeWindow = nearTitanLand || (t >= 292.0F && t < 312.0F) || (t >= 334.0F && t < 346.0F);
        } else {
            activeWindow = (t >= 86.0F && t < 106.0F) || (t >= 216.0F && t < 234.0F) || (t >= 258.0F && t < 272.0F);
        }
        if (!activeWindow) {
            return;
        }
        Vec3 anchor = CommandBlockFinaleClient.anchorPos();
        Vec3 ground = CommandBlockFinaleClient.groundPos();
        float span = Math.max(CommandBlockFinaleClient.arenaRadius() * 0.90F, 26.0F);
        VertexConsumer beams = consumers.getBuffer(RenderType.lightning());

        int boltCount = 4;
        int seedFrame = (int) (t * 0.65F);
        RandomSource rng = RandomSource.create(seedFrame * 31337L + (victory ? 991L : 443L));
        int outerColor = victory ? 0xCCFF1C40 : 0xCCD24CFF;
        int coreColor = 0xEEFFFFFF;

        pose.pushPose();
        pose.translate(-cam.x, -cam.y, -cam.z);
        Matrix4f mat = pose.last().pose();

        for (int b = 0; b < boltCount; b++) {
            double ang = rng.nextDouble() * Math.PI * 2.0D;
            double dist = (0.35D + rng.nextDouble() * 0.65D) * span;
            Vector3f start = new Vector3f((float) anchor.x, (float) anchor.y, (float) anchor.z);
            Vector3f end = new Vector3f(
                    (float) (ground.x + Math.cos(ang) * dist),
                    (float) (ground.y - (victory && t > 292.0F ? 22.0D : 0.0D)),
                    (float) (ground.z + Math.sin(ang) * dist));
            int segments = 7;
            Vector3f prev = start;
            for (int s = 1; s <= segments; s++) {
                float frac = s / (float) segments;
                Vector3f next = new Vector3f(
                        Mth.lerp(frac, start.x, end.x),
                        Mth.lerp(frac, start.y, end.y),
                        Mth.lerp(frac, start.z, end.z));
                if (s < segments) {
                    float jag = 3.8F;
                    next.add((rng.nextFloat() - 0.5F) * jag, (rng.nextFloat() - 0.5F) * jag * 0.5F,
                            (rng.nextFloat() - 0.5F) * jag);
                }
                drawThickRibbon(beams, mat, prev, next, 0.78F, outerColor);
                drawThickRibbon(beams, mat, prev, next, 0.28F, coreColor);
                prev = next;
            }
        }
        pose.popPose();
    }

    private static void renderVictoryOrbitalBeam(PoseStack pose, MultiBufferSource consumers, Vec3 cam, float t) {
        Vec3 anchor = CommandBlockFinaleClient.anchorPos();
        Vec3 ground = CommandBlockFinaleClient.groundPos();
        float enter = CommandBlockFinaleClient.smooth((t - 70.0F) / 10.0F);
        float boost = t >= 292.0F ? CommandBlockFinaleClient.smooth((t - 292.0F) / 12.0F) : 0.0F;
        float radius = (0.95F + boost * 1.45F) * enter + Mth.sin(t * 1.2F) * 0.14F;
        float bottomY = (float) ground.y - (t >= 292.0F ? 52.0F : 1.0F);
        float topY = (float) anchor.y;

        VertexConsumer beams = consumers.getBuffer(RenderType.lightning());
        pose.pushPose();
        pose.translate(anchor.x - cam.x, -cam.y, anchor.z - cam.z);
        pose.mulPose(Axis.YP.rotationDegrees(t * 4.0F));
        Matrix4f mat = pose.last().pose();

        int outer = FastColor.ARGB32.color(Math.round(enter * 135.0F), 255, 22, 56);
        int mid = FastColor.ARGB32.color(Math.round(enter * 185.0F), 255, 95, 130);
        int core = FastColor.ARGB32.color(Math.round(enter * 230.0F), 255, 245, 250);
        drawAdditiveBox(beams, mat, -radius, bottomY, -radius, radius, topY, radius, outer);
        drawAdditiveBox(beams, mat, -radius * 0.55F, bottomY, -radius * 0.55F, radius * 0.55F, topY, radius * 0.55F, mid);
        drawAdditiveBox(beams, mat, -radius * 0.25F, bottomY, -radius * 0.25F, radius * 0.25F, topY, radius * 0.25F, core);
        pose.popPose();
    }

    private static void renderShatterBlastDome(PoseStack pose, MultiBufferSource consumers, Vec3 cam, float t) {
        float age = t - 90.0F;
        float life = Mth.clamp(age / 44.0F, 0.0F, 1.0F);
        if (life >= 1.0F) {
            return;
        }
        Vec3 anchor = CommandBlockFinaleClient.anchorPos();
        float radius = 4.0F + (float) Math.pow(life, 0.72D) * 74.0F;
        float alpha = (1.0F - life) * (1.0F - life);
        int col = FastColor.ARGB32.color(Math.round(alpha * 155.0F), 210, 68, 255);
        int core = FastColor.ARGB32.color(Math.round(alpha * 210.0F), 255, 240, 255);

        VertexConsumer beams = consumers.getBuffer(RenderType.lightning());
        pose.pushPose();
        pose.translate(anchor.x - cam.x, anchor.y - cam.y, anchor.z - cam.z);
        pose.mulPose(Axis.YP.rotationDegrees(age * 2.0F));
        Matrix4f mat = pose.last().pose();

        int lonSegs = 16;
        int latSegs = 6;
        for (int lat = 1; lat < latSegs; lat++) {
            float phi = (lat / (float) latSegs - 0.5F) * Mth.PI;
            float y = Mth.sin(phi) * radius;
            float rr = Mth.cos(phi) * radius;
            for (int lon = 0; lon < lonSegs; lon++) {
                float a0 = (lon / (float) lonSegs) * Mth.TWO_PI;
                float a1 = ((lon + 1) / (float) lonSegs) * Mth.TWO_PI;
                Vector3f p0 = new Vector3f(Mth.cos(a0) * rr, y, Mth.sin(a0) * rr);
                Vector3f p1 = new Vector3f(Mth.cos(a1) * rr, y, Mth.sin(a1) * rr);
                drawThickRibbon(beams, mat, p0, p1, 0.85F, col);
                drawThickRibbon(beams, mat, p0, p1, 0.28F, core);
            }
        }
        pose.popPose();
    }

    // ==================== 几何绘制辅助 ====================

    private static void drawMissingTextureCube(VertexConsumer consumer, Matrix4f mat, float h) {
        int mag = 0xFFFF00FF;
        int blk = 0xFF0A040E;
        drawCheckerFaceZ(consumer, mat, h, h, mag, blk);
        drawCheckerFaceZ(consumer, mat, -h, h, blk, mag);
        drawCheckerFaceX(consumer, mat, h, h, mag, blk);
        drawCheckerFaceX(consumer, mat, -h, h, blk, mag);
        drawCheckerFaceY(consumer, mat, h, h, mag, blk);
        drawCheckerFaceY(consumer, mat, -h, h, blk, mag);
    }

    private static void drawCheckerFaceZ(VertexConsumer c, Matrix4f m, float z, float h, int cA, int cB) {
        quad(c, m, -h, 0, z, 0, 0, z, 0, h, z, -h, h, z, cA);
        quad(c, m, 0, 0, z, h, 0, z, h, h, z, 0, h, z, cB);
        quad(c, m, -h, -h, z, 0, -h, z, 0, 0, z, -h, 0, z, cB);
        quad(c, m, 0, -h, z, h, -h, z, h, 0, z, 0, 0, z, cA);
    }

    private static void drawCheckerFaceX(VertexConsumer c, Matrix4f m, float x, float h, int cA, int cB) {
        quad(c, m, x, 0, -h, x, 0, 0, x, h, 0, x, h, -h, cA);
        quad(c, m, x, 0, 0, x, 0, h, x, h, h, x, h, 0, cB);
        quad(c, m, x, -h, -h, x, -h, 0, x, 0, 0, x, 0, -h, cB);
        quad(c, m, x, -h, 0, x, -h, h, x, 0, h, x, 0, 0, cA);
    }

    private static void drawCheckerFaceY(VertexConsumer c, Matrix4f m, float y, float h, int cA, int cB) {
        quad(c, m, -h, y, -h, 0, y, -h, 0, y, 0, -h, y, 0, cA);
        quad(c, m, 0, y, -h, h, y, -h, h, y, 0, 0, y, 0, cB);
        quad(c, m, -h, y, 0, 0, y, 0, 0, y, h, -h, y, h, cB);
        quad(c, m, 0, y, 0, h, y, 0, h, y, h, 0, y, h, cA);
    }

    private static void drawSolidBox(VertexConsumer c, Matrix4f m,
            float x0, float y0, float z0, float x1, float y1, float z1, int argb) {
        quad(c, m, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, argb);
        quad(c, m, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, argb);
        quad(c, m, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, argb);
        quad(c, m, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, argb);
        quad(c, m, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, argb);
        quad(c, m, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, argb);
    }

    private static void drawAdditiveBox(VertexConsumer c, Matrix4f m,
            float x0, float y0, float z0, float x1, float y1, float z1, int argb) {
        drawSolidBox(c, m, x0, y0, z0, x1, y1, z1, argb);
    }

    private static void drawThickRibbon(VertexConsumer c, Matrix4f m, Vector3f a, Vector3f b, float width, int argb) {
        Vector3f dir = new Vector3f(b.x - a.x, b.y - a.y, b.z - a.z);
        if (dir.lengthSquared() < 1.0E-4F) {
            return;
        }
        dir.normalize();
        Vector3f up = Math.abs(dir.y) > 0.9F ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0);
        Vector3f side1 = new Vector3f(dir).cross(up).normalize().mul(width * 0.5F);
        Vector3f side2 = new Vector3f(dir).cross(side1).normalize().mul(width * 0.5F);

        quad(c, m,
                a.x - side1.x, a.y - side1.y, a.z - side1.z,
                a.x + side1.x, a.y + side1.y, a.z + side1.z,
                b.x + side1.x, b.y + side1.y, b.z + side1.z,
                b.x - side1.x, b.y - side1.y, b.z - side1.z, argb);
        quad(c, m,
                a.x - side2.x, a.y - side2.y, a.z - side2.z,
                a.x + side2.x, a.y + side2.y, a.z + side2.z,
                b.x + side2.x, b.y + side2.y, b.z + side2.z,
                b.x - side2.x, b.y - side2.y, b.z - side2.z, argb);
    }

    private static void drawHorizontalStrip(VertexConsumer c, Matrix4f m,
            float x0, float y, float z0, float x1, float y1, float z1, float halfW, int argb) {
        if (Math.abs(x1 - x0) > Math.abs(z1 - z0)) {
            quad(c, m, x0, y, z0 - halfW, x0, y, z0 + halfW, x1, y1, z1 + halfW, x1, y1, z1 - halfW, argb);
        } else {
            quad(c, m, x0 - halfW, y, z0, x0 + halfW, y, z0, x1 + halfW, y1, z1, x1 - halfW, y1, z1, argb);
        }
    }

    private static void quad(VertexConsumer c, Matrix4f m,
            float x1, float y1, float z1,
            float x2, float y2, float z2,
            float x3, float y3, float z3,
            float x4, float y4, float z4, int argb) {
        c.addVertex(m, x1, y1, z1).setColor(argb);
        c.addVertex(m, x2, y2, z2).setColor(argb);
        c.addVertex(m, x3, y3, z3).setColor(argb);
        c.addVertex(m, x4, y4, z4).setColor(argb);
        c.addVertex(m, x4, y4, z4).setColor(argb);
        c.addVertex(m, x3, y3, z3).setColor(argb);
        c.addVertex(m, x2, y2, z2).setColor(argb);
        c.addVertex(m, x1, y1, z1).setColor(argb);
    }
}
