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
import org.joml.Matrix4f;

@Environment(EnvType.CLIENT)
public final class BioGun3DRenderer {
    private static final ResourceLocation PALETTE_TEX = Noellesroles.id("textures/item/bio_gun_palette.png");
    private static final ResourceLocation GUNSHOT_TEX = StarRailExpressID.watheId("textures/particle/gunshot.png");

    // 4x4 调色板网格下标 (bx, by)
    private static final int MAT_GUNMETAL = 0;
    private static final int MAT_STEEL = 1;
    private static final int MAT_POLYMER = 2;
    private static final int MAT_TITANIUM = 3;
    private static final int MAT_WOOD = 4;
    private static final int MAT_WALNUT = 5;
    private static final int MAT_TAN = 6;
    private static final int MAT_BRASS = 7;
    private static final int MAT_OLIVE = 8;
    private static final int MAT_RED_SHELL = 9;
    private static final int MAT_CYAN_LENS = 10;
    private static final int MAT_TRITIUM = 11;
    private static final int MAT_RED_FIBER = 12;
    private static final int MAT_MUZZLE_GOLD = 13;
    private static final int MAT_CHROME = 14;
    private static final int MAT_BORE = 15;

    private BioGun3DRenderer() {}

    // 独立原版模型，避免 PlayerRenderer.setupAnim 把第三人称的持枪旋转再叠到第一人称。
    private static final class Arms {
        static final ModelPart WIDE = Minecraft.getInstance().getEntityModels().bakeLayer(ModelLayers.PLAYER);
        static final ModelPart SLIM = Minecraft.getInstance().getEntityModels().bakeLayer(ModelLayers.PLAYER_SLIM);
    }

    public static void register() {
        BuiltinItemRendererRegistry.INSTANCE.register(BiohazardItems.BIO_PISTOL, BioGun3DRenderer::render);
        BuiltinItemRendererRegistry.INSTANCE.register(BiohazardItems.BIO_AK47, BioGun3DRenderer::render);
        BuiltinItemRendererRegistry.INSTANCE.register(BiohazardItems.BIO_SMG, BioGun3DRenderer::render);
        BuiltinItemRendererRegistry.INSTANCE.register(BiohazardItems.BIO_SHOTGUN, BioGun3DRenderer::render);
        BuiltinItemRendererRegistry.INSTANCE.register(BiohazardItems.BIO_HEAVY_RIFLE, BioGun3DRenderer::render);
        BuiltinItemRendererRegistry.INSTANCE.register(BiohazardItems.BIO_MAGNUM, BioGun3DRenderer::render);
        BuiltinItemRendererRegistry.INSTANCE.register(BiohazardItems.BIO_M4A1, BioGun3DRenderer::render);
        BuiltinItemRendererRegistry.INSTANCE.register(BiohazardItems.BIO_LMG, BioGun3DRenderer::render);
        BuiltinItemRendererRegistry.INSTANCE.register(BiohazardItems.BIO_PLASMA_RIFLE, BioGun3DRenderer::render);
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
        applyDisplayTransform(spec, mode, poseStack);

        VertexConsumer vc = buffer.getBuffer(RenderType.entityCutoutNoCull(PALETTE_TEX));
        float bolt = Math.max(0.0F, anim.boltTravel);
        float magDrop = 0.0F;
        float magTilt = 0.0F;
        if (anim.reloading) {
            float p = anim.reloadProgress;
            float arc = p < 0.25F ? (p / 0.25F) : (p < 0.56F ? 1.0F : (p < 0.72F ? 1.0F - (p - 0.56F) / 0.16F : 0.0F));
            magDrop = arc * 0.28F;
            magTilt = arc * 24.0F;
            if (p > 0.72F && p < 0.96F) {
                bolt = Mth.sin(((p - 0.72F) / 0.24F) * (float) Math.PI);
            }
        }

        float muzzleZ = switch (spec) {
            case PISTOL -> -0.37F;
            case SMG -> -0.40F;
            case MAGNUM -> -0.46F;
            case AK47 -> -0.64F;
            case M4A1 -> -0.66F;
            case SHOTGUN -> -0.62F;
            case LMG -> -0.76F;
            case PLASMA_RIFLE -> -0.60F;
            case HEAVY_RIFLE -> -0.86F;
        };
        float muzzleY = spec == BiohazardGunSpec.HEAVY_RIFLE ? 0.095F : 0.085F;

        switch (spec) {
            case PISTOL -> drawPistol(poseStack, vc, light, overlay, bolt, magDrop);
            case AK47 -> drawAk47(poseStack, vc, light, overlay, bolt, magDrop, magTilt);
            case SMG -> drawSmg(poseStack, vc, light, overlay, bolt, magDrop);
            case SHOTGUN -> drawShotgun(poseStack, vc, light, overlay, bolt);
            case HEAVY_RIFLE -> drawHeavyRifle(poseStack, vc, light, overlay, bolt, magDrop);
            case MAGNUM -> drawMagnum(poseStack, vc, light, overlay, anim);
            case M4A1 -> drawM4A1(poseStack, vc, light, overlay, bolt, magDrop, magTilt);
            case LMG -> drawLmg(poseStack, vc, light, overlay, bolt, magDrop, magTilt);
            case PLASMA_RIFLE -> drawPlasmaRifle(poseStack, vc, light, overlay, Math.max(0.0F, anim.recoil), magDrop);
        }

        VertexConsumer glow = buffer.getBuffer(RenderType.eyes(PALETTE_TEX));
        int ammoRatioPct = spec.hasInfiniteClip() ? 100
                : Math.round(100.0F * BioGunItem.getAmmo(stack, spec) / Math.max(1, spec.magSize));
        drawGlowingDetails(poseStack, glow, spec, anim.barrelHeat, ammoRatioPct);

        if (anim.muzzleFlash > 0.02F && (mode.firstPerson() || mode == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                || mode == ItemDisplayContext.THIRD_PERSON_LEFT_HAND)) {
            drawMuzzleFlash(poseStack, buffer.getBuffer(TMMRenderLayers.additive(GUNSHOT_TEX)),
                    0.0F, muzzleY, muzzleZ, anim.muzzleFlash, anim.shotSeq, spec);
        }

        if (mode.firstPerson() && owner instanceof AbstractClientPlayer cp && !cp.isInvisible()) {
            drawFirstPersonHands(poseStack, buffer, light, cp, mode, spec, anim, bolt, magDrop);
        }

        poseStack.popPose();
    }

    private static void applyDisplayTransform(BiohazardGunSpec spec, ItemDisplayContext mode, PoseStack ps) {
        if (mode == ItemDisplayContext.GUI) {
            // 以各模型的前后端中点为中心，沿槽位横向展示，略微倾斜露出顶部细节。
            float scale = switch (spec) {
                case PISTOL -> 1.94F;
                case MAGNUM -> 1.60F;
                case SMG -> 1.23F;
                case HEAVY_RIFLE -> 0.70F;
                case LMG -> 0.76F;
                case PLASMA_RIFLE -> 0.91F;
                default -> 0.84F;
            };
            float centerOffset = switch (spec) {
                case SMG -> 0.03F;
                case HEAVY_RIFLE -> 0.20F;
                case MAGNUM -> 0.18F;
                case LMG -> 0.15F;
                case M4A1, PISTOL -> 0.125F;
                default -> 0.10F;
            };
            ps.mulPose(Axis.ZP.rotationDegrees(13));
            ps.mulPose(Axis.XP.rotationDegrees(9));
            ps.mulPose(Axis.YP.rotationDegrees(-90));
            ps.scale(scale, scale * 1.10F, scale);
            ps.translate(0, 0.012F, centerOffset);
        } else if (mode == ItemDisplayContext.GROUND || mode == ItemDisplayContext.FIXED) {
            float s = (spec == BiohazardGunSpec.HEAVY_RIFLE || spec == BiohazardGunSpec.LMG) ? 0.66F : 0.85F;
            ps.scale(s, s, s);
        } else if (!mode.firstPerson()) {
            ps.translate(0.0F, 0.02F, 0.04F);
            float s = (spec == BiohazardGunSpec.PISTOL || spec == BiohazardGunSpec.MAGNUM) ? 0.88F : 0.92F;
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

        // 主手始终稳固扣握各枪械主握把
        float mainZ = (spec == BiohazardGunSpec.PISTOL || spec == BiohazardGunSpec.MAGNUM) ? 0.042F : 0.068F;
        renderSkinnedArm(ps, buffer, light, cp, arms, mainIsRight,
                0.038F * side, -0.084F, mainZ, -59.0F, 21.0F * side, 4.0F * side, 0.64F);
        if (mainIsRight != (cp.getMainArm() == HumanoidArm.RIGHT) || !cp.getOffhandItem().isEmpty()) return;

        // 副手根据武器结构执行双手托枪 / 泵动拉栓 / 换弹协同动作
        boolean offIsRight = !mainIsRight;
        float reloadP = anim.reloading ? anim.reloadProgress : 0.0F;
        if (!spec.isTwoHandedGrip()) {
            // 战术手枪单手击发；仅在换弹时抬起副手退插弹匣与拉套筒
            if (!anim.reloading) {
                return;
            }
            float lift = reloadP < 0.20F ? reloadP / 0.20F : (reloadP > 0.86F ? (1.0F - reloadP) / 0.14F : 1.0F);
            if (reloadP <= 0.72F) {
                renderSkinnedArm(ps, buffer, light, cp, arms, offIsRight,
                        -0.025F * side, -0.14F - magDrop * 0.75F + 0.04F * lift, 0.04F,
                        -68.0F, -20.0F * side, -16.0F * side, 0.70F);
            } else {
                renderSkinnedArm(ps, buffer, light, cp, arms, offIsRight,
                        -0.048F * side, 0.048F, -0.07F + bolt * 0.085F,
                        -64.0F, -24.0F * side, -28.0F * side, 0.70F);
            }
            return;
        }

        float offX;
        float offY;
        float offZ;
        float offYaw = -36.0F * side;
        float offRoll = -10.0F * side;
        if (anim.reloading) {
            if (spec == BiohazardGunSpec.MAGNUM) {
                offX = -0.072F * side;
                offY = 0.015F;
                offZ = -0.055F;
            } else if (reloadP < 0.72F) {
                offX = -0.028F * side;
                offY = -0.115F - magDrop * 0.75F;
                offZ = spec == BiohazardGunSpec.HEAVY_RIFLE || spec == BiohazardGunSpec.LMG ? -0.12F : -0.055F;
            } else {
                offX = spec == BiohazardGunSpec.M4A1 ? -0.036F * side : 0.045F * side;
                offY = 0.052F;
                offZ = -0.06F + bolt * 0.11F;
            }
        } else {
            switch (spec) {
                case MAGNUM -> {
                    offX = -0.066F * side;
                    offY = -0.105F;
                    offZ = 0.072F;
                    offYaw = -16.0F * side;
                    offRoll = -12.0F * side;
                }
                case SMG -> {
                    offX = -0.022F * side;
                    offY = -0.068F;
                    offZ = -0.165F;
                }
                case SHOTGUN -> {
                    offX = -0.026F * side;
                    offY = -0.012F;
                    offZ = -0.34F + bolt * 0.12F;
                }
                case AK47, LMG -> {
                    offX = -0.028F * side;
                    offY = -0.010F;
                    offZ = spec == BiohazardGunSpec.LMG ? -0.32F : -0.28F;
                }
                case HEAVY_RIFLE -> {
                    offX = -0.028F * side;
                    offY = -0.008F;
                    offZ = -0.34F;
                }
                default -> {
                    // M4A1 & PLASMA_RIFLE
                    offX = -0.026F * side;
                    offY = -0.010F;
                    offZ = -0.30F;
                }
            }
        }
        renderSkinnedArm(ps, buffer, light, cp, arms, offIsRight,
                offX - 0.014F * side, offY - 0.031F, offZ, -57.0F, offYaw, offRoll, 0.62F);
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

    private static void drawPistol(PoseStack ps, VertexConsumer vc, int light, int ov, float slideBack, float magDrop) {
        angledBox(ps, vc, light, ov, MAT_POLYMER, 0.0F, 0.02F, 0.05F, -16.0F, 0.0F, 0.0F,
                -0.034F, -0.15F, -0.028F, 0.068F, 0.16F, 0.080F);
        angledBox(ps, vc, light, ov, MAT_OLIVE, 0.0F, 0.02F, 0.05F, -16.0F, 0.0F, 0.0F,
                -0.036F, -0.115F, -0.020F, 0.072F, 0.090F, 0.064F);
        triggerAssembly(ps, vc, light, ov, MAT_POLYMER, -0.026F, -0.055F);
        // 带战术导轨齿的底把
        box(ps, vc, light, ov, MAT_GUNMETAL, -0.036F, 0.020F, -0.22F, 0.072F, 0.042F, 0.32F);
        picatinnyRail(ps, vc, light, ov, MAT_TITANIUM, 0.012F, -0.20F, 3, 0.032F);
        // 抛壳窗与铜弹壳膛口露出
        box(ps, vc, light, ov, MAT_BRASS, -0.020F, 0.054F, -0.09F, 0.040F, 0.028F, 0.085F);
        // 往复套筒 + 后防滑纹 + 镂空缺口照门
        float zSlide = slideBack * 0.085F;
        box(ps, vc, light, ov, MAT_STEEL, -0.038F, 0.056F, -0.22F + zSlide, 0.076F, 0.052F, 0.32F);
        for (int i = 0; i < 4; i++) {
            box(ps, vc, light, ov, MAT_GUNMETAL, -0.041F, 0.064F, 0.015F + i * 0.020F + zSlide, 0.082F, 0.034F, 0.009F);
        }
        rearNotchSight(ps, vc, light, ov, MAT_STEEL, 0.116F, 0.068F + zSlide, 0.056F, 0.022F, 0.018F, 0.020F);
        // 精工八角形消音器与消音环
        octagonalZ(ps, vc, light, ov, MAT_BORE, 0.0F, 0.082F, -0.370F, 0.027F, 0.150F);
        box(ps, vc, light, ov, MAT_TITANIUM, -0.028F, 0.056F, -0.245F, 0.056F, 0.052F, 0.020F);
        // 可拆卸斜角弹匣 + 底座板
        angledBox(ps, vc, light, ov, MAT_TITANIUM, 0.0F, -magDrop, 0.05F, -16.0F, 0.0F, 0.0F,
                -0.025F, -0.165F, -0.020F, 0.050F, 0.14F, 0.058F);
        angledBox(ps, vc, light, ov, MAT_GUNMETAL, 0.0F, -magDrop, 0.05F, -16.0F, 0.0F, 0.0F,
                -0.030F, -0.172F, -0.026F, 0.060F, 0.016F, 0.070F);
    }

    private static void drawAk47(PoseStack ps, VertexConsumer vc, int light, int ov, float bolt, float magDrop, float magTilt) {
        angledBox(ps, vc, light, ov, MAT_WALNUT, 0.0F, 0.04F, 0.16F, -6.0F, 0.0F, 0.0F,
                -0.036F, -0.06F, 0.0F, 0.072F, 0.105F, 0.28F);
        box(ps, vc, light, ov, MAT_POLYMER, -0.038F, -0.035F, 0.43F, 0.076F, 0.115F, 0.026F);
        box(ps, vc, light, ov, MAT_GUNMETAL, -0.042F, 0.020F, -0.18F, 0.084F, 0.095F, 0.34F);
        // 冲压机匣肋条与快慢机拨片
        box(ps, vc, light, ov, MAT_STEEL, -0.045F, 0.052F, -0.10F, 0.090F, 0.020F, 0.22F);
        angledBox(ps, vc, light, ov, MAT_OLIVE, 0.0F, 0.02F, 0.07F, -18.0F, 0.0F, 0.0F,
                -0.030F, -0.16F, -0.035F, 0.060F, 0.16F, 0.070F);
        triggerAssembly(ps, vc, light, ov, MAT_STEEL, -0.024F, -0.020F);
        // 上下实木护木 + 导气管 + 枪管箍
        box(ps, vc, light, ov, MAT_WOOD, -0.044F, 0.022F, -0.39F, 0.088F, 0.052F, 0.21F);
        box(ps, vc, light, ov, MAT_WALNUT, -0.034F, 0.078F, -0.37F, 0.068F, 0.034F, 0.18F);
        box(ps, vc, light, ov, MAT_STEEL, -0.046F, 0.030F, -0.41F, 0.092F, 0.078F, 0.022F);
        octagonalZ(ps, vc, light, ov, MAT_STEEL, 0.0F, 0.080F, -0.61F, 0.019F, 0.43F);
        octagonalZ(ps, vc, light, ov, MAT_GUNMETAL, 0.0F, 0.106F, -0.40F, 0.014F, 0.22F);
        // 斜切式防跳制退器与前准星翼
        box(ps, vc, light, ov, MAT_BORE, -0.024F, 0.060F, -0.65F, 0.048F, 0.044F, 0.048F);
        box(ps, vc, light, ov, MAT_STEEL, -0.018F, 0.096F, -0.58F, 0.036F, 0.028F, 0.024F);
        rearNotchSight(ps, vc, light, ov, MAT_STEEL, 0.122F, -0.15F, 0.050F, 0.020F, 0.018F, 0.030F);
        // 往复拉机柄（右侧）
        box(ps, vc, light, ov, MAT_CHROME, 0.042F, 0.075F, -0.07F + bolt * 0.12F, 0.042F, 0.024F, 0.058F);
        // 两段弯曲加强筋大弹匣
        ps.pushPose();
        ps.translate(0.0F, -magDrop, -0.04F);
        ps.mulPose(Axis.XP.rotationDegrees(-magTilt));
        box(ps, vc, light, ov, MAT_STEEL, -0.030F, -0.08F, -0.08F, 0.060F, 0.11F, 0.086F);
        box(ps, vc, light, ov, MAT_GUNMETAL, -0.033F, -0.05F, -0.045F, 0.066F, 0.065F, 0.016F);
        angledBox(ps, vc, light, ov, MAT_STEEL, 0.0F, -0.08F, -0.04F, 14.0F, 0.0F, 0.0F,
                -0.029F, -0.115F, -0.042F, 0.058F, 0.12F, 0.082F);
        ps.popPose();
    }

    private static void drawSmg(PoseStack ps, VertexConsumer vc, int light, int ov, float bolt, float magDrop) {
        box(ps, vc, light, ov, MAT_POLYMER, -0.038F, 0.020F, -0.22F, 0.076F, 0.095F, 0.34F);
        // 折叠双臂骨托 + 缓冲托垫
        box(ps, vc, light, ov, MAT_TITANIUM, -0.022F, 0.075F, 0.12F, 0.044F, 0.026F, 0.20F);
        box(ps, vc, light, ov, MAT_TITANIUM, -0.022F, 0.015F, 0.12F, 0.044F, 0.022F, 0.20F);
        box(ps, vc, light, ov, MAT_POLYMER, -0.026F, -0.015F, 0.31F, 0.052F, 0.115F, 0.028F);
        angledBox(ps, vc, light, ov, MAT_POLYMER, 0.0F, 0.02F, 0.04F, -14.0F, 0.0F, 0.0F,
                -0.028F, -0.15F, -0.032F, 0.056F, 0.15F, 0.066F);
        triggerAssembly(ps, vc, light, ov, MAT_POLYMER, -0.022F, -0.018F);
        angledBox(ps, vc, light, ov, MAT_OLIVE, 0.0F, 0.02F, -0.17F, 8.0F, 0.0F, 0.0F,
                -0.024F, -0.115F, -0.026F, 0.048F, 0.115F, 0.052F);
        octagonalZ(ps, vc, light, ov, MAT_BORE, 0.0F, 0.080F, -0.40F, 0.027F, 0.18F);
        box(ps, vc, light, ov, MAT_TITANIUM, -0.030F, 0.052F, -0.255F, 0.060F, 0.056F, 0.024F);
        picatinnyRail(ps, vc, light, ov, MAT_TITANIUM, 0.115F, -0.20F, 5, 0.045F);
        // 镂空全息瞄准窗 (中心对齐 Y = 0.146F)
        hollowSightHood(ps, vc, light, ov, MAT_GUNMETAL, 0.0F, 0.124F, -0.09F, 0.060F, 0.044F, 0.095F, 0.009F);
        box(ps, vc, light, ov, MAT_CHROME, -0.046F, 0.082F, -0.16F + bolt * 0.07F, 0.024F, 0.022F, 0.040F);
        box(ps, vc, light, ov, MAT_TAN, -0.022F, -0.21F - magDrop, -0.085F, 0.044F, 0.23F, 0.058F);
        box(ps, vc, light, ov, MAT_GUNMETAL, -0.026F, -0.222F - magDrop, -0.090F, 0.052F, 0.016F, 0.068F);
    }

    private static void drawShotgun(PoseStack ps, VertexConsumer vc, int light, int ov, float pump) {
        angledBox(ps, vc, light, ov, MAT_POLYMER, 0.0F, 0.02F, 0.14F, -8.0F, 0.0F, 0.0F,
                -0.040F, -0.05F, 0.0F, 0.080F, 0.11F, 0.28F);
        box(ps, vc, light, ov, MAT_POLYMER, -0.042F, -0.058F, 0.41F, 0.084F, 0.115F, 0.024F);
        box(ps, vc, light, ov, MAT_GUNMETAL, -0.042F, 0.025F, -0.18F, 0.084F, 0.095F, 0.32F);
        triggerAssembly(ps, vc, light, ov, MAT_STEEL, -0.022F, 0.020F);
        // 通风散热筋 + 镂空鬼环照门 (Y = 0.134F)
        box(ps, vc, light, ov, MAT_STEEL, -0.016F, 0.118F, -0.56F, 0.032F, 0.010F, 0.38F);
        rearNotchSight(ps, vc, light, ov, MAT_STEEL, 0.134F, -0.12F, 0.052F, 0.022F, 0.020F, 0.022F);
        // 八角形上枪管 + 下管状弹仓 + 前箍环
        octagonalZ(ps, vc, light, ov, MAT_STEEL, 0.0F, 0.098F, -0.62F, 0.024F, 0.44F);
        octagonalZ(ps, vc, light, ov, MAT_TITANIUM, 0.0F, 0.052F, -0.58F, 0.021F, 0.40F);
        box(ps, vc, light, ov, MAT_GUNMETAL, -0.028F, 0.036F, -0.56F, 0.056F, 0.082F, 0.026F);
        float pumpOffset = pump * 0.12F;
        box(ps, vc, light, ov, MAT_OLIVE, -0.044F, 0.015F, -0.44F + pumpOffset, 0.088F, 0.068F, 0.18F);
        for (int i = 0; i < 3; i++) {
            box(ps, vc, light, ov, MAT_POLYMER, -0.047F, 0.024F, -0.41F + i * 0.045F + pumpOffset, 0.094F, 0.044F, 0.016F);
        }
        // 左侧 4 发红铜霰弹备弹
        for (int i = 0; i < 4; i++) {
            box(ps, vc, light, ov, MAT_RED_SHELL, -0.052F, 0.045F, -0.14F + i * 0.052F, 0.016F, 0.045F, 0.034F);
            box(ps, vc, light, ov, MAT_BRASS, -0.053F, 0.038F, -0.14F + i * 0.052F, 0.017F, 0.012F, 0.034F);
        }
    }

    private static void drawHeavyRifle(PoseStack ps, VertexConsumer vc, int light, int ov, float bolt, float magDrop) {
        box(ps, vc, light, ov, MAT_POLYMER, -0.040F, -0.02F, 0.16F, 0.080F, 0.115F, 0.30F);
        box(ps, vc, light, ov, MAT_TITANIUM, -0.036F, 0.095F, 0.22F, 0.072F, 0.025F, 0.18F);
        box(ps, vc, light, ov, MAT_GUNMETAL, -0.044F, 0.025F, -0.24F, 0.088F, 0.10F, 0.40F);
        angledBox(ps, vc, light, ov, MAT_OLIVE, 0.0F, 0.02F, 0.07F, -16.0F, 0.0F, 0.0F,
                -0.030F, -0.15F, -0.035F, 0.060F, 0.15F, 0.072F);
        triggerAssembly(ps, vc, light, ov, MAT_TITANIUM, -0.024F, -0.022F);
        picatinnyRail(ps, vc, light, ov, MAT_TITANIUM, 0.125F, -0.22F, 7, 0.045F);
        // 悬空重型管身 + 双室膛口制退器
        octagonalZ(ps, vc, light, ov, MAT_STEEL, 0.0F, 0.095F, -0.80F, 0.024F, 0.56F);
        box(ps, vc, light, ov, MAT_TITANIUM, -0.048F, 0.062F, -0.86F, 0.096F, 0.074F, 0.095F);
        box(ps, vc, light, ov, MAT_BORE, -0.052F, 0.078F, -0.84F, 0.104F, 0.036F, 0.022F);
        // 战术双镜环 + 多段八角狙击镜 (中心 Y = 0.178F)
        box(ps, vc, light, ov, MAT_STEEL, -0.030F, 0.135F, -0.16F, 0.060F, 0.048F, 0.026F);
        box(ps, vc, light, ov, MAT_STEEL, -0.030F, 0.135F, -0.01F, 0.060F, 0.048F, 0.026F);
        octagonalZ(ps, vc, light, ov, MAT_POLYMER, 0.0F, 0.178F, -0.26F, 0.035F, 0.36F);
        octagonalZ(ps, vc, light, ov, MAT_GUNMETAL, 0.0F, 0.178F, -0.30F, 0.040F, 0.09F);
        box(ps, vc, light, ov, MAT_CHROME, 0.044F, 0.085F, -0.04F + bolt * 0.12F, 0.045F, 0.025F, 0.035F);
        box(ps, vc, light, ov, MAT_TITANIUM, -0.048F, -0.04F, -0.52F, 0.020F, 0.09F, 0.024F);
        box(ps, vc, light, ov, MAT_TITANIUM, 0.028F, -0.04F, -0.52F, 0.020F, 0.09F, 0.024F);
        box(ps, vc, light, ov, MAT_TAN, -0.032F, -0.14F - magDrop, -0.14F, 0.064F, 0.165F, 0.13F);
    }

    private static void drawMagnum(PoseStack ps, VertexConsumer vc, int light, int ov, BioGunClientAnimState.SampledAnim anim) {
        // 胡桃木斜握把
        angledBox(ps, vc, light, ov, MAT_WALNUT, 0.0F, 0.01F, 0.09F, -22.0F, 0.0F, 0.0F,
                -0.034F, -0.16F, -0.03F, 0.068F, 0.17F, 0.078F);
        box(ps, vc, light, ov, MAT_CHROME, -0.034F, 0.015F, -0.16F, 0.068F, 0.095F, 0.26F);
        triggerAssembly(ps, vc, light, ov, MAT_TITANIUM, -0.026F, -0.018F);
        // 重型八角形枪管 + 下配重块 + 通风散热肋 + 后镂空照门 (Y = 0.136F)
        octagonalZ(ps, vc, light, ov, MAT_CHROME, 0.0F, 0.088F, -0.46F, 0.028F, 0.31F);
        box(ps, vc, light, ov, MAT_STEEL, -0.020F, 0.038F, -0.44F, 0.040F, 0.042F, 0.27F);
        box(ps, vc, light, ov, MAT_STEEL, -0.018F, 0.114F, -0.44F, 0.036F, 0.018F, 0.29F);
        rearNotchSight(ps, vc, light, ov, MAT_TITANIUM, 0.136F, 0.06F, 0.050F, 0.020F, 0.018F, 0.024F);
        // 6 发旋转弹巢（每次击发精确转动 60°，换弹时向左外摆 38°）
        ps.pushPose();
        float swingOut = 0.0F;
        if (anim.reloading) {
            float p = anim.reloadProgress;
            swingOut = p < 0.22F ? p / 0.22F : (p < 0.72F ? 1.0F : Math.max(0.0F, 1.0F - (p - 0.72F) / 0.16F));
        }
        ps.translate(-0.065F * swingOut, 0.066F, -0.06F);
        ps.mulPose(Axis.ZP.rotationDegrees((anim.shotSeq * 60.0F) + swingOut * 38.0F));
        octagonalZ(ps, vc, light, ov, MAT_STEEL, 0.0F, 0.0F, -0.06F, 0.044F, 0.12F);
        for (int i = 0; i < 6; i++) {
            float ang = i * (float) (Math.PI / 3.0D);
            box(ps, vc, light, ov, MAT_BRASS,
                    Mth.cos(ang) * 0.028F - 0.008F,
                    Mth.sin(ang) * 0.028F - 0.008F,
                    0.045F, 0.016F, 0.016F, 0.022F);
        }
        ps.popPose();
        float hammerTilt = Math.max(0.0F, anim.boltTravel) * 28.0F;
        angledBox(ps, vc, light, ov, MAT_STEEL, 0.0F, 0.09F, 0.10F, 24.0F + hammerTilt, 0.0F, 0.0F,
                -0.012F, 0.0F, -0.012F, 0.024F, 0.045F, 0.024F);
    }

    private static void drawM4A1(PoseStack ps, VertexConsumer vc, int light, int ov, float bolt, float magDrop, float magTilt) {
        box(ps, vc, light, ov, MAT_POLYMER, -0.036F, 0.01F, 0.16F, 0.072F, 0.105F, 0.24F);
        box(ps, vc, light, ov, MAT_GUNMETAL, -0.038F, -0.002F, 0.39F, 0.076F, 0.122F, 0.024F);
        octagonalZ(ps, vc, light, ov, MAT_GUNMETAL, 0.0F, 0.088F, 0.12F, 0.024F, 0.18F);
        box(ps, vc, light, ov, MAT_GUNMETAL, -0.040F, 0.022F, -0.18F, 0.080F, 0.095F, 0.32F);
        angledBox(ps, vc, light, ov, MAT_POLYMER, 0.0F, 0.02F, 0.06F, -18.0F, 0.0F, 0.0F,
                -0.028F, -0.15F, -0.032F, 0.056F, 0.15F, 0.066F);
        triggerAssembly(ps, vc, light, ov, MAT_POLYMER, -0.022F, -0.016F);
        // 四向皮卡汀尼护木 + 倾斜前握把 + 侧面 PEQ 激光盒
        box(ps, vc, light, ov, MAT_TITANIUM, -0.042F, 0.032F, -0.44F, 0.084F, 0.078F, 0.26F);
        picatinnyRail(ps, vc, light, ov, MAT_GUNMETAL, 0.112F, -0.42F, 8, 0.044F);
        angledBox(ps, vc, light, ov, MAT_TAN, 0.0F, 0.03F, -0.31F, 12.0F, 0.0F, 0.0F,
                -0.020F, -0.065F, -0.022F, 0.040F, 0.065F, 0.044F);
        box(ps, vc, light, ov, MAT_TAN, 0.040F, 0.062F, -0.38F, 0.030F, 0.032F, 0.11F);
        // 碳纤维消音器
        octagonalZ(ps, vc, light, ov, MAT_TITANIUM, 0.0F, 0.078F, -0.66F, 0.030F, 0.24F);
        // 镂空反射红点镜窗 (中心 Y = 0.146F) + T型拉机柄
        hollowSightHood(ps, vc, light, ov, MAT_POLYMER, 0.0F, 0.124F, -0.10F, 0.056F, 0.044F, 0.090F, 0.008F);
        box(ps, vc, light, ov, MAT_CHROME, -0.032F, 0.098F, 0.12F + bolt * 0.09F, 0.064F, 0.018F, 0.030F);
        ps.pushPose();
        ps.translate(0.0F, -magDrop, -0.06F);
        ps.mulPose(Axis.XP.rotationDegrees(-magTilt));
        angledBox(ps, vc, light, ov, MAT_TAN, 0.0F, 0.0F, 0.0F, 8.0F, 0.0F, 0.0F,
                -0.028F, -0.18F, -0.042F, 0.056F, 0.19F, 0.084F);
        angledBox(ps, vc, light, ov, MAT_GUNMETAL, 0.0F, 0.0F, 0.0F, 8.0F, 0.0F, 0.0F,
                -0.031F, -0.186F, -0.045F, 0.062F, 0.016F, 0.090F);
        ps.popPose();
    }

    private static void drawLmg(PoseStack ps, VertexConsumer vc, int light, int ov, float bolt, float magDrop, float magTilt) {
        angledBox(ps, vc, light, ov, MAT_WALNUT, 0.0F, 0.02F, 0.16F, -8.0F, 0.0F, 0.0F,
                -0.038F, -0.065F, 0.0F, 0.076F, 0.125F, 0.28F);
        box(ps, vc, light, ov, MAT_STEEL, -0.040F, -0.062F, 0.43F, 0.080F, 0.125F, 0.022F);
        box(ps, vc, light, ov, MAT_GUNMETAL, -0.048F, 0.018F, -0.22F, 0.096F, 0.105F, 0.38F);
        angledBox(ps, vc, light, ov, MAT_OLIVE, 0.0F, 0.02F, 0.06F, -16.0F, 0.0F, 0.0F,
                -0.030F, -0.15F, -0.032F, 0.060F, 0.15F, 0.068F);
        triggerAssembly(ps, vc, light, ov, MAT_STEEL, -0.024F, -0.016F);
        rearNotchSight(ps, vc, light, ov, MAT_STEEL, 0.126F, -0.18F, 0.054F, 0.022F, 0.018F, 0.026F);
        // 重型散热鳍片长枪管 + 前折叠双脚架
        octagonalZ(ps, vc, light, ov, MAT_STEEL, 0.0F, 0.086F, -0.76F, 0.026F, 0.54F);
        for (int i = 0; i < 4; i++) {
            box(ps, vc, light, ov, MAT_GUNMETAL, -0.029F, 0.060F, -0.58F + i * 0.038F, 0.058F, 0.052F, 0.014F);
        }
        box(ps, vc, light, ov, MAT_WOOD, -0.044F, 0.025F, -0.44F, 0.088F, 0.078F, 0.22F);
        box(ps, vc, light, ov, MAT_TITANIUM, -0.048F, -0.045F, -0.54F, 0.022F, 0.095F, 0.024F);
        box(ps, vc, light, ov, MAT_TITANIUM, 0.026F, -0.045F, -0.54F, 0.022F, 0.095F, 0.024F);
        box(ps, vc, light, ov, MAT_CHROME, 0.046F, 0.082F, -0.06F + bolt * 0.12F, 0.040F, 0.024F, 0.050F);
        // 铜弹链入口 + 大容量圆形弹鼓
        box(ps, vc, light, ov, MAT_BRASS, 0.040F, 0.045F, -0.14F, 0.028F, 0.032F, 0.090F);
        ps.pushPose();
        ps.translate(0.0F, -0.08F - magDrop, -0.09F);
        ps.mulPose(Axis.XP.rotationDegrees(-magTilt));
        octagonalZ(ps, vc, light, ov, MAT_STEEL, 0.0F, 0.0F, -0.055F, 0.115F, 0.110F);
        octagonalZ(ps, vc, light, ov, MAT_GUNMETAL, 0.0F, 0.0F, -0.062F, 0.052F, 0.124F);
        ps.popPose();
    }

    private static void drawPlasmaRifle(PoseStack ps, VertexConsumer vc, int light, int ov, float recoil, float magDrop) {
        box(ps, vc, light, ov, MAT_TITANIUM, -0.038F, 0.015F, 0.14F, 0.076F, 0.11F, 0.25F);
        box(ps, vc, light, ov, MAT_POLYMER, -0.044F, 0.020F, -0.26F, 0.088F, 0.105F, 0.40F);
        angledBox(ps, vc, light, ov, MAT_POLYMER, 0.0F, 0.02F, 0.05F, -18.0F, 0.0F, 0.0F,
                -0.028F, -0.15F, -0.032F, 0.056F, 0.15F, 0.066F);
        triggerAssembly(ps, vc, light, ov, MAT_TITANIUM, -0.022F, -0.018F);
        // 双轨磁力炮管
        box(ps, vc, light, ov, MAT_STEEL, -0.036F, 0.098F, -0.60F, 0.072F, 0.024F, 0.36F);
        box(ps, vc, light, ov, MAT_STEEL, -0.036F, 0.042F, -0.60F, 0.072F, 0.024F, 0.36F);
        // 随开火后座外张的散热翼片
        float flare = recoil * 14.0F;
        angledBox(ps, vc, light, ov, MAT_TITANIUM, -0.044F, 0.07F, -0.18F, 0.0F, 0.0F, -flare,
                -0.014F, -0.035F, -0.12F, 0.014F, 0.070F, 0.22F);
        angledBox(ps, vc, light, ov, MAT_TITANIUM, 0.044F, 0.07F, -0.18F, 0.0F, 0.0F, flare,
                0.0F, -0.035F, -0.12F, 0.014F, 0.070F, 0.22F);
        // 镂空智能全息瞄准框 (中心 Y = 0.150F)
        hollowSightHood(ps, vc, light, ov, MAT_GUNMETAL, 0.0F, 0.128F, -0.12F, 0.060F, 0.044F, 0.130F, 0.009F);
        box(ps, vc, light, ov, MAT_GUNMETAL, -0.030F, -0.14F - magDrop, -0.14F, 0.060F, 0.155F, 0.115F);
    }

    private static void drawGlowingDetails(PoseStack ps, VertexConsumer vc, BiohazardGunSpec spec,
                                           float barrelHeat, int ammoPct) {
        int fullBright = 0x00F000F0;
        int ov = OverlayTexture.NO_OVERLAY;
        switch (spec) {
            case PISTOL -> {
                box(ps, vc, fullBright, ov, MAT_TRITIUM, -0.022F, 0.112F, 0.072F, 0.009F, 0.012F, 0.012F);
                box(ps, vc, fullBright, ov, MAT_TRITIUM, 0.013F, 0.112F, 0.072F, 0.009F, 0.012F, 0.012F);
                box(ps, vc, fullBright, ov, MAT_TRITIUM, -0.005F, 0.114F, -0.20F, 0.010F, 0.014F, 0.012F);
            }
            case SMG -> box(ps, vc, fullBright, ov, MAT_CYAN_LENS, -0.005F, 0.141F, -0.04F, 0.010F, 0.010F, 0.010F);
            case SHOTGUN -> box(ps, vc, fullBright, ov, MAT_RED_FIBER, -0.006F, 0.130F, -0.59F, 0.012F, 0.014F, 0.016F);
            case HEAVY_RIFLE -> {
                box(ps, vc, fullBright, ov, MAT_CYAN_LENS, -0.022F, 0.156F, -0.265F, 0.044F, 0.044F, 0.008F);
                box(ps, vc, fullBright, ov, MAT_TRITIUM, -0.020F, 0.158F, 0.095F, 0.040F, 0.040F, 0.008F);
            }
            case AK47 -> box(ps, vc, fullBright, ov, MAT_RED_FIBER, -0.005F, 0.118F, -0.585F, 0.010F, 0.014F, 0.014F);
            case MAGNUM -> box(ps, vc, fullBright, ov, MAT_RED_FIBER, -0.006F, 0.134F, -0.43F, 0.012F, 0.016F, 0.016F);
            case M4A1 -> {
                box(ps, vc, fullBright, ov, MAT_RED_FIBER, -0.005F, 0.141F, -0.055F, 0.010F, 0.010F, 0.008F);
                box(ps, vc, fullBright, ov, MAT_TRITIUM, 0.048F, 0.072F, -0.382F, 0.012F, 0.012F, 0.010F);
            }
            case LMG -> box(ps, vc, fullBright, ov, MAT_TRITIUM, -0.005F, 0.122F, -0.73F, 0.010F, 0.016F, 0.014F);
            case PLASMA_RIFLE -> {
                int coils = ammoPct > 65 ? 3 : (ammoPct > 25 ? 2 : (ammoPct > 0 ? 1 : 0));
                for (int i = 0; i < coils; i++) {
                    box(ps, vc, fullBright, ov, MAT_CYAN_LENS, -0.022F, 0.068F, -0.54F + i * 0.11F, 0.044F, 0.028F, 0.048F);
                }
                box(ps, vc, fullBright, ov, MAT_CYAN_LENS, -0.006F, 0.145F, -0.05F, 0.012F, 0.012F, 0.010F);
                box(ps, vc, fullBright, ov, MAT_CYAN_LENS, -0.024F, -0.105F, -0.11F, 0.048F, 0.095F, 0.055F);
            }
        }
        if (barrelHeat > 0.35F && (spec == BiohazardGunSpec.LMG || spec == BiohazardGunSpec.AK47)) {
            box(ps, vc, fullBright, ov, MAT_RED_FIBER, -0.016F, 0.078F, -0.56F, 0.032F, 0.022F, 0.22F);
        }
    }

    private static void hollowSightHood(PoseStack ps, VertexConsumer vc, int light, int ov, int mat,
                                        float cx, float bottomY, float z0, float w, float h, float d, float wall) {
        float x0 = cx - w * 0.5F;
        box(ps, vc, light, ov, mat, x0, bottomY, z0, w, wall, d);
        box(ps, vc, light, ov, mat, x0, bottomY + h - wall, z0, w, wall, d);
        box(ps, vc, light, ov, mat, x0, bottomY + wall, z0, wall, h - wall * 2.0F, d);
        box(ps, vc, light, ov, mat, x0 + w - wall, bottomY + wall, z0, wall, h - wall * 2.0F, d);
    }

    private static void rearNotchSight(PoseStack ps, VertexConsumer vc, int light, int ov, int mat,
                                       float centerY, float z, float outerW, float gapW, float h, float d) {
        float wingW = (outerW - gapW) * 0.5F;
        float y0 = centerY - h * 0.5F;
        box(ps, vc, light, ov, mat, -outerW * 0.5F, y0, z, wingW, h, d);
        box(ps, vc, light, ov, mat, gapW * 0.5F, y0, z, wingW, h, d);
        box(ps, vc, light, ov, mat, -outerW * 0.5F, y0 - 0.005F, z, outerW, 0.006F, d);
    }

    private static void triggerAssembly(PoseStack ps, VertexConsumer vc, int light, int ov, int guardMat, float y, float z) {
        box(ps, vc, light, ov, guardMat, -0.014F, y, z, 0.028F, 0.010F, 0.082F);
        box(ps, vc, light, ov, guardMat, -0.014F, y, z, 0.028F, 0.044F, 0.010F);
        angledBox(ps, vc, light, ov, MAT_CHROME, 0.0F, y + 0.036F, z + 0.042F, 18.0F, 0.0F, 0.0F,
                -0.006F, -0.028F, -0.006F, 0.012F, 0.028F, 0.012F);
    }

    private static void picatinnyRail(PoseStack ps, VertexConsumer vc, int light, int ov, int mat,
                                      float y, float zStart, int teeth, float step) {
        for (int i = 0; i < teeth; i++) {
            box(ps, vc, light, ov, mat, -0.022F, y, zStart + i * step, 0.044F, 0.009F, step * 0.52F);
        }
    }

    private static void drawMuzzleFlash(PoseStack ps, VertexConsumer vc, float x, float y, float z,
                                        float intensity, int shotSeq, BiohazardGunSpec spec) {
        int fullBright = 0x00F000F0;
        int ov = OverlayTexture.NO_OVERLAY;
        float size = (spec == BiohazardGunSpec.HEAVY_RIFLE ? 0.25F
                : (spec == BiohazardGunSpec.SHOTGUN || spec == BiohazardGunSpec.MAGNUM ? 0.21F
                : (spec.isSuppressed() ? 0.11F : 0.17F))) * (0.65F + 0.35F * intensity);
        float len = size * 1.45F;
        int a = Mth.clamp((int) ((spec.isSuppressed() ? 165 : 240) * intensity), 24, 255);
        boolean plasma = spec.hasChainArc();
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

    private static void octagonalZ(PoseStack ps, VertexConsumer vc, int light, int ov, int mat,
                                   float cx, float cy, float z0, float radius, float len) {
        float w = radius * 1.8477F;
        box(ps, vc, light, ov, mat, cx - w * 0.5F, cy - w * 0.5F, z0, w, w, len);
        angledBox(ps, vc, light, ov, mat, cx, cy, z0, 0.0F, 0.0F, 45.0F,
                -w * 0.5F, -w * 0.5F, 0.0F, w, w, len);
    }

    private static void angledBox(PoseStack ps, VertexConsumer vc, int light, int ov, int mat,
                                  float px, float py, float pz,
                                  float rx, float ry, float rz,
                                  float lx, float ly, float lz,
                                  float w, float h, float d) {
        ps.pushPose();
        ps.translate(px, py, pz);
        if (rz != 0.0F) ps.mulPose(Axis.ZP.rotationDegrees(rz));
        if (ry != 0.0F) ps.mulPose(Axis.YP.rotationDegrees(ry));
        if (rx != 0.0F) ps.mulPose(Axis.XP.rotationDegrees(rx));
        box(ps, vc, light, ov, mat, lx, ly, lz, w, h, d);
        ps.popPose();
    }

    // 补给箱与装备共用金属调色板和方盒顶点，只有锁扣指示灯自发光。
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

    private static void box(PoseStack ps, VertexConsumer vc, int light, int ov, int matIndex,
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
