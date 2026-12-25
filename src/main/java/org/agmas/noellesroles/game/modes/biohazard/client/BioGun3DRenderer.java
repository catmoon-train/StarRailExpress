package org.agmas.noellesroles.game.modes.biohazard.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import io.wifi.StarRailExpressID;
import io.wifi.starrailexpress.client.render.TMMRenderLayers;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.modes.biohazard.combat.BiohazardGunSpec;
import org.agmas.noellesroles.game.modes.biohazard.content.BioGunItem;
import org.agmas.noellesroles.game.modes.biohazard.content.BiohazardItems;

@Environment(EnvType.CLIENT)
public final class BioGun3DRenderer {
    private static final ResourceLocation PALETTE_TEX = Noellesroles.id("textures/item/bio_gun_palette.png");
    private static final ResourceLocation GUNSHOT_TEX = StarRailExpressID.watheId("textures/particle/gunshot.png");

    // 4x4 调色板网格下标 (bx, by)
    private static final int MAT_GUNMETAL = 0;
    private static final int MAT_STEEL = 1;
    private static final int MAT_POLYMER = 2;
    private static final int MAT_TITANIUM = 3;
    private static final int MAT_BRASS = 7;
    private static final int MAT_OLIVE = 8;
    private static final int MAT_CYAN_LENS = 10;

    private BioGun3DRenderer() {}

    // 独立原版模型，避免 PlayerRenderer.setupAnim 把第三人称的持枪旋转再叠到第一人称。
    private static final class Arms {
        static final ModelPart WIDE = Minecraft.getInstance().getEntityModels().bakeLayer(ModelLayers.PLAYER);
        static final ModelPart SLIM = Minecraft.getInstance().getEntityModels().bakeLayer(ModelLayers.PLAYER_SLIM);
    }

    public static void register() {
        for (BiohazardGunSpec spec : BiohazardGunSpec.values()) {
            BuiltinItemRendererRegistry.INSTANCE.register(BiohazardItems.itemForGun(spec), BioGun3DRenderer::render);
        }
    }

    private static void render(ItemStack stack, ItemDisplayContext mode, PoseStack poseStack,
                               MultiBufferSource buffer, int light, int overlay) {
        if (!(stack.getItem() instanceof BioGunItem gunItem)) {
            return;
        }
        BiohazardGunSpec spec = gunItem.spec();
        LivingEntity owner = mode == ItemDisplayContext.GUI ? null : BioGunClientAnimState.CURRENT_RENDER_OWNER.get();
        BioGunClientAnimState.SampledAnim anim = owner != null
                ? BioGunClientAnimState.sample(owner.getUUID())
                : BioGunClientAnimState.sample(null);

        if (mode.firstPerson() && spec.hasScopeOverlay() && !anim.reloading && anim.adsProgress > 0.72F) {
            return;
        }

        poseStack.pushPose();
        poseStack.translate(0.5F, 0.5F, 0.5F);
        BioGunModel model = BioGunModel.of(spec);
        applyDisplayTransform(spec, model, mode, poseStack);
        VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(model.texture));
        float bolt = Math.max(0.0F, anim.boltTravel);
        float magDrop = 0.0F;
        float magTilt = 0.0F;
        if (anim.reloadWeight > 0) {
            float p = anim.reloadProgress;
            float arc = smooth(p, 0.12F, 0.36F) * (1 - smooth(p, 0.49F, 0.68F)) * anim.reloadWeight;
            magDrop = arc * (spec.isDrumFed() ? 0.22F : 0.27F);
            magTilt = arc * (spec.isSidearm() ? -12 : 18);
            if (p > 0.72F && p < 0.96F) {
                bolt = Mth.lerp(anim.reloadWeight, bolt, Mth.sin(((p - 0.72F) / 0.24F) * (float) Math.PI));
            }
        }

        int charge = BioGunItem.isBreachStack(stack) ? -1 : spec.hasInfiniteClip() ? 100
                : Math.round(100.0F * BioGunItem.getAmmo(stack, spec) / spec.magSize);
        int side = mode == ItemDisplayContext.FIRST_PERSON_LEFT_HAND || mode == ItemDisplayContext.THIRD_PERSON_LEFT_HAND ? -1 : 1;
        model.render(poseStack, vc, light, overlay, anim, bolt, magDrop, magTilt, charge, side);

        if (anim.muzzleFlash > 0.02F && (mode.firstPerson() || mode == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                || mode == ItemDisplayContext.THIRD_PERSON_LEFT_HAND)) {
            float alternate = (anim.shotSeq & 1) == 0 ? 1 : -1;
            float x = switch (spec) {
                case DUET, DRIFT -> 0.034F;
                case RIFT -> 0.041F;
                case TIDE -> 0.044F;
                default -> 0;
            };
            float y = switch (spec) {
                case TWIN, CROWN, FORGE -> 0.074F + 0.034F * alternate;
                default -> 0.081F;
            };
            VertexConsumer flash = buffer.getBuffer(TMMRenderLayers.additive(GUNSHOT_TEX));
            drawMuzzleFlash(poseStack, flash, x * alternate, y, -model.front * 0.001F, anim.muzzleFlash, anim.shotSeq, spec);
            if (spec == BiohazardGunSpec.DUET || spec == BiohazardGunSpec.DRIFT) {
                drawMuzzleFlash(poseStack, flash, -x * alternate, y, -model.front * 0.001F, anim.muzzleFlash, anim.shotSeq + 1, spec);
            }
        }

        if (mode.firstPerson() && owner instanceof AbstractClientPlayer cp && !cp.isInvisible()) {
            drawFirstPersonHands(poseStack, buffer, light, cp, mode, spec, anim, bolt, magDrop);
        }

        poseStack.popPose();
    }

    private static float smooth(float p, float start, float end) {
        float u = Mth.clamp((p - start) / (end - start), 0, 1);
        return u * u * (3 - 2 * u);
    }

    private static void applyDisplayTransform(BiohazardGunSpec spec, BioGunModel model, ItemDisplayContext mode, PoseStack ps) {
        float center = (model.front - model.rear) * 0.0005F;
        float fit = Math.min(2.06F, 906.0F / (model.front + model.rear));
        if (mode == ItemDisplayContext.GUI) {
            ps.mulPose(Axis.ZP.rotationDegrees(14));
            ps.mulPose(Axis.XP.rotationDegrees(13));
            ps.mulPose(Axis.YP.rotationDegrees(-90));
            ps.scale(fit, fit * 1.08F, fit);
            ps.translate(0, spec.hasScopeOverlay() ? -0.055F : 0.007F, center);
        } else if (mode == ItemDisplayContext.GROUND || mode == ItemDisplayContext.FIXED) {
            float s = Math.min(fit, 1.05F);
            ps.scale(s, s, s);
            ps.translate(0, 0, center);
        } else if (mode == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND || mode == ItemDisplayContext.THIRD_PERSON_LEFT_HAND) {
            int sign = mode == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND ? 1 : -1;
            // 抵消 ItemInHandLayer 和 bio_gun_base 的偏移，将握把中心放在拳心（距肩 8.5 像素）。
            // 左右手的横向定位和细臂修正仍由原版负责，模型的 -Z 已沿手臂向前。
            ps.translate(0, -4F / (16F * 0.95F), 3F / (16F * 0.95F));
            ps.mulPose(Axis.YP.rotation(-sign * BioGunThirdPersonPose.INWARD_YAW));
            float s = spec.isSidearm() ? 0.94F : spec.isDrumFed() ? 0.90F : 0.97F;
            ps.scale(s, s, s);
            ps.translate(0, 0.060F, -0.026F);
        } else if (!mode.firstPerson()) {
            ps.translate(0, -0.048F, 0.068F);
            float s = spec.isSidearm() ? 0.94F : spec.isDrumFed() ? 0.90F : 0.97F;
            ps.scale(s, s, s);
        }
    }

    private static void drawFirstPersonHands(
            PoseStack ps, MultiBufferSource buffer, int light, AbstractClientPlayer cp,
            ItemDisplayContext mode, BiohazardGunSpec spec, BioGunClientAnimState.SampledAnim anim,
            float bolt, float magDrop) {
        boolean mainIsRight = mode == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND;
        int side = mainIsRight ? 1 : -1;
        boolean slim = cp.getSkin().model() == PlayerSkin.Model.SLIM;
        ModelPart arms = slim ? Arms.SLIM : Arms.WIDE;

        BioGunModel model = BioGunModel.of(spec);
        float mainZ = spec.isSidearm() ? 0.035F : 0.047F;
        renderSkinnedArm(ps, buffer, light, cp, arms, mainIsRight,
                0.039F * side, -0.078F, mainZ, -59, 21 * side, 4 * side, 0.62F);
        if (mainIsRight != (cp.getMainArm() == HumanoidArm.RIGHT) || !cp.getOffhandItem().isEmpty()) return;
        if (!spec.isTwoHandedGrip() && anim.reloadWeight == 0) return;

        boolean brace = model.support == 0;
        float offX = brace ? -0.068F : -0.041F;
        float offY = brace ? -0.109F : -0.047F;
        float offZ = brace ? 0.034F : -model.support * 0.001F;
        if (spec == BiohazardGunSpec.SHOTGUN || spec == BiohazardGunSpec.DRIFT) offZ += bolt * 0.083F;
        float yaw = brace ? -19 : -34;
        float roll = -12;
        if (anim.reloadWeight > 0) {
            float p = anim.reloadProgress;
            float reach = smooth(p, 0, 0.15F) * (1 - smooth(p, 0.86F, 1)) * anim.reloadWeight;
            float rack = spec.hasRevolvingCylinder() ? 0 : smooth(p, 0.66F, 0.79F);
            float targetY = spec.hasRevolvingCylinder() ? 0.012F : -0.118F - magDrop;
            float targetX = spec.hasRevolvingCylinder() ? -0.082F - magDrop * 0.375F : -0.043F - magDrop * 0.13F;
            offX = Mth.lerp(reach, offX, Mth.lerp(rack, targetX, -0.072F));
            offY = Mth.lerp(reach, offY, Mth.lerp(rack, targetY, 0.054F));
            offZ = Mth.lerp(reach, offZ, Mth.lerp(rack, -model.cell * 0.001F, -0.045F + bolt * 0.06F));
            if (!spec.isTwoHandedGrip()) offY -= (1 - reach) * 0.55F;
            roll -= 20 * reach;
            yaw += 9 * reach;
        }
        renderSkinnedArm(ps, buffer, light, cp, arms, !mainIsRight,
                offX * side, offY, offZ, -57, yaw * side, roll * side, 0.57F);
    }

    private static void renderSkinnedArm(
            PoseStack ps, MultiBufferSource buffer, int light,
            AbstractClientPlayer cp, ModelPart arms, boolean rightArm,
            float fistX, float fistY, float fistZ,
            float pitchBackDeg, float yawInDeg, float rollDeg, float armScale) {
        ps.pushPose();
        ps.translate(fistX, fistY, fistZ);
        if (yawInDeg != 0.0F) {
            ps.mulPose(Axis.YP.rotationDegrees(yawInDeg));
        }
        ps.mulPose(Axis.XP.rotationDegrees(180.0F + pitchBackDeg));
        if (rollDeg != 0.0F) {
            ps.mulPose(Axis.ZP.rotationDegrees(rollDeg));
        }
        // 原版模型 Y 轴向下，手臂含肩部偏移；拳心在手臂末端向内两像素。
        boolean slim = arms == Arms.SLIM;
        float centerX = (rightArm ? -1 : 1) * (slim ? 5.5F : 6.0F);
        ps.scale(-armScale, -armScale * 1.32F, armScale);
        ps.translate(-centerX / 16, -10.0F / 16, 0);
        var skin = cp.getSkin().texture();
        arms.getChild(rightArm ? "right_arm" : "left_arm").render(ps,
                buffer.getBuffer(RenderType.entitySolid(skin)), light, OverlayTexture.NO_OVERLAY);
        if (cp.isModelPartShown(rightArm ? PlayerModelPart.RIGHT_SLEEVE : PlayerModelPart.LEFT_SLEEVE)) {
            arms.getChild(rightArm ? "right_sleeve" : "left_sleeve").render(ps,
                    buffer.getBuffer(RenderType.entityTranslucent(skin)), light, OverlayTexture.NO_OVERLAY);
        }
        ps.popPose();
    }

    private static void drawMuzzleFlash(PoseStack ps, VertexConsumer vc, float x, float y, float z,
                                        float intensity, int shotSeq, BiohazardGunSpec spec) {
        int fullBright = 0x00F000F0;
        int ov = OverlayTexture.NO_OVERLAY;
        float size = (spec.hasScopeOverlay() ? 0.25F
                : (spec.pellets > 1 || spec.profile == BiohazardGunSpec.MAGNUM ? 0.21F
                : (spec.isSuppressed() ? 0.11F : 0.17F))) * (0.65F + 0.35F * intensity);
        float len = size * 1.45F;
        int a = Mth.clamp((int) ((spec.isSuppressed() ? 165 : 240) * intensity), 24, 255);
        boolean plasma = spec.hasChainArc() || spec == BiohazardGunSpec.RIFT || spec == BiohazardGunSpec.TIDE;
        int r = plasma ? 120 : 255;
        int g = plasma ? 235 : 242;
        int b = plasma ? 255 : 210;

        ps.pushPose();
        ps.translate(x, y, z - 0.015F);
        ps.mulPose(Axis.ZP.rotationDegrees((shotSeq * 53.0F) % 360.0F));
        PoseStack.Pose frontPose = ps.last();
        texturedQuad(vc, frontPose,
                -size, -size, 0.0F,
                size, -size, 0.0F,
                size, size, 0.0F,
                -size, size, 0.0F,
                0.0F, 0.0F, 1.0F, r, g, b, a, fullBright, ov);
        texturedQuad(vc, frontPose,
                -size * 0.72F, 0.0F, 0.0F,
                size * 0.72F, 0.0F, 0.0F,
                size * 0.45F, 0.0F, -len,
                -size * 0.45F, 0.0F, -len,
                0.0F, 1.0F, 0.0F, r, g, b, (int) (a * 0.85F), fullBright, ov);
        texturedQuad(vc, frontPose,
                0.0F, -size * 0.72F, 0.0F,
                0.0F, size * 0.72F, 0.0F,
                0.0F, size * 0.45F, -len,
                0.0F, -size * 0.45F, -len,
                1.0F, 0.0F, 0.0F, r, g, b, (int) (a * 0.85F), fullBright, ov);
        ps.popPose();
    }

    static void drawGunFace(PoseStack.Pose pose, VertexConsumer vc, int light, int overlay, int mat, BioGunModel.Face face) {
        float u = (mat & 3) * 0.25F, v = (mat >> 2) * 0.25F;
        gunVertex(vc, pose, face, face.a(), u, v, light, overlay);
        gunVertex(vc, pose, face, face.b(), u, v, light, overlay);
        gunVertex(vc, pose, face, face.c(), u, v, light, overlay);
        gunVertex(vc, pose, face, face.d(), u, v, light, overlay);
    }

    private static void gunVertex(VertexConsumer vc, PoseStack.Pose pose, BioGunModel.Face face, BioGunModel.Vertex p,
                                  float u, float v, int light, int overlay) {
        int shade = face.shade();
        vc.addVertex(pose, p.x(), p.y(), p.z()).setColor(shade, shade, shade, 255).setUv(u + p.u(), v + p.v())
                .setOverlay(overlay).setLight(light).setNormal(pose, face.nx(), face.ny(), face.nz());
    }

    // 补给箱保留独立的调色板和方盒 UV。
    static void drawSupplyCase(PoseStack ps, MultiBufferSource buffers, int light, boolean airdrop) {
        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(PALETTE_TEX));
        int ov = OverlayTexture.NO_OVERLAY;
        int accent = airdrop ? MAT_CYAN_LENS : MAT_BRASS;
        int panel = airdrop ? MAT_STEEL : MAT_OLIVE;
        box(ps, vc, light, ov, MAT_POLYMER, -0.5F, 0, -0.34F, 1, 0.08F, 0.68F);
        box(ps, vc, light, ov, panel, -0.48F, 0.08F, -0.32F, 0.96F, 0.36F, 0.64F);
        box(ps, vc, light, ov, MAT_GUNMETAL, -0.5F, 0.44F, -0.34F, 1, 0.12F, 0.68F);
        box(ps, vc, light, ov, panel, -0.46F, 0.56F, -0.30F, 0.92F, 0.04F, 0.60F);
        for (int side = -1; side <= 1; side += 2) {
            float x = side * 0.32F;
            box(ps, vc, light, ov, MAT_POLYMER, x - 0.05F, 0.01F, -0.35F, 0.10F, 0.61F, 0.70F);
            box(ps, vc, light, ov, accent, x - 0.026F, 0.62F, -0.35F, 0.052F, 0.012F, 0.70F);
            for (int face = -1; face <= 1; face += 2) {
                box(ps, vc, light, ov, MAT_TITANIUM, x - 0.064F, 0.32F, face * 0.35F - 0.016F, 0.128F, 0.17F, 0.032F);
                box(ps, vc, 0xF000F0, ov, accent, x - 0.038F, 0.36F, face * 0.37F - 0.008F, 0.076F, 0.04F, 0.016F);
            }
        }
        box(ps, vc, light, ov, accent, -0.15F, 0.60F, -0.045F, 0.30F, 0.012F, 0.09F);
        box(ps, vc, light, ov, accent, -0.045F, 0.60F, -0.15F, 0.09F, 0.014F, 0.30F);
    }

    static void box(PoseStack ps, VertexConsumer vc, int light, int ov, int matIndex,
                            float x, float y, float z, float w, float h, float d) {
        int bx = matIndex & 3;
        int by = (matIndex >> 2) & 3;
        float u0 = bx * 0.25F + 0.025F;
        float u1 = (bx + 1) * 0.25F - 0.025F;
        float v0 = by * 0.25F + 0.025F;
        float v1 = (by + 1) * 0.25F - 0.025F;

        float x2 = x + w;
        float y2 = y + h;
        float z2 = z + d;
        PoseStack.Pose pose = ps.last();

        face(vc, pose, x, y2, z, x, y2, z2, x2, y2, z2, x2, y2, z, 0, 1, 0, u0, v0, u1, v1, light, ov, 255);
        face(vc, pose, x, y, z2, x, y, z, x2, y, z, x2, y, z2, 0, -1, 0, u0, v0, u1, v1, light, ov, 152);
        face(vc, pose, x2, y2, z, x2, y, z, x, y, z, x, y2, z, 0, 0, -1, u0, v0, u1, v1, light, ov, 224);
        face(vc, pose, x, y2, z2, x, y, z2, x2, y, z2, x2, y2, z2, 0, 0, 1, u0, v0, u1, v1, light, ov, 224);
        face(vc, pose, x, y2, z, x, y, z, x, y, z2, x, y2, z2, -1, 0, 0, u0, v0, u1, v1, light, ov, 196);
        face(vc, pose, x2, y2, z2, x2, y, z2, x2, y, z, x2, y2, z, 1, 0, 0, u0, v0, u1, v1, light, ov, 196);
    }

    private static void face(VertexConsumer vc, PoseStack.Pose pose,
                             float x1, float y1, float z1,
                             float x2, float y2, float z2,
                             float x3, float y3, float z3,
                             float x4, float y4, float z4,
                             float nx, float ny, float nz,
                             float u0, float v0, float u1, float v1,
                             int light, int ov, int shade) {
        vc.addVertex(pose, x1, y1, z1).setColor(shade, shade, shade, 255).setUv(u0, v0).setOverlay(ov).setLight(light).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, x2, y2, z2).setColor(shade, shade, shade, 255).setUv(u0, v1).setOverlay(ov).setLight(light).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, x3, y3, z3).setColor(shade, shade, shade, 255).setUv(u1, v1).setOverlay(ov).setLight(light).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, x4, y4, z4).setColor(shade, shade, shade, 255).setUv(u1, v0).setOverlay(ov).setLight(light).setNormal(pose, nx, ny, nz);
    }

    private static void texturedQuad(VertexConsumer vc, PoseStack.Pose pose,
                                     float x1, float y1, float z1,
                                     float x2, float y2, float z2,
                                     float x3, float y3, float z3,
                                     float x4, float y4, float z4,
                                     float nx, float ny, float nz,
                                     int r, int g, int b, int a, int light, int ov) {
        vc.addVertex(pose, x1, y1, z1).setColor(r, g, b, a).setUv(0.0F, 1.0F).setOverlay(ov).setLight(light).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, x2, y2, z2).setColor(r, g, b, a).setUv(1.0F, 1.0F).setOverlay(ov).setLight(light).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, x3, y3, z3).setColor(r, g, b, a).setUv(1.0F, 0.0F).setOverlay(ov).setLight(light).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, x4, y4, z4).setColor(r, g, b, a).setUv(0.0F, 0.0F).setOverlay(ov).setLight(light).setNormal(pose, nx, ny, nz);
    }
}
