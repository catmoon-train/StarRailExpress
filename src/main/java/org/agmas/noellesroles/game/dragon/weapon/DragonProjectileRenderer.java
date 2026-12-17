package org.agmas.noellesroles.game.dragon.weapon;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.agmas.noellesroles.init.ModItems;

/** 沿用命令方块石枪的模型朝向，火球使用始终面向镜头的自发光火焰弹。 */
public final class DragonProjectileRenderer extends EntityRenderer<DragonProjectile> {
    private final ItemRenderer items;
    private final ItemStack spear = ModItems.DRAGON_SPEAR.getDefaultInstance();
    private final ItemStack fireball = Items.FIRE_CHARGE.getDefaultInstance();

    public DragonProjectileRenderer(EntityRendererProvider.Context context) {
        super(context);
        items = context.getItemRenderer();
    }

    @Override
    public void render(DragonProjectile shot, float yaw, float partialTick, PoseStack pose,
            MultiBufferSource buffers, int light) {
        pose.pushPose();
        if (shot.fireball()) {
            pose.mulPose(entityRenderDispatcher.cameraOrientation());
            pose.mulPose(Axis.YP.rotationDegrees(180));
            pose.mulPose(Axis.ZP.rotationDegrees((shot.tickCount + partialTick) * 14));
            pose.scale(1.6F, 1.6F, 1.6F);
            light = LightTexture.FULL_BRIGHT;
        } else {
            // 石枪沿 +X，最后抵消模型 FIXED 自带的 Y 轴 90° 旋转。
            pose.mulPose(Axis.YP.rotationDegrees(Mth.rotLerp(partialTick, shot.yRotO, shot.getYRot()) - 90));
            pose.mulPose(Axis.ZP.rotationDegrees(Mth.rotLerp(partialTick, shot.xRotO, shot.getXRot())));
            pose.mulPose(Axis.YP.rotationDegrees(-90));
            float scale = 1.15F * shot.scaleFactor();
            pose.scale(scale, scale, scale);
        }
        items.renderStatic(shot.fireball() ? fireball : spear, ItemDisplayContext.FIXED, light,
                OverlayTexture.NO_OVERLAY, pose, buffers, shot.level(), shot.getId());
        pose.popPose();
        super.render(shot, yaw, partialTick, pose, buffers, light);
    }

    @SuppressWarnings("deprecation")
    @Override
    public ResourceLocation getTextureLocation(DragonProjectile shot) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
