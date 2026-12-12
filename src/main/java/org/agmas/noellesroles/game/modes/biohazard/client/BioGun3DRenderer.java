package org.agmas.noellesroles.game.modes.biohazard.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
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
        LivingEntity owner = BioGunClientAnimState.CURRENT_RENDER_OWNER.get();
        BioGunClientAnimState.SampledAnim anim = owner != null
                ? BioGunClientAnimState.sample(owner.getUUID())
                : BioGunClientAnimState.sample(null);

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
            case PISTOL -> -0.36F;
            case SMG -> -0.38F;
            case MAGNUM -> -0.44F;
            case AK47 -> -0.62F;
            case M4A1 -> -0.64F;
            case SHOTGUN -> -0.60F;
            case LMG -> -0.74F;
            case PLASMA_RIFLE -> -0.58F;
            case HEAVY_RIFLE -> -0.84F;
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

        // 发光准星、热管辉光与等离子核心线圈
        VertexConsumer glow = buffer.getBuffer(RenderType.eyes(PALETTE_TEX));
        int ammoRatioPct = spec.hasInfiniteClip() ? 100
                : Math.round(100.0F * BioGunItem.getAmmo(stack, spec) / Math.max(1, spec.magSize));
        drawGlowingDetails(poseStack, glow, spec, anim.barrelHeat, ammoRatioPct);

        if (anim.muzzleFlash > 0.02F && (mode.firstPerson() || mode == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                || mode == ItemDisplayContext.THIRD_PERSON_LEFT_HAND)) {
            drawMuzzleFlash(poseStack, buffer.getBuffer(RenderType.lightning()), 0.0F, muzzleY, muzzleZ,
                    anim.muzzleFlash, spec);
        }

        poseStack.popPose();
    }

    private static void applyDisplayTransform(BiohazardGunSpec spec, ItemDisplayContext mode, PoseStack ps) {
        if (mode == ItemDisplayContext.GUI) {
            float s = (spec == BiohazardGunSpec.PISTOL || spec == BiohazardGunSpec.MAGNUM) ? 1.12F
                    : (spec == BiohazardGunSpec.HEAVY_RIFLE || spec == BiohazardGunSpec.LMG ? 0.68F : 0.86F);
            ps.mulPose(Axis.YP.rotationDegrees(45.0F));
            ps.mulPose(Axis.XP.rotationDegrees(18.0F));
            ps.scale(s, s, s);
        } else if (mode == ItemDisplayContext.GROUND || mode == ItemDisplayContext.FIXED) {
            float s = (spec == BiohazardGunSpec.HEAVY_RIFLE || spec == BiohazardGunSpec.LMG) ? 0.66F : 0.85F;
            ps.scale(s, s, s);
        } else if (mode.firstPerson()) {
            ps.translate(0.02F, -0.02F, 0.05F);
            float s = (spec == BiohazardGunSpec.PISTOL || spec == BiohazardGunSpec.MAGNUM) ? 1.02F : 0.96F;
            ps.scale(s, s, s);
        } else {
            ps.translate(0.0F, 0.02F, 0.04F);
            float s = (spec == BiohazardGunSpec.PISTOL || spec == BiohazardGunSpec.MAGNUM) ? 0.88F : 0.92F;
            ps.scale(s, s, s);
        }
    }

    private static void drawPistol(PoseStack ps, VertexConsumer vc, int light, int ov, float slideBack, float magDrop) {
        angledBox(ps, vc, light, ov, MAT_POLYMER, 0.0F, 0.02F, 0.05F, -16.0F, 0.0F, 0.0F,
                -0.036F, -0.15F, -0.03F, 0.072F, 0.16F, 0.082F);
        // 扳机护圈 + 扳机
        box(ps, vc, light, ov, MAT_POLYMER, -0.014F, -0.028F, -0.06F, 0.028F, 0.012F, 0.09F);
        box(ps, vc, light, ov, MAT_CHROME, -0.008F, -0.018F, -0.035F, 0.016F, 0.035F, 0.016F);
        // 底把与导轨
        box(ps, vc, light, ov, MAT_GUNMETAL, -0.038F, 0.020F, -0.22F, 0.076F, 0.042F, 0.32F);
        // 抛壳窗与铜弹壳膛口露出
        box(ps, vc, light, ov, MAT_BRASS, -0.022F, 0.052F, -0.09F, 0.044F, 0.028F, 0.085F);
        // 往复套筒
        float zSlide = slideBack * 0.085F;
        box(ps, vc, light, ov, MAT_STEEL, -0.040F, 0.056F, -0.22F + zSlide, 0.080F, 0.052F, 0.32F);
        // 八角形战术消音器
        octagonalZ(ps, vc, light, ov, MAT_BORE, 0.0F, 0.082F, -0.365F, 0.028F, 0.145F);
        // 可拆卸斜角弹匣
        angledBox(ps, vc, light, ov, MAT_TITANIUM, 0.0F, -magDrop, 0.05F, -16.0F, 0.0F, 0.0F,
                -0.026F, -0.165F, -0.020F, 0.052F, 0.14F, 0.060F);
    }

    private static void drawAk47(PoseStack ps, VertexConsumer vc, int light, int ov, float bolt, float magDrop, float magTilt) {
        angledBox(ps, vc, light, ov, MAT_WALNUT, 0.0F, 0.04F, 0.16F, -6.0F, 0.0F, 0.0F,
                -0.036F, -0.06F, 0.0F, 0.072F, 0.105F, 0.28F);
        box(ps, vc, light, ov, MAT_POLYMER, -0.038F, -0.035F, 0.43F, 0.076F, 0.115F, 0.025F);
        box(ps, vc, light, ov, MAT_GUNMETAL, -0.042F, 0.020F, -0.18F, 0.084F, 0.095F, 0.34F);
        angledBox(ps, vc, light, ov, MAT_OLIVE, 0.0F, 0.02F, 0.07F, -18.0F, 0.0F, 0.0F,
                -0.030F, -0.16F, -0.035F, 0.060F, 0.16F, 0.070F);
        // 枪机室开口 + 铜底弹匣可见面
        box(ps, vc, light, ov, MAT_WOOD, -0.044F, 0.025F, -0.38F, 0.088F, 0.082F, 0.20F);
        octagonalZ(ps, vc, light, ov, MAT_STEEL, 0.0F, 0.082F, -0.60F, 0.020F, 0.42F);
        octagonalZ(ps, vc, light, ov, MAT_GUNMETAL, 0.0F, 0.106F, -0.38F, 0.014F, 0.20F);
        box(ps, vc, light, ov, MAT_BORE, -0.026F, 0.058F, -0.63F, 0.052F, 0.046F, 0.045F);
        // 往复拉机柄（右侧）
        box(ps, vc, light, ov, MAT_CHROME, 0.042F, 0.075F, -0.07F + bolt * 0.12F, 0.042F, 0.024F, 0.058F);
        // 两段弯曲香蕉形大弹匣
        ps.pushPose();
        ps.translate(0.0F, -magDrop, -0.04F);
        ps.mulPose(Axis.XP.rotationDegrees(-magTilt));
        box(ps, vc, light, ov, MAT_STEEL, -0.030F, -0.08F, -0.08F, 0.060F, 0.11F, 0.086F);
        angledBox(ps, vc, light, ov, MAT_STEEL, 0.0F, -0.08F, -0.04F, 14.0F, 0.0F, 0.0F,
                -0.029F, -0.115F, -0.042F, 0.058F, 0.12F, 0.082F);
        ps.popPose();
    }

    private static void drawSmg(PoseStack ps, VertexConsumer vc, int light, int ov, float bolt, float magDrop) {
        box(ps, vc, light, ov, MAT_POLYMER, -0.038F, 0.020F, -0.22F, 0.076F, 0.095F, 0.34F);
        // 折叠骨托
        box(ps, vc, light, ov, MAT_TITANIUM, -0.022F, 0.075F, 0.12F, 0.044F, 0.026F, 0.20F);
        box(ps, vc, light, ov, MAT_TITANIUM, -0.022F, 0.015F, 0.12F, 0.044F, 0.022F, 0.20F);
        box(ps, vc, light, ov, MAT_POLYMER, -0.026F, -0.015F, 0.31F, 0.052F, 0.115F, 0.026F);
        angledBox(ps, vc, light, ov, MAT_POLYMER, 0.0F, 0.02F, 0.04F, -14.0F, 0.0F, 0.0F,
                -0.028F, -0.15F, -0.032F, 0.056F, 0.15F, 0.066F);
        angledBox(ps, vc, light, ov, MAT_OLIVE, 0.0F, 0.02F, -0.16F, 8.0F, 0.0F, 0.0F,
                -0.024F, -0.11F, -0.026F, 0.048F, 0.11F, 0.052F);
        octagonalZ(ps, vc, light, ov, MAT_BORE, 0.0F, 0.080F, -0.38F, 0.026F, 0.16F);
        // 皮卡汀尼导轨 + 全息框
        for (int i = 0; i < 4; i++) {
            box(ps, vc, light, ov, MAT_TITANIUM, -0.024F, 0.115F, -0.18F + i * 0.055F, 0.048F, 0.012F, 0.028F);
        }
        box(ps, vc, light, ov, MAT_GUNMETAL, -0.032F, 0.122F, -0.09F, 0.064F, 0.048F, 0.10F);
        box(ps, vc, light, ov, MAT_CHROME, -0.046F, 0.082F, -0.16F + bolt * 0.07F, 0.024F, 0.022F, 0.040F);
        box(ps, vc, light, ov, MAT_TAN, -0.022F, -0.21F - magDrop, -0.085F, 0.044F, 0.23F, 0.058F);
    }

    private static void drawShotgun(PoseStack ps, VertexConsumer vc, int light, int ov, float pump) {
        angledBox(ps, vc, light, ov, MAT_POLYMER, 0.0F, 0.02F, 0.14F, -8.0F, 0.0F, 0.0F,
                -0.040F, -0.05F, 0.0F, 0.080F, 0.11F, 0.28F);
        box(ps, vc, light, ov, MAT_GUNMETAL, -0.042F, 0.025F, -0.18F, 0.084F, 0.095F, 0.32F);
        // 八角形上枪管 + 下管状弹仓
        octagonalZ(ps, vc, light, ov, MAT_STEEL, 0.0F, 0.098F, -0.60F, 0.024F, 0.42F);
        octagonalZ(ps, vc, light, ov, MAT_TITANIUM, 0.0F, 0.052F, -0.56F, 0.021F, 0.38F);
        float pumpOffset = pump * 0.12F;
        box(ps, vc, light, ov, MAT_OLIVE, -0.044F, 0.015F, -0.44F + pumpOffset, 0.088F, 0.068F, 0.18F);
        for (int i = 0; i < 4; i++) {
            box(ps, vc, light, ov, MAT_RED_SHELL, -0.052F, 0.045F, -0.14F + i * 0.052F, 0.016F, 0.045F, 0.034F);
        }
    }

    private static void drawHeavyRifle(PoseStack ps, VertexConsumer vc, int light, int ov, float bolt, float magDrop) {
        box(ps, vc, light, ov, MAT_POLYMER, -0.040F, -0.02F, 0.16F, 0.080F, 0.115F, 0.30F);
        box(ps, vc, light, ov, MAT_GUNMETAL, -0.044F, 0.025F, -0.24F, 0.088F, 0.10F, 0.40F);
        angledBox(ps, vc, light, ov, MAT_OLIVE, 0.0F, 0.02F, 0.07F, -16.0F, 0.0F, 0.0F,
                -0.030F, -0.15F, -0.035F, 0.060F, 0.15F, 0.072F);
        octagonalZ(ps, vc, light, ov, MAT_STEEL, 0.0F, 0.095F, -0.78F, 0.024F, 0.54F);
        box(ps, vc, light, ov, MAT_TITANIUM, -0.046F, 0.062F, -0.85F, 0.092F, 0.074F, 0.09F);
        // 高架战术八角瞄准镜
        box(ps, vc, light, ov, MAT_TITANIUM, -0.026F, 0.125F, -0.14F, 0.052F, 0.030F, 0.22F);
        octagonalZ(ps, vc, light, ov, MAT_POLYMER, 0.0F, 0.175F, -0.24F, 0.034F, 0.34F);
        box(ps, vc, light, ov, MAT_CHROME, 0.044F, 0.085F, -0.04F + bolt * 0.12F, 0.045F, 0.025F, 0.035F);
        box(ps, vc, light, ov, MAT_TITANIUM, -0.048F, -0.04F, -0.52F, 0.020F, 0.09F, 0.024F);
        box(ps, vc, light, ov, MAT_TITANIUM, 0.028F, -0.04F, -0.52F, 0.020F, 0.09F, 0.024F);
        box(ps, vc, light, ov, MAT_TAN, -0.032F, -0.14F - magDrop, -0.14F, 0.064F, 0.165F, 0.13F);
    }

    private static void drawMagnum(PoseStack ps, VertexConsumer vc, int light, int ov, BioGunClientAnimState.SampledAnim anim) {
        // 胡桃木斜握把
        angledBox(ps, vc, light, ov, MAT_WALNUT, 0.0F, 0.01F, 0.09F, -22.0F, 0.0F, 0.0F,
                -0.034F, -0.16F, -0.03F, 0.068F, 0.17F, 0.078F);
        // 重型拉丝不锈钢框架
        box(ps, vc, light, ov, MAT_CHROME, -0.034F, 0.015F, -0.16F, 0.068F, 0.095F, 0.26F);
        box(ps, vc, light, ov, MAT_TITANIUM, -0.014F, -0.03F, -0.06F, 0.028F, 0.014F, 0.09F);
        // 重型八角形枪管 + 散热肋条
        octagonalZ(ps, vc, light, ov, MAT_CHROME, 0.0F, 0.088F, -0.44F, 0.028F, 0.29F);
        box(ps, vc, light, ov, MAT_STEEL, -0.018F, 0.114F, -0.43F, 0.036F, 0.018F, 0.28F);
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
        // 后击锤
        float hammerTilt = Math.max(0.0F, anim.boltTravel) * 28.0F;
        angledBox(ps, vc, light, ov, MAT_STEEL, 0.0F, 0.09F, 0.10F, 24.0F + hammerTilt, 0.0F, 0.0F,
                -0.012F, 0.0F, -0.012F, 0.024F, 0.045F, 0.024F);
    }

    private static void drawM4A1(PoseStack ps, VertexConsumer vc, int light, int ov, float bolt, float magDrop, float magTilt) {
        // 伸缩战术托
        box(ps, vc, light, ov, MAT_POLYMER, -0.036F, 0.01F, 0.16F, 0.072F, 0.105F, 0.24F);
        octagonalZ(ps, vc, light, ov, MAT_GUNMETAL, 0.0F, 0.088F, 0.12F, 0.024F, 0.18F);
        // AR-15 上下机匣
        box(ps, vc, light, ov, MAT_GUNMETAL, -0.040F, 0.022F, -0.18F, 0.080F, 0.095F, 0.32F);
        angledBox(ps, vc, light, ov, MAT_POLYMER, 0.0F, 0.02F, 0.06F, -18.0F, 0.0F, 0.0F,
                -0.028F, -0.15F, -0.032F, 0.056F, 0.15F, 0.066F);
        // 四向导轨护木 + 侧面 PEQ 激光盒
        box(ps, vc, light, ov, MAT_TITANIUM, -0.042F, 0.032F, -0.44F, 0.084F, 0.078F, 0.26F);
        box(ps, vc, light, ov, MAT_TAN, 0.040F, 0.062F, -0.38F, 0.030F, 0.032F, 0.11F);
        // 碳纤维八角消音器
        octagonalZ(ps, vc, light, ov, MAT_TITANIUM, 0.0F, 0.078F, -0.64F, 0.030F, 0.22F);
        // 反射红点瞄准镜座 + T型拉机柄
        box(ps, vc, light, ov, MAT_POLYMER, -0.030F, 0.118F, -0.10F, 0.060F, 0.050F, 0.095F);
        box(ps, vc, light, ov, MAT_CHROME, -0.032F, 0.098F, 0.12F + bolt * 0.09F, 0.064F, 0.018F, 0.030F);
        // STANAG 弹匣
        ps.pushPose();
        ps.translate(0.0F, -magDrop, -0.06F);
        ps.mulPose(Axis.XP.rotationDegrees(-magTilt));
        angledBox(ps, vc, light, ov, MAT_TAN, 0.0F, 0.0F, 0.0F, 8.0F, 0.0F, 0.0F,
                -0.028F, -0.18F, -0.042F, 0.056F, 0.19F, 0.084F);
        ps.popPose();
    }

    private static void drawLmg(PoseStack ps, VertexConsumer vc, int light, int ov, float bolt, float magDrop, float magTilt) {
        angledBox(ps, vc, light, ov, MAT_WALNUT, 0.0F, 0.02F, 0.16F, -8.0F, 0.0F, 0.0F,
                -0.038F, -0.065F, 0.0F, 0.076F, 0.125F, 0.28F);
        box(ps, vc, light, ov, MAT_GUNMETAL, -0.048F, 0.018F, -0.22F, 0.096F, 0.105F, 0.38F);
        angledBox(ps, vc, light, ov, MAT_OLIVE, 0.0F, 0.02F, 0.06F, -16.0F, 0.0F, 0.0F,
                -0.030F, -0.15F, -0.032F, 0.060F, 0.15F, 0.068F);
        // 重型散热鳍片长枪管 + 前折叠双脚架
        octagonalZ(ps, vc, light, ov, MAT_STEEL, 0.0F, 0.086F, -0.74F, 0.026F, 0.52F);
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
        // 科技感分体式钛合金护罩 + 托腮
        box(ps, vc, light, ov, MAT_TITANIUM, -0.038F, 0.015F, 0.14F, 0.076F, 0.11F, 0.25F);
        box(ps, vc, light, ov, MAT_POLYMER, -0.044F, 0.020F, -0.26F, 0.088F, 0.105F, 0.40F);
        angledBox(ps, vc, light, ov, MAT_POLYMER, 0.0F, 0.02F, 0.05F, -18.0F, 0.0F, 0.0F,
                -0.028F, -0.15F, -0.032F, 0.056F, 0.15F, 0.066F);
        // 双轨磁力炮管
        box(ps, vc, light, ov, MAT_STEEL, -0.036F, 0.098F, -0.58F, 0.072F, 0.024F, 0.34F);
        box(ps, vc, light, ov, MAT_STEEL, -0.036F, 0.042F, -0.58F, 0.072F, 0.024F, 0.34F);
        // 随开火后座外张的散热翼片
        float flare = recoil * 14.0F;
        angledBox(ps, vc, light, ov, MAT_TITANIUM, -0.044F, 0.07F, -0.18F, 0.0F, 0.0F, -flare,
                -0.014F, -0.035F, -0.12F, 0.014F, 0.070F, 0.22F);
        angledBox(ps, vc, light, ov, MAT_TITANIUM, 0.044F, 0.07F, -0.18F, 0.0F, 0.0F, flare,
                0.0F, -0.035F, -0.12F, 0.014F, 0.070F, 0.22F);
        // 全息智能瞄准框
        box(ps, vc, light, ov, MAT_GUNMETAL, -0.032F, 0.125F, -0.12F, 0.064F, 0.052F, 0.14F);
        // 底部等离子能量电池弹匣
        box(ps, vc, light, ov, MAT_GUNMETAL, -0.030F, -0.14F - magDrop, -0.14F, 0.060F, 0.155F, 0.115F);
    }

    private static void drawGlowingDetails(PoseStack ps, VertexConsumer vc, BiohazardGunSpec spec,
                                           float barrelHeat, int ammoPct) {
        int fullBright = 0x00F000F0;
        int ov = OverlayTexture.NO_OVERLAY;
        switch (spec) {
            case PISTOL -> {
                box(ps, vc, fullBright, ov, MAT_TRITIUM, -0.024F, 0.108F, 0.07F, 0.012F, 0.014F, 0.014F);
                box(ps, vc, fullBright, ov, MAT_TRITIUM, 0.012F, 0.108F, 0.07F, 0.012F, 0.014F, 0.014F);
                box(ps, vc, fullBright, ov, MAT_TRITIUM, -0.006F, 0.110F, -0.20F, 0.012F, 0.016F, 0.014F);
            }
            case SMG -> box(ps, vc, fullBright, ov, MAT_CYAN_LENS, -0.022F, 0.132F, -0.04F, 0.044F, 0.030F, 0.010F);
            case SHOTGUN -> box(ps, vc, fullBright, ov, MAT_RED_FIBER, -0.007F, 0.126F, -0.57F, 0.014F, 0.016F, 0.018F);
            case HEAVY_RIFLE -> {
                box(ps, vc, fullBright, ov, MAT_CYAN_LENS, -0.026F, 0.152F, -0.245F, 0.052F, 0.052F, 0.010F);
                box(ps, vc, fullBright, ov, MAT_TRITIUM, -0.022F, 0.156F, 0.095F, 0.044F, 0.044F, 0.010F);
            }
            case AK47 -> box(ps, vc, fullBright, ov, MAT_RED_FIBER, -0.006F, 0.110F, -0.57F, 0.012F, 0.016F, 0.014F);
            case MAGNUM -> box(ps, vc, fullBright, ov, MAT_RED_FIBER, -0.007F, 0.132F, -0.41F, 0.014F, 0.018F, 0.018F);
            case M4A1 -> {
                box(ps, vc, fullBright, ov, MAT_RED_FIBER, -0.010F, 0.136F, -0.05F, 0.020F, 0.020F, 0.010F);
                box(ps, vc, fullBright, ov, MAT_TRITIUM, 0.048F, 0.072F, -0.382F, 0.012F, 0.012F, 0.010F);
            }
            case LMG -> box(ps, vc, fullBright, ov, MAT_TRITIUM, -0.006F, 0.118F, -0.71F, 0.012F, 0.018F, 0.014F);
            case PLASMA_RIFLE -> {
                int coils = ammoPct > 65 ? 3 : (ammoPct > 25 ? 2 : (ammoPct > 0 ? 1 : 0));
                for (int i = 0; i < coils; i++) {
                    box(ps, vc, fullBright, ov, MAT_CYAN_LENS, -0.022F, 0.068F, -0.52F + i * 0.11F, 0.044F, 0.028F, 0.048F);
                }
                box(ps, vc, fullBright, ov, MAT_CYAN_LENS, -0.020F, 0.138F, -0.05F, 0.040F, 0.026F, 0.012F);
                box(ps, vc, fullBright, ov, MAT_CYAN_LENS, -0.024F, -0.105F, -0.11F, 0.048F, 0.095F, 0.055F);
            }
        }
        // 高热枪管微弱余辉（LMG / AK47 扫射时发热）
        if (barrelHeat > 0.35F && (spec == BiohazardGunSpec.LMG || spec == BiohazardGunSpec.AK47)) {
            box(ps, vc, fullBright, ov, MAT_RED_FIBER, -0.016F, 0.078F, -0.56F, 0.032F, 0.022F, 0.22F);
        }
    }

    private static void drawMuzzleFlash(PoseStack ps, VertexConsumer vc, float x, float y, float z,
                                        float intensity, BiohazardGunSpec spec) {
        float len = (spec == BiohazardGunSpec.HEAVY_RIFLE ? 0.34F : (spec.isSuppressed() ? 0.12F : 0.24F)) * intensity;
        float rad = (spec == BiohazardGunSpec.SHOTGUN ? 0.13F : (spec.isSuppressed() ? 0.045F : 0.085F)) * intensity;
        int a = (int) ((spec.isSuppressed() ? 130 : 215) * intensity);
        boolean plasma = spec.hasChainArc();
        int r1 = plasma ? 85 : 255;
        int g1 = plasma ? 225 : 215;
        int b1 = plasma ? 255 : 110;
        int r2 = plasma ? 140 : 255;
        int g2 = plasma ? 175 : 185;
        int b2 = plasma ? 255 : 80;
        Matrix4f m = ps.last().pose();
        quad(vc, m, x - rad, y, z, x + rad, y, z, x + rad * 0.2F, y, z - len, x - rad * 0.2F, y, z - len, r1, g1, b1, a);
        quad(vc, m, x, y - rad, z, x, y + rad, z, x, y + rad * 0.2F, z - len, x, y - rad * 0.2F, z - len, r2, g2, b2, a);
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

        // 分方向面明暗乘区，强化金属与握把边缘体积感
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

    private static void quad(VertexConsumer vc, Matrix4f m,
                             float x1, float y1, float z1,
                             float x2, float y2, float z2,
                             float x3, float y3, float z3,
                             float x4, float y4, float z4,
                             int r, int g, int b, int a) {
        vc.addVertex(m, x1, y1, z1).setColor(r, g, b, a);
        vc.addVertex(m, x2, y2, z2).setColor(r, g, b, a);
        vc.addVertex(m, x3, y3, z3).setColor(r, g, b, a);
        vc.addVertex(m, x4, y4, z4).setColor(r, g, b, a);
    }
}
