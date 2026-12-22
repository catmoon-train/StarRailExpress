package org.agmas.noellesroles.vehicle.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ItemSupplier;
import net.minecraft.world.item.ItemDisplayContext;

/** 物品模型的 +Z 端是弹头，直接沿当前速度定向，首帧和下坠段都不朝向相机。 */
public final class TankShellRenderer<T extends Entity & ItemSupplier> extends EntityRenderer<T> {
    private final ItemRenderer items;

    public TankShellRenderer(EntityRendererProvider.Context context) {
        super(context);
        items = context.getItemRenderer();
    }

    @Override public void render(T shell, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        var velocity = shell.getDeltaMovement();
        pose.pushPose();
        pose.mulPose(Axis.YP.rotation((float) Math.atan2(velocity.x, velocity.z)));
        pose.mulPose(Axis.XP.rotation((float) -Math.atan2(velocity.y, velocity.horizontalDistance())));
        pose.scale(.8f, .8f, .8f);
        items.renderStatic(shell.getItem(), ItemDisplayContext.NONE, light, OverlayTexture.NO_OVERLAY,
                pose, buffers, shell.level(), shell.getId());
        pose.popPose();
        super.render(shell, yaw, partial, pose, buffers, light);
    }

    @Override public ResourceLocation getTextureLocation(T shell) { return TextureAtlas.LOCATION_BLOCKS; }
}
